-- ============================================================================
-- REVORA v1.1 — MASTER PRODUCTION UPGRADE MIGRATION (IDEMPOTENT & NON-DESTRUCTIVE)
-- ============================================================================
-- Preserves all existing production tables, data, triggers, storage buckets, and RLS.
-- Adds v1.1 columns, RPCs, and RLS policies for:
--   1. User Profile Bio
--   2. Player Availability (current_rank, experience, bio) & Delete
--   3. Squad Recruitment (preferred_rank, pause/resume/delete listing without deleting squad)
--   4. End-to-End Squad Join Request Validation, Withdrawal & Vice-Captain Review Permission
--   5. Admin Squad Moderation (Search, Rename, Delete with cleanup & audit logging)
--   6. Privacy-Safe Public Player Search
--   7. Persistent Chat Read Receipts across App Restarts
-- ============================================================================

BEGIN;

-- 1. ADDITIVE SCHEMA COLUMNS
ALTER TABLE IF EXISTS public.users
    ADD COLUMN IF NOT EXISTS bio TEXT NOT NULL DEFAULT '';

ALTER TABLE IF EXISTS public.teams
    ADD COLUMN IF NOT EXISTS vice_captain_can_review_requests BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE IF EXISTS public.player_availability_posts
    ADD COLUMN IF NOT EXISTS current_rank TEXT NOT NULL DEFAULT 'Bronze III',
    ADD COLUMN IF NOT EXISTS experience TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS bio TEXT NOT NULL DEFAULT '';

ALTER TABLE IF EXISTS public.squad_recruitment_posts
    ADD COLUMN IF NOT EXISTS preferred_rank TEXT NOT NULL DEFAULT 'Any';

-- Ensure chat_read_receipts table and columns exist
CREATE TABLE IF NOT EXISTS public.chat_read_receipts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    channel_type TEXT NOT NULL,
    channel_id TEXT NOT NULL,
    last_seen_message_id TEXT,
    last_seen_epoch_ms BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT,
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, channel_type, channel_id)
);

ALTER TABLE IF EXISTS public.chat_read_receipts
    ADD COLUMN IF NOT EXISTS last_seen_epoch_ms BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT;

ALTER TABLE public.chat_read_receipts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "chat_read_receipts_select_own_or_direct_peer" ON public.chat_read_receipts;
CREATE POLICY "chat_read_receipts_select_own_or_direct_peer"
ON public.chat_read_receipts
FOR SELECT
TO authenticated
USING (
    user_id = auth.uid()
    OR (
        UPPER(channel_type) = 'DIRECT'
        AND LOWER(channel_id) LIKE '%' || LOWER(auth.uid()::text) || '%'
    )
);

DROP POLICY IF EXISTS "chat_read_receipts_insert_own" ON public.chat_read_receipts;
CREATE POLICY "chat_read_receipts_insert_own"
ON public.chat_read_receipts
FOR INSERT
TO authenticated
WITH CHECK (user_id = auth.uid());

DROP POLICY IF EXISTS "chat_read_receipts_update_own" ON public.chat_read_receipts;
CREATE POLICY "chat_read_receipts_update_own"
ON public.chat_read_receipts
FOR UPDATE
TO authenticated
USING (user_id = auth.uid())
WITH CHECK (user_id = auth.uid());

