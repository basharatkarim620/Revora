-- ============================================================================
-- REVORA v1.2.6 — AC ECONOMY CONVERSION UPDATE (10 AC = ₹1  -->  1 AC = ₹1)
-- File: supabase/migrations/20261203_revora_v1_2_6_ac_1_to_1_economy.sql
--
-- Safety & Audit Guarantees:
--   1. Strictly Idempotent: Guarded by an immutable marker in
--      public.financial_audit_logs (`action = 'MIGRATE_AC_1_TO_1_ECONOMY'`)
--      AND wallet_settings.conversion_rate = 10 check inside FOR UPDATE lock.
--      Re-running this migration will NEVER double-convert balances.
--   2. Preserves Real INR Value:
--      - Existing user wallet_accounts (available_balance & pending_balance),
--        users.wallet_balance, team_wallet_accounts, pending/processing
--        wallet_withdrawals.coin_amount, active tournaments, active
--        championships, and active home_banners are re-denominated 10:1 -> 1:1.
--      - wallet_withdrawals.amount_inr_paise stays unchanged so payout ₹
--        never changes.
--      - Historical completed/rejected wallet_deposits, completed/rejected
--        wallet_withdrawals, existing wallet_ledger rows, completed/cancelled
--        tournaments, and historical tournament_results remain untouched.
--   3. Append-Only Ledger Compliance:
--      - Uses ADMIN_ADJUSTMENT DEBIT entries with deterministic idempotency keys
--        to reconcile re-denominated available_balance in wallet_ledger
--        (respecting trg_immutable_wallet_ledger).
--   4. Historical Cancellation Refund Accuracy:
--      - Upgrades cancel_tournament() so pre-migration TOURNAMENT_ENTRY debits
--        (recorded at 10 AC = ₹1) refund the exact 1:1 equivalent AC instead
--        of 10x inflated coins.
-- ============================================================================

BEGIN;

-- Update column defaults for fresh installs / rows
ALTER TABLE public.wallet_settings
    ALTER COLUMN conversion_rate SET DEFAULT 1,
    ALTER COLUMN min_withdrawal_ac SET DEFAULT 10;

DO $$
DECLARE
    v_settings public.wallet_settings%ROWTYPE;
    v_already_migrated BOOLEAN := false;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_acc RECORD;
    v_team_acc RECORD;
    v_tour RECORD;
    v_old_avail INT;
    v_old_pend INT;
    v_new_avail INT;
    v_new_pend INT;
    v_diff_avail INT;
    v_notes_json JSONB;
    v_placements JSONB;
    v_scaled_placements JSONB;
    v_pk_key TEXT;
    v_pk_val INT;
    v_new_per_kill INT;
    v_users_migrated INT := 0;
    v_teams_migrated INT := 0;
    v_pending_wth_migrated INT := 0;
    v_tours_migrated INT := 0;
    v_champs_migrated INT := 0;
    v_banners_migrated INT := 0;
