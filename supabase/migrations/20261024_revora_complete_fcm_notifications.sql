-- ============================================================================
-- REVORA ESPORTS PLATFORM — COMPLETE NOTIFICATION & FCM PIPELINE MIGRATION
-- File: supabase/migrations/20261024_revora_complete_fcm_notifications.sql
--
-- Capabilities Added:
--   1. public.user_device_tokens (Multi-device FCM registration with RLS)
--   2. public.user_notifications (In-app notification history & read state)
--   3. public.fcm_notification_queue (Transactional outbox for reliable FCM delivery)
--   4. Security-definer RPC functions for authenticated clients:
--        - public.register_device_token(p_device_id, p_fcm_token, p_device_model)
--        - public.unregister_device_token(p_device_id)
--        - public.mark_notification_read(p_notification_id)
--        - public.mark_all_notifications_read()
--        - public.admin_broadcast_announcement(p_title, p_body, p_destination)
--   5. Business-event notification triggers:
--        - Wallet deposits (Approved / Rejected) -> Notify player
--        - Wallet deposits (Pending submission) -> Notify admins
--        - Wallet withdrawals (Completed / Rejected) -> Notify player
--        - Wallet withdrawals (Pending request) -> Notify admins
--        - Tournament room credentials released -> Notify confirmed participants (safe body, no raw password)
--        - Tournament cancellation -> Notify confirmed participants
--        - Tournament registration confirmed -> Notify player
--        - Support ticket created -> Notify admins
--        - Support ticket reply -> Notify ticket owner
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ============================================================================
-- 1. DEVICE TOKENS TABLE (One user -> multiple active devices)
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.user_device_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    fcm_token TEXT NOT NULL,
    device_model TEXT NOT NULL DEFAULT '',
    platform TEXT NOT NULL DEFAULT 'ANDROID',
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_user_device UNIQUE (user_id, device_id)
);

CREATE INDEX IF NOT EXISTS idx_device_tokens_lookup ON public.user_device_tokens(user_id, is_active);
CREATE INDEX IF NOT EXISTS idx_device_tokens_fcm ON public.user_device_tokens(fcm_token);
CREATE INDEX IF NOT EXISTS idx_device_tokens_device_id ON public.user_device_tokens(device_id);

ALTER TABLE public.user_device_tokens ENABLE ROW LEVEL SECURITY;

-- Device token policies: Users can only view, update, and manage their own device records
DROP POLICY IF EXISTS "user_device_tokens_select_own" ON public.user_device_tokens;
CREATE POLICY "user_device_tokens_select_own" ON public.user_device_tokens
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_device_tokens_update_own" ON public.user_device_tokens;
CREATE POLICY "user_device_tokens_update_own" ON public.user_device_tokens
    FOR UPDATE TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_device_tokens_delete_own" ON public.user_device_tokens;
CREATE POLICY "user_device_tokens_delete_own" ON public.user_device_tokens
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id);

-- ============================================================================
-- 2. IN-APP USER NOTIFICATIONS TABLE
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.user_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    notification_type TEXT NOT NULL,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    destination TEXT NOT NULL DEFAULT 'home',
    entity_id TEXT,
    is_read BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    read_at TIMESTAMPTZ,
    idempotency_key TEXT UNIQUE
);

