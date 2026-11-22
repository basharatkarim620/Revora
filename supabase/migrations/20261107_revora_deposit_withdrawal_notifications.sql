-- ============================================================================
-- REVORA ESPORTS PLATFORM — COMPLETE DEPOSIT & WITHDRAWAL NOTIFICATION SYSTEM
-- Migration: 20261107_revora_deposit_withdrawal_notifications.sql
--
-- Purpose:
--   Replaces the trigger functions `public.trg_notify_wallet_deposit()` and
--   `public.trg_notify_wallet_withdrawal()` in-place while retaining the
--   existing triggers (`trg_wallet_deposit_notify` on `public.wallet_deposits`
--   and `trg_wallet_withdrawal_notify` on `public.wallet_withdrawals`).
--
-- Schema & Security Compliance:
--   1. Queries `public.users` using only confirmed production columns:
--      `id`, `role`, `free_fire_ign`, `full_name` (no `is_banned` reference).
--   2. References only confirmed `public.wallet_deposits` and
--      `public.wallet_withdrawals` columns (`id`, `user_id`, `amount_inr_paise`,
--      `coin_amount`, `status`).
--   3. Excludes all sensitive payment identifiers and raw rejection reasons
--      (no UPI IDs, UTR numbers, bank details, or raw rejection notes in
--      notification titles or bodies).
--   4. Aligns withdrawal status transitions with the production constraint
--      `status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'REJECTED')` and
--      existing RPCs (`admin_mark_withdrawal_processing`,
--      `admin_complete_withdrawal`, `admin_reject_withdrawal`).
--   5. Enforces deterministic idempotency keys via `public.enqueue_notification`
--      within the same database transaction as the underlying INSERT/UPDATE.
-- ============================================================================

BEGIN;

-- 1. Wallet Deposit Notification Trigger Function
CREATE OR REPLACE FUNCTION public.trg_notify_wallet_deposit()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin RECORD;
    v_amount_inr NUMERIC;
    v_player_label TEXT;
BEGIN
    v_amount_inr := round((NEW.amount_inr_paise / 100.0), 2);

    -- A. USER SUBMISSION: When user submits a new deposit request (status = 'PENDING')
    IF TG_OP = 'INSERT' AND NEW.status = 'PENDING' THEN
        SELECT coalesce(nullif(trim(free_fire_ign), ''), nullif(trim(full_name), ''), 'Player')
        INTO v_player_label
        FROM public.users
        WHERE id = NEW.user_id;

        IF v_player_label IS NULL OR length(trim(v_player_label)) = 0 THEN
            v_player_label := 'Player';
        END IF;

        -- 1. Create in-app and push notification for the submitting user
        PERFORM public.enqueue_notification(
            p_user_id := NEW.user_id,
            p_notification_type := 'WALLET_DEPOSIT_SUBMITTED',
            p_title := 'Deposit Request Submitted',
            p_body := 'Your deposit request of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins) has been submitted successfully. Please wait for admin verification.',
            p_destination := 'wallet',
            p_entity_id := NEW.id::text,
            p_idempotency_key := 'deposit_submitted:' || NEW.id::text
        );

        -- 2. Create in-app and push notification for all authorized ADMIN accounts
        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_DEPOSIT_PENDING',
                p_title := 'New Deposit Request Received',
                p_body := v_player_label || ' has submitted a new deposit request of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins). Tap to review.',
                p_destination := 'admin_deposits',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_deposit_pending:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;

        RETURN NEW;
    END IF;

    -- B. ADMIN ACTION: When admin updates the deposit status ('APPROVED' or 'REJECTED')
    IF TG_OP = 'UPDATE' AND OLD.status IS DISTINCT FROM NEW.status THEN
        IF NEW.status = 'APPROVED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_DEPOSIT_APPROVED',
                p_title := 'Deposit Request Approved',
                p_body := 'Your deposit request has been approved. Your wallet has been credited with ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins).',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'deposit_approved:' || NEW.id::text
            );
        ELSIF NEW.status = 'REJECTED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_DEPOSIT_REJECTED',
                p_title := 'Deposit Request Declined',
                p_body := 'Your deposit request was declined. Open Revora Wallet for details.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'deposit_rejected:' || NEW.id::text
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;


-- 2. Wallet Withdrawal Notification Trigger Function
CREATE OR REPLACE FUNCTION public.trg_notify_wallet_withdrawal()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin RECORD;
    v_amount_inr NUMERIC;
    v_player_label TEXT;
BEGIN
    v_amount_inr := round((NEW.amount_inr_paise / 100.0), 2);

    -- A. USER SUBMISSION: When user submits a new withdrawal request (status = 'PENDING')
    IF TG_OP = 'INSERT' AND NEW.status = 'PENDING' THEN
        SELECT coalesce(nullif(trim(free_fire_ign), ''), nullif(trim(full_name), ''), 'Player')
        INTO v_player_label
        FROM public.users
        WHERE id = NEW.user_id;

        IF v_player_label IS NULL OR length(trim(v_player_label)) = 0 THEN
            v_player_label := 'Player';
        END IF;

        -- 1. Create in-app and push notification for the submitting user
        PERFORM public.enqueue_notification(
            p_user_id := NEW.user_id,
            p_notification_type := 'WALLET_WITHDRAWAL_SUBMITTED',
            p_title := 'Withdrawal Request Submitted',
            p_body := 'Your withdrawal request of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins) has been submitted successfully. You will be notified once the admin reviews your request.',
            p_destination := 'wallet',
            p_entity_id := NEW.id::text,
            p_idempotency_key := 'withdrawal_submitted:' || NEW.id::text
        );

        -- 2. Create in-app and push notification for all authorized ADMIN accounts
        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_WITHDRAWAL_PENDING',
                p_title := 'New Withdrawal Request Received',
                p_body := v_player_label || ' has submitted a withdrawal request of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins). Tap to review.',
                p_destination := 'admin_withdrawals',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_withdrawal_pending:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;

        RETURN NEW;
    END IF;

    -- B. ADMIN ACTION: When admin updates withdrawal status ('PROCESSING', 'COMPLETED', or 'REJECTED')
    IF TG_OP = 'UPDATE' AND OLD.status IS DISTINCT FROM NEW.status THEN
        IF NEW.status = 'PROCESSING' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_WITHDRAWAL_PROCESSING',
                p_title := 'Withdrawal Approved & Processing',
                p_body := 'Your withdrawal request of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins) has been approved by the admin and is being processed for payout.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'withdrawal_processing:' || NEW.id::text
            );
        ELSIF NEW.status = 'COMPLETED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_WITHDRAWAL_COMPLETED',
                p_title := 'Withdrawal Payout Completed',
                p_body := 'Your withdrawal payout of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins) has been completed successfully.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'withdrawal_completed:' || NEW.id::text
            );
        ELSIF NEW.status = 'REJECTED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_WITHDRAWAL_REJECTED',
                p_title := 'Withdrawal Request Declined',
                p_body := 'Your withdrawal request was declined. Open Revora Wallet for details.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'withdrawal_rejected:' || NEW.id::text
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

COMMIT;