BEGIN
    -- Ensure default settings row exists
    INSERT INTO public.wallet_settings (
        id, conversion_rate, min_deposit_inr, max_deposit_inr,
        min_withdrawal_ac, max_withdrawal_ac, is_deposit_enabled,
        is_withdrawal_enabled, is_coin_entry_enabled, is_reward_credit_enabled,
        admin_upi_id, admin_payee_name, admin_qr_code_url,
        deposit_instructions, withdrawal_instructions, updated_at
    ) VALUES (
        'default', 1, 10, 5000,
        10, 10000, true,
        true, true, true,
        'revora.esports@upi', 'Revora Official', '',
        'Send INR via UPI to our official VPA and enter the 12-digit UTR / Reference number for verification.',
        'Withdrawals are processed within 2-24 hours directly to your submitted UPI ID.',
        v_now
    ) ON CONFLICT (id) DO NOTHING;

    SELECT * INTO v_settings
    FROM public.wallet_settings
    WHERE id = 'default'
    FOR UPDATE;

    SELECT EXISTS (
        SELECT 1
        FROM public.financial_audit_logs
        WHERE action = 'MIGRATE_AC_1_TO_1_ECONOMY'
    ) INTO v_already_migrated;

    IF NOT v_already_migrated AND COALESCE(v_settings.conversion_rate, 10) = 10 THEN
        -- 1. Re-denominate pending/processing withdrawal coin_amount (preserving amount_inr_paise!)
        UPDATE public.wallet_withdrawals
        SET coin_amount = GREATEST(1, ROUND(coin_amount::NUMERIC / 10.0)::INT),
            updated_at = v_now
        WHERE status IN ('PENDING', 'PROCESSING')
          AND coin_amount > 0
          AND ABS(coin_amount - ROUND((amount_inr_paise::NUMERIC / 100.0) * 10.0)) <= 1;
        GET DIAGNOSTICS v_pending_wth_migrated = ROW_COUNT;

        -- 2. Re-denominate wallet_accounts & sync users.wallet_balance + append audit ledger entry
        FOR v_acc IN
            SELECT *
            FROM public.wallet_accounts
            WHERE currency_code = 'AC'
            ORDER BY user_id ASC
            FOR UPDATE
        LOOP
            v_old_avail := COALESCE(v_acc.available_balance, 0);
            v_old_pend := COALESCE(v_acc.pending_balance, 0);
            v_new_avail := CASE WHEN v_old_avail > 0 THEN GREATEST(1, ROUND(v_old_avail::NUMERIC / 10.0)::INT) ELSE 0 END;
            v_new_pend := CASE WHEN v_old_pend > 0 THEN GREATEST(1, ROUND(v_old_pend::NUMERIC / 10.0)::INT) ELSE 0 END;

            IF v_new_avail <> v_old_avail OR v_new_pend <> v_old_pend THEN
                UPDATE public.wallet_accounts
                SET available_balance = v_new_avail,
                    pending_balance = v_new_pend,
                    updated_at = v_now
                WHERE id = v_acc.id;

                PERFORM set_config('arenax.financial_operation', 'true', true);
                UPDATE public.users
                SET wallet_balance = v_new_avail,
                    updated_at = v_now
                WHERE id = v_acc.user_id;
                PERFORM set_config('arenax.financial_operation', 'false', true);

                v_diff_avail := v_old_avail - v_new_avail;
                IF v_diff_avail > 0 THEN
                    INSERT INTO public.wallet_ledger (
                        account_id,
                        user_id,
                        transaction_type,
                        direction,
                        amount,
                        balance_before,
                        balance_after,
                        description,
                        reference_id,
                        idempotency_key,
                        created_at
                    ) VALUES (
                        v_acc.id,
                        v_acc.user_id,
                        'ADMIN_ADJUSTMENT',
                        'DEBIT',
                        v_diff_avail,
                        v_old_avail,
                        v_new_avail,
                        format('AC Economy Re-denomination (10 AC = ₹1 to 1 AC = ₹1): %s AC -> %s AC (INR value unchanged)', v_old_avail, v_new_avail),
                        'ac_1_to_1_economy_migration',
                        'ac_1_to_1_migration_avail_' || v_acc.user_id::text,
                        v_now
                    )
                    ON CONFLICT (idempotency_key) DO NOTHING;
                END IF;

                v_users_migrated := v_users_migrated + 1;
            END IF;
        END LOOP;

        -- 3. Re-denominate team_wallet_accounts if present
        IF to_regclass('public.team_wallet_accounts') IS NOT NULL THEN
            FOR v_team_acc IN
                SELECT *
                FROM public.team_wallet_accounts
                WHERE currency_code = 'AC'
                FOR UPDATE
            LOOP
                v_old_avail := COALESCE(v_team_acc.available_balance, 0);
                v_old_pend := COALESCE(v_team_acc.pending_balance, 0);
                v_new_avail := CASE WHEN v_old_avail > 0 THEN GREATEST(1, ROUND(v_old_avail::NUMERIC / 10.0)::INT) ELSE 0 END;
                v_new_pend := CASE WHEN v_old_pend > 0 THEN GREATEST(1, ROUND(v_old_pend::NUMERIC / 10.0)::INT) ELSE 0 END;

                IF v_new_avail <> v_old_avail OR v_new_pend <> v_old_pend THEN
                    UPDATE public.team_wallet_accounts
                    SET available_balance = v_new_avail,
                        pending_balance = v_new_pend,
                        updated_at = v_now
                    WHERE id = v_team_acc.id;
                    v_teams_migrated := v_teams_migrated + 1;
                END IF;
            END LOOP;
        END IF;

        -- 4. Re-denominate active (non-COMPLETED, non-CANCELLED) tournaments & embedded reward_notes JSON
        FOR v_tour IN
            SELECT *
            FROM public.tournaments
            WHERE UPPER(COALESCE(status, '')) NOT IN ('COMPLETED', 'CANCELLED')
            FOR UPDATE
        LOOP
            v_notes_json := NULL;
            IF v_tour.reward_notes IS NOT NULL AND TRIM(v_tour.reward_notes) LIKE '{%}' THEN
                BEGIN
                    v_notes_json := v_tour.reward_notes::JSONB;
                    IF v_notes_json ? 'per_kill_ac' THEN
                        v_new_per_kill := COALESCE((v_notes_json->>'per_kill_ac')::INT, 0);
                        IF v_new_per_kill > 0 THEN
                            v_new_per_kill := GREATEST(1, ROUND(v_new_per_kill::NUMERIC / 10.0)::INT);
                            v_notes_json := jsonb_set(v_notes_json, '{per_kill_ac}', to_jsonb(v_new_per_kill), true);
                        END IF;
                    END IF;
                    IF jsonb_typeof(v_notes_json->'placement_rewards') = 'object' THEN
                        v_placements := v_notes_json->'placement_rewards';
                        v_scaled_placements := '{}'::jsonb;
                        FOR v_pk_key IN SELECT jsonb_object_keys(v_placements)
                        LOOP
                            BEGIN
                                v_pk_val := COALESCE((v_placements->>v_pk_key)::INT, 0);
                                IF v_pk_val > 0 THEN
                                    v_pk_val := GREATEST(1, ROUND(v_pk_val::NUMERIC / 10.0)::INT);
                                END IF;
                                v_scaled_placements := v_scaled_placements || jsonb_build_object(v_pk_key, v_pk_val);
                            EXCEPTION WHEN OTHERS THEN
                                v_scaled_placements := v_scaled_placements || jsonb_build_object(v_pk_key, v_placements->v_pk_key);
                            END;
                        END LOOP;
                        v_notes_json := jsonb_set(v_notes_json, '{placement_rewards}', v_scaled_placements, true);
                    END IF;
                EXCEPTION WHEN OTHERS THEN
                    v_notes_json := NULL;
                END;
            END IF;

            UPDATE public.tournaments
            SET entry_fee_ac = CASE WHEN COALESCE(entry_fee_ac, 0) > 0 THEN GREATEST(1, ROUND(entry_fee_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                prize_pool_ac = CASE WHEN COALESCE(prize_pool_ac, 0) > 0 THEN GREATEST(1, ROUND(prize_pool_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                per_kill_ac = CASE WHEN COALESCE(per_kill_ac, 0) > 0 THEN GREATEST(1, ROUND(per_kill_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                reward_notes = COALESCE(v_notes_json::TEXT, reward_notes),
                updated_at = v_now
            WHERE id = v_tour.id;

            v_tours_migrated := v_tours_migrated + 1;
        END LOOP;

        -- 5. Re-denominate active championships if extended AC columns exist
        IF to_regclass('public.championships') IS NOT NULL
           AND EXISTS (
               SELECT 1 FROM information_schema.columns
               WHERE table_schema = 'public' AND table_name = 'championships' AND column_name = 'prize_pool_ac'
           )
        THEN
            UPDATE public.championships
            SET entry_fee_ac = CASE WHEN COALESCE(entry_fee_ac, 0) > 0 THEN GREATEST(1, ROUND(entry_fee_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                prize_pool_ac = CASE WHEN COALESCE(prize_pool_ac, 0) > 0 THEN GREATEST(1, ROUND(prize_pool_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                reward_per_kill_ac = CASE WHEN COALESCE(reward_per_kill_ac, 0) > 0 THEN GREATEST(1, ROUND(reward_per_kill_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                updated_at = v_now
            WHERE UPPER(COALESCE(status, '')) NOT IN ('COMPLETED', 'CANCELLED');
            GET DIAGNOSTICS v_champs_migrated = ROW_COUNT;
        END IF;

        -- 6. Re-denominate active home_banners display AC metadata
        IF to_regclass('public.home_banners') IS NOT NULL
           AND (
               SELECT COUNT(*) = 2
               FROM information_schema.columns
               WHERE table_schema = 'public'
                 AND table_name = 'home_banners'
                 AND column_name IN ('prize_pool_ac', 'entry_fee_ac')
           )
        THEN
            UPDATE public.home_banners
            SET prize_pool_ac = CASE WHEN COALESCE(prize_pool_ac, 0) > 0 THEN GREATEST(1, ROUND(prize_pool_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                entry_fee_ac = CASE WHEN COALESCE(entry_fee_ac, 0) > 0 THEN GREATEST(1, ROUND(entry_fee_ac::NUMERIC / 10.0)::INT) ELSE 0 END,
                updated_at = v_now
            WHERE is_active = true
              AND (COALESCE(prize_pool_ac, 0) > 0 OR COALESCE(entry_fee_ac, 0) > 0);
            GET DIAGNOSTICS v_banners_migrated = ROW_COUNT;
        END IF;

        -- 7. Switch global conversion rate to 1 AC = ₹1
        UPDATE public.wallet_settings
        SET conversion_rate = 1,
            min_withdrawal_ac = CASE WHEN min_withdrawal_ac = 100 THEN 10 ELSE min_withdrawal_ac END,
            updated_at = v_now
        WHERE id = 'default';

        -- 8. Record immutable audit log marker so migration runs strictly once
        INSERT INTO public.financial_audit_logs (
            actor_id,
            action,
            target_entity,
            target_id,
            details,
            created_at
        ) VALUES (
            NULL,
            'MIGRATE_AC_1_TO_1_ECONOMY',
            'wallet_settings',
            NULL,
            jsonb_build_object(
                'previous_conversion_rate', 10,
                'new_conversion_rate', 1,
                'migrated_at', v_now,
                'users_migrated', v_users_migrated,
                'teams_migrated', v_teams_migrated,
                'pending_withdrawals_migrated', v_pending_wth_migrated,
                'active_tournaments_migrated', v_tours_migrated,
                'active_championships_migrated', v_champs_migrated,
                'active_banners_migrated', v_banners_migrated
            ),
            v_now
        );
    END IF;
END;
$$;

-- 9. Ensure Revora AI public snapshot RPC maps legacy total_prize_pool_inr 1:1 with AC
CREATE OR REPLACE FUNCTION public.get_revora_ai_public_snapshot()
RETURNS JSONB
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
    SELECT jsonb_build_object(
        'tournaments', COALESCE((
            SELECT jsonb_agg(t_row)
            FROM (
                SELECT
                    t.id,
                    t.title,
                    t.game_mode,
                    t.match_type,
                    t.map,
                    t.entry_fee_ac,
                    t.prize_pool_ac,
                    t.per_kill_ac,
                    t.max_slots,
                    t.registered_slots,
                    t.status,
                    t.start_time
                FROM public.tournaments t
                WHERE UPPER(COALESCE(t.status, '')) NOT IN ('DRAFT', 'CANCELLED')
                ORDER BY t.start_time ASC NULLS LAST
                LIMIT 20
            ) t_row
        ), '[]'::jsonb),
        'championships', COALESCE((
            SELECT jsonb_agg(c_row)
            FROM (
                SELECT
                    c.id,
                    to_jsonb(c)->>'tournament_id' AS tournament_id,
                    COALESCE(NULLIF(to_jsonb(c)->>'name', ''), c.title, '') AS title,
                    COALESCE(to_jsonb(c)->>'subtitle', '') AS subtitle,
                    COALESCE(NULLIF(to_jsonb(c)->>'game_mode', ''), 'SQUAD') AS game_mode,
                    COALESCE(to_jsonb(c)->>'match_type', to_jsonb(c)->>'format', 'MULTI_STAGE') AS match_type,
                    COALESCE(to_jsonb(c)->>'map_name', 'Prime Arena') AS map_name,
                    COALESCE((to_jsonb(c)->>'entry_fee_ac')::int, 0) AS entry_fee_ac,
                    COALESCE(
                        NULLIF((to_jsonb(c)->>'prize_pool_ac')::int, 0),
                        ROUND(COALESCE((to_jsonb(c)->>'total_prize_pool_inr')::numeric, c.prize_pool, 0))::int,
                        0
                    ) AS prize_pool_ac,
                    COALESCE((to_jsonb(c)->>'max_teams')::int, 12) AS max_teams,
                    COALESCE((to_jsonb(c)->>'stage_count')::int, 1) AS stage_count,
                    COALESCE((to_jsonb(c)->>'expected_match_count')::int, 1) AS expected_match_count,
                    COALESCE((to_jsonb(c)->>'registered_teams')::int, 0) AS registered_teams,
                    c.status,
                    COALESCE(to_jsonb(c)->>'start_time', to_jsonb(c)->>'starts_at') AS start_time
                FROM public.championships c
                WHERE UPPER(COALESCE(c.status, '')) NOT IN ('DRAFT', 'CANCELLED')
                ORDER BY c.created_at DESC NULLS LAST
                LIMIT 12
            ) c_row
        ), '[]'::jsonb)
    );
$$;

REVOKE ALL ON FUNCTION public.get_revora_ai_public_snapshot() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_revora_ai_public_snapshot() TO authenticated;

-- 10. Upgrade cancel_tournament so pre-migration 10:1 entry debits refund accurately at 1:1 AC
CREATE OR REPLACE FUNCTION public.cancel_tournament(
    p_tournament_id TEXT,
    p_reason TEXT DEFAULT 'Cancelled by organizer'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_tour_uuid UUID;
    v_tour RECORD;
    v_reg RECORD;
    v_account public.wallet_accounts%ROWTYPE;
    v_refund_ac INT;
    v_entry_debit_ac INT;
    v_entry_created_at TIMESTAMPTZ;
    v_migrated_at TIMESTAMPTZ;
    v_refund_credit_ac INT;
    v_refunded_count INT := 0;
    v_refunded_total_ac INT := 0;
    v_idempotency_key TEXT;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required to cancel tournament.';
    END IF;

    BEGIN
        v_tour_uuid := TRIM(p_tournament_id)::UUID;
    EXCEPTION WHEN OTHERS THEN
        RAISE EXCEPTION 'Invalid tournament UUID: %', p_tournament_id;
    END;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_tour_uuid
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Tournament not found: %', p_tournament_id;
    END IF;

    IF NOT public.can_manage_tournament(v_tour_uuid) THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators or the owning Organizer can cancel this tournament.';
    END IF;

    IF v_tour.status = 'CANCELLED' THEN
        RETURN jsonb_build_object(
            'status', 'success',
            'already_cancelled', true,
            'tournament_id', v_tour_uuid,
            'refunded_count', 0,
            'refunded_total_ac', 0,
            'message', 'Tournament is already cancelled.'
        );
    END IF;

    IF v_tour.status = 'COMPLETED' THEN
        RAISE EXCEPTION 'Completed tournaments cannot be cancelled.';
    END IF;

    SELECT MAX(created_at)
    INTO v_migrated_at
    FROM public.financial_audit_logs
    WHERE action = 'MIGRATE_AC_1_TO_1_ECONOMY';

    PERFORM set_config('arenax.cancellation_operation', 'true', true);

    UPDATE public.tournaments
    SET status = 'CANCELLED',
        room_released = false,
        room_id = '',
        room_password = '',
        updated_at = timezone('utc'::text, now())
    WHERE id = v_tour_uuid;

    PERFORM set_config('arenax.cancellation_operation', 'false', true);

    UPDATE public.tournament_matches
    SET status = 'ABANDONED',
        room_id = '',
        room_password = ''
    WHERE tournament_id = v_tour_uuid
      AND status IN ('PENDING', 'READY', 'LIVE');

    UPDATE public.registrations
    SET status = 'CANCELLED'
    WHERE tournament_id = v_tour_uuid
      AND status = 'PENDING';

    v_refund_ac := COALESCE(v_tour.entry_fee_ac, 0);

    FOR v_reg IN
        SELECT *
        FROM public.registrations
        WHERE tournament_id = v_tour_uuid
          AND status = 'CONFIRMED'
        ORDER BY user_id ASC
        FOR UPDATE
    LOOP
        UPDATE public.registrations
        SET status = 'CANCELLED',
            payment_status = CASE
                WHEN COALESCE(v_reg.payment_status, '') = 'FREE' OR v_refund_ac = 0 THEN 'FREE'
                WHEN v_refund_ac > 0 THEN 'REFUNDED'
                ELSE payment_status
            END
        WHERE id = v_reg.id;

        IF COALESCE(v_reg.payment_status, '') = 'FREE' OR v_refund_ac = 0 THEN
            NULL;
        ELSIF COALESCE(v_reg.payment_status, '') = 'REFUNDED'
           OR EXISTS (
               SELECT 1
               FROM public.refund_requests rr
               WHERE rr.registration_id = v_reg.id
                 AND rr.status = 'PROCESSED'
           )
        THEN
            NULL;
        ELSIF v_refund_ac > 0 THEN
            SELECT wl.amount, wl.created_at
            INTO v_entry_debit_ac, v_entry_created_at
            FROM public.wallet_ledger wl
            WHERE wl.user_id = v_reg.user_id
              AND wl.reference_id = v_tour_uuid::text
              AND wl.transaction_type::text = 'TOURNAMENT_ENTRY'
              AND wl.direction = 'DEBIT'
              AND wl.amount > 0
            ORDER BY wl.created_at DESC
            LIMIT 1;

            IF v_entry_debit_ac IS NULL OR v_entry_debit_ac <= 0 THEN
                RAISE EXCEPTION 'Refund integrity error: Cannot verify original paid entry debit in wallet_ledger for user %', v_reg.user_id;
            END IF;

            IF v_migrated_at IS NOT NULL AND v_entry_created_at < v_migrated_at THEN
                v_refund_credit_ac := GREATEST(1, ROUND(v_entry_debit_ac::NUMERIC / 10.0)::INT);
            ELSE
                v_refund_credit_ac := v_entry_debit_ac;
            END IF;

            v_idempotency_key := 'cancel_refund_' || v_tour_uuid::text || '_' || v_reg.id::text;

            IF NOT EXISTS (
                SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = v_idempotency_key
            ) THEN
                INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
                VALUES (v_reg.user_id, 'AC', 0, 0)
                ON CONFLICT (user_id, currency_code) DO NOTHING;

                SELECT * INTO v_account
                FROM public.wallet_accounts
                WHERE user_id = v_reg.user_id AND currency_code = 'AC'
                FOR UPDATE;

                UPDATE public.wallet_accounts
                SET available_balance = available_balance + v_refund_credit_ac,
                    updated_at = timezone('utc'::text, now())
                WHERE id = v_account.id;

                PERFORM set_config('arenax.financial_operation', 'true', true);

                UPDATE public.users
                SET wallet_balance = wallet_balance + v_refund_credit_ac,
                    updated_at = timezone('utc'::text, now())
                WHERE id = v_reg.user_id;

                PERFORM set_config('arenax.financial_operation', 'false', true);

                INSERT INTO public.wallet_ledger (
                    account_id,
                    user_id,
                    transaction_type,
                    direction,
                    amount,
                    balance_before,
                    balance_after,
                    description,
                    reference_id,
                    idempotency_key,
                    created_at
                ) VALUES (
                    v_account.id,
                    v_reg.user_id,
                    'REFUND_CREDIT',
                    'CREDIT',
                    v_refund_credit_ac,
                    v_account.available_balance,
                    v_account.available_balance + v_refund_credit_ac,
                    'Tournament Cancelled Refund: ' || COALESCE(v_tour.title, 'Tournament') || ' (' || COALESCE(NULLIF(TRIM(p_reason), ''), 'Cancelled by organizer') || ')',
                    v_tour_uuid::text,
                    v_idempotency_key,
                    timezone('utc'::text, now())
                );

                v_refunded_count := v_refunded_count + 1;
                v_refunded_total_ac := v_refunded_total_ac + v_refund_credit_ac;

                PERFORM public.enqueue_notification(
                    p_user_id := v_reg.user_id,
                    p_notification_type := 'TOURNAMENT_CANCELLED',
                    p_title := 'Tournament Cancelled',
                    p_body := v_tour.title || ' has been cancelled.',
                    p_destination := 'wallet',
                    p_entity_id := v_tour_uuid::text,
                    p_idempotency_key := 'tour_cancelled:' || p_tournament_id::text || ':' || v_reg.user_id::text
                );
            END IF;
        END IF;
    END LOOP;

    INSERT INTO public.financial_audit_logs (
        actor_id, action, target_entity, target_id, details
    ) VALUES (
        v_caller_id,
        'CANCEL_TOURNAMENT',
        'tournaments',
        v_tour_uuid,
        jsonb_build_object(
            'reason', p_reason,
            'refunded_count', v_refunded_count,
            'refunded_total_ac', v_refunded_total_ac
        )
    );

    RETURN jsonb_build_object(
        'status', 'success',
        'already_cancelled', false,
        'tournament_id', v_tour_uuid,
        'refunded_count', v_refunded_count,
        'refunded_total_ac', v_refunded_total_ac,
        'message', format('Tournament cancelled. %s participant(s) refunded a total of %s AC.', v_refunded_count, v_refunded_total_ac)
    );
END;
$$;

REVOKE ALL ON FUNCTION public.cancel_tournament(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.cancel_tournament(TEXT, TEXT) TO authenticated, service_role;

COMMIT;