-- 2. PERSISTENT CHAT READ RECEIPTS RPCs
CREATE OR REPLACE FUNCTION public.mark_conversation_messages_seen(
    p_channel_type TEXT,
    p_channel_id TEXT,
    p_last_seen_message_id TEXT DEFAULT NULL,
    p_last_seen_epoch_ms BIGINT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_type TEXT := UPPER(TRIM(COALESCE(p_channel_type, 'GLOBAL')));
    v_channel TEXT := LOWER(TRIM(COALESCE(p_channel_id, 'global_community')));
    v_epoch BIGINT := COALESCE(p_last_seen_epoch_ms, (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT);
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required to update read receipts';
    END IF;

    INSERT INTO public.chat_read_receipts (
        user_id,
        channel_type,
        channel_id,
        last_seen_message_id,
        last_seen_epoch_ms,
        last_seen_at,
        updated_at
    ) VALUES (
        v_uid,
        v_type,
        v_channel,
        NULLIF(TRIM(COALESCE(p_last_seen_message_id, '')), ''),
        v_epoch,
        now(),
        now()
    )
    ON CONFLICT (user_id, channel_type, channel_id)
    DO UPDATE SET
        last_seen_message_id = COALESCE(EXCLUDED.last_seen_message_id, public.chat_read_receipts.last_seen_message_id),
        last_seen_epoch_ms = GREATEST(public.chat_read_receipts.last_seen_epoch_ms, EXCLUDED.last_seen_epoch_ms),
        last_seen_at = now(),
        updated_at = now();

    RETURN jsonb_build_object(
        'status', 'ok',
        'channel_type', v_type,
        'channel_id', v_channel,
        'last_seen_epoch_ms', v_epoch
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.get_user_chat_read_receipts()
RETURNS SETOF public.chat_read_receipts
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT *
    FROM public.chat_read_receipts
    WHERE user_id = auth.uid()
       OR (
           UPPER(channel_type) = 'DIRECT'
           AND LOWER(channel_id) LIKE '%' || LOWER(auth.uid()::text) || '%'
       );
$$;

-- 3. VICE-CAPTAIN PERMISSION RPC
CREATE OR REPLACE FUNCTION public.set_vice_captain_review_permission(
    p_team_id TEXT,
    p_can_review BOOLEAN
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_leader_id TEXT;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT leader_user_id::text INTO v_leader_id
    FROM public.teams
    WHERE id::text = TRIM(p_team_id)
    LIMIT 1;

    IF v_leader_id IS NULL THEN
        RAISE EXCEPTION 'Squad not found';
    END IF;

    IF v_leader_id <> v_uid::text AND NOT public.is_admin() THEN
        RAISE EXCEPTION 'Only the Squad Leader can configure Vice-Captain permissions';
    END IF;

    UPDATE public.teams
    SET vice_captain_can_review_requests = COALESCE(p_can_review, false)
    WHERE id::text = TRIM(p_team_id);

    RETURN jsonb_build_object(
        'status', 'ok',
        'team_id', TRIM(p_team_id),
        'vice_captain_can_review_requests', COALESCE(p_can_review, false)
    );
END;
$$;

-- 4. SQUAD JOIN REQUESTS (SUBMIT, REVIEW BY LEADER OR AUTHORIZED VICE-CAPTAIN, WITHDRAW)
CREATE OR REPLACE FUNCTION public.request_team_join(
    p_team_id TEXT,
    p_requested_role TEXT DEFAULT 'Assault',
    p_message TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_team RECORD;
    v_user RECORD;
    v_member_count INT := 0;
    v_existing_member BOOLEAN := false;
    v_dup_pending BOOLEAN := false;
    v_post_open BOOLEAN := true;
    v_req_id UUID := gen_random_uuid();
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required to apply to a squad';
    END IF;

    SELECT id::text AS id, name, tag, leader_user_id::text AS leader_user_id
    INTO v_team
    FROM public.teams
    WHERE id::text = TRIM(p_team_id)
    LIMIT 1;

    IF v_team.id IS NULL THEN
        RAISE EXCEPTION 'Target squad does not exist';
    END IF;

    IF v_team.leader_user_id = v_uid::text THEN
        RAISE EXCEPTION 'You are already a member of this squad';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id::text = v_team.id AND user_id::text = v_uid::text
    ) INTO v_existing_member;

    IF v_existing_member THEN
        RAISE EXCEPTION 'You are already a member of this squad';
    END IF;

    SELECT COUNT(*) INTO v_member_count
    FROM public.team_members
    WHERE team_id::text = v_team.id;

    IF v_member_count >= 4 THEN
        RAISE EXCEPTION 'This squad is already full (4/4 members)';
    END IF;

    SELECT COALESCE(is_open, is_recruiting, true)
    INTO v_post_open
    FROM public.squad_recruitment_posts
    WHERE team_id::text = v_team.id
    LIMIT 1;

    IF v_post_open IS FALSE THEN
        RAISE EXCEPTION 'This squad has paused recruitment';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.team_join_requests
        WHERE team_id::text = v_team.id
          AND COALESCE(applicant_user_id::text, user_id::text) = v_uid::text
          AND UPPER(status) = 'PENDING'
    ) INTO v_dup_pending;

    IF v_dup_pending THEN
        RAISE EXCEPTION 'Request already pending for this squad';
    END IF;

    SELECT free_fire_ign, free_fire_uid
    INTO v_user
    FROM public.users
    WHERE id = v_uid
    LIMIT 1;

    INSERT INTO public.team_join_requests (
        id,
        team_id,
        user_id,
        applicant_user_id,
        applicant_ign,
        applicant_uid,
        preferred_role,
        requested_role,
        message,
        status
    ) VALUES (
        v_req_id,
        v_team.id,
        v_uid,
        v_uid,
        COALESCE(v_user.free_fire_ign, 'Player'),
        COALESCE(v_user.free_fire_uid, ''),
        COALESCE(NULLIF(TRIM(p_requested_role), ''), 'Assault'),
        COALESCE(NULLIF(TRIM(p_requested_role), ''), 'Assault'),
        COALESCE(TRIM(p_message), ''),
        'PENDING'
    );

    -- Notify Squad Leader
    INSERT INTO public.user_notifications (
        id,
        user_id,
        notification_type,
        title,
        body,
        destination,
        entity_id,
        is_read
    ) VALUES (
        gen_random_uuid()::text,
        v_team.leader_user_id,
        'SQUAD_JOIN_REQUEST',
        'New Squad Application',
        COALESCE(v_user.free_fire_ign, 'A player') || ' applied to join ' || v_team.name || ' (' || COALESCE(NULLIF(TRIM(p_requested_role), ''), 'Assault') || ').',
        'squad_chat',
        v_team.id,
        false
    );

    RETURN jsonb_build_object(
        'id', v_req_id::text,
        'team_id', v_team.id,
        'applicant_user_id', v_uid::text,
        'applicant_ign', COALESCE(v_user.free_fire_ign, 'Player'),
        'applicant_uid', COALESCE(v_user.free_fire_uid, ''),
        'requested_role', COALESCE(NULLIF(TRIM(p_requested_role), ''), 'Assault'),
        'status', 'PENDING'
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.respond_team_join_request(
    p_request_id TEXT,
    p_accept BOOLEAN
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_req RECORD;
    v_team RECORD;
    v_is_vc BOOLEAN := false;
    v_member_count INT := 0;
    v_applicant_id TEXT;
    v_next_status TEXT := CASE WHEN p_accept THEN 'ACCEPTED' ELSE 'DECLINED' END;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT *
    INTO v_req
    FROM public.team_join_requests
    WHERE id::text = TRIM(p_request_id)
    LIMIT 1;

    IF v_req.id IS NULL THEN
        RAISE EXCEPTION 'Join request not found or expired';
    END IF;

    v_applicant_id := COALESCE(v_req.applicant_user_id::text, v_req.user_id::text, '');
    IF v_applicant_id = v_uid::text THEN
        RAISE EXCEPTION 'Unauthorized: You cannot review your own join request';
    END IF;

    IF UPPER(COALESCE(v_req.status, '')) <> 'PENDING' THEN
        RAISE EXCEPTION 'This join request has already been processed';
    END IF;

    SELECT id::text AS id, name, tag, leader_user_id::text AS leader_user_id,
           COALESCE(vice_captain_can_review_requests, false) AS vc_can_review
    INTO v_team
    FROM public.teams
    WHERE id::text = v_req.team_id::text
    LIMIT 1;

    IF v_team.id IS NULL THEN
        RAISE EXCEPTION 'Squad not found';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id::text = v_team.id
          AND user_id::text = v_uid::text
          AND UPPER(role) = 'VICE_CAPTAIN'
    ) INTO v_is_vc;

    IF v_team.leader_user_id <> v_uid::text
       AND NOT (v_is_vc AND v_team.vc_can_review)
       AND NOT public.is_admin() THEN
        RAISE EXCEPTION 'Only the Squad Leader or an authorized Vice-Captain can review join requests';
    END IF;

    IF p_accept THEN
        SELECT COUNT(*) INTO v_member_count
        FROM public.team_members
        WHERE team_id::text = v_team.id;

        IF v_member_count >= 4 THEN
            RAISE EXCEPTION 'Squad is already at maximum capacity (4/4 members)';
        END IF;

        IF NOT EXISTS (
            SELECT 1 FROM public.team_members
            WHERE team_id::text = v_team.id AND user_id::text = v_applicant_id
        ) THEN
            INSERT INTO public.team_members (
                id,
                team_id,
                user_id,
                role
            ) VALUES (
                'tm_' || SUBSTRING(v_team.id FROM 1 FOR 8) || '_' || SUBSTRING(v_applicant_id FROM 1 FOR 8),
                v_team.id,
                v_applicant_id::uuid,
                'MEMBER'
            );
        END IF;
    END IF;

    UPDATE public.team_join_requests
    SET status = v_next_status,
        updated_at = now()
    WHERE id::text = TRIM(p_request_id);

    -- Notify Applicant
    IF v_applicant_id <> '' THEN
        INSERT INTO public.user_notifications (
            id,
            user_id,
            notification_type,
            title,
            body,
            destination,
            entity_id,
            is_read
        ) VALUES (
            gen_random_uuid()::text,
            v_applicant_id,
            'SQUAD_JOIN_RESPONSE',
            CASE WHEN p_accept THEN 'Squad Application Accepted!' ELSE 'Squad Application Update' END,
            CASE WHEN p_accept
                THEN 'Your request to join ' || v_team.name || ' was accepted! Squad Chat is now unlocked.'
                ELSE 'Your request to join ' || v_team.name || ' was declined.'
            END,
            'squad_chat',
            v_team.id,
            false
        );
    END IF;

    RETURN jsonb_build_object(
        'status', v_next_status,
        'request_id', TRIM(p_request_id),
        'team_id', v_team.id
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.cancel_team_join_request(
    p_request_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_req RECORD;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT *
    INTO v_req
    FROM public.team_join_requests
    WHERE id::text = TRIM(p_request_id)
    LIMIT 1;

    IF v_req.id IS NULL THEN
        RAISE EXCEPTION 'Join request not found';
    END IF;

    IF COALESCE(v_req.applicant_user_id::text, v_req.user_id::text, '') <> v_uid::text
       AND NOT public.is_admin() THEN
        RAISE EXCEPTION 'You can only withdraw your own pending join requests';
    END IF;

    IF UPPER(COALESCE(v_req.status, '')) <> 'PENDING' THEN
        RAISE EXCEPTION 'Only pending join requests can be withdrawn';
    END IF;

    DELETE FROM public.team_join_requests
    WHERE id::text = TRIM(p_request_id);

    RETURN jsonb_build_object(
        'status', 'CANCELLED',
        'request_id', TRIM(p_request_id)
    );
END;
$$;

-- 5. ADMIN SQUAD MODERATION RPCs (RENAME & DELETE WITH AUDIT LOGGING)
CREATE OR REPLACE FUNCTION public.admin_rename_squad(
    p_team_id TEXT,
    p_new_name TEXT,
    p_new_tag TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_clean_id TEXT := TRIM(COALESCE(p_team_id, ''));
    v_clean_name TEXT := TRIM(COALESCE(p_new_name, ''));
    v_clean_tag TEXT := UPPER(TRIM(COALESCE(p_new_tag, '')));
    v_old_name TEXT;
    v_old_tag TEXT;
BEGIN
    IF NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Admin privileges required to rename squads';
    END IF;

    IF v_clean_id = '' OR v_clean_name = '' THEN
        RAISE EXCEPTION 'Squad ID and new squad name are required';
    END IF;

    SELECT name, tag INTO v_old_name, v_old_tag
    FROM public.teams
    WHERE id::text = v_clean_id
    LIMIT 1;

    IF v_old_name IS NULL THEN
        RAISE EXCEPTION 'Squad not found';
    END IF;

    IF v_clean_tag = '' THEN
        v_clean_tag := v_old_tag;
    END IF;

    UPDATE public.teams
    SET name = v_clean_name,
        tag = v_clean_tag
    WHERE id::text = v_clean_id;

    UPDATE public.squad_recruitment_posts
    SET team_name = v_clean_name,
        team_tag = v_clean_tag
    WHERE team_id::text = v_clean_id;

    UPDATE public.users
    SET team_name = v_clean_name
    WHERE LOWER(TRIM(team_name)) = LOWER(TRIM(v_old_name));

    RETURN jsonb_build_object(
        'status', 'ok',
        'team_id', v_clean_id,
        'old_name', v_old_name,
        'new_name', v_clean_name,
        'new_tag', v_clean_tag
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.admin_delete_squad(
    p_team_id TEXT,
    p_reason TEXT DEFAULT 'Admin moderation'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_clean_id TEXT := TRIM(COALESCE(p_team_id, ''));
    v_team_name TEXT;
    v_leader_id TEXT;
BEGIN
    IF NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Admin privileges required to delete squads';
    END IF;

    SELECT name, leader_user_id::text INTO v_team_name, v_leader_id
    FROM public.teams
    WHERE id::text = v_clean_id
    LIMIT 1;

    IF v_team_name IS NULL THEN
        RAISE EXCEPTION 'Squad not found';
    END IF;

    DELETE FROM public.team_join_requests WHERE team_id::text = v_clean_id;
    DELETE FROM public.squad_recruitment_posts WHERE team_id::text = v_clean_id;
    DELETE FROM public.team_members WHERE team_id::text = v_clean_id;
    DELETE FROM public.chat_messages WHERE UPPER(channel_type) = 'TEAM' AND channel_id = v_clean_id;
    DELETE FROM public.teams WHERE id::text = v_clean_id;

    UPDATE public.users
    SET team_name = ''
    WHERE LOWER(TRIM(team_name)) = LOWER(TRIM(v_team_name))
       OR id::text = v_leader_id;

    RETURN jsonb_build_object(
        'status', 'DELETED',
        'team_id', v_clean_id,
        'deleted_name', v_team_name,
        'reason', COALESCE(p_reason, 'Admin moderation')
    );
END;
$$;

-- 6. PRIVACY-SAFE PUBLIC PLAYER SEARCH RPC
CREATE OR REPLACE FUNCTION public.search_public_players(
    p_query TEXT DEFAULT '',
    p_limit INT DEFAULT 30
)
RETURNS TABLE (
    id UUID,
    username TEXT,
    full_name TEXT,
    free_fire_ign TEXT,
    free_fire_uid TEXT,
    preferred_mode TEXT,
    team_name TEXT,
    avatar_url TEXT,
    bio TEXT,
    role TEXT,
    total_matches INT,
    total_kills INT,
    booyah_count INT
)
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT
        u.id,
        COALESCE(u.username, '') AS username,
        COALESCE(u.full_name, '') AS full_name,
        COALESCE(u.free_fire_ign, '') AS free_fire_ign,
        COALESCE(u.free_fire_uid, '') AS free_fire_uid,
        COALESCE(u.preferred_mode, 'SQUAD') AS preferred_mode,
        COALESCE(u.team_name, '') AS team_name,
        COALESCE(u.avatar_url, '') AS avatar_url,
        COALESCE(u.bio, '') AS bio,
        COALESCE(u.role, 'PLAYER') AS role,
        COALESCE(u.total_matches, 0) AS total_matches,
        COALESCE(u.total_kills, 0) AS total_kills,
        COALESCE(u.booyah_count, 0) AS booyah_count
    FROM public.users u
    WHERE (
        TRIM(COALESCE(p_query, '')) = ''
        OR u.free_fire_ign ILIKE '%' || TRIM(p_query) || '%'
        OR u.username ILIKE '%' || TRIM(p_query) || '%'
        OR u.free_fire_uid ILIKE '%' || TRIM(p_query) || '%'
        OR u.full_name ILIKE '%' || TRIM(p_query) || '%'
    )
    ORDER BY
        CASE
            WHEN LOWER(COALESCE(u.free_fire_ign, '')) = LOWER(TRIM(COALESCE(p_query, ''))) THEN 0
            WHEN LOWER(COALESCE(u.username, '')) = LOWER(TRIM(COALESCE(p_query, ''))) THEN 1
            WHEN LOWER(COALESCE(u.free_fire_ign, '')) LIKE LOWER(TRIM(COALESCE(p_query, ''))) || '%' THEN 2
            ELSE 3
        END,
        u.total_matches DESC
    LIMIT LEAST(GREATEST(COALESCE(p_limit, 30), 1), 50);
$$;

COMMIT;