CREATE INDEX IF NOT EXISTS idx_user_notifications_user_feed
    ON public.user_notifications(user_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_user_notifications_idempotency
    ON public.user_notifications(idempotency_key);

ALTER TABLE public.user_notifications ENABLE ROW LEVEL SECURITY;

-- Notifications policies: Users can only read their own notifications and mark them as read
DROP POLICY IF EXISTS "user_notifications_select_own" ON public.user_notifications;
CREATE POLICY "user_notifications_select_own" ON public.user_notifications
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_notifications_update_own" ON public.user_notifications;
CREATE POLICY "user_notifications_update_own" ON public.user_notifications
    FOR UPDATE TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

-- ============================================================================
-- 3. FCM DISPATCH OUTBOX / QUEUE TABLE
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.fcm_notification_queue (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notification_id UUID NOT NULL REFERENCES public.user_notifications(id) ON DELETE CASCADE,
    target_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PROCESSING', 'DELIVERED', 'FAILED', 'DEAD_LETTER')),
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 3,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_fcm_queue_poll
    ON public.fcm_notification_queue(status, next_attempt_at)
    WHERE status IN ('PENDING', 'FAILED');

ALTER TABLE public.fcm_notification_queue ENABLE ROW LEVEL SECURITY;

-- Queue is strictly internal (service_role or database triggers only)
DROP POLICY IF EXISTS "fcm_queue_service_role" ON public.fcm_notification_queue;
CREATE POLICY "fcm_queue_service_role" ON public.fcm_notification_queue
    FOR ALL TO service_role
    USING (true)
    WITH CHECK (true);

-- ============================================================================
-- 4. SECURITY-DEFINER RPC FUNCTIONS FOR CLIENTS
-- ============================================================================

-- A. Register or update device FCM token for authenticated user
CREATE OR REPLACE FUNCTION public.register_device_token(
    p_device_id TEXT,
    p_fcm_token TEXT,
    p_device_model TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID;
    v_clean_device_id TEXT;
    v_clean_token TEXT;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: User is not authenticated';
    END IF;

    v_clean_device_id := trim(p_device_id);
    v_clean_token := trim(p_fcm_token);

    IF length(v_clean_device_id) < 4 OR length(v_clean_token) < 10 THEN
        RAISE EXCEPTION 'Invalid parameters: device_id and fcm_token are required';
    END IF;

    -- Enforce device & token exclusivity: deactivate this device_id or fcm_token for any other user/device to prevent duplicates and cross-account delivery
    UPDATE public.user_device_tokens
    SET is_active = false,
        updated_at = timezone('utc'::text, now())
    WHERE is_active = true
      AND (
          (device_id = v_clean_device_id AND user_id != v_user_id)
          OR (fcm_token = v_clean_token AND (user_id != v_user_id OR device_id != v_clean_device_id))
      );

    -- Upsert the device registration for this user
    INSERT INTO public.user_device_tokens (
        user_id,
        device_id,
        fcm_token,
        device_model,
        platform,
        is_active,
        created_at,
        updated_at,
        last_seen_at
    ) VALUES (
        v_user_id,
        v_clean_device_id,
        v_clean_token,
        coalesce(trim(p_device_model), ''),
        'ANDROID',
        true,
        timezone('utc'::text, now()),
        timezone('utc'::text, now()),
        timezone('utc'::text, now())
    )
    ON CONFLICT (user_id, device_id) DO UPDATE SET
        fcm_token = EXCLUDED.fcm_token,
        device_model = CASE WHEN length(EXCLUDED.device_model) > 0 THEN EXCLUDED.device_model ELSE public.user_device_tokens.device_model END,
        is_active = true,
        updated_at = timezone('utc'::text, now()),
        last_seen_at = timezone('utc'::text, now());

    RETURN jsonb_build_object(
        'success', true,
        'message', 'Device token registered successfully'
    );
END;
$$;

-- B. Unregister device FCM token upon logout
CREATE OR REPLACE FUNCTION public.unregister_device_token(
    p_device_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID;
    v_clean_device_id TEXT;
    v_rows INT;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        -- Allow idempotency if session already dropped
        RETURN jsonb_build_object('success', true, 'message', 'Session inactive');
    END IF;

    v_clean_device_id := trim(p_device_id);

    UPDATE public.user_device_tokens
    SET is_active = false,
        updated_at = timezone('utc'::text, now())
    WHERE user_id = v_user_id AND device_id = v_clean_device_id;

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    RETURN jsonb_build_object('success', true, 'message', 'Device token unregistered', 'deactivated_count', v_rows);
END;
$$;

-- C. Mark single notification as read
CREATE OR REPLACE FUNCTION public.mark_notification_read(
    p_notification_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized';
    END IF;

    UPDATE public.user_notifications
    SET is_read = true,
        read_at = timezone('utc'::text, now())
    WHERE id = p_notification_id AND user_id = v_user_id;

    RETURN jsonb_build_object('success', true);
END;
$$;

-- D. Mark all notifications as read
CREATE OR REPLACE FUNCTION public.mark_all_notifications_read()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID;
    v_count INT;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized';
    END IF;

    UPDATE public.user_notifications
    SET is_read = true,
        read_at = timezone('utc'::text, now())
    WHERE user_id = v_user_id AND is_read = false;

    GET DIAGNOSTICS v_count = ROW_COUNT;

    RETURN jsonb_build_object('success', true, 'marked_count', v_count);
END;
$$;

-- E. Helper to insert notification & enqueue push outbox job
CREATE OR REPLACE FUNCTION public.enqueue_notification(
    p_user_id UUID,
    p_notification_type TEXT,
    p_title TEXT,
    p_body TEXT,
    p_destination TEXT DEFAULT 'home',
    p_entity_id TEXT DEFAULT NULL,
    p_idempotency_key TEXT DEFAULT NULL
)
RETURNS UUID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_notif_id UUID;
    v_key TEXT;
BEGIN
    v_key := coalesce(p_idempotency_key, p_notification_type || ':' || p_user_id::text || ':' || coalesce(p_entity_id, '') || ':' || extract(epoch from now())::text);

    -- Insert notification (idempotent)
    INSERT INTO public.user_notifications (
        user_id,
        notification_type,
        title,
        body,
        destination,
        entity_id,
        is_read,
        created_at,
        idempotency_key
    ) VALUES (
        p_user_id,
        p_notification_type,
        p_title,
        p_body,
        coalesce(p_destination, 'home'),
        p_entity_id,
        false,
        timezone('utc'::text, now()),
        v_key
    )
    ON CONFLICT (idempotency_key) DO NOTHING
    RETURNING id INTO v_notif_id;

    -- If a new notification was inserted AND user has an active device token, enqueue push outbox job
    IF v_notif_id IS NOT NULL AND EXISTS (
        SELECT 1 FROM public.user_device_tokens udt
        WHERE udt.user_id = p_user_id AND udt.is_active = true
    ) THEN
        INSERT INTO public.fcm_notification_queue (
            notification_id,
            target_user_id,
            status,
            attempts,
            next_attempt_at,
            created_at,
            updated_at
        ) VALUES (
            v_notif_id,
            p_user_id,
            'PENDING',
            0,
            timezone('utc'::text, now()),
            timezone('utc'::text, now()),
            timezone('utc'::text, now())
        );
    END IF;

    RETURN v_notif_id;
END;
$$;

-- F. Admin Broadcast Announcement RPC
CREATE OR REPLACE FUNCTION public.admin_broadcast_announcement(
    p_title TEXT,
    p_body TEXT,
    p_destination TEXT DEFAULT 'home'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin_id UUID;
    v_user RECORD;
    v_count INT := 0;
    v_clean_title TEXT;
    v_clean_body TEXT;
    v_announcement_id TEXT;
BEGIN
    v_admin_id := auth.uid();
    IF v_admin_id IS NULL OR NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Only Revora Administrators can broadcast announcements.';
    END IF;

    v_clean_title := trim(p_title);
    v_clean_body := trim(p_body);

    IF length(v_clean_title) < 3 OR length(v_clean_body) < 3 THEN
        RAISE EXCEPTION 'Title and message body are required.';
    END IF;

    v_announcement_id := 'announcement:' || gen_random_uuid()::text;

    FOR v_user IN SELECT id FROM public.users LOOP
        PERFORM public.enqueue_notification(
            p_user_id := v_user.id,
            p_notification_type := 'ANNOUNCEMENT',
            p_title := v_clean_title,
            p_body := v_clean_body,
            p_destination := coalesce(p_destination, 'home'),
            p_entity_id := NULL,
            p_idempotency_key := v_announcement_id || ':' || v_user.id::text
        );
        v_count := v_count + 1;
    END LOOP;

    RETURN jsonb_build_object(
        'success', true,
        'recipients_count', v_count,
        'message', 'Announcement broadcast queued successfully.'
    );
END;
$$;

-- ============================================================================
-- 5. EVENT TRIGGERS (Automated Business Pipeline)
-- ============================================================================

-- A. Wallet Deposit Status Trigger
CREATE OR REPLACE FUNCTION public.trg_notify_wallet_deposit()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin RECORD;
    v_amount_inr NUMERIC;
BEGIN
    v_amount_inr := round((NEW.amount_inr_paise / 100.0), 2);

    -- 1. New Pending Deposit -> Notify all verified Admins
    IF TG_OP = 'INSERT' AND NEW.status = 'PENDING' THEN
        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_DEPOSIT_PENDING',
                p_title := 'Deposit Verification Pending',
                p_body := 'New deposit of ₹' || v_amount_inr::text || ' (UTR: ' || coalesce(NEW.utr_number, 'Pending') || ') awaiting review.',
                p_destination := 'profile',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_deposit_pending:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;
        RETURN NEW;
    END IF;

    -- 2. Status Updated -> Notify Player
    IF TG_OP = 'UPDATE' AND OLD.status IS DISTINCT FROM NEW.status THEN
        IF NEW.status = 'APPROVED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_DEPOSIT_APPROVED',
                p_title := 'Deposit Approved! 🎉',
                p_body := 'Your deposit of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins) has been verified and added to your wallet.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'deposit_approved:' || NEW.id::text
            );
        ELSIF NEW.status = 'REJECTED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_DEPOSIT_REJECTED',
                p_title := 'Deposit Not Verified',
                p_body := 'Your deposit submission was declined' || CASE WHEN NEW.rejection_reason IS NOT NULL AND length(NEW.rejection_reason) > 0 THEN ': ' || NEW.rejection_reason ELSE '. Please check details.' END,
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'deposit_rejected:' || NEW.id::text
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_wallet_deposit_notify ON public.wallet_deposits;
CREATE TRIGGER trg_wallet_deposit_notify
    AFTER INSERT OR UPDATE OF status
    ON public.wallet_deposits
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_wallet_deposit();

-- B. Wallet Withdrawal Status Trigger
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

    -- 1. New Pending Withdrawal -> Notify all verified Admins
    IF TG_OP = 'INSERT' AND NEW.status = 'PENDING' THEN
        SELECT coalesce(nullif(trim(free_fire_ign), ''), nullif(trim(full_name), ''), 'Player')
        INTO v_player_label
        FROM public.users
        WHERE id = NEW.user_id;

        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_WITHDRAWAL_PENDING',
                p_title := 'Withdrawal Request Pending',
                p_body := 'New payout request of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' AC) for ' || coalesce(v_player_label, 'Player') || '.',
                p_destination := 'profile',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_withdrawal_pending:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;
        RETURN NEW;
    END IF;

    -- 2. Status Updated -> Notify Player
    IF TG_OP = 'UPDATE' AND OLD.status IS DISTINCT FROM NEW.status THEN
        IF NEW.status = 'COMPLETED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_WITHDRAWAL_COMPLETED',
                p_title := 'Payout Processed! 💸',
                p_body := 'Your payout of ₹' || v_amount_inr::text || ' has been successfully transferred to your UPI ID.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'withdrawal_completed:' || NEW.id::text
            );
        ELSIF NEW.status = 'REJECTED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_WITHDRAWAL_REJECTED',
                p_title := 'Withdrawal Request Declined',
                p_body := 'Your withdrawal was declined and coins have been restored to your wallet.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'withdrawal_rejected:' || NEW.id::text
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_wallet_withdrawal_notify ON public.wallet_withdrawals;
CREATE TRIGGER trg_wallet_withdrawal_notify
    AFTER INSERT OR UPDATE OF status
    ON public.wallet_withdrawals
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_wallet_withdrawal();

-- C. Tournament Room Release & Cancellation Trigger
CREATE OR REPLACE FUNCTION public.trg_notify_tournament_events()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_player RECORD;
BEGIN
    -- 1. Room Credentials Released -> Notify all confirmed players
    -- STRICT PRIVACY: Do NOT put the raw room password in the notification payload!
    IF TG_OP = 'UPDATE' AND
       ((OLD.room_released IS FALSE AND NEW.room_released IS TRUE) OR
        (coalesce(OLD.room_id, '') = '' AND coalesce(NEW.room_id, '') <> '' AND NEW.room_released IS TRUE)) THEN

        FOR v_player IN
            SELECT user_id FROM public.registrations
            WHERE tournament_id = NEW.id AND status = 'CONFIRMED'
        LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_player.user_id,
                p_notification_type := 'ROOM_CREDENTIALS_READY',
                p_title := 'Match Room Ready! ⚔️',
                p_body := 'Room details for ' || NEW.title || ' are now live. Open Revora to view your Room ID and Password.',
                p_destination := 'room',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'room_released:' || NEW.id::text || ':' || v_player.user_id::text
            );
        END LOOP;
    END IF;

    -- 2. Tournament Cancelled -> Notify confirmed players
    IF TG_OP = 'UPDATE' AND OLD.status <> 'CANCELLED' AND NEW.status = 'CANCELLED' THEN
        FOR v_player IN
            SELECT user_id FROM public.registrations
            WHERE tournament_id = NEW.id AND status IN ('CONFIRMED', 'REGISTERED')
        LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_player.user_id,
                p_notification_type := 'TOURNAMENT_CANCELLED',
                p_title := 'Tournament Cancelled',
                p_body := NEW.title || ' has been cancelled. Any entry fees have been refunded to your wallet.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'tour_cancelled:' || NEW.id::text || ':' || v_player.user_id::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_tournament_notify ON public.tournaments;
CREATE TRIGGER trg_tournament_notify
    AFTER UPDATE OF room_released, room_id, status
    ON public.tournaments
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_tournament_events();

-- D. Match-Level Room Credentials Trigger
CREATE OR REPLACE FUNCTION public.trg_notify_match_credentials()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_player RECORD;
    v_tour_title TEXT;
BEGIN
    IF TG_OP = 'UPDATE' AND
       coalesce(OLD.room_id, '') = '' AND coalesce(NEW.room_id, '') <> '' THEN

        SELECT title INTO v_tour_title FROM public.tournaments WHERE id = NEW.tournament_id;

        FOR v_player IN
            SELECT user_id FROM public.registrations
            WHERE tournament_id = NEW.tournament_id AND status = 'CONFIRMED'
        LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_player.user_id,
                p_notification_type := 'ROOM_CREDENTIALS_READY',
                p_title := 'Match #' || NEW.match_number::text || ' Room Ready! ⚔️',
                p_body := 'Room details for ' || coalesce(v_tour_title, 'your tournament') || ' (Match #' || NEW.match_number::text || ') are now live. Open Revora to view your Room ID and Password.',
                p_destination := 'room',
                p_entity_id := NEW.tournament_id::text,
                p_idempotency_key := 'match_room_released:' || NEW.id::text || ':' || v_player.user_id::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_match_credentials_notify ON public.tournament_matches;
CREATE TRIGGER trg_match_credentials_notify
    AFTER UPDATE OF room_id, room_password
    ON public.tournament_matches
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_match_credentials();

-- E. Registration Confirmation Trigger
CREATE OR REPLACE FUNCTION public.trg_notify_registration_confirmed()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_tour_title TEXT;
BEGIN
    IF (TG_OP = 'INSERT' AND NEW.status = 'CONFIRMED') OR
       (TG_OP = 'UPDATE' AND OLD.status <> 'CONFIRMED' AND NEW.status = 'CONFIRMED') THEN

        SELECT title INTO v_tour_title FROM public.tournaments WHERE id = NEW.tournament_id;

        PERFORM public.enqueue_notification(
            p_user_id := NEW.user_id,
            p_notification_type := 'REGISTRATION_CONFIRMED',
            p_title := 'Slot Confirmed! 🎮',
            p_body := 'You are registered for ' || coalesce(v_tour_title, 'the tournament') || ' (Slot #' || NEW.slot_number::text || '). Good luck!',
            p_destination := 'my_games',
            p_entity_id := NEW.tournament_id::text,
            p_idempotency_key := 'reg_confirmed:' || NEW.tournament_id::text || ':' || NEW.user_id::text
        );
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_registration_notify ON public.registrations;
CREATE TRIGGER trg_registration_notify
    AFTER INSERT OR UPDATE OF status
    ON public.registrations
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_registration_confirmed();

-- F. Support Ticket Created & Admin Reply Trigger
CREATE OR REPLACE FUNCTION public.trg_notify_support_ticket()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin RECORD;
    v_player_label TEXT;
BEGIN
    IF TG_OP = 'INSERT' THEN
        SELECT coalesce(nullif(trim(free_fire_ign), ''), nullif(trim(full_name), ''), 'Player')
        INTO v_player_label
        FROM public.users
        WHERE id = NEW.user_id;

        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_TICKET_OPENED',
                p_title := 'New Support Ticket',
                p_body := 'Support ticket #' || substring(NEW.id::text, 1, 8) || ' (' || NEW.category || ') opened by ' || coalesce(v_player_label, 'Player') || '.',
                p_destination := 'support',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_ticket_open:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF (coalesce(OLD.admin_reply, '') IS DISTINCT FROM coalesce(NEW.admin_reply, '') AND length(trim(coalesce(NEW.admin_reply, ''))) > 0)
           OR (OLD.status IS DISTINCT FROM NEW.status AND NEW.status IN ('IN_PROGRESS', 'RESOLVED', 'CLOSED')) THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'SUPPORT_TICKET_UPDATED',
                p_title := 'Support Ticket Update 💬',
                p_body := 'Your support ticket "' || coalesce(NEW.subject, '#' || substring(NEW.id::text, 1, 8)) || '" has been updated (' || NEW.status || ').',
                p_destination := 'support',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'ticket_updated:' || NEW.id::text || ':' || NEW.status || ':' || md5(coalesce(NEW.admin_reply, ''))
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_support_ticket_notify ON public.support_tickets;
CREATE TRIGGER trg_support_ticket_notify
    AFTER INSERT OR UPDATE OF status, admin_reply
    ON public.support_tickets
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_support_ticket();

-- ============================================================================
-- 6. PERMISSIONS & GRANTS (Zero-Trust Least-Privilege)
-- ============================================================================

REVOKE ALL ON TABLE public.user_device_tokens FROM PUBLIC, anon;
REVOKE ALL ON TABLE public.user_notifications FROM PUBLIC, anon;
REVOKE ALL ON TABLE public.fcm_notification_queue FROM PUBLIC, anon, authenticated;

GRANT SELECT, UPDATE, DELETE ON public.user_device_tokens TO authenticated;
GRANT SELECT, UPDATE ON public.user_notifications TO authenticated;
GRANT ALL ON TABLE public.user_device_tokens, public.user_notifications, public.fcm_notification_queue TO service_role;

-- Prevent arbitrary callers from invoking internal SECURITY DEFINER helper or trigger functions
REVOKE ALL ON FUNCTION public.enqueue_notification(UUID, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.enqueue_notification(UUID, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) TO service_role;

REVOKE ALL ON FUNCTION public.trg_notify_wallet_deposit() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_wallet_withdrawal() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_tournament_events() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_match_credentials() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_registration_confirmed() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_support_ticket() FROM PUBLIC, anon, authenticated;

-- Client-callable SECURITY DEFINER RPCs
REVOKE ALL ON FUNCTION public.register_device_token(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.register_device_token(TEXT, TEXT, TEXT) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.unregister_device_token(TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.unregister_device_token(TEXT) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.mark_notification_read(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_notification_read(UUID) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.mark_all_notifications_read() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_all_notifications_read() TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.admin_broadcast_announcement(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_broadcast_announcement(TEXT, TEXT, TEXT) TO authenticated, service_role;

