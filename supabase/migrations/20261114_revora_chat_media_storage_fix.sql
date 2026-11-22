-- =============================================================================
-- REVORA v1.2.3 — CHAT IMAGE STORAGE & ATTACHMENT SCHEMA FIX (HARDENED)
-- File: supabase/migrations/20261114_revora_chat_media_storage_fix.sql
--
-- Non-destructive, idempotent production migration fixing:
-- 1. Missing media attachment columns on public.chat_messages (image_url,
--    thumbnail_url) required by the Android chat pipeline while preserving all
--    existing messages and table triggers/policies.
-- 2. Private Storage bucket 'file' configuration (public = false, >= 5 MB limit,
--    JPG/PNG/WebP MIME types preserved without weakening existing buckets).
-- 3. Hardened SECURITY DEFINER helper public.can_access_chat_media_object with
--    SET search_path = '', strict auth.uid() caller enforcement (anti-spoofing),
--    and zero unverified external function dependencies.
-- 4. Least-privilege participant-scoped Storage RLS policies on 'file' under
--    chat/<uploader_uid>/<channel_type>/<channel_id>/<filename>:
--      - Authenticated users can upload ONLY inside their own UID folder AND
--        only to conversations they belong to.
--      - Authenticated users can retrieve/download chat images ONLY if they are
--        authorized participants of that conversation (DIRECT, TEAM/squad,
--        TOURNAMENT/group, SUPPORT, or GLOBAL).
--      - Zero public/anonymous access to private chat images.
--      - Preserves all existing Storage policies on arenax-assets,
--        revora-assets, and deposit-screenshots.
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 1. ADDITIVE CHAT ATTACHMENT COLUMNS ON public.chat_messages
--    (Only image_url and thumbnail_url are required by Android ChatMessageDto)
-- -----------------------------------------------------------------------------
ALTER TABLE public.chat_messages
    ADD COLUMN IF NOT EXISTS image_url TEXT DEFAULT NULL,
    ADD COLUMN IF NOT EXISTS thumbnail_url TEXT DEFAULT NULL;

CREATE INDEX IF NOT EXISTS idx_chat_messages_channel_media
    ON public.chat_messages (channel_type, channel_id, created_at DESC)
    WHERE image_url IS NOT NULL;

-- -----------------------------------------------------------------------------
-- 2. ENSURE PRIVATE STORAGE BUCKET 'file' SUPPORTS CHAT IMAGES SAFELY
--    Uses table alias `AS b` and `EXCLUDED` for strict PostgreSQL compatibility.
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.tables
        WHERE table_schema = 'storage'
          AND table_name = 'buckets'
    ) THEN
        INSERT INTO storage.buckets AS b (id, name, public, file_size_limit, allowed_mime_types)
        VALUES (
            'file',
            'file',
            false,
            5242880,
            ARRAY['image/jpeg', 'image/jpg', 'image/png', 'image/webp']
        )
        ON CONFLICT (id) DO UPDATE
        SET public = false,
            file_size_limit = GREATEST(COALESCE(b.file_size_limit, EXCLUDED.file_size_limit), EXCLUDED.file_size_limit),
            allowed_mime_types = CASE
                WHEN b.allowed_mime_types IS NULL THEN NULL
                ELSE ARRAY(
                    SELECT DISTINCT unnest(
                        b.allowed_mime_types || EXCLUDED.allowed_mime_types
                    )
                )
            END;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 3. PARTICIPANT-SCOPED CHAT MEDIA ACCESS AUTHORIZATION HELPER
