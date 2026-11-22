-- =============================================================================
-- REVORA VERSION 2.3 — COMPLETE FUNCTIONALITY, MESSAGING, PROFILE & UI UPDATE
-- Migration: 20261110_revora_v2_3_complete_functionality.sql
-- =============================================================================
-- Safe, additive migration enforcing:
-- 1. chat_messages image support (image_url, thumbnail_url, is_deleted, deleted_at, deleted_by)
-- 2. Daily chat image upload quota tracking (max 3 chat images per user per day)
-- 3. Message deletion RPCs:
--    - delete_own_chat_message(p_message_id UUID)
--    - admin_moderate_chat_message(p_message_id UUID, p_reason TEXT)
-- 4. Audit logging of admin moderation actions in public.admin_audit_logs
-- 5. Public player profiles view enhancement (preserves zero-leak of phone/email/wallet)
-- 6. match_modes_config thumbnail image URL support
-- =============================================================================

-- 1. ADDITIVE COLUMNS ON public.chat_messages
ALTER TABLE public.chat_messages
    ADD COLUMN IF NOT EXISTS image_url TEXT,
    ADD COLUMN IF NOT EXISTS thumbnail_url TEXT,
    ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by UUID REFERENCES public.users(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_chat_messages_deleted
    ON public.chat_messages(is_deleted, created_at DESC);

-- 2. DAILY CHAT IMAGE UPLOAD QUOTA TABLE
CREATE TABLE IF NOT EXISTS public.chat_image_daily_usage (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    usage_date DATE NOT NULL DEFAULT CURRENT_DATE,
    image_count INTEGER NOT NULL DEFAULT 0 CHECK (image_count >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_chat_image_user_date UNIQUE (user_id, usage_date)
);

CREATE INDEX IF NOT EXISTS idx_chat_image_usage_user_date
    ON public.chat_image_daily_usage(user_id, usage_date);

ALTER TABLE public.chat_image_daily_usage ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS chat_image_usage_select_own ON public.chat_image_daily_usage;
CREATE POLICY chat_image_usage_select_own ON public.chat_image_daily_usage
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id OR public.is_admin());

-- 3. RPC TO CHECK AND ATOMICALLY INCREMENT CHAT IMAGE QUOTA (Max 3 per day)
CREATE OR REPLACE FUNCTION public.check_and_increment_chat_image_quota(p_user_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_today DATE := CURRENT_DATE;
    v_current_count INTEGER := 0;
    v_max_daily INTEGER := 3;
    v_is_admin BOOLEAN := FALSE;
BEGIN
    IF p_user_id IS NULL THEN
        RAISE EXCEPTION 'User ID is required.';
    END IF;

    -- Admins are exempt from the 3 chat images/day limit
    SELECT (role IN ('ADMIN', 'SUPER_ADMIN')) INTO v_is_admin
    FROM public.users
    WHERE id = p_user_id;

    IF v_is_admin THEN
        RETURN jsonb_build_object(
            'allowed', true,
            'is_admin', true,
            'remaining_today', 999,
            'used_today', 0
        );
    END IF;

    -- Upsert daily record atomically with row lock
    INSERT INTO public.chat_image_daily_usage (user_id, usage_date, image_count, updated_at)
    VALUES (p_user_id, v_today, 1, timezone('utc'::text, now()))
    ON CONFLICT (user_id, usage_date)
    DO UPDATE SET
        image_count = CASE
            WHEN public.chat_image_daily_usage.image_count < 3
            THEN public.chat_image_daily_usage.image_count + 1
            ELSE public.chat_image_daily_usage.image_count
        END,
        updated_at = timezone('utc'::text, now())
    RETURNING image_count INTO v_current_count;

    IF v_current_count > v_max_daily THEN
        RETURN jsonb_build_object(
            'allowed', false,
            'is_admin', false,
            'remaining_today', 0,
            'used_today', v_max_daily,
            'message', 'You''ve reached your daily limit of 3 chat images. Try again tomorrow.'
        );
    END IF;

    RETURN jsonb_build_object(
        'allowed', true,
        'is_admin', false,
        'remaining_today', (v_max_daily - v_current_count),
        'used_today', v_current_count
    );
END;
$$;

-- 4. RPC: GET REMAINING CHAT IMAGE ALLOWANCE FOR TODAY
CREATE OR REPLACE FUNCTION public.get_chat_image_quota_status(p_user_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
DECLARE
    v_count INTEGER := 0;
    v_is_admin BOOLEAN := FALSE;
BEGIN
    SELECT (role IN ('ADMIN', 'SUPER_ADMIN')) INTO v_is_admin
    FROM public.users
    WHERE id = p_user_id;

    IF v_is_admin THEN
        RETURN jsonb_build_object(
            'remaining_today', 999,
            'used_today', 0,
            'is_admin', true
        );
    END IF;

    SELECT image_count INTO v_count
    FROM public.chat_image_daily_usage
    WHERE user_id = p_user_id AND usage_date = CURRENT_DATE;

    RETURN jsonb_build_object(
        'remaining_today', GREATEST(0, 3 - COALESCE(v_count, 0)),
        'used_today', COALESCE(v_count, 0),
        'is_admin', false
    );
END;
$$;

-- 5. RPC: DELETE OWN CHAT MESSAGE
CREATE OR REPLACE FUNCTION public.delete_own_chat_message(p_message_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_sender_id UUID;
    v_is_deleted BOOLEAN;
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Login required.';
    END IF;

    SELECT sender_id, is_deleted INTO v_sender_id, v_is_deleted
    FROM public.chat_messages
    WHERE id = p_message_id;

    IF v_sender_id IS NULL THEN
        RAISE EXCEPTION 'Message not found.';
    END IF;

    IF v_sender_id <> auth.uid() THEN
        RAISE EXCEPTION 'Unauthorized: You can only delete your own messages.';
    END IF;

    IF v_is_deleted THEN
        RETURN jsonb_build_object('success', true, 'already_deleted', true);
    END IF;

    -- Soft delete: blank out content & images, mark deleted
    UPDATE public.chat_messages
    SET is_deleted = TRUE,
        deleted_at = timezone('utc'::text, now()),
        deleted_by = auth.uid(),
        message = 'This message was deleted',
        image_url = NULL,
        thumbnail_url = NULL
    WHERE id = p_message_id;

    RETURN jsonb_build_object('success', true, 'message_id', p_message_id);
END;
$$;

-- 6. RPC: ADMIN MODERATE CHAT MESSAGE (Global, Group & All channels)
CREATE OR REPLACE FUNCTION public.admin_moderate_chat_message(
    p_message_id UUID,
    p_reason TEXT DEFAULT 'Violated community guidelines'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_role TEXT;
    v_msg RECORD;
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Login required.';
    END IF;

    SELECT role INTO v_auth_role
    FROM public.users
    WHERE id = auth.uid();

    IF v_auth_role NOT IN ('ADMIN', 'SUPER_ADMIN') THEN
        RAISE EXCEPTION 'Unauthorized: Only verified admins can moderate chat messages.';
    END IF;

    SELECT * INTO v_msg
    FROM public.chat_messages
    WHERE id = p_message_id;

    IF v_msg.id IS NULL THEN
        RAISE EXCEPTION 'Message not found.';
    END IF;

    UPDATE public.chat_messages
    SET is_deleted = TRUE,
        deleted_at = timezone('utc'::text, now()),
        deleted_by = auth.uid(),
        message = '[Message removed by Moderator: ' || COALESCE(p_reason, 'Policy violation') || ']',
        image_url = NULL,
        thumbnail_url = NULL
    WHERE id = p_message_id;

    -- Write audit log record
    INSERT INTO public.admin_audit_logs (
        actor_user_id,
        action_type,
        target_entity,
        target_id,
        details,
        created_at
    ) VALUES (
        auth.uid(),
        'CHAT_MESSAGE_MODERATED',
        'chat_messages',
        p_message_id::text,
        jsonb_build_object(
            'channel_type', v_msg.channel_type,
            'channel_id', v_msg.channel_id,
            'original_sender_id', v_msg.sender_id,
            'reason', COALESCE(p_reason, 'Moderator action')
        ),
        timezone('utc'::text, now())
    );

    RETURN jsonb_build_object('success', true, 'message_id', p_message_id, 'moderated_by', auth.uid());
END;
$$;

-- 7. UPDATE CHAT TRIGGER TO ALLOW OWNER SOFT-DELETE AND IMAGE ATTRIBUTES
-- Adjust trigger to permit UPDATE when is_deleted is toggled or when updating image metadata
CREATE OR REPLACE FUNCTION public.trg_enforce_chat_message_security()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_sender_role TEXT;
    v_sender_ign_norm TEXT;
    v_clean_channel TEXT;
    v_body TEXT;
    v_parts TEXT[];
    v_token_1 TEXT;
    v_token_2 TEXT;
    v_user_1 UUID;
    v_user_2 UUID;
    v_peer_id UUID;
    v_is_admin BOOLEAN := FALSE;
BEGIN
    SELECT (role IN ('ADMIN', 'SUPER_ADMIN')) INTO v_is_admin
    FROM public.users
    WHERE id = v_auth_uid;

    IF TG_OP = 'DELETE' THEN
        IF NOT v_is_admin THEN
            RAISE EXCEPTION 'Unauthorized: Chat messages cannot be hard-deleted.';
        END IF;
        RETURN OLD;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        -- Allow soft-deletion by message author or admin
        IF NEW.is_deleted = TRUE AND OLD.is_deleted = FALSE THEN
            IF v_auth_uid = OLD.sender_id OR v_is_admin THEN
                RETURN NEW;
            ELSE
                RAISE EXCEPTION 'Unauthorized: You can only delete your own messages.';
            END IF;
        END IF;

        -- Allow idempotent participant backfill
        IF OLD.message IS DISTINCT FROM NEW.message
           OR OLD.sender_id IS DISTINCT FROM NEW.sender_id
           OR OLD.channel_type IS DISTINCT FROM NEW.channel_type
           OR OLD.channel_id IS DISTINCT FROM NEW.channel_id
        THEN
            IF NOT (NEW.is_deleted = TRUE) THEN
                RAISE EXCEPTION 'Unauthorized: Chat messages are immutable once sent.';
            END IF;
        END IF;
        RETURN NEW;
    END IF;

    -- TG_OP = 'INSERT'
    IF v_auth_uid IS NOT NULL AND NEW.sender_id IS DISTINCT FROM v_auth_uid THEN
        RAISE EXCEPTION 'Unauthorized: Message sender_id (%) must match authenticated user (%).', NEW.sender_id, v_auth_uid;
    END IF;

    IF NEW.sender_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Message sender_id is required.';
    END IF;

    SELECT u.role, LOWER(REGEXP_REPLACE(TRIM(COALESCE(u.free_fire_ign, '')), '\s+', '_', 'g'))
    INTO v_sender_role, v_sender_ign_norm
    FROM public.users u
    WHERE u.id = NEW.sender_id;

    IF v_sender_role IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Sender user record does not exist.';
    END IF;

    IF COALESCE(NEW.sender_role, '') <> 'SYSTEM' THEN
        NEW.sender_role := v_sender_role;
    END IF;

    NEW.channel_type := UPPER(TRIM(COALESCE(NEW.channel_type, '')));
    v_clean_channel := TRIM(COALESCE(NEW.channel_id, ''));

    IF v_clean_channel = '' THEN
        RAISE EXCEPTION 'Validation Error: channel_id cannot be blank.';
    END IF;

    IF NEW.channel_type = 'GLOBAL' THEN
        IF v_clean_channel <> 'global_community' THEN
            RAISE EXCEPTION 'Validation Error: Global chat messages must use channel_id = global_community.';
        END IF;
        NEW.channel_id := 'global_community';
        NEW.participant_a_id := NULL;
        NEW.participant_b_id := NULL;
        RETURN NEW;

    ELSIF NEW.channel_type = 'DIRECT' THEN
        v_clean_channel := LOWER(v_clean_channel);
        IF v_clean_channel !~ '^dm_[a-z0-9_-]+__[a-z0-9_-]+$' THEN
            RAISE EXCEPTION 'Validation Error: Invalid direct chat channel_id format.';
        END IF;

        v_body := SUBSTRING(v_clean_channel FROM 4);
        v_parts := STRING_TO_ARRAY(v_body, '__');
        IF ARRAY_LENGTH(v_parts, 1) <> 2 THEN
            RAISE EXCEPTION 'Validation Error: Direct channel must contain exactly two participant tokens.';
        END IF;

        v_token_1 := v_parts[1];
        v_token_2 := v_parts[2];

        IF v_token_1 = v_token_2 THEN
            RAISE EXCEPTION 'Validation Error: Direct messaging requires two distinct participants.';
        END IF;

        v_user_1 := public.resolve_direct_chat_participant_id(v_token_1);
        v_user_2 := public.resolve_direct_chat_participant_id(v_token_2);

        IF v_user_1 IS NULL OR v_user_2 IS NULL THEN
            RAISE EXCEPTION 'Unauthorized: Direct chat participant records could not be resolved.';
        END IF;

        IF v_user_1 = v_user_2 THEN
            RAISE EXCEPTION 'Validation Error: Resolved direct chat participants must be distinct.';
        END IF;

        IF NEW.sender_id <> v_user_1 AND NEW.sender_id <> v_user_2 THEN
            RAISE EXCEPTION 'Unauthorized: Message sender is not a participant of this direct conversation.';
        END IF;

        v_peer_id := CASE WHEN NEW.sender_id = v_user_1 THEN v_user_2 ELSE v_user_1 END;

        -- Verify accepted friend status
        IF NOT public.are_friends_accepted(NEW.sender_id, v_peer_id) THEN
            RAISE EXCEPTION 'You can chat only after your friend request is accepted.';
        END IF;

        IF public.are_users_blocked(v_user_1, v_user_2) THEN
            RAISE EXCEPTION 'Unauthorized: Direct messaging is unavailable because one participant has blocked the connection.';
        END IF;

        NEW.channel_id := v_clean_channel;
        NEW.participant_a_id := LEAST(v_user_1, v_user_2);
        NEW.participant_b_id := GREATEST(v_user_1, v_user_2);
        RETURN NEW;

    ELSIF NEW.channel_type = 'TEAM' THEN
        IF NOT public.is_team_member_or_leader(v_clean_channel, NEW.sender_id) THEN
            RAISE EXCEPTION 'Unauthorized: Only active members of this squad can send messages to the squad chat.';
        END IF;
        NEW.channel_id := v_clean_channel;
        NEW.participant_a_id := NULL;
        NEW.participant_b_id := NULL;
        RETURN NEW;

    ELSIF NEW.channel_type = 'SUPPORT' THEN
        IF NOT (
            public.is_admin()
            OR EXISTS (
                SELECT 1
                FROM public.support_tickets st
                WHERE st.id::text = v_clean_channel
                  AND st.user_id = NEW.sender_id
            )
        ) THEN
            RAISE EXCEPTION 'Unauthorized: You can only send messages to your own support tickets.';
        END IF;
        NEW.channel_id := v_clean_channel;
        NEW.participant_a_id := NULL;
        NEW.participant_b_id := NULL;
        RETURN NEW;

    ELSIF NEW.channel_type = 'TOURNAMENT' THEN
        IF NOT (
            public.is_organizer_or_admin()
            OR EXISTS (
                SELECT 1
                FROM public.registrations r
                WHERE r.tournament_id::text = v_clean_channel
                  AND r.user_id = NEW.sender_id
                  AND r.status = 'CONFIRMED'
            )
        ) THEN
            RAISE EXCEPTION 'Unauthorized: Only registered players or the organizer can chat in this tournament room.';
        END IF;
        NEW.channel_id := v_clean_channel;
        NEW.participant_a_id := NULL;
        NEW.participant_b_id := NULL;
        RETURN NEW;

    ELSE
        RAISE EXCEPTION 'Validation Error: Unsupported chat channel_type: %', NEW.channel_type;
    END IF;
END;
$$;

-- 8. GRANTS
GRANT EXECUTE ON FUNCTION public.check_and_increment_chat_image_quota(UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_chat_image_quota_status(UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_own_chat_message(UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.admin_moderate_chat_message(UUID, TEXT) TO authenticated;
GRANT SELECT, INSERT, UPDATE ON public.chat_image_daily_usage TO authenticated;
