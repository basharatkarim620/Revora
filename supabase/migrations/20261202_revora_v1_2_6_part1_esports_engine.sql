-- ============================================================================
-- REVORA v1.2.6 PART 1 — UNIFIED ESPORTS ENGINE, MULTI-MATCH CHAMPIONSHIPS
-- AND TEAM REWARD LEDGER (ADDITIVE & IDEMPOTENT)
-- ============================================================================

-- 1. Additive schema extensions on championships & tournament_results
ALTER TABLE public.championships
    ADD COLUMN IF NOT EXISTS tournament_id UUID REFERENCES public.tournaments(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS expected_match_count INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS reward_scope TEXT NOT NULL DEFAULT 'TEAM';

ALTER TABLE public.tournament_results
    ADD COLUMN IF NOT EXISTS team_id TEXT,
    ADD COLUMN IF NOT EXISTS member_igns TEXT,
    ADD COLUMN IF NOT EXISTS match_number INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS reward_scope TEXT NOT NULL DEFAULT 'PLAYER';

CREATE INDEX IF NOT EXISTS idx_championships_tournament_id
    ON public.championships(tournament_id);

CREATE INDEX IF NOT EXISTS idx_tournament_results_tour_match
    ON public.tournament_results(tournament_id, match_id);

-- 2. Team Wallet & Team Reward Ledger for Duo / Squad prizes
--    (Ensures Duo/Squad prizes never silently route into a single member's solo wallet)
CREATE TABLE IF NOT EXISTS public.team_wallet_accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id TEXT NOT NULL,
    team_name TEXT NOT NULL DEFAULT '',
    currency_code TEXT NOT NULL DEFAULT 'AC',
    available_balance INT NOT NULL DEFAULT 0 CHECK (available_balance >= 0),
    pending_balance INT NOT NULL DEFAULT 0 CHECK (pending_balance >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    UNIQUE (team_id, currency_code)
);

CREATE TABLE IF NOT EXISTS public.team_reward_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_wallet_id UUID NOT NULL REFERENCES public.team_wallet_accounts(id) ON DELETE CASCADE,
    team_id TEXT NOT NULL,
    team_name TEXT NOT NULL DEFAULT '',
    tournament_id UUID REFERENCES public.tournaments(id) ON DELETE SET NULL,
    championship_id UUID REFERENCES public.championships(id) ON DELETE SET NULL,
    reward_scope TEXT NOT NULL DEFAULT 'TEAM',
    amount_ac INT NOT NULL CHECK (amount_ac > 0),
    balance_before INT NOT NULL DEFAULT 0,
    balance_after INT NOT NULL DEFAULT 0,
    description TEXT NOT NULL DEFAULT '',
    idempotency_key TEXT NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

-- 3. Championship Final Payout Idempotency Ledger (keyed by championship_id + reward_scope)
CREATE TABLE IF NOT EXISTS public.championship_reward_payouts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    championship_id TEXT NOT NULL,
    tournament_id UUID NOT NULL REFERENCES public.tournaments(id) ON DELETE CASCADE,
    reward_scope TEXT NOT NULL,
    rank INT NOT NULL CHECK (rank >= 1),
    participant_key TEXT NOT NULL,
    recipient_user_id UUID REFERENCES public.users(id) ON DELETE SET NULL,
    team_id TEXT,
    amount_ac INT NOT NULL DEFAULT 0,
    idempotency_key TEXT NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    UNIQUE (championship_id, reward_scope, participant_key),
    UNIQUE (championship_id, reward_scope, rank)
);

ALTER TABLE public.team_wallet_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.team_reward_ledger ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.championship_reward_payouts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "team_wallet_accounts_read_authenticated" ON public.team_wallet_accounts;
CREATE POLICY "team_wallet_accounts_read_authenticated"
    ON public.team_wallet_accounts FOR SELECT
    TO authenticated
    USING (true);

DROP POLICY IF EXISTS "team_reward_ledger_read_authenticated" ON public.team_reward_ledger;
CREATE POLICY "team_reward_ledger_read_authenticated"
    ON public.team_reward_ledger FOR SELECT
    TO authenticated
    USING (true);

DROP POLICY IF EXISTS "championship_reward_payouts_read_authenticated" ON public.championship_reward_payouts;
CREATE POLICY "championship_reward_payouts_read_authenticated"
    ON public.championship_reward_payouts FOR SELECT
    TO authenticated
    USING (true);

-- 4. Helper for standard placement points across all modes
CREATE OR REPLACE FUNCTION public.revora_placement_points(p_rank INT)
RETURNS INT
LANGUAGE sql
IMMUTABLE
AS $$
    SELECT CASE p_rank
        WHEN 1 THEN 12
        WHEN 2 THEN 9
        WHEN 3 THEN 8
        WHEN 4 THEN 7
        WHEN 5 THEN 6
        WHEN 6 THEN 5
        WHEN 7 THEN 4
        WHEN 8 THEN 3
        WHEN 9 THEN 2
        WHEN 10 THEN 1
        ELSE 0
    END;
$$;

-- 5. Upgraded distribute_match_results_and_rewards:
--    - Standard single-match tournaments preserve immediate per-match payouts.
--    - Multi-match championships record verified per-match results, mark ONLY the
--      played match FINISHED, keep the championship ONGOING until ALL matches are
--      verified, and defer 1st/2nd/3rd placement payouts to finalize_championship_rewards.
--    - Team modes route TEAM placement rewards to team_wallet_accounts / team_reward_ledger.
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
    v_tour public.tournaments%ROWTYPE;
    v_tour_uuid UUID;
    v_match_uuid UUID := NULL;
    v_match public.tournament_matches%ROWTYPE;
    v_match_key TEXT;
    v_match_number INT := 1;
    v_reward_notes JSONB;
    v_enable_placement BOOLEAN := true;
    v_enable_kill BOOLEAN := true;
    v_per_kill_ac INT := 0;
    v_cap_kills INT := 20;
    v_placements JSONB := '{}'::jsonb;

    v_total_matches INT := 1;
    v_champ_expected INT := 1;
    v_champ_id UUID := NULL;
    v_is_championship BOOLEAN := false;
    v_is_multi_match_champ BOOLEAN := false;
    v_finished_matches INT := 0;

    v_item JSONB;
    v_user_id UUID;
    v_resolved_reg_id UUID;
    v_participant_name TEXT;
    v_team_id TEXT;
    v_member_igns TEXT;
    v_reward_scope TEXT;
    v_rank INT;
    v_kills INT;
    v_capped_kills INT;
    v_placement_ac INT;
    v_kill_ac INT;
    v_total_ac INT;
    v_idempotency_key TEXT;
    v_account public.wallet_accounts%ROWTYPE;
    v_team_wallet public.team_wallet_accounts%ROWTYPE;
    v_payout_status TEXT;
    v_result_already_recorded BOOLEAN := false;

    v_credited_count INT := 0;
    v_total_distributed_ac INT := 0;
    v_results_output JSONB := '[]'::jsonb;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_operator_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required.';
    END IF;

    BEGIN
        v_tour_uuid := TRIM(p_tournament_id)::UUID;
    EXCEPTION WHEN OTHERS THEN
        RAISE EXCEPTION 'Invalid tournament UUID format: %', p_tournament_id;
    END;

    IF p_match_id IS NOT NULL AND TRIM(p_match_id) <> '' AND LOWER(TRIM(p_match_id)) <> 'main' THEN
        BEGIN
            v_match_uuid := TRIM(p_match_id)::UUID;
            v_match_key := v_match_uuid::text;
        EXCEPTION WHEN OTHERS THEN
            RAISE EXCEPTION 'Invalid match UUID format: %', p_match_id;
        END;
    ELSE
        v_match_uuid := NULL;
        v_match_key := 'main';
    END IF;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_tour_uuid
    FOR UPDATE;

    IF v_tour.id IS NULL THEN
        RAISE EXCEPTION 'Tournament % not found.', p_tournament_id;
    END IF;

    IF NOT public.can_manage_tournament(v_tour_uuid) THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators or the owning Organizer can publish results.';
    END IF;

    IF v_tour.status = 'CANCELLED' THEN
        RAISE EXCEPTION 'Cannot distribute results or rewards for a CANCELLED tournament.';
    END IF;

    SELECT COUNT(*) INTO v_total_matches
    FROM public.tournament_matches
    WHERE tournament_id = v_tour_uuid
      AND COALESCE(status, 'PENDING') <> 'ABANDONED';

    SELECT id, COALESCE(expected_match_count, 1)
    INTO v_champ_id, v_champ_expected
    FROM public.championships
    WHERE tournament_id = v_tour_uuid OR id = v_tour_uuid
    LIMIT 1;

    v_is_championship := (
        v_champ_id IS NOT NULL
        OR UPPER(COALESCE(v_tour.match_type, '')) LIKE '%CHAMPIONSHIP%'
        OR UPPER(COALESCE(v_tour.match_type, '')) LIKE '%MULTI_STAGE%'
        OR UPPER(COALESCE(v_tour.reward_notes, '')) LIKE '%TYPE: ESPORTS CHAMPIONSHIP%'
    );
    v_champ_expected := GREATEST(1, COALESCE(v_champ_expected, 1), COALESCE(v_total_matches, 1));
    v_is_multi_match_champ := (v_is_championship AND v_champ_expected > 1) OR (v_total_matches > 1);

    IF v_match_uuid IS NOT NULL THEN
        SELECT * INTO v_match
        FROM public.tournament_matches
        WHERE id = v_match_uuid
          AND tournament_id = v_tour_uuid
        FOR UPDATE;

        IF v_match.id IS NULL THEN
            RAISE EXCEPTION 'Match % does not belong to tournament %.', v_match_uuid, v_tour_uuid;
        END IF;

        IF v_match.status = 'ABANDONED' THEN
            RAISE EXCEPTION 'Cannot distribute results or rewards for an ABANDONED match.';
        END IF;
        v_match_number := GREATEST(1, COALESCE(v_match.match_number, 1));
    END IF;

    IF jsonb_typeof(p_results) IS DISTINCT FROM 'array' OR jsonb_array_length(p_results) = 0 THEN
        RAISE EXCEPTION 'Invalid p_results payload: expected a non-empty JSON array.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements(p_results) AS elem
        WHERE COALESCE(TRIM(elem->>'user_id'), '') = ''
    ) THEN
        RAISE EXCEPTION 'Invalid p_results payload: every result entry must include a valid user_id.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements(p_results) AS elem
        GROUP BY LOWER(TRIM(elem->>'user_id'))
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate user_id detected in p_results payload.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements(p_results) AS elem
        GROUP BY (TRIM(elem->>'rank'))::INT
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate rank detected in p_results payload.';
    END IF;

    -- Parse reward configuration
    IF v_tour.reward_notes IS NOT NULL AND TRIM(v_tour.reward_notes) LIKE '{%}' THEN
        BEGIN
            v_reward_notes := v_tour.reward_notes::JSONB;
            v_enable_placement := COALESCE((v_reward_notes->>'enable_placement_rewards')::BOOLEAN, true);
            v_enable_kill := COALESCE((v_reward_notes->>'enable_per_kill_reward')::BOOLEAN, v_tour.per_kill_ac > 0);
            v_per_kill_ac := GREATEST(0, COALESCE((v_reward_notes->>'per_kill_ac')::INT, v_tour.per_kill_ac));
            v_cap_kills := CASE
                WHEN COALESCE((v_reward_notes->>'per_kill_cap')::INT, 20) > 0
                THEN (v_reward_notes->>'per_kill_cap')::INT
                ELSE 20
            END;
            v_placements := COALESCE(v_reward_notes->'placement_rewards', '{}'::jsonb);
            IF jsonb_typeof(v_placements) IS DISTINCT FROM 'object' THEN
                v_placements := '{}'::jsonb;
            END IF;
        EXCEPTION WHEN OTHERS THEN
            v_enable_placement := v_tour.prize_pool_ac > 0;
            v_enable_kill := v_tour.per_kill_ac > 0;
            v_per_kill_ac := GREATEST(0, v_tour.per_kill_ac);
            v_cap_kills := 20;
            v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
        END;
    ELSE
        v_enable_placement := v_tour.prize_pool_ac > 0;
        v_enable_kill := v_tour.per_kill_ac > 0;
        v_per_kill_ac := GREATEST(0, v_tour.per_kill_ac);
        v_cap_kills := 20;
        v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
    END IF;

    FOR v_item IN
        SELECT elem FROM jsonb_array_elements(p_results) AS elem
        WHERE COALESCE(TRIM(elem->>'user_id'), '') <> ''
        ORDER BY (elem->>'user_id')::UUID ASC
    LOOP
        v_user_id := (TRIM(v_item->>'user_id'))::UUID;
        v_participant_name := COALESCE(NULLIF(TRIM(v_item->>'participant_name'), ''), 'Participant');
        v_team_id := NULLIF(TRIM(COALESCE(v_item->>'team_id', '')), '');
        v_member_igns := COALESCE(TRIM(v_item->>'member_igns'), '');
        v_reward_scope := UPPER(COALESCE(NULLIF(TRIM(v_item->>'reward_scope'), ''), CASE WHEN UPPER(COALESCE(v_tour.game_mode, 'SOLO')) = 'SOLO' THEN 'PLAYER' ELSE 'TEAM' END));
        v_rank := (TRIM(v_item->>'rank'))::INT;
        v_kills := GREATEST(0, COALESCE(NULLIF(TRIM(v_item->>'kills'), '')::INT, 0));

        IF v_rank < 1 THEN
            RAISE EXCEPTION 'Invalid rank for user %', v_user_id;
        END IF;

        SELECT r.id INTO v_resolved_reg_id
        FROM public.registrations r
        WHERE r.tournament_id = v_tour_uuid
          AND r.user_id = v_user_id
          AND r.status = 'CONFIRMED'
        LIMIT 1;

        IF v_resolved_reg_id IS NULL THEN
            RAISE EXCEPTION 'Security error: User % does not have a CONFIRMED registration in tournament %.', v_user_id, p_tournament_id;
        END IF;

        IF EXISTS (
            SELECT 1 FROM public.tournament_results tr
            WHERE tr.tournament_id = v_tour_uuid
              AND COALESCE(tr.match_id::text, 'main') = v_match_key
              AND tr.rank = v_rank
              AND tr.user_id IS DISTINCT FROM v_user_id
        ) THEN
            RAISE EXCEPTION 'Rank #% has already been awarded to another participant for this match.', v_rank;
        END IF;

        v_idempotency_key := format('reward_%s_%s_%s', v_tour_uuid::text, v_match_key, v_user_id::text);

        IF v_is_multi_match_champ THEN
            -- Multi-match championship: NEVER pay 1st/2nd/3rd placement prizes on individual matches!
            v_placement_ac := 0;
            v_kill_ac := 0;
            v_total_ac := 0;
            v_payout_status := 'CHAMPIONSHIP_PENDING_FINAL';
        ELSE
            IF v_enable_placement AND v_rank > 0 AND v_placements ? v_rank::TEXT THEN
                BEGIN
                    v_placement_ac := GREATEST(0, (v_placements->>v_rank::TEXT)::INT);
                EXCEPTION WHEN OTHERS THEN
                    v_placement_ac := 0;
                END;
            ELSE
                v_placement_ac := 0;
            END IF;

            v_capped_kills := LEAST(v_kills, v_cap_kills);
            IF v_enable_kill AND v_kills > 0 AND v_per_kill_ac > 0 THEN
                v_kill_ac := GREATEST(0, v_capped_kills * v_per_kill_ac);
            ELSE
                v_kill_ac := 0;
            END IF;
            v_total_ac := v_placement_ac + v_kill_ac;

            SELECT EXISTS (
                SELECT 1 FROM public.tournament_results
                WHERE idempotency_key = v_idempotency_key
                  AND payout_status IN ('DISTRIBUTED', 'SKIPPED_ZERO', 'ALREADY_CREDITED')
            ) INTO v_result_already_recorded;

            IF v_result_already_recorded
               OR EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = v_idempotency_key)
               OR EXISTS (SELECT 1 FROM public.team_reward_ledger WHERE idempotency_key = v_idempotency_key)
            THEN
                v_payout_status := 'ALREADY_CREDITED';
            ELSIF v_total_ac > 0 THEN
                IF v_reward_scope = 'TEAM' AND v_team_id IS NOT NULL THEN
                    -- Route Duo/Squad placement & match prize to the Team's Reward Ledger (never into one member's solo wallet)
                    INSERT INTO public.team_wallet_accounts (team_id, team_name, currency_code, available_balance, pending_balance)
                    VALUES (v_team_id, v_participant_name, 'AC', 0, 0)
                    ON CONFLICT (team_id, currency_code) DO NOTHING;

                    SELECT * INTO v_team_wallet
                    FROM public.team_wallet_accounts
                    WHERE team_id = v_team_id AND currency_code = 'AC'
                    FOR UPDATE;

                    UPDATE public.team_wallet_accounts
                    SET available_balance = available_balance + v_total_ac,
                        team_name = COALESCE(NULLIF(v_participant_name, ''), team_name),
                        updated_at = v_now
                    WHERE id = v_team_wallet.id;

                    INSERT INTO public.team_reward_ledger (
                        team_wallet_id, team_id, team_name, tournament_id, championship_id,
                        reward_scope, amount_ac, balance_before, balance_after,
                        description, idempotency_key, created_at
                    ) VALUES (
                        v_team_wallet.id, v_team_id, v_participant_name, v_tour_uuid, v_champ_id,
                        'TEAM', v_total_ac, v_team_wallet.available_balance,
                        v_team_wallet.available_balance + v_total_ac,
                        format('Team Match Reward (%s: Rank #%s +%s AC, %s Kills +%s AC)', v_tour.title, v_rank, v_placement_ac, v_kills, v_kill_ac),
                        v_idempotency_key, v_now
                    );
                ELSE
                    -- Route Solo reward to individual player's wallet
                    INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
                    VALUES (v_user_id, 'AC', 0, 0)
                    ON CONFLICT (user_id, currency_code) DO NOTHING;

                    SELECT * INTO v_account
                    FROM public.wallet_accounts
                    WHERE user_id = v_user_id AND currency_code = 'AC'
                    FOR UPDATE;

                    UPDATE public.wallet_accounts
                    SET available_balance = available_balance + v_total_ac,
                        updated_at = v_now
                    WHERE id = v_account.id;

                    INSERT INTO public.wallet_ledger (
                        account_id, user_id, transaction_type, direction, amount,
                        balance_before, balance_after, description, reference_id,
                        idempotency_key, created_at
                    ) VALUES (
                        v_account.id, v_user_id, 'TOURNAMENT_REWARD', 'CREDIT', v_total_ac,
                        v_account.available_balance, v_account.available_balance + v_total_ac,
                        format('Tournament Reward (%s: Rank #%s +%s AC, %s Kills +%s AC)', v_tour.title, v_rank, v_placement_ac, v_kills, v_kill_ac),
                        v_tour_uuid::text, v_idempotency_key, v_now
                    );
                END IF;

                PERFORM set_config('arenax.financial_operation', 'true', true);
                UPDATE public.users
                SET wallet_balance = CASE
                        WHEN v_reward_scope = 'TEAM' AND v_team_id IS NOT NULL THEN wallet_balance
                        ELSE wallet_balance + v_total_ac
                    END,
                    booyah_count = CASE WHEN v_rank = 1 THEN booyah_count + 1 ELSE booyah_count END,
                    total_kills = total_kills + v_kills,
                    total_matches = total_matches + 1,
                    updated_at = v_now
                WHERE id = v_user_id;
                PERFORM set_config('arenax.financial_operation', 'false', true);

                v_payout_status := 'DISTRIBUTED';
                v_credited_count := v_credited_count + 1;
                v_total_distributed_ac := v_total_distributed_ac + v_total_ac;
            ELSE
                v_payout_status := 'SKIPPED_ZERO';
            END IF;
        END IF;

        INSERT INTO public.tournament_results (
            tournament_id, match_id, match_number, user_id, registration_id,
            team_id, member_igns, reward_scope,
            winner_team_name, winner_leader_name, kills, rank,
            prize_amount_ac, placement_reward_ac, kill_reward_ac, total_reward_ac,
            payout_status, idempotency_key, created_at
        ) VALUES (
            v_tour_uuid, v_match_uuid, v_match_number, v_user_id, v_resolved_reg_id,
            v_team_id, v_member_igns, v_reward_scope,
            v_participant_name, v_participant_name, v_kills, v_rank,
            v_total_ac, v_placement_ac, v_kill_ac, v_total_ac,
            v_payout_status, v_idempotency_key, v_now
        )
        ON CONFLICT (idempotency_key) DO UPDATE SET
            rank = EXCLUDED.rank,
            kills = EXCLUDED.kills,
            team_id = COALESCE(EXCLUDED.team_id, public.tournament_results.team_id),
            member_igns = COALESCE(NULLIF(EXCLUDED.member_igns, ''), public.tournament_results.member_igns),
            reward_scope = EXCLUDED.reward_scope,
            winner_team_name = EXCLUDED.winner_team_name,
            match_number = EXCLUDED.match_number;

        v_results_output := v_results_output || jsonb_build_object(
            'user_id', v_user_id,
            'team_id', v_team_id,
            'participant_name', v_participant_name,
            'rank', v_rank,
            'kills', v_kills,
            'placement_reward_ac', v_placement_ac,
            'kill_reward_ac', v_kill_ac,
            'total_reward_ac', v_total_ac,
            'reward_scope', v_reward_scope,
            'payout_status', v_payout_status
        );
    END LOOP;

    IF v_match_uuid IS NOT NULL THEN
        UPDATE public.tournament_matches
        SET status = 'FINISHED'
        WHERE id = v_match_uuid;
    END IF;

    SELECT COUNT(*) INTO v_finished_matches
    FROM public.tournament_matches
    WHERE tournament_id = v_tour_uuid
      AND status = 'FINISHED';

    IF v_is_multi_match_champ THEN
        -- Keep championship ONGOING until ALL configured matches finish and finalize_championship_rewards runs!
        UPDATE public.tournaments
        SET status = 'ONGOING',
            updated_at = v_now
        WHERE id = v_tour_uuid;

        IF v_champ_id IS NOT NULL THEN
            UPDATE public.championships
            SET status = 'ONGOING',
                updated_at = v_now
            WHERE id = v_champ_id;
        END IF;
    ELSE
        UPDATE public.tournaments
        SET status = 'COMPLETED',
            updated_at = v_now
        WHERE id = v_tour_uuid;

        IF v_champ_id IS NOT NULL THEN
            UPDATE public.championships
            SET status = 'COMPLETED',
                updated_at = v_now
            WHERE id = v_champ_id;
        END IF;
    END IF;

    RETURN jsonb_build_object(
        'status', 'ok',
        'success', true,
        'is_multi_match_championship', v_is_multi_match_champ,
        'finished_matches', v_finished_matches,
        'expected_matches', v_champ_expected,
        'credited_participants', v_credited_count,
        'total_distributed_ac', v_total_distributed_ac,
        'participants', v_results_output,
        'message', CASE
            WHEN v_is_multi_match_champ THEN
                format('Match #%s verified (%s/%s matches completed). Championship remains active until all matches finish.', v_match_number, v_finished_matches, v_champ_expected)
            ELSE
                format('Published results and credited %s participant(s) (%s AC).', v_credited_count, v_total_distributed_ac)
        END
    );
