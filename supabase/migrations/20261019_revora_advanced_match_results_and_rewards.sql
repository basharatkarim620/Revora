-- ============================================================================
-- REVORA ESPORTS PLATFORM — ADVANCED MATCH RESULTS & PER-PLAYER AC REWARDS
-- File: supabase/migrations/20261019_revora_advanced_match_results_and_rewards.sql
-- Description:
--   1. Enhances tournament_results table with per-participant reward breakdown,
--      user/match links, and payout status.
--   2. Provides atomic, server-side RPC `distribute_match_results_and_rewards`
--      that validates registered participants, calculates placement and kill
--      rewards from authoritative tournament settings, credits wallet accounts,
--      inserts immutable wallet ledger entries with idempotency keys, and records
--      audit logs.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. EXTEND TOURNAMENT_RESULTS SCHEMA
-- ----------------------------------------------------------------------------
ALTER TABLE public.tournament_results
    ADD COLUMN IF NOT EXISTS match_id UUID REFERENCES public.tournament_matches(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS registration_id UUID REFERENCES public.registrations(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS placement_reward_ac INT NOT NULL DEFAULT 0 CHECK (placement_reward_ac >= 0),
    ADD COLUMN IF NOT EXISTS kill_reward_ac INT NOT NULL DEFAULT 0 CHECK (kill_reward_ac >= 0),
    ADD COLUMN IF NOT EXISTS total_reward_ac INT NOT NULL DEFAULT 0 CHECK (total_reward_ac >= 0),
    ADD COLUMN IF NOT EXISTS payout_status TEXT NOT NULL DEFAULT 'PENDING' CHECK (payout_status IN ('PENDING', 'DISTRIBUTED', 'SKIPPED_ZERO', 'ALREADY_CREDITED', 'FAILED')),
    ADD COLUMN IF NOT EXISTS idempotency_key TEXT UNIQUE;

CREATE INDEX IF NOT EXISTS idx_results_user ON public.tournament_results(user_id);
CREATE INDEX IF NOT EXISTS idx_results_match ON public.tournament_results(match_id);

-- RLS Policy: Authenticated users can read tournament results
DROP POLICY IF EXISTS "Public can view tournament results" ON public.tournament_results;
CREATE POLICY "Public can view tournament results"
    ON public.tournament_results FOR SELECT
    USING (true);

-- Admins and Organizers can insert/update results
DROP POLICY IF EXISTS "Admins and Organizers can manage tournament results" ON public.tournament_results;
CREATE POLICY "Admins and Organizers can manage tournament results"
    ON public.tournament_results FOR ALL
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.users
            WHERE users.id = auth.uid()
              AND users.role IN ('ADMIN', 'ORGANIZER')
        )
    );