--    Object path contract inside private bucket 'file':
--      chat/<uploader_uid>/<channel_type>/<channel_id>/<filename>
--
--    Security Hardening:
--    - SECURITY DEFINER owned by postgres with `SET search_path = ''`
--    - Enforces `auth.uid()` caller identity (rejects any attempt by an
--      authenticated caller to pass another user's UUID in `p_user_id`)
--    - Queries only live-verified production tables and columns:
--        * public.users (id, role, free_fire_ign)
--        * public.friend_requests (sender_id, recipient_id, status)
--        * public.teams (id, leader_user_id)
--        * public.team_members (team_id, user_id)
--        * public.registrations (tournament_id, user_id, status)
--        * public.support_tickets (id, user_id)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.can_access_chat_media_object(
    p_object_name TEXT,
    p_user_id UUID DEFAULT auth.uid(),
    p_for_write BOOLEAN DEFAULT FALSE
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
STABLE
SET search_path = ''
AS $$
DECLARE
    v_caller_uid UUID;
    v_clean_name TEXT;
    v_parts TEXT[];
    v_root TEXT;
    v_uploader_uid TEXT;
    v_channel_type TEXT;
    v_channel_id TEXT;
    v_filename TEXT;
    v_dm_parts TEXT[];
    v_token_1 TEXT;
    v_token_2 TEXT;
    v_user_1 UUID;
    v_user_2 UUID;
    v_ign_matches INT;
BEGIN
    -- Enforce authenticated caller identity from JWT (prevents UUID spoofing)
    v_caller_uid := auth.uid();
    IF v_caller_uid IS NULL THEN
        RETURN FALSE;
    END IF;

    IF p_user_id IS NOT NULL AND p_user_id <> v_caller_uid THEN
        RETURN FALSE;
    END IF;

    -- Require an active registered user record in public.users
    IF NOT EXISTS (
        SELECT 1
        FROM public.users u
        WHERE u.id = v_caller_uid
    ) THEN
        RETURN FALSE;
    END IF;

    v_clean_name := pg_catalog.btrim(COALESCE(p_object_name, ''), '/');
    IF v_clean_name = ''
       OR v_clean_name LIKE '%..%'
       OR v_clean_name LIKE '%\\%'
       OR v_clean_name LIKE '%\%%'
       OR v_clean_name ~ '\s'
    THEN
        RETURN FALSE;
    END IF;

    v_parts := pg_catalog.string_to_array(v_clean_name, '/');
    IF pg_catalog.array_length(v_parts, 1) <> 5 THEN
        RETURN FALSE;
    END IF;

    v_root := pg_catalog.lower(pg_catalog.btrim(COALESCE(v_parts[1], '')));
    v_uploader_uid := pg_catalog.lower(pg_catalog.btrim(COALESCE(v_parts[2], '')));
    v_channel_type := pg_catalog.upper(pg_catalog.btrim(COALESCE(v_parts[3], '')));
    v_channel_id := pg_catalog.btrim(COALESCE(v_parts[4], ''));
    v_filename := pg_catalog.lower(pg_catalog.btrim(COALESCE(v_parts[5], '')));

    IF v_root <> 'chat' THEN
        RETURN FALSE;
    END IF;

    -- Validate uploader folder is a canonical UUID
    IF v_uploader_uid !~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' THEN
        RETURN FALSE;
    END IF;

    -- Validate safe image filename extension (JPG, JPEG, PNG, WebP)
    IF v_filename = '' OR v_filename !~ '^[a-z0-9._-]+\.(jpg|jpeg|png|webp)$' THEN
        RETURN FALSE;
    END IF;

    -- Uploads/writes are strictly confined to the authenticated caller's own UID folder
    IF COALESCE(p_for_write, FALSE) AND v_uploader_uid <> pg_catalog.lower(v_caller_uid::text) THEN
        RETURN FALSE;
    END IF;

    -- Authorize by conversation channel membership / participation
    IF v_channel_type = 'GLOBAL' THEN
        RETURN pg_catalog.lower(v_channel_id) = 'global_community';

    ELSIF v_channel_type = 'DIRECT' THEN
        v_channel_id := pg_catalog.lower(v_channel_id);
        IF v_channel_id !~ '^dm_[a-z0-9_-]+__[a-z0-9_-]+$' THEN
            RETURN FALSE;
        END IF;

        v_dm_parts := pg_catalog.string_to_array(pg_catalog.substring(v_channel_id FROM 4), '__');
        IF pg_catalog.array_length(v_dm_parts, 1) <> 2 THEN
            RETURN FALSE;
        END IF;

        v_token_1 := pg_catalog.btrim(v_dm_parts[1]);
        v_token_2 := pg_catalog.btrim(v_dm_parts[2]);
        IF v_token_1 = '' OR v_token_2 = '' OR v_token_1 >= v_token_2 THEN
            RETURN FALSE;
        END IF;

        -- Resolve participant 1 (exact UUID match first, fallback to unique normalized IGN)
        SELECT u.id INTO v_user_1
        FROM public.users u
        WHERE pg_catalog.lower(u.id::text) = v_token_1
        LIMIT 1;

        IF v_user_1 IS NULL THEN
            SELECT COUNT(*), ( MIN(u.id::text) )::uuid
            INTO v_ign_matches, v_user_1
            FROM public.users u
            WHERE pg_catalog.lower(pg_catalog.regexp_replace(pg_catalog.btrim(COALESCE(u.free_fire_ign, '')), '\s+', '_', 'g')) = v_token_1;
            IF v_ign_matches <> 1 THEN
                v_user_1 := NULL;
            END IF;
        END IF;

        -- Resolve participant 2 (exact UUID match first, fallback to unique normalized IGN)
        SELECT u.id INTO v_user_2
        FROM public.users u
        WHERE pg_catalog.lower(u.id::text) = v_token_2
        LIMIT 1;

        IF v_user_2 IS NULL THEN
            SELECT COUNT(*), ( MIN(u.id::text) )::uuid
            INTO v_ign_matches, v_user_2
            FROM public.users u
            WHERE pg_catalog.lower(pg_catalog.regexp_replace(pg_catalog.btrim(COALESCE(u.free_fire_ign, '')), '\s+', '_', 'g')) = v_token_2;
            IF v_ign_matches <> 1 THEN
                v_user_2 := NULL;
            END IF;
        END IF;

        IF v_user_1 IS NULL OR v_user_2 IS NULL OR v_user_1 = v_user_2 THEN
            RETURN FALSE;
        END IF;

        -- Caller must be one of the two verified direct chat participants
        IF v_caller_uid <> v_user_1 AND v_caller_uid <> v_user_2 THEN
            RETURN FALSE;
        END IF;

        -- Block check on uploads against public.friend_requests (sender_id, recipient_id, status)
        IF COALESCE(p_for_write, FALSE) AND EXISTS (
            SELECT 1
            FROM public.friend_requests fr
            WHERE pg_catalog.upper(COALESCE(fr.status, '')) = 'BLOCKED'
              AND (
                  (fr.sender_id = v_user_1 AND fr.recipient_id = v_user_2)
                  OR (fr.sender_id = v_user_2 AND fr.recipient_id = v_user_1)
              )
        ) THEN
            RETURN FALSE;
        END IF;

        RETURN TRUE;

    ELSIF v_channel_type = 'TEAM' THEN
        RETURN EXISTS (
            SELECT 1
            FROM public.teams t
            WHERE t.id::text = v_channel_id
              AND t.leader_user_id = v_caller_uid
        )
        OR EXISTS (
            SELECT 1
            FROM public.team_members tm
            WHERE tm.team_id::text = v_channel_id
              AND tm.user_id = v_caller_uid
        );

    ELSIF v_channel_type = 'TOURNAMENT' THEN
        RETURN EXISTS (
            SELECT 1
            FROM public.users u
            WHERE u.id = v_caller_uid
              AND pg_catalog.upper(COALESCE(u.role, '')) IN ('ADMIN', 'SUPER_ADMIN', 'ORGANIZER')
        )
        OR EXISTS (
            SELECT 1
            FROM public.registrations r
            WHERE r.tournament_id::text = v_channel_id
              AND r.user_id = v_caller_uid
              AND pg_catalog.upper(COALESCE(r.status, '')) = 'CONFIRMED'
        );

    ELSIF v_channel_type = 'SUPPORT' THEN
        RETURN EXISTS (
            SELECT 1
            FROM public.users u
            WHERE u.id = v_caller_uid
              AND pg_catalog.upper(COALESCE(u.role, '')) IN ('ADMIN', 'SUPER_ADMIN')
        )
        OR EXISTS (
            SELECT 1
            FROM public.support_tickets st
            WHERE st.id::text = v_channel_id
              AND st.user_id = v_caller_uid
        );
    END IF;

    RETURN FALSE;
END;
$$;

ALTER FUNCTION public.can_access_chat_media_object(TEXT, UUID, BOOLEAN) OWNER TO postgres;
REVOKE ALL ON FUNCTION public.can_access_chat_media_object(TEXT, UUID, BOOLEAN) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.can_access_chat_media_object(TEXT, UUID, BOOLEAN) TO authenticated, service_role;

-- -----------------------------------------------------------------------------
-- 4. LEAST-PRIVILEGE STORAGE RLS POLICIES ON PRIVATE BUCKET 'file' (chat/ ONLY)
--    Preserves all existing policies on avatars, team logos, promotional
--    assets, and deposit screenshots.
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.tables
        WHERE table_schema = 'storage'
          AND table_name = 'objects'
    ) THEN
        DROP POLICY IF EXISTS "Chat Media Authenticated Upload V123" ON storage.objects;
        DROP POLICY IF EXISTS "Chat Media Participant Read V123" ON storage.objects;
        DROP POLICY IF EXISTS "Chat Media Owner Delete V123" ON storage.objects;

        -- Authenticated participants can upload chat images only inside chat/<auth.uid()>/<channel_type>/<channel_id>/
        CREATE POLICY "Chat Media Authenticated Upload V123" ON storage.objects
            FOR INSERT
            TO authenticated
            WITH CHECK (
                bucket_id = 'file'
                AND name LIKE 'chat/%'
                AND public.can_access_chat_media_object(name, auth.uid(), TRUE)
            );

        -- Only authorized participants of that chat conversation can download/view private chat images
        CREATE POLICY "Chat Media Participant Read V123" ON storage.objects
            FOR SELECT
            TO authenticated
            USING (
                bucket_id = 'file'
                AND name LIKE 'chat/%'
                AND public.can_access_chat_media_object(name, auth.uid(), FALSE)
            );

        -- Uploaders can delete only objects under their own UID folder
        CREATE POLICY "Chat Media Owner Delete V123" ON storage.objects
            FOR DELETE
            TO authenticated
            USING (
                bucket_id = 'file'
                AND name LIKE 'chat/%'
                AND LOWER((storage.foldername(name))[1]) = 'chat'
                AND LOWER((storage.foldername(name))[2]) = LOWER(auth.uid()::text)
            );
    END IF;
END $$;

COMMIT;