END;
$$;

-- 6. Finalize Multi-Match Championship: verifies all matches completed, computes final overall
--    standings via the exact 5-tier tie-breaker, credits 1st/2nd/3rd ONCE with
--    (championship_id + reward_scope) idempotency, and routes Solo->Player / Team->Team Ledger.
CREATE OR REPLACE FUNCTION public.finalize_championship_rewards(
    p_tournament_id TEXT,
    p_reward_scope TEXT DEFAULT 'AUTO'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_operator_id UUID := auth.uid();
    v_tour public.tournaments%ROWTYPE;
    v_tour_uuid UUID;
    v_champ_id UUID := NULL;
    v_champ_key TEXT;
    v_expected_matches INT := 1;
    v_finished_matches INT := 0;
    v_reward_notes JSONB;
    v_enable_placement BOOLEAN := true;
    v_placements JSONB := '{}'::jsonb;
    v_scope TEXT;
    v_row RECORD;
    v_rank_counter INT := 0;
    v_prize_ac INT := 0;
    v_idempotency_key TEXT;
    v_already_exists BOOLEAN := false;
    v_credited_count INT := 0;
    v_total_distributed_ac INT := 0;
    v_account public.wallet_accounts%ROWTYPE;
    v_team_wallet public.team_wallet_accounts%ROWTYPE;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_payouts JSONB := '[]'::jsonb;
BEGIN
    IF v_operator_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required.';
    END IF;

    v_tour_uuid := TRIM(p_tournament_id)::UUID;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_tour_uuid
    FOR UPDATE;

    IF v_tour.id IS NULL THEN
        RAISE EXCEPTION 'Tournament % not found.', p_tournament_id;
    END IF;

    IF NOT public.can_manage_tournament(v_tour_uuid) THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators or the owning Organizer can finalize championship rewards.';
    END IF;

    SELECT id, COALESCE(expected_match_count, 1)
    INTO v_champ_id, v_expected_matches
    FROM public.championships
    WHERE tournament_id = v_tour_uuid OR id = v_tour_uuid
    LIMIT 1;

    v_champ_key := COALESCE(v_champ_id::text, v_tour_uuid::text);

    SELECT COUNT(*) INTO v_finished_matches
    FROM public.tournament_matches
    WHERE tournament_id = v_tour_uuid
      AND status = 'FINISHED';

    v_expected_matches := GREATEST(
        1,
        COALESCE(v_expected_matches, 1),
        (SELECT COUNT(*) FROM public.tournament_matches WHERE tournament_id = v_tour_uuid AND COALESCE(status, 'PENDING') <> 'ABANDONED')
    );

    IF v_finished_matches < v_expected_matches THEN
        RAISE EXCEPTION 'Cannot finalize championship yet: % of % matches verified.', v_finished_matches, v_expected_matches;
    END IF;

    v_scope := UPPER(COALESCE(NULLIF(TRIM(p_reward_scope), ''), 'AUTO'));
    IF v_scope = 'AUTO' THEN
        v_scope := CASE WHEN UPPER(COALESCE(v_tour.game_mode, 'SOLO')) = 'SOLO' THEN 'PLAYER' ELSE 'TEAM' END;
    END IF;

    IF v_tour.reward_notes IS NOT NULL AND TRIM(v_tour.reward_notes) LIKE '{%}' THEN
        BEGIN
            v_reward_notes := v_tour.reward_notes::JSONB;
            v_enable_placement := COALESCE((v_reward_notes->>'enable_placement_rewards')::BOOLEAN, true);
            v_placements := COALESCE(v_reward_notes->'placement_rewards', '{}'::jsonb);
        EXCEPTION WHEN OTHERS THEN
            v_enable_placement := v_tour.prize_pool_ac > 0;
            v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
        END;
    ELSE
        v_enable_placement := v_tour.prize_pool_ac > 0;
        v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
    END IF;

    FOR v_row IN
        WITH per_entry AS (
            SELECT
                COALESCE(NULLIF(TRIM(tr.team_id), ''), tr.user_id::text) AS participant_key,
                MAX(tr.user_id::text)::UUID AS leader_user_id,
                NULLIF(MAX(TRIM(tr.team_id)), '') AS team_id,
                MAX(COALESCE(NULLIF(TRIM(tr.winner_team_name), ''), tr.winner_leader_name)) AS display_name,
                tr.match_number,
                tr.rank,
                tr.kills,
                public.revora_placement_points(tr.rank) AS place_pts,
                public.revora_placement_points(tr.rank) + GREATEST(0, tr.kills) AS total_pts
            FROM public.tournament_results tr
            WHERE tr.tournament_id = v_tour_uuid
            GROUP BY 1, tr.match_number, tr.rank, tr.kills
        ),
        latest_ranks AS (
            SELECT DISTINCT ON (participant_key)
                participant_key,
                rank AS latest_match_rank
            FROM per_entry
            ORDER BY participant_key, match_number DESC, rank ASC
        )
        SELECT
            pe.participant_key,
            MAX(pe.leader_user_id::text)::UUID AS leader_user_id,
            MAX(pe.team_id) AS team_id,
            MAX(pe.display_name) AS display_name,
            COUNT(*) AS matches_played,
            COUNT(*) FILTER (WHERE pe.rank = 1) AS booyahs,
            SUM(pe.place_pts) AS placement_points,
            SUM(pe.kills) AS total_kills,
            SUM(pe.total_pts) AS total_points,
            COALESCE(MIN(lr.latest_match_rank), 999) AS latest_match_best_rank
        FROM per_entry pe
        LEFT JOIN latest_ranks lr ON lr.participant_key = pe.participant_key
        GROUP BY pe.participant_key
        ORDER BY
            SUM(pe.total_pts) DESC,
            COUNT(*) FILTER (WHERE pe.rank = 1) DESC,
            SUM(pe.place_pts) DESC,
            SUM(pe.kills) DESC,
            COALESCE(MIN(lr.latest_match_rank), 999) ASC,
            LOWER(MAX(pe.display_name)) ASC
    LOOP
        v_rank_counter := v_rank_counter + 1;
        v_prize_ac := 0;
        IF v_enable_placement AND v_placements ? v_rank_counter::TEXT THEN
            BEGIN
                v_prize_ac := GREATEST(0, (v_placements->>v_rank_counter::TEXT)::INT);
            EXCEPTION WHEN OTHERS THEN
                v_prize_ac := 0;
            END;
        END IF;

        v_idempotency_key := format('champ_final_%s_%s_%s', v_champ_key, v_scope, v_row.participant_key);

        SELECT EXISTS (
            SELECT 1 FROM public.championship_reward_payouts
            WHERE championship_id = v_champ_key
              AND reward_scope = v_scope
              AND (participant_key = v_row.participant_key OR rank = v_rank_counter)
        ) INTO v_already_exists;

        IF NOT v_already_exists AND v_prize_ac > 0 THEN
            INSERT INTO public.championship_reward_payouts (
                championship_id, tournament_id, reward_scope, rank, participant_key,
                recipient_user_id, team_id, amount_ac, idempotency_key, created_at
            ) VALUES (
                v_champ_key, v_tour_uuid, v_scope, v_rank_counter, v_row.participant_key,
                v_row.leader_user_id, v_row.team_id, v_prize_ac, v_idempotency_key, v_now
            );

            IF v_scope = 'TEAM' AND v_row.team_id IS NOT NULL THEN
                INSERT INTO public.team_wallet_accounts (team_id, team_name, currency_code, available_balance, pending_balance)
                VALUES (v_row.team_id, v_row.display_name, 'AC', 0, 0)
                ON CONFLICT (team_id, currency_code) DO NOTHING;

                SELECT * INTO v_team_wallet
                FROM public.team_wallet_accounts
                WHERE team_id = v_row.team_id AND currency_code = 'AC'
                FOR UPDATE;

                UPDATE public.team_wallet_accounts
                SET available_balance = available_balance + v_prize_ac,
                    team_name = COALESCE(NULLIF(v_row.display_name, ''), team_name),
                    updated_at = v_now
                WHERE id = v_team_wallet.id;

                INSERT INTO public.team_reward_ledger (
                    team_wallet_id, team_id, team_name, tournament_id, championship_id,
                    reward_scope, amount_ac, balance_before, balance_after,
                    description, idempotency_key, created_at
                ) VALUES (
                    v_team_wallet.id, v_row.team_id, v_row.display_name, v_tour_uuid, v_champ_id,
                    'TEAM', v_prize_ac, v_team_wallet.available_balance,
                    v_team_wallet.available_balance + v_prize_ac,
                    format('Championship Final Rank #%s Prize (%s)', v_rank_counter, v_tour.title),
                    v_idempotency_key, v_now
                );
            ELSE
                INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
                VALUES (v_row.leader_user_id, 'AC', 0, 0)
                ON CONFLICT (user_id, currency_code) DO NOTHING;

                SELECT * INTO v_account
                FROM public.wallet_accounts
                WHERE user_id = v_row.leader_user_id AND currency_code = 'AC'
                FOR UPDATE;

                UPDATE public.wallet_accounts
                SET available_balance = available_balance + v_prize_ac,
                    updated_at = v_now
                WHERE id = v_account.id;

                PERFORM set_config('arenax.financial_operation', 'true', true);
                UPDATE public.users
                SET wallet_balance = wallet_balance + v_prize_ac,
                    updated_at = v_now
                WHERE id = v_row.leader_user_id;
                PERFORM set_config('arenax.financial_operation', 'false', true);

                INSERT INTO public.wallet_ledger (
                    account_id, user_id, transaction_type, direction, amount,
                    balance_before, balance_after, description, reference_id,
                    idempotency_key, created_at
                ) VALUES (
                    v_account.id, v_row.leader_user_id, 'TOURNAMENT_REWARD', 'CREDIT', v_prize_ac,
                    v_account.available_balance, v_account.available_balance + v_prize_ac,
                    format('Championship Final Rank #%s Prize (%s)', v_rank_counter, v_tour.title),
                    v_tour_uuid::text, v_idempotency_key, v_now
                );
            END IF;

            v_credited_count := v_credited_count + 1;
            v_total_distributed_ac := v_total_distributed_ac + v_prize_ac;
        END IF;

        v_payouts := v_payouts || jsonb_build_object(
            'rank', v_rank_counter,
            'participant_key', v_row.participant_key,
            'display_name', v_row.display_name,
            'total_points', v_row.total_points,
            'prize_ac', v_prize_ac
        );
    END LOOP;

    UPDATE public.tournaments
    SET status = 'COMPLETED',
        updated_at = v_now
    WHERE id = v_tour_uuid;

    IF v_champ_id IS NOT NULL THEN
        UPDATE public.championships
        SET status = 'COMPLETED',
            updated_at = v_now
        WHERE id = v_champ_id;
    END IF;

    RETURN jsonb_build_object(
        'status', 'ok',
        'success', true,
        'championship_id', v_champ_key,
        'reward_scope', v_scope,
        'credited_count', v_credited_count,
        'total_distributed_ac', v_total_distributed_ac,
        'standings', v_payouts,
        'message', format('Championship finalized! Credited %s winner(s) (%s AC) via %s reward ledger.', v_credited_count, v_total_distributed_ac, v_scope)
    );
END;
$$;

REVOKE ALL ON FUNCTION public.finalize_championship_rewards(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.finalize_championship_rewards(TEXT, TEXT) TO authenticated, service_role;
