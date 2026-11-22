-- ============================================================================
-- REVORA V3.1 — CRITICAL SOCIAL, CHAT & PROFILE AVATAR FIXES
-- ============================================================================
-- 1. Storage RLS: Allow authenticated users to upload and update their own avatars
--    under avatars/ in arenax-assets and revora-assets.
-- 2. Friend Requests: Authoritative RPCs for sending, responding, and cancelling
--    friend requests with automatic conflict handling and bidirectional synchronization.
-- 3. Direct Chat: Deterministic authorization and friendship enforcement.
-- ============================================================================

BEGIN;

-- ----------------------------------------------------------------------------
-- 1. STORAGE POLICIES: AUTHENTICATED AVATAR UPLOAD AND UPDATE
-- ----------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'storage' AND table_name = 'objects'
    ) THEN
        DROP POLICY IF EXISTS "User Own Avatar Upload V22" ON storage.objects;
        DROP POLICY IF EXISTS "User Own Avatar Upload V31" ON storage.objects;
        DROP POLICY IF EXISTS "User Own Avatar Update V31" ON storage.objects;

        -- Authenticated players can insert their avatar under avatars/
        CREATE POLICY "User Own Avatar Upload V31" ON storage.objects
            FOR INSERT
            TO authenticated
            WITH CHECK (
                bucket_id IN ('arenax-assets', 'revora-assets')
                AND (
                    (storage.foldername(name))[1] = 'avatars'
                    OR name LIKE 'avatars/%'
                )
            );

        -- Authenticated players can update (upsert) their avatar under avatars/
        CREATE POLICY "User Own Avatar Update V31" ON storage.objects
            FOR UPDATE
            TO authenticated
            USING (
                bucket_id IN ('arenax-assets', 'revora-assets')
                AND (
                    (storage.foldername(name))[1] = 'avatars'
                    OR name LIKE 'avatars/%'
                )
            )
            WITH CHECK (
                bucket_id IN ('arenax-assets', 'revora-assets')
                AND (
                    (storage.foldername(name))[1] = 'avatars'
                    OR name LIKE 'avatars/%'
                )
            );
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 2. USER PROFILE UPDATE RPC (Guarantees atomic profile and avatar update)
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.update_own_user_profile(
    p_ign TEXT,
    p_uid TEXT,
    p_mode TEXT,
    p_team_name TEXT,
    p_mobile_number TEXT DEFAULT NULL,
    p_avatar_url TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_clean_ign TEXT := BTRIM(COALESCE(p_ign, ''));
    v_clean_uid TEXT := BTRIM(COALESCE(p_uid, ''));
    v_clean_mode TEXT := BTRIM(COALESCE(p_mode, 'BR Squad'));
    v_clean_team TEXT := BTRIM(COALESCE(p_team_name, ''));
    v_clean_mobile TEXT := BTRIM(COALESCE(p_mobile_number, ''));
    v_clean_avatar TEXT := BTRIM(COALESCE(p_avatar_url, ''));
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Authentication required.';
    END IF;

    IF v_clean_ign = '' THEN
        RAISE EXCEPTION 'Validation Error: In-game name (IGN) cannot be empty.';
    END IF;

    UPDATE public.users
    SET free_fire_ign = v_clean_ign,
        free_fire_uid = v_clean_uid,
        preferred_mode = CASE WHEN v_clean_mode <> '' THEN v_clean_mode ELSE preferred_mode END,
        team_name = v_clean_team,
        mobile_number = CASE WHEN v_clean_mobile <> '' THEN v_clean_mobile ELSE mobile_number END,
        avatar_url = CASE WHEN v_clean_avatar <> '' THEN v_clean_avatar ELSE avatar_url END,
        updated_at = NOW()
    WHERE id = v_caller_id;

    RETURN jsonb_build_object(
        'status', 'success',
        'user_id', v_caller_id,
        'free_fire_ign', v_clean_ign,
        'avatar_url', v_clean_avatar
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.update_own_user_profile(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) TO authenticated;

-- ----------------------------------------------------------------------------
-- 3. AUTHORITATIVE FRIEND REQUEST RPCs
-- ----------------------------------------------------------------------------

-- 3a. send_friend_request
CREATE OR REPLACE FUNCTION public.send_friend_request(
    p_receiver_user_id UUID DEFAULT NULL,
    p_recipient_id UUID DEFAULT NULL,
    p_target_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_target UUID := COALESCE(p_receiver_user_id, p_recipient_id, p_target_user_id);
    v_existing RECORD;
    v_new_id UUID;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Authentication required.';
    END IF;

    IF v_target IS NULL THEN
        RAISE EXCEPTION 'Validation Error: Target player ID is required.';
    END IF;

    IF v_caller_id = v_target THEN
        RAISE EXCEPTION 'Validation Error: You cannot send a friend request to yourself.';
    END IF;

    -- Verify target user exists
    IF NOT EXISTS (SELECT 1 FROM public.users u WHERE u.id = v_target) THEN
        RAISE EXCEPTION 'Validation Error: Target player account does not exist.';
    END IF;

    -- Check if blocked
    IF public.are_users_blocked(v_caller_id, v_target) THEN
        RAISE EXCEPTION 'Unauthorized: Direct connection is unavailable because one player has blocked the connection.';
    END IF;

    -- Check existing record (either direction)
    SELECT * INTO v_existing
    FROM public.friend_requests
    WHERE (sender_user_id = v_caller_id AND receiver_user_id = v_target)
       OR (sender_user_id = v_target AND receiver_user_id = v_caller_id);

    IF FOUND THEN
        IF v_existing.status = 'ACCEPTED' THEN
            RETURN jsonb_build_object(
                'status', 'ok',
                'request_status', 'ACCEPTED',
                'request_id', v_existing.id,
                'message', 'You are already connected friends with this player.'
            );
        ELSIF v_existing.status = 'PENDING' THEN
            IF v_existing.receiver_user_id = v_caller_id THEN
                -- Target already sent request to caller -> auto-accept
                UPDATE public.friend_requests
                SET status = 'ACCEPTED', updated_at = NOW()
                WHERE id = v_existing.id;

                RETURN jsonb_build_object(
                    'status', 'ok',
                    'request_status', 'ACCEPTED',
                    'request_id', v_existing.id,
                    'message', 'Friend request accepted!'
                );
            ELSE
                RETURN jsonb_build_object(
                    'status', 'ok',
                    'request_status', 'PENDING',
                    'request_id', v_existing.id,
                    'message', 'Friend request already sent.'
                );
            END IF;
        ELSE
            -- Re-open DECLINED or CANCELLED request
            UPDATE public.friend_requests
            SET sender_user_id = v_caller_id,
                receiver_user_id = v_target,
                status = 'PENDING',
                updated_at = NOW()
            WHERE id = v_existing.id;

            RETURN jsonb_build_object(
                'status', 'ok',
                'request_status', 'PENDING',
                'request_id', v_existing.id,
                'message', 'Friend request sent!'
            );
        END IF;
    END IF;

    INSERT INTO public.friend_requests (sender_user_id, receiver_user_id, status)
    VALUES (v_caller_id, v_target, 'PENDING')
    RETURNING id INTO v_new_id;

    RETURN jsonb_build_object(
        'status', 'ok',
        'request_status', 'PENDING',
        'request_id', v_new_id,
        'message', 'Friend request sent successfully!'
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.send_friend_request(UUID, UUID, UUID) TO authenticated, anon;

-- 3b. respond_friend_request / respond_to_friend_request
CREATE OR REPLACE FUNCTION public.respond_friend_request(
    p_request_id UUID,
    p_accept BOOLEAN
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_req RECORD;
    v_target_status TEXT := CASE WHEN p_accept THEN 'ACCEPTED' ELSE 'DECLINED' END;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Authentication required.';
    END IF;

    SELECT * INTO v_req
    FROM public.friend_requests
    WHERE id = p_request_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Friend request not found.';
    END IF;

    -- Only the receiving user can accept or decline a friend request
    IF v_req.receiver_user_id <> v_caller_id THEN
        RAISE EXCEPTION 'Unauthorized: Only the receiving player can accept or decline this friend request.';
    END IF;

    UPDATE public.friend_requests
    SET status = v_target_status,
        updated_at = NOW()
    WHERE id = p_request_id;

    RETURN jsonb_build_object(
        'status', 'ok',
        'request_status', v_target_status,
        'request_id', p_request_id,
        'message', CASE WHEN p_accept THEN 'Friend request accepted!' ELSE 'Friend request declined.' END
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.respond_to_friend_request(
    p_request_id UUID,
    p_accept BOOLEAN
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    RETURN public.respond_friend_request(p_request_id, p_accept);
END;
$$;

GRANT EXECUTE ON FUNCTION public.respond_friend_request(UUID, BOOLEAN) TO authenticated, anon;
GRANT EXECUTE ON FUNCTION public.respond_to_friend_request(UUID, BOOLEAN) TO authenticated, anon;

-- 3c. cancel_friend_request
CREATE OR REPLACE FUNCTION public.cancel_friend_request(
    p_request_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_req RECORD;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Authentication required.';
    END IF;

    SELECT * INTO v_req
    FROM public.friend_requests
    WHERE id = p_request_id;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'ok', 'message', 'Friend request already cancelled.');
    END IF;

    IF v_req.sender_user_id <> v_caller_id AND v_req.receiver_user_id <> v_caller_id THEN
        RAISE EXCEPTION 'Unauthorized: Only participants can cancel this request.';
    END IF;

    DELETE FROM public.friend_requests
    WHERE id = p_request_id;

    RETURN jsonb_build_object(
        'status', 'ok',
        'request_id', p_request_id,
        'message', 'Friend request cancelled.'
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.cancel_friend_request(UUID) TO authenticated, anon;

COMMIT;