-- ----------------------------------------------------------------------------
-- 2. SERVER-SIDE RPC: DISTRIBUTE MATCH RESULTS & PER-PLAYER AC REWARDS
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.distribute_match_results_and_rewards(
    p_tournament_id TEXT,
    p_match_id TEXT DEFAULT NULL,
    p_results JSONB DEFAULT '[]'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_operator_id UUID := auth.uid();
    v_operator_role TEXT;
    v_tour public.tournaments%ROWTYPE;
    v_tour_uuid UUID;
    v_match_uuid UUID := NULL;
    v_reward_notes JSONB;
    v_enable_placement BOOLEAN := true;
    v_enable_kill BOOLEAN := true;
    v_per_kill_ac INT := 0;
    v_cap_kills INT := 20;
    v_placements JSONB := '{}'::jsonb;

    v_item JSONB;
    v_user_id UUID;
    v_reg_id UUID;
    v_participant_name TEXT;
    v_rank INT;
    v_kills INT;
    v_capped_kills INT;
    v_placement_ac INT;
    v_kill_ac INT;
    v_total_ac INT;
    v_idempotency_key TEXT;
    v_account_id UUID;
    v_payout_status TEXT;

    v_credited_count INT := 0;
    v_total_distributed_ac INT := 0;
    v_results_output JSONB := '[]'::jsonb;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    -- 1. Authenticate caller
    IF v_operator_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required.';
    END IF;

    -- 2. Verify Admin or Organizer role
    SELECT role INTO v_operator_role
    FROM public.users
    WHERE id = v_operator_id;

    IF v_operator_role NOT IN ('ADMIN', 'ORGANIZER') THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators and Organizers can publish results and distribute rewards.';
    END IF;

    -- 3. Resolve tournament UUID & lock row
    BEGIN
        v_tour_uuid := p_tournament_id::UUID;
    EXCEPTION WHEN OTHERS THEN
        RAISE EXCEPTION 'Invalid tournament UUID format: %', p_tournament_id;
    END;

    IF p_match_id IS NOT NULL AND p_match_id != '' AND p_match_id != 'main' THEN
        BEGIN
            v_match_uuid := p_match_id::UUID;
        EXCEPTION WHEN OTHERS THEN
            v_match_uuid := NULL;
        END;
    END IF;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_tour_uuid
    FOR UPDATE;

    IF v_tour.id IS NULL THEN
        RAISE EXCEPTION 'Tournament % not found.', p_tournament_id;
    END IF;

    -- Organizers can only manage their own tournaments (unless Admin)
    IF v_operator_role = 'ORGANIZER' AND v_tour.organizer_id IS NOT NULL AND v_tour.organizer_id != v_operator_id::text THEN
        RAISE EXCEPTION 'Unauthorized: Organizers can only record results for their own tournaments.';
    END IF;

    -- 4. Parse authoritative reward configuration from tournament
    IF v_tour.reward_notes IS NOT NULL AND TRIM(v_tour.reward_notes) LIKE '{%}' THEN
        BEGIN
            v_reward_notes := v_tour.reward_notes::JSONB;
            v_enable_placement := COALESCE((v_reward_notes->>'enable_placement_rewards')::BOOLEAN, true);
            v_enable_kill := COALESCE((v_reward_notes->>'enable_per_kill_reward')::BOOLEAN, v_tour.per_kill_ac > 0);
            v_per_kill_ac := COALESCE((v_reward_notes->>'per_kill_ac')::INT, v_tour.per_kill_ac);
            v_cap_kills := COALESCE((v_reward_notes->>'per_kill_cap')::INT, 20);
            v_placements := COALESCE(v_reward_notes->'placement_rewards', '{}'::jsonb);
        EXCEPTION WHEN OTHERS THEN
            v_enable_placement := true;
            v_enable_kill := v_tour.per_kill_ac > 0;
            v_per_kill_ac := v_tour.per_kill_ac;
            v_cap_kills := 20;
            v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
        END;
    ELSE
        v_enable_placement := v_tour.prize_pool_ac > 0;
        v_enable_kill := v_tour.per_kill_ac > 0;
        v_per_kill_ac := v_tour.per_kill_ac;
        v_cap_kills := 20;
        v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
    END IF;

    -- 5. Process each participant result
    FOR v_item IN SELECT * FROM jsonb_array_elements(p_results)
    LOOP
        BEGIN
            v_user_id := (v_item->>'user_id')::UUID;
        EXCEPTION WHEN OTHERS THEN
            v_user_id := NULL;
        END;

        BEGIN
            v_reg_id := (v_item->>'registration_id')::UUID;
        EXCEPTION WHEN OTHERS THEN
            v_reg_id := NULL;
        END;

        v_participant_name := COALESCE(v_item->>'participant_name', 'Participant');
        v_rank := COALESCE((v_item->>'rank')::INT, 1);
        v_kills := GREATEST(0, COALESCE((v_item->>'kills')::INT, 0));

        IF v_user_id IS NULL THEN
            CONTINUE; -- Skip entries without a valid user ID
        END IF;

        -- Validate participant registration for this tournament
        IF NOT EXISTS (
            SELECT 1 FROM public.registrations
            WHERE tournament_id = v_tour_uuid
              AND (user_id = v_user_id OR (v_reg_id IS NOT NULL AND id = v_reg_id))
        ) THEN
            RAISE EXCEPTION 'Security error: User % is not a registered participant in tournament %.', v_user_id, p_tournament_id;
        END IF;

        -- Calculate Placement Reward
        IF v_enable_placement AND v_rank > 0 AND v_placements ? v_rank::TEXT THEN
            v_placement_ac := GREATEST(0, (v_placements->>v_rank::TEXT)::INT);
        ELSE
            v_placement_ac := 0;
        END IF;

        -- Calculate Kill Reward (Capped at configured max kills)
        v_capped_kills := LEAST(v_kills, v_cap_kills);
        IF v_enable_kill AND v_kills > 0 THEN
            v_kill_ac := GREATEST(0, v_capped_kills * v_per_kill_ac);
        ELSE
            v_kill_ac := 0;
        END IF;

        -- Total calculated reward
        v_total_ac := v_placement_ac + v_kill_ac;

        -- Unique idempotency key per tournament/match/user
        v_idempotency_key := format('reward_%s_%s_%s', p_tournament_id, COALESCE(p_match_id, 'main'), v_user_id);

        -- Check if already credited
        IF EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = v_idempotency_key) THEN
            v_payout_status := 'ALREADY_CREDITED';
        ELSIF v_total_ac > 0 THEN
            -- Get or create wallet
            v_account_id := public.get_or_create_wallet_account(v_user_id);

            -- Increment wallet balance
            UPDATE public.wallet_accounts
            SET available_balance = available_balance + v_total_ac,
                updated_at = v_now
            WHERE id = v_account_id;

            -- Update user profile stats
            PERFORM set_config('arenax.financial_operation', 'true', true);
            UPDATE public.users
            SET wallet_balance = wallet_balance + (v_total_ac / 10.0),
                booyah_count = CASE WHEN v_rank = 1 THEN booyah_count + 1 ELSE booyah_count END,
                total_kills = total_kills + v_kills,
                total_matches = total_matches + 1,
                updated_at = v_now
            WHERE id = v_user_id;
            PERFORM set_config('arenax.financial_operation', 'false', true);

            -- Insert immutable wallet ledger entry
            INSERT INTO public.wallet_ledger (
                user_id,
                wallet_account_id,
                transaction_type,
                direction,
                amount,
                currency_code,
                status,
                idempotency_key,
                reference_type,
                reference_id,
                description,
                metadata,
                created_at,
                processed_at
            ) VALUES (
                v_user_id,
                v_account_id,
                'TOURNAMENT_PRIZE',
                'CREDIT',
                v_total_ac,
                'AC',
                'COMPLETED',
                v_idempotency_key,
                'TOURNAMENT_RESULT',
                p_tournament_id,
                format('Tournament Reward (%s: Rank #%s +%s AC, %s Kills +%s AC)', v_tour.title, v_rank, v_placement_ac, v_kills, v_kill_ac),
                jsonb_build_object(
                    'tournament_id', p_tournament_id,
                    'match_id', p_match_id,
                    'rank', v_rank,
                    'kills', v_kills,
                    'placement_reward_ac', v_placement_ac,
                    'kill_reward_ac', v_kill_ac,
                    'total_reward_ac', v_total_ac
                ),
                v_now,
                v_now
            );

            -- Financial audit log
            INSERT INTO public.financial_audit_logs (
                action,
                performed_by,
                target_user_id,
                amount_inr,
                details
            ) VALUES (
                'TOURNAMENT_REWARD_CREDIT',
                v_operator_id,
                v_user_id,
                (v_total_ac / 10.0),
                jsonb_build_object(
                    'tournament_id', p_tournament_id,
                    'match_id', p_match_id,
                    'rank', v_rank,
                    'kills', v_kills,
                    'coins_credited', v_total_ac
                )
            );

            v_payout_status := 'DISTRIBUTED';
            v_credited_count := v_credited_count + 1;
            v_total_distributed_ac := v_total_distributed_ac + v_total_ac;
        ELSE
            v_payout_status := 'SKIPPED_ZERO';
        END IF;

        -- Record into tournament_results table
        INSERT INTO public.tournament_results (
            tournament_id,
            match_id,
            user_id,
            registration_id,
            winner_team_name,
            winner_leader_name,
            kills,
            rank,
            prize_amount_ac,
            placement_reward_ac,
            kill_reward_ac,
            total_reward_ac,
            payout_status,
            idempotency_key,
            created_at
        ) VALUES (
            v_tour_uuid,
            v_match_uuid,
            v_user_id,
            v_reg_id,
            v_participant_name,
            v_participant_name,
            v_kills,
            v_rank,
            v_total_ac,
            v_placement_ac,
            v_kill_ac,
            v_total_ac,
            v_payout_status,
            v_idempotency_key,
            v_now
        )
        ON CONFLICT (idempotency_key) DO UPDATE SET
            kills = EXCLUDED.kills,
            rank = EXCLUDED.rank,
            prize_amount_ac = EXCLUDED.prize_amount_ac,
            placement_reward_ac = EXCLUDED.placement_reward_ac,
            kill_reward_ac = EXCLUDED.kill_reward_ac,
            total_reward_ac = EXCLUDED.total_reward_ac,
            payout_status = EXCLUDED.payout_status;

        -- Append item to output array
        v_results_output := v_results_output || jsonb_build_object(
            'user_id', v_user_id,
            'participant_name', v_participant_name,
            'rank', v_rank,
            'kills', v_kills,
            'placement_reward_ac', v_placement_ac,
            'kill_reward_ac', v_kill_ac,
            'total_reward_ac', v_total_ac,
            'payout_status', v_payout_status
        );
    END LOOP;

    -- Update match status if match specified
    IF v_match_uuid IS NOT NULL THEN
        UPDATE public.tournament_matches
        SET status = 'FINISHED'
        WHERE id = v_match_uuid;
    END IF;

    -- Update tournament status to COMPLETED
    UPDATE public.tournaments
    SET status = 'COMPLETED',
        updated_at = v_now
    WHERE id = v_tour_uuid;

    RETURN jsonb_build_object(
        'success', true,
        'tournament_id', p_tournament_id,
        'credited_participants', v_credited_count,
        'total_distributed_ac', v_total_distributed_ac,
        'participants', v_results_output
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.distribute_match_results_and_rewards(TEXT, TEXT, JSONB) TO authenticated;
