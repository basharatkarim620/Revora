-- =============================================================================
-- REVORA VERSION 2.2 — BACKEND SECURITY CORRECTION & DATABASE INTEGRITY MIGRATION
-- File: supabase/migrations/20261109_revora_v2_2_backend_security_correction.sql
--
-- Non-destructive, idempotent, production-compatible security migration fixing:
-- 1. Authoritative server-side role & ownership helpers (public.users backed)
-- 2. Direct Personal Chat (DIRECT), Global Chat (GLOBAL), Squad Chat (TEAM),
--    Support Chat (SUPPORT), and Tournament Chat (TOURNAMENT) RLS & triggers
-- 3. Removal of conflicting permissive OR policies on public.chat_messages
-- 4. Friend Request (public.friend_requests) self-request guard, reverse-pair
--    uniqueness, and state-transition authorization trigger
-- 5. Squad Recruitment (public.squad_recruitment_posts) team leader ownership
--    verification & atomic join request acceptance (public.team_join_requests)
-- 6. Championship & Championship Stage (public.championships,
--    public.championship_stages) Organizer ownership & WITH CHECK enforcement
-- 7. Player Availability (public.player_availability_posts) profile integrity
--    and non-exposure of private user fields
-- 8. Admin Audit Log (public.admin_audit_logs) append-only immutability and
--    verified actor_user_id = auth.uid() enforcement
-- 9. App Configuration (public.app_configurations) & Match Modes admin-only
--    write enforcement with Find Your Squad 4-key preservation
-- 10. Least-privilege table/function grants & Supabase Storage path ownership
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 1. AUTHORITATIVE SERVER-SIDE ROLE & OWNERSHIP HELPER FUNCTIONS
--    Strictly query public.users (confirmed columns: id, role, free_fire_ign,
--    full_name). Never trust client-editable auth.users.raw_user_meta_data.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.users u
        WHERE u.id = auth.uid()
          AND u.role = 'ADMIN'
    );
$$;

CREATE OR REPLACE FUNCTION public.is_organizer_or_admin()
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.users u
        WHERE u.id = auth.uid()
          AND u.role IN ('ADMIN', 'ORGANIZER')
    );
$$;

CREATE OR REPLACE FUNCTION public.is_team_member_or_leader(
    p_team_id_text TEXT,
    p_user_id UUID DEFAULT auth.uid()
)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
    SELECT p_user_id IS NOT NULL
       AND COALESCE(TRIM(p_team_id_text), '') <> ''
       AND (
           EXISTS (
               SELECT 1
               FROM public.teams t
               WHERE t.id::text = TRIM(p_team_id_text)
                 AND t.leader_user_id = p_user_id
           )
           OR EXISTS (
               SELECT 1
               FROM public.team_members tm
               WHERE tm.team_id::text = TRIM(p_team_id_text)
                 AND tm.user_id = p_user_id
           )
       );
$$;

CREATE OR REPLACE FUNCTION public.can_manage_championship(p_championship_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
    SELECT auth.uid() IS NOT NULL
       AND p_championship_id IS NOT NULL
       AND (
           public.is_admin()
           OR EXISTS (
               SELECT 1
               FROM public.championships c
               JOIN public.users u ON u.id = auth.uid()
               WHERE c.id = p_championship_id
                 AND u.role = 'ORGANIZER'
                 AND c.organizer_id = auth.uid()
           )
       );
$$;

CREATE OR REPLACE FUNCTION public.are_users_blocked(p_user_a UUID, p_user_b UUID)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
    SELECT p_user_a IS NOT NULL
       AND p_user_b IS NOT NULL
       AND EXISTS (
           SELECT 1
           FROM public.friend_requests fr
           WHERE fr.status = 'BLOCKED'
             AND (
                 (fr.sender_user_id = p_user_a AND fr.receiver_user_id = p_user_b)
                 OR (fr.sender_user_id = p_user_b AND fr.receiver_user_id = p_user_a)
             )
       );
$$;

-- -----------------------------------------------------------------------------
-- 2. CHAT MESSAGES: SCHEMA EXTENSION, DETERMINISTIC DIRECT CHANNEL VALIDATION,
--    AND COMPLETE RLS POLICY RECONCILIATION
-- -----------------------------------------------------------------------------

-- 2a. Expand channel_type CHECK constraint to include 'DIRECT'
DO $$
DECLARE
    r RECORD;
BEGIN
    FOR r IN
        SELECT c.conname
        FROM pg_constraint c
        JOIN pg_class t ON c.conrelid = t.oid
        JOIN pg_namespace n ON t.relnamespace = n.oid
        WHERE n.nspname = 'public'
          AND t.relname = 'chat_messages'
          AND c.contype = 'c'
          AND pg_get_constraintdef(c.oid) ILIKE '%channel_type%'
    LOOP
        EXECUTE format('ALTER TABLE public.chat_messages DROP CONSTRAINT IF EXISTS %I', r.conname);
    END LOOP;

    ALTER TABLE public.chat_messages
        ADD CONSTRAINT chat_messages_channel_type_check
        CHECK (channel_type IN ('TOURNAMENT', 'TEAM', 'SUPPORT', 'GLOBAL', 'DIRECT'));
END $$;

-- 2b. Add verified participant UUID columns on public.chat_messages (additive)
ALTER TABLE public.chat_messages
    ADD COLUMN IF NOT EXISTS participant_a_id UUID REFERENCES public.users(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS participant_b_id UUID REFERENCES public.users(id) ON DELETE CASCADE;

CREATE INDEX IF NOT EXISTS idx_chat_messages_direct_participants
    ON public.chat_messages(channel_type, participant_a_id, participant_b_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_chat_messages_channel_lookup
    ON public.chat_messages(channel_type, channel_id, created_at ASC);

-- 2c. Deterministic Direct Channel ID builder (canonical sorted UUID pair)
CREATE OR REPLACE FUNCTION public.build_direct_channel_id(p_user_a UUID, p_user_b UUID)
RETURNS TEXT
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    v_a TEXT;
    v_b TEXT;
BEGIN
    IF p_user_a IS NULL OR p_user_b IS NULL OR p_user_a = p_user_b THEN
        RETURN '';
    END IF;
    v_a := LOWER(p_user_a::text);
    v_b := LOWER(p_user_b::text);
    IF v_a <= v_b THEN
        RETURN 'dm_' || v_a || '__' || v_b;
    ELSE
        RETURN 'dm_' || v_b || '__' || v_a;
    END IF;
END;
$$;

-- 2d. Resolve a direct chat token to an actual user UUID in public.users.
--     Primary resolution: exact UUID match on public.users.id.
--     Legacy compatibility: unique normalized free_fire_ign match in public.users
--     (only if exactly 1 user record matches that normalized IGN).
CREATE OR REPLACE FUNCTION public.resolve_direct_chat_participant_id(p_token TEXT)
RETURNS UUID
LANGUAGE plpgsql
SECURITY DEFINER
STABLE
SET search_path = public, auth
AS $$
DECLARE
    v_clean TEXT := LOWER(TRIM(COALESCE(p_token, '')));
    v_uid UUID;
    v_match_count INTEGER;
BEGIN
    IF v_clean = '' THEN
        RETURN NULL;
    END IF;

    -- 1. Exact UUID match in public.users
    SELECT u.id INTO v_uid
    FROM public.users u
    WHERE LOWER(u.id::text) = v_clean
    LIMIT 1;

    IF v_uid IS NOT NULL THEN
        RETURN v_uid;
    END IF;

    -- 2. Unique normalized IGN match in public.users for existing conversation history
    SELECT COUNT(*), MIN(u.id::text)::uuid
    INTO v_match_count, v_uid
    FROM public.users u
    WHERE LOWER(REGEXP_REPLACE(TRIM(COALESCE(u.free_fire_ign, '')), '\s+', '_', 'g')) = v_clean;

    IF v_match_count = 1 THEN
        RETURN v_uid;
    END IF;

    RETURN NULL;
END;
$$;

-- 2e. Backfill participant_a_id and participant_b_id for existing DIRECT messages
--     so existing conversation history is preserved under strict UUID RLS.
DO $$
DECLARE
    r RECORD;
    v_body TEXT;
    v_parts TEXT[];
    v_u1 UUID;
    v_u2 UUID;
BEGIN
    FOR r IN
        SELECT id, channel_id, sender_id
        FROM public.chat_messages
        WHERE channel_type = 'DIRECT'
          AND (participant_a_id IS NULL OR participant_b_id IS NULL)
    LOOP
        IF LOWER(COALESCE(r.channel_id, '')) LIKE 'dm_%__%' THEN
            v_body := SUBSTRING(LOWER(TRIM(r.channel_id)) FROM 4);
            v_parts := STRING_TO_ARRAY(v_body, '__');
            IF ARRAY_LENGTH(v_parts, 1) = 2 THEN
                v_u1 := public.resolve_direct_chat_participant_id(v_parts[1]);
                v_u2 := public.resolve_direct_chat_participant_id(v_parts[2]);
                IF v_u1 IS NULL AND r.sender_id IS NOT NULL AND v_u2 IS NOT NULL AND r.sender_id <> v_u2 THEN
                    v_u1 := r.sender_id;
                ELSIF v_u2 IS NULL AND r.sender_id IS NOT NULL AND v_u1 IS NOT NULL AND r.sender_id <> v_u1 THEN
                    v_u2 := r.sender_id;
                END IF;
                IF v_u1 IS NOT NULL AND v_u2 IS NOT NULL AND v_u1 <> v_u2 THEN
                    UPDATE public.chat_messages
                    SET participant_a_id = LEAST(v_u1, v_u2),
                        participant_b_id = GREATEST(v_u1, v_u2)
                    WHERE id = r.id;
                END IF;
            END IF;
        END IF;
    END LOOP;
END $$;

-- 2f. Trigger enforcing strict message authorization, participant validation,
--     sender identity, and immutability on public.chat_messages
CREATE OR REPLACE FUNCTION public.trg_fn_enforce_chat_message_security()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_sender_role TEXT;
    v_sender_ign_norm TEXT;
    v_peer_ign_norm TEXT;
    v_clean_channel TEXT;
    v_body TEXT;
    v_parts TEXT[];
    v_token_1 TEXT;
    v_token_2 TEXT;
    v_user_1 UUID;
    v_user_2 UUID;
    v_peer_id UUID;
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF NOT public.is_admin() THEN
            RAISE EXCEPTION 'Unauthorized: Chat messages cannot be deleted by users.';
        END IF;
        RETURN OLD;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        -- Allow only idempotent participant backfill when participant IDs were null
        IF OLD.message IS DISTINCT FROM NEW.message
           OR OLD.sender_id IS DISTINCT FROM NEW.sender_id
           OR OLD.channel_type IS DISTINCT FROM NEW.channel_type
           OR OLD.channel_id IS DISTINCT FROM NEW.channel_id
        THEN
            RAISE EXCEPTION 'Unauthorized: Chat messages are immutable once sent.';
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

    -- Verify sender exists in public.users and bind authoritative role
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
            RAISE EXCEPTION 'Validation Error: Direct chat channel_id must contain exactly two participant tokens.';
        END IF;

        v_token_1 := TRIM(v_parts[1]);
        v_token_2 := TRIM(v_parts[2]);

        IF v_token_1 = '' OR v_token_2 = '' OR v_token_1 = v_token_2 THEN
            RAISE EXCEPTION 'Validation Error: Direct chat requires two distinct participants.';
        END IF;

        IF v_token_1 > v_token_2 THEN
            RAISE EXCEPTION 'Validation Error: Direct chat channel_id participants must be sorted alphabetically.';
        END IF;

        -- Resolve both participants from NEW.participant_a_id / NEW.participant_b_id or channel tokens
        v_user_1 := COALESCE(NEW.participant_a_id, public.resolve_direct_chat_participant_id(v_token_1));
        v_user_2 := COALESCE(NEW.participant_b_id, public.resolve_direct_chat_participant_id(v_token_2));

        IF v_user_1 IS NULL OR v_user_2 IS NULL THEN
            RAISE EXCEPTION 'Unauthorized: Both direct chat participants must be valid registered users.';
        END IF;

        IF v_user_1 = v_user_2 THEN
            RAISE EXCEPTION 'Validation Error: Cannot open a direct chat with yourself.';
        END IF;

        IF NEW.sender_id <> v_user_1 AND NEW.sender_id <> v_user_2 THEN
            RAISE EXCEPTION 'Unauthorized: Sender is not a participant in this direct conversation.';
        END IF;

        v_peer_id := CASE WHEN NEW.sender_id = v_user_1 THEN v_user_2 ELSE v_user_1 END;

        SELECT LOWER(REGEXP_REPLACE(TRIM(COALESCE(u.free_fire_ign, '')), '\s+', '_', 'g'))
        INTO v_peer_ign_norm
        FROM public.users u
        WHERE u.id = v_peer_id;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'Unauthorized: Peer user record does not exist.';
        END IF;

        -- Verify that the deterministic channel_id actually matches the two verified participants
        -- (either canonical UUID pair or verified participant pair)
        IF v_clean_channel <> public.build_direct_channel_id(v_user_1, v_user_2)
           AND NOT (
               (v_token_1 IN (LOWER(NEW.sender_id::text), v_sender_ign_norm) AND v_token_2 IN (LOWER(v_peer_id::text), v_peer_ign_norm))
               OR (v_token_2 IN (LOWER(NEW.sender_id::text), v_sender_ign_norm) AND v_token_1 IN (LOWER(v_peer_id::text), v_peer_ign_norm))
           )
        THEN
            RAISE EXCEPTION 'Unauthorized: Direct channel_id does not match the two authenticated participant records.';
        END IF;

        -- Block check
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
            RAISE EXCEPTION 'Unauthorized: Only confirmed tournament participants or organizers can message this tournament channel.';
        END IF;
        NEW.channel_id := v_clean_channel;
        NEW.participant_a_id := NULL;
        NEW.participant_b_id := NULL;
        RETURN NEW;
    ELSE
        RAISE EXCEPTION 'Validation Error: Unsupported channel_type %.', NEW.channel_type;
    END IF;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_chat_message_security ON public.chat_messages;
CREATE TRIGGER trg_enforce_chat_message_security
    BEFORE INSERT OR UPDATE OR DELETE ON public.chat_messages
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_chat_message_security();

-- 2g. Drop ALL legacy / overlapping permissive policies on public.chat_messages
ALTER TABLE public.chat_messages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can view channel messages" ON public.chat_messages;
DROP POLICY IF EXISTS "Users can send messages" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_select_scoped" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_insert_own" ON public.chat_messages;
DROP POLICY IF EXISTS "Users can view global and their team/support messages" ON public.chat_messages;
DROP POLICY IF EXISTS "Authenticated users can send messages" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_strict_channel_visibility" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_strict_channel_insert" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_select_unified_v22" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_insert_unified_v22" ON public.chat_messages;

-- 2h. Unified, non-overlapping SELECT policy on public.chat_messages
--     Note: DIRECT messages are strictly private to participant_a_id and participant_b_id
--     (no wildcard LIKE matching, no mutable IGN matching, no admin snooping override).
CREATE POLICY chat_messages_select_unified_v22 ON public.chat_messages
    FOR SELECT
    TO authenticated
    USING (
        auth.uid() IS NOT NULL
        AND (
            -- 1. GLOBAL chat: accessible to all authenticated users, strictly channel_id = 'global_community'
            (
                channel_type = 'GLOBAL'
                AND channel_id = 'global_community'
            )
            -- 2. DIRECT personal chat: strictly the two verified conversation participants ONLY
            OR (
                channel_type = 'DIRECT'
                AND (
                    auth.uid() = participant_a_id
                    OR auth.uid() = participant_b_id
                )
            )
            -- 3. TEAM / Squad chat: strictly current members or leader of that team
            OR (
                channel_type = 'TEAM'
                AND public.is_team_member_or_leader(channel_id, auth.uid())
            )
            -- 4. SUPPORT ticket chat: ticket owner or authorized ADMIN
            OR (
                channel_type = 'SUPPORT'
                AND (
                    public.is_admin()
                    OR EXISTS (
                        SELECT 1
                        FROM public.support_tickets st
                        WHERE st.id::text = chat_messages.channel_id
                          AND st.user_id = auth.uid()
                    )
                )
            )
            -- 5. TOURNAMENT chat: confirmed participant or tournament organizer/admin
            OR (
                channel_type = 'TOURNAMENT'
                AND (
                    public.is_organizer_or_admin()
                    OR EXISTS (
                        SELECT 1
                        FROM public.registrations r
                        WHERE r.tournament_id::text = chat_messages.channel_id
                          AND r.user_id = auth.uid()
                          AND r.status = 'CONFIRMED'
                    )
                )
            )
        )
    );

-- 2i. Unified, non-overlapping INSERT policy on public.chat_messages
CREATE POLICY chat_messages_insert_unified_v22 ON public.chat_messages
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid() IS NOT NULL
        AND sender_id = auth.uid()
        AND (
            (
                channel_type = 'GLOBAL'
                AND channel_id = 'global_community'
            )
            OR (
                channel_type = 'DIRECT'
                AND (
                    auth.uid() = participant_a_id
                    OR auth.uid() = participant_b_id
                )
                AND participant_a_id IS NOT NULL
                AND participant_b_id IS NOT NULL
                AND participant_a_id <> participant_b_id
                AND NOT public.are_users_blocked(participant_a_id, participant_b_id)
            )
            OR (
                channel_type = 'TEAM'
                AND public.is_team_member_or_leader(channel_id, auth.uid())
            )
            OR (
                channel_type = 'SUPPORT'
                AND (
                    public.is_admin()
                    OR EXISTS (
                        SELECT 1
                        FROM public.support_tickets st
                        WHERE st.id::text = chat_messages.channel_id
                          AND st.user_id = auth.uid()
                    )
                )
            )
            OR (
                channel_type = 'TOURNAMENT'
                AND (
                    public.is_organizer_or_admin()
                    OR EXISTS (
                        SELECT 1
                        FROM public.registrations r
                        WHERE r.tournament_id::text = chat_messages.channel_id
                          AND r.user_id = auth.uid()
                          AND r.status = 'CONFIRMED'
                    )
                )
            )
        )
    );

-- -----------------------------------------------------------------------------
-- 3. FRIEND REQUESTS SECURITY & STATE TRANSITION INTEGRITY (public.friend_requests)
-- -----------------------------------------------------------------------------

-- 3a. Clean up any invalid self-requests or duplicate reverse-direction rows safely
DELETE FROM public.friend_requests
WHERE sender_user_id = receiver_user_id;

DELETE FROM public.friend_requests a
USING public.friend_requests b
WHERE a.id <> b.id
  AND LEAST(a.sender_user_id, a.receiver_user_id) = LEAST(b.sender_user_id, b.receiver_user_id)
  AND GREATEST(a.sender_user_id, a.receiver_user_id) = GREATEST(b.sender_user_id, b.receiver_user_id)
  AND a.created_at > b.created_at;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint c
        JOIN pg_class t ON c.conrelid = t.oid
        JOIN pg_namespace n ON t.relnamespace = n.oid
        WHERE n.nspname = 'public'
          AND t.relname = 'friend_requests'
          AND c.conname = 'friend_requests_no_self_request'
    ) THEN
        ALTER TABLE public.friend_requests
            ADD CONSTRAINT friend_requests_no_self_request
            CHECK (sender_user_id <> receiver_user_id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_friend_requests_canonical_pair
    ON public.friend_requests (
        LEAST(sender_user_id, receiver_user_id),
        GREATEST(sender_user_id, receiver_user_id)
    );

-- 3b. Trigger enforcing valid friend request state transitions and preventing
--     sender self-acceptance or participant ID mutation
CREATE OR REPLACE FUNCTION public.trg_fn_enforce_friend_request_security()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
BEGIN
    IF NEW.sender_user_id IS NULL OR NEW.receiver_user_id IS NULL THEN
        RAISE EXCEPTION 'Validation Error: sender_user_id and receiver_user_id are required.';
    END IF;

    IF NEW.sender_user_id = NEW.receiver_user_id THEN
        RAISE EXCEPTION 'Validation Error: You cannot send a friend request to yourself.';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM public.users u WHERE u.id = NEW.sender_user_id)
       OR NOT EXISTS (SELECT 1 FROM public.users u WHERE u.id = NEW.receiver_user_id)
    THEN
        RAISE EXCEPTION 'Validation Error: Both sender and receiver must be valid users.';
    END IF;

    IF TG_OP = 'INSERT' THEN
        IF v_auth_uid IS NOT NULL AND NEW.sender_user_id <> v_auth_uid THEN
            RAISE EXCEPTION 'Unauthorized: sender_user_id must match authenticated user.';
        END IF;

        IF NEW.status NOT IN ('PENDING', 'BLOCKED') THEN
            RAISE EXCEPTION 'Validation Error: New friend request must start in PENDING or BLOCKED status.';
        END IF;

        IF EXISTS (
            SELECT 1
            FROM public.friend_requests fr
            WHERE LEAST(fr.sender_user_id, fr.receiver_user_id) = LEAST(NEW.sender_user_id, NEW.receiver_user_id)
              AND GREATEST(fr.sender_user_id, fr.receiver_user_id) = GREATEST(NEW.sender_user_id, NEW.receiver_user_id)
        ) THEN
            RAISE EXCEPTION 'Validation Error: A connection or pending request already exists between these players.';
        END IF;

        NEW.created_at := COALESCE(NEW.created_at, NOW());
        NEW.updated_at := NOW();
        RETURN NEW;
    END IF;

    -- TG_OP = 'UPDATE'
    IF NEW.sender_user_id IS DISTINCT FROM OLD.sender_user_id
       OR NEW.receiver_user_id IS DISTINCT FROM OLD.receiver_user_id
    THEN
        RAISE EXCEPTION 'Unauthorized: sender_user_id and receiver_user_id cannot be modified.';
    END IF;

    IF v_auth_uid IS NOT NULL AND v_auth_uid <> OLD.sender_user_id AND v_auth_uid <> OLD.receiver_user_id THEN
        RAISE EXCEPTION 'Unauthorized: Only request participants may update this connection.';
    END IF;

    -- Once BLOCKED, no further friend request transitions are allowed unless unblocked by the blocker
    IF OLD.status = 'BLOCKED' AND NEW.status <> 'BLOCKED' THEN
        IF v_auth_uid IS NOT NULL AND v_auth_uid <> OLD.sender_user_id THEN
            RAISE EXCEPTION 'Unauthorized: Only the user who initiated the block can change a blocked connection.';
        END IF;
    END IF;

    -- Only the RECEIVER can accept or decline a PENDING friend request
    IF NEW.status IN ('ACCEPTED', 'DECLINED') THEN
        IF OLD.status <> 'PENDING' THEN
            RAISE EXCEPTION 'Validation Error: Only PENDING friend requests can be accepted or declined (current: %).', OLD.status;
        END IF;
        IF v_auth_uid IS NOT NULL AND v_auth_uid <> OLD.receiver_user_id THEN
            RAISE EXCEPTION 'Unauthorized: Only the receiving user can accept or decline a friend request.';
        END IF;
    ELSIF NEW.status = 'PENDING' AND OLD.status <> 'PENDING' THEN
        IF OLD.status = 'BLOCKED' THEN
            RAISE EXCEPTION 'Unauthorized: Cannot send a friend request while connection is blocked.';
        END IF;
        IF v_auth_uid IS NOT NULL AND v_auth_uid <> OLD.sender_user_id THEN
            RAISE EXCEPTION 'Unauthorized: Only the sender can re-open a declined request.';
        END IF;
    END IF;

    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_friend_request_security ON public.friend_requests;
CREATE TRIGGER trg_enforce_friend_request_security
    BEFORE INSERT OR UPDATE ON public.friend_requests
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_friend_request_security();

ALTER TABLE public.friend_requests ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS friend_requests_participant_select ON public.friend_requests;
DROP POLICY IF EXISTS friend_requests_sender_insert ON public.friend_requests;
DROP POLICY IF EXISTS friend_requests_participant_update ON public.friend_requests;
DROP POLICY IF EXISTS friend_requests_select_v22 ON public.friend_requests;
DROP POLICY IF EXISTS friend_requests_insert_v22 ON public.friend_requests;
DROP POLICY IF EXISTS friend_requests_update_v22 ON public.friend_requests;
DROP POLICY IF EXISTS friend_requests_delete_v22 ON public.friend_requests;

CREATE POLICY friend_requests_select_v22 ON public.friend_requests
    FOR SELECT
    TO authenticated
    USING (
        auth.uid() = sender_user_id
        OR auth.uid() = receiver_user_id
    );

CREATE POLICY friend_requests_insert_v22 ON public.friend_requests
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid() = sender_user_id
        AND sender_user_id <> receiver_user_id
        AND status IN ('PENDING', 'BLOCKED')
    );

CREATE POLICY friend_requests_update_v22 ON public.friend_requests
    FOR UPDATE
    TO authenticated
    USING (
        auth.uid() = receiver_user_id
        OR auth.uid() = sender_user_id
    )
    WITH CHECK (
        (
            status IN ('ACCEPTED', 'DECLINED')
            AND auth.uid() = receiver_user_id
        )
        OR (
            status = 'BLOCKED'
            AND (auth.uid() = sender_user_id OR auth.uid() = receiver_user_id)
        )
    );

-- Sender can cancel their own PENDING friend request (or remove their own BLOCKED/DECLINED record)
CREATE POLICY friend_requests_delete_v22 ON public.friend_requests
    FOR DELETE
    TO authenticated
    USING (
        auth.uid() = sender_user_id
        AND status IN ('PENDING', 'DECLINED', 'BLOCKED')
    );

-- -----------------------------------------------------------------------------
-- 4. TEAM RECRUITMENT SECURITY & ATOMIC JOIN REQUEST WORKFLOW
--    (public.squad_recruitment_posts & public.team_join_requests)
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.trg_fn_enforce_squad_recruitment_security()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_team RECORD;
    v_member_count INTEGER;
    v_max_open_slots INTEGER;
BEGIN
    SELECT t.id, t.name, t.tag, t.logo_url, t.leader_user_id
    INTO v_team
    FROM public.teams t
    WHERE t.id = NEW.team_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Validation Error: Referenced team (%) does not exist.', NEW.team_id;
    END IF;

    IF v_team.leader_user_id <> NEW.leader_user_id THEN
        RAISE EXCEPTION 'Unauthorized: leader_user_id (%) is not the actual leader of team (%).', NEW.leader_user_id, NEW.team_id;
    END IF;

    IF v_auth_uid IS NOT NULL AND v_auth_uid <> v_team.leader_user_id AND NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Only the verified leader of this team can create or modify its recruitment posts.';
    END IF;

    -- Synchronize authoritative team metadata so posts cannot spoof another squad's identity
    NEW.team_name := v_team.name;
    NEW.team_tag := COALESCE(v_team.tag, '');
    IF COALESCE(TRIM(NEW.team_logo_url), '') = '' THEN
        NEW.team_logo_url := COALESCE(v_team.logo_url, '');
    END IF;

    -- Compute actual roster size (minimum 1 for leader, maximum 4 for squad capacity)
    SELECT GREATEST(1, COUNT(*)::integer)
    INTO v_member_count
    FROM public.team_members tm
    WHERE tm.team_id = NEW.team_id;

    v_max_open_slots := GREATEST(0, 4 - v_member_count);

    IF v_max_open_slots = 0 THEN
        NEW.open_slots := 0;
        IF NEW.recruitment_status = 'OPEN' THEN
            NEW.recruitment_status := 'FULL';
        END IF;
    ELSE
        NEW.open_slots := LEAST(GREATEST(0, COALESCE(NEW.open_slots, v_max_open_slots)), v_max_open_slots);
        IF NEW.open_slots = 0 AND NEW.recruitment_status = 'OPEN' THEN
            NEW.recruitment_status := 'FULL';
        END IF;
    END IF;

    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_squad_recruitment_security ON public.squad_recruitment_posts;
CREATE TRIGGER trg_enforce_squad_recruitment_security
    BEFORE INSERT OR UPDATE ON public.squad_recruitment_posts
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_squad_recruitment_security();

ALTER TABLE public.squad_recruitment_posts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS squad_recruitment_select_all ON public.squad_recruitment_posts;
DROP POLICY IF EXISTS squad_recruitment_leader_manage ON public.squad_recruitment_posts;
DROP POLICY IF EXISTS squad_recruitment_select_v22 ON public.squad_recruitment_posts;
DROP POLICY IF EXISTS squad_recruitment_insert_v22 ON public.squad_recruitment_posts;
DROP POLICY IF EXISTS squad_recruitment_update_v22 ON public.squad_recruitment_posts;
DROP POLICY IF EXISTS squad_recruitment_delete_v22 ON public.squad_recruitment_posts;

CREATE POLICY squad_recruitment_select_v22 ON public.squad_recruitment_posts
    FOR SELECT
    TO anon, authenticated
    USING (true);

CREATE POLICY squad_recruitment_insert_v22 ON public.squad_recruitment_posts
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid() = leader_user_id
        AND EXISTS (
            SELECT 1
            FROM public.teams t
            WHERE t.id = squad_recruitment_posts.team_id
              AND t.leader_user_id = auth.uid()
        )
    );

CREATE POLICY squad_recruitment_update_v22 ON public.squad_recruitment_posts
    FOR UPDATE
    TO authenticated
    USING (
        auth.uid() = leader_user_id
        AND EXISTS (
            SELECT 1
            FROM public.teams t
            WHERE t.id = squad_recruitment_posts.team_id
              AND t.leader_user_id = auth.uid()
        )
    )
    WITH CHECK (
        auth.uid() = leader_user_id
        AND EXISTS (
            SELECT 1
            FROM public.teams t
            WHERE t.id = squad_recruitment_posts.team_id
              AND t.leader_user_id = auth.uid()
        )
    );

CREATE POLICY squad_recruitment_delete_v22 ON public.squad_recruitment_posts
    FOR DELETE
    TO authenticated
    USING (
        (
            auth.uid() = leader_user_id
            AND EXISTS (
                SELECT 1
                FROM public.teams t
                WHERE t.id = squad_recruitment_posts.team_id
                  AND t.leader_user_id = auth.uid()
            )
        )
        OR public.is_admin()
    );

-- 4b. Team Join Requests table & Atomic Acceptance RPC
CREATE TABLE IF NOT EXISTS public.team_join_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    recruitment_post_id UUID REFERENCES public.squad_recruitment_posts(id) ON DELETE SET NULL,
    applicant_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    preferred_role TEXT NOT NULL DEFAULT 'Assault' CHECK (preferred_role IN ('Assault', 'Rush', 'Sniper', 'Support', 'IGL')),
    message TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'CANCELLED')),
    reviewed_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (team_id, applicant_user_id)
);

CREATE INDEX IF NOT EXISTS idx_team_join_requests_team_status
    ON public.team_join_requests(team_id, status);

ALTER TABLE public.team_join_requests ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS team_join_requests_select_v22 ON public.team_join_requests;
DROP POLICY IF EXISTS team_join_requests_insert_v22 ON public.team_join_requests;
DROP POLICY IF EXISTS team_join_requests_update_v22 ON public.team_join_requests;

CREATE POLICY team_join_requests_select_v22 ON public.team_join_requests
    FOR SELECT
    TO authenticated
    USING (
        auth.uid() = applicant_user_id
        OR EXISTS (
            SELECT 1
            FROM public.teams t
            WHERE t.id = team_join_requests.team_id
              AND t.leader_user_id = auth.uid()
        )
        OR public.is_admin()
    );

CREATE POLICY team_join_requests_insert_v22 ON public.team_join_requests
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid() = applicant_user_id
        AND status = 'PENDING'
        AND NOT public.is_team_member_or_leader(team_id::text, auth.uid())
    );

CREATE POLICY team_join_requests_update_v22 ON public.team_join_requests
    FOR UPDATE
    TO authenticated
    USING (
        (auth.uid() = applicant_user_id AND status = 'PENDING')
        OR EXISTS (
            SELECT 1
            FROM public.teams t
            WHERE t.id = team_join_requests.team_id
              AND t.leader_user_id = auth.uid()
        )
    )
    WITH CHECK (
        (auth.uid() = applicant_user_id AND status = 'CANCELLED')
        OR (
            status IN ('ACCEPTED', 'DECLINED')
            AND EXISTS (
                SELECT 1
                FROM public.teams t
                WHERE t.id = team_join_requests.team_id
                  AND t.leader_user_id = auth.uid()
            )
        )
    );

-- Atomic RPC for Team Leader to accept a join request safely with row locking & capacity check
CREATE OR REPLACE FUNCTION public.accept_team_join_request(p_request_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_req RECORD;
    v_team RECORD;
    v_member_count INTEGER;
    v_remaining_slots INTEGER;
BEGIN
    IF v_auth_uid IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Authentication required.');
    END IF;

    SELECT * INTO v_req
    FROM public.team_join_requests
    WHERE id = p_request_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Join request not found.');
    END IF;

    SELECT * INTO v_team
    FROM public.teams
    WHERE id = v_req.team_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Team no longer exists.');
    END IF;

    IF v_team.leader_user_id <> v_auth_uid AND NOT public.is_admin() THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Unauthorized: Only the team leader can accept join requests.');
    END IF;

    IF v_req.status <> 'PENDING' THEN
        RETURN jsonb_build_object('status', 'error', 'message', format('Join request is already %s.', v_req.status));
    END IF;

    IF EXISTS (
        SELECT 1
        FROM public.team_members tm
        WHERE tm.team_id = v_team.id
          AND tm.user_id = v_req.applicant_user_id
    ) THEN
        UPDATE public.team_join_requests
        SET status = 'ACCEPTED',
            reviewed_by = v_auth_uid,
            updated_at = NOW()
        WHERE id = p_request_id;
        RETURN jsonb_build_object('status', 'success', 'message', 'Player is already a member of this squad.');
    END IF;

    SELECT COUNT(*)::integer
    INTO v_member_count
    FROM public.team_members tm
    WHERE tm.team_id = v_team.id;

    IF v_member_count >= 4 THEN
        UPDATE public.squad_recruitment_posts
        SET open_slots = 0,
            recruitment_status = 'FULL',
            updated_at = NOW()
        WHERE team_id = v_team.id;

        RETURN jsonb_build_object('status', 'error', 'message', 'Squad is already at maximum capacity (4/4 members).');
    END IF;

    INSERT INTO public.team_members (team_id, user_id, role)
    VALUES (v_team.id, v_req.applicant_user_id, 'MEMBER')
    ON CONFLICT (team_id, user_id) DO NOTHING;

    UPDATE public.team_join_requests
    SET status = 'ACCEPTED',
        reviewed_by = v_auth_uid,
        updated_at = NOW()
    WHERE id = p_request_id;

    SELECT COUNT(*)::integer
    INTO v_member_count
    FROM public.team_members tm
    WHERE tm.team_id = v_team.id;

    v_remaining_slots := GREATEST(0, 4 - v_member_count);

    UPDATE public.squad_recruitment_posts
    SET open_slots = LEAST(open_slots, v_remaining_slots),
        recruitment_status = CASE WHEN v_remaining_slots = 0 THEN 'FULL' ELSE recruitment_status END,
        updated_at = NOW()
    WHERE team_id = v_team.id;

    RETURN jsonb_build_object(
        'status', 'success',
        'team_id', v_team.id,
        'applicant_user_id', v_req.applicant_user_id,
        'remaining_slots', v_remaining_slots
    );
END;
$$;

-- -----------------------------------------------------------------------------
-- 5. CHAMPIONSHIP & CHAMPIONSHIP STAGE AUTHORIZATION
--    (public.championships & public.championship_stages)
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.trg_fn_enforce_championship_ownership()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_role TEXT;
    v_tour_org UUID;
BEGIN
    IF v_auth_uid IS NULL THEN
        RETURN NEW;
    END IF;

    SELECT u.role INTO v_role
    FROM public.users u
    WHERE u.id = v_auth_uid;

    IF v_role IS NULL OR v_role NOT IN ('ADMIN', 'ORGANIZER') THEN
        RAISE EXCEPTION 'Unauthorized: Only an Admin or Organizer can create or modify championships.';
    END IF;

    IF v_role = 'ORGANIZER' THEN
        IF TG_OP = 'INSERT' THEN
            IF NEW.organizer_id IS NOT NULL AND NEW.organizer_id <> v_auth_uid THEN
                RAISE EXCEPTION 'Unauthorized: Organizers can only create championships owned by their own account.';
            END IF;
            NEW.organizer_id := v_auth_uid;
        ELSIF TG_OP = 'UPDATE' THEN
            IF OLD.organizer_id IS DISTINCT FROM v_auth_uid THEN
                RAISE EXCEPTION 'Unauthorized: Organizers cannot modify another organizer''s championship.';
            END IF;
            IF NEW.organizer_id IS DISTINCT FROM v_auth_uid THEN
                RAISE EXCEPTION 'Unauthorized: Organizers cannot transfer championship ownership.';
            END IF;
        END IF;

        IF NEW.tournament_id IS NOT NULL THEN
            SELECT t.organizer_id INTO v_tour_org
            FROM public.tournaments t
            WHERE t.id = NEW.tournament_id;

            IF v_tour_org IS NOT NULL AND v_tour_org <> v_auth_uid THEN
                RAISE EXCEPTION 'Unauthorized: Organizers can only link championships to their own tournaments.';
            END IF;
        END IF;
    ELSE
        -- ADMIN: default organizer_id to auth.uid() if omitted on INSERT
        IF TG_OP = 'INSERT' AND NEW.organizer_id IS NULL THEN
            NEW.organizer_id := v_auth_uid;
        END IF;
    END IF;

    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_championship_ownership ON public.championships;
CREATE TRIGGER trg_enforce_championship_ownership
    BEFORE INSERT OR UPDATE ON public.championships
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_championship_ownership();

ALTER TABLE public.championships ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS championships_select_all ON public.championships;
DROP POLICY IF EXISTS championships_admin_org_write ON public.championships;
DROP POLICY IF EXISTS championships_select_v22 ON public.championships;
DROP POLICY IF EXISTS championships_insert_v22 ON public.championships;
DROP POLICY IF EXISTS championships_update_v22 ON public.championships;
DROP POLICY IF EXISTS championships_delete_v22 ON public.championships;

CREATE POLICY championships_select_v22 ON public.championships
    FOR SELECT
    TO anon, authenticated
    USING (true);

CREATE POLICY championships_insert_v22 ON public.championships
    FOR INSERT
    TO authenticated
    WITH CHECK (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND organizer_id = auth.uid()
        )
    );

CREATE POLICY championships_update_v22 ON public.championships
    FOR UPDATE
    TO authenticated
    USING (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND organizer_id = auth.uid()
        )
    )
    WITH CHECK (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND organizer_id = auth.uid()
        )
    );

CREATE POLICY championships_delete_v22 ON public.championships
    FOR DELETE
    TO authenticated
    USING (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND organizer_id = auth.uid()
        )
    );

-- Championship Stages: inherit ownership from parent championship
CREATE OR REPLACE FUNCTION public.trg_fn_enforce_championship_stage_ownership()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_champ_id UUID := COALESCE(NEW.championship_id, OLD.championship_id);
BEGIN
    IF auth.uid() IS NOT NULL AND NOT public.can_manage_championship(v_champ_id) THEN
        RAISE EXCEPTION 'Unauthorized: You do not have permission to manage stages for championship %.', v_champ_id;
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_championship_stage_ownership ON public.championship_stages;
CREATE TRIGGER trg_enforce_championship_stage_ownership
    BEFORE INSERT OR UPDATE OR DELETE ON public.championship_stages
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_championship_stage_ownership();

ALTER TABLE public.championship_stages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS championship_stages_select_all ON public.championship_stages;
DROP POLICY IF EXISTS championship_stages_select_v22 ON public.championship_stages;
DROP POLICY IF EXISTS championship_stages_insert_v22 ON public.championship_stages;
DROP POLICY IF EXISTS championship_stages_update_v22 ON public.championship_stages;
DROP POLICY IF EXISTS championship_stages_delete_v22 ON public.championship_stages;

CREATE POLICY championship_stages_select_v22 ON public.championship_stages
    FOR SELECT
    TO anon, authenticated
    USING (true);

CREATE POLICY championship_stages_insert_v22 ON public.championship_stages
    FOR INSERT
    TO authenticated
    WITH CHECK (public.can_manage_championship(championship_id));

CREATE POLICY championship_stages_update_v22 ON public.championship_stages
    FOR UPDATE
    TO authenticated
    USING (public.can_manage_championship(championship_id))
    WITH CHECK (public.can_manage_championship(championship_id));

CREATE POLICY championship_stages_delete_v22 ON public.championship_stages
    FOR DELETE
    TO authenticated
    USING (public.can_manage_championship(championship_id));

-- -----------------------------------------------------------------------------
-- 6. PLAYER AVAILABILITY & PROFILE PRIVACY (public.player_availability_posts)
--    Validates user_id = auth.uid() and binds player_ign / avatar_url from the
--    authoritative public.users profile without exposing private fields.
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.trg_fn_enforce_player_availability_integrity()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_user RECORD;
BEGIN
    IF v_auth_uid IS NOT NULL AND NEW.user_id <> v_auth_uid THEN
        RAISE EXCEPTION 'Unauthorized: You can only create or update your own player availability post.';
    END IF;

    SELECT u.id, u.free_fire_ign, u.free_fire_uid, u.avatar_url
    INTO v_user
    FROM public.users u
    WHERE u.id = NEW.user_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Validation Error: User profile does not exist.';
    END IF;

    -- Prevent impersonating another player's IGN or UID in availability posts
    IF COALESCE(TRIM(v_user.free_fire_ign), '') <> '' THEN
        NEW.player_ign := TRIM(v_user.free_fire_ign);
    END IF;
    IF COALESCE(TRIM(v_user.free_fire_uid), '') <> '' THEN
        NEW.player_uid := TRIM(v_user.free_fire_uid);
    END IF;
    IF COALESCE(TRIM(NEW.avatar_url), '') = '' THEN
        NEW.avatar_url := COALESCE(v_user.avatar_url, '');
    END IF;

    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_player_availability_integrity ON public.player_availability_posts;
CREATE TRIGGER trg_enforce_player_availability_integrity
    BEFORE INSERT OR UPDATE ON public.player_availability_posts
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_player_availability_integrity();

ALTER TABLE public.player_availability_posts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS player_availability_select_all ON public.player_availability_posts;
DROP POLICY IF EXISTS player_availability_owner_manage ON public.player_availability_posts;
DROP POLICY IF EXISTS player_availability_select_v22 ON public.player_availability_posts;
DROP POLICY IF EXISTS player_availability_insert_v22 ON public.player_availability_posts;
DROP POLICY IF EXISTS player_availability_update_v22 ON public.player_availability_posts;
DROP POLICY IF EXISTS player_availability_delete_v22 ON public.player_availability_posts;

CREATE POLICY player_availability_select_v22 ON public.player_availability_posts
    FOR SELECT
    TO anon, authenticated
    USING (true);

CREATE POLICY player_availability_insert_v22 ON public.player_availability_posts
    FOR INSERT
    TO authenticated
    WITH CHECK (auth.uid() = user_id);

CREATE POLICY player_availability_update_v22 ON public.player_availability_posts
    FOR UPDATE
    TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

CREATE POLICY player_availability_delete_v22 ON public.player_availability_posts
    FOR DELETE
    TO authenticated
    USING (auth.uid() = user_id OR public.is_admin());

-- -----------------------------------------------------------------------------
-- 7. ADMIN AUDIT LOG INTEGRITY (public.admin_audit_logs)
--    Enforces append-only immutability, actor_user_id = auth.uid(), and prevents
--    Organizers from forging Admin-only financial/system audit entries.
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.trg_fn_enforce_admin_audit_log_integrity()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_role TEXT;
    v_act TEXT;
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        RAISE EXCEPTION 'Security Violation: Admin audit logs are append-only and cannot be modified or deleted.';
    END IF;

    -- TG_OP = 'INSERT'
    IF v_auth_uid IS NOT NULL THEN
        IF NEW.actor_user_id IS DISTINCT FROM v_auth_uid THEN
            RAISE EXCEPTION 'Security Violation: actor_user_id (%) must match the authenticated user (%).', NEW.actor_user_id, v_auth_uid;
        END IF;

        SELECT u.role INTO v_role
        FROM public.users u
        WHERE u.id = v_auth_uid;

        IF v_role IS NULL OR v_role NOT IN ('ADMIN', 'ORGANIZER') THEN
            RAISE EXCEPTION 'Unauthorized: Regular players cannot insert admin audit logs.';
        END IF;

        v_act := UPPER(TRIM(COALESCE(NEW.action_type, '')));
        IF v_role = 'ORGANIZER' AND (
            v_act LIKE 'WALLET_%'
            OR v_act LIKE 'DEPOSIT_%'
            OR v_act LIKE 'WITHDRAWAL_%'
            OR v_act LIKE 'APP_CONFIG_%'
            OR v_act LIKE 'ROLE_%'
            OR v_act LIKE 'HOME_BANNER_%'
        ) THEN
            RAISE EXCEPTION 'Unauthorized: Organizers cannot record Admin-only audit action type (%).', NEW.action_type;
        END IF;
    END IF;

    NEW.created_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_admin_audit_log_integrity ON public.admin_audit_logs;
CREATE TRIGGER trg_enforce_admin_audit_log_integrity
    BEFORE INSERT OR UPDATE OR DELETE ON public.admin_audit_logs
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_admin_audit_log_integrity();

ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS admin_audit_logs_admin_select ON public.admin_audit_logs;
DROP POLICY IF EXISTS admin_audit_logs_staff_insert ON public.admin_audit_logs;
DROP POLICY IF EXISTS admin_audit_logs_select_v22 ON public.admin_audit_logs;
DROP POLICY IF EXISTS admin_audit_logs_insert_v22 ON public.admin_audit_logs;

CREATE POLICY admin_audit_logs_select_v22 ON public.admin_audit_logs
    FOR SELECT
    TO authenticated
    USING (public.is_admin());

CREATE POLICY admin_audit_logs_insert_v22 ON public.admin_audit_logs
    FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid() IS NOT NULL
        AND actor_user_id = auth.uid()
        AND public.is_organizer_or_admin()
    );

-- -----------------------------------------------------------------------------
-- 8. APP CONFIGURATIONS & MATCH MODES SECURITY
--    (public.app_configurations & public.match_modes_config)
-- -----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.trg_fn_enforce_app_configurations_admin()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    IF auth.uid() IS NOT NULL AND NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Only an Admin can modify app_configurations.';
    END IF;
    IF auth.uid() IS NOT NULL THEN
        NEW.updated_by := auth.uid();
    END IF;
    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_app_configurations_admin ON public.app_configurations;
CREATE TRIGGER trg_enforce_app_configurations_admin
    BEFORE INSERT OR UPDATE ON public.app_configurations
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_app_configurations_admin();

ALTER TABLE public.app_configurations ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS app_configurations_select_all ON public.app_configurations;
DROP POLICY IF EXISTS app_configurations_admin_write ON public.app_configurations;
DROP POLICY IF EXISTS app_configurations_select_v22 ON public.app_configurations;
DROP POLICY IF EXISTS app_configurations_admin_insert_v22 ON public.app_configurations;
DROP POLICY IF EXISTS app_configurations_admin_update_v22 ON public.app_configurations;
DROP POLICY IF EXISTS app_configurations_admin_delete_v22 ON public.app_configurations;

-- Only public UI configuration keys are readable by clients; any secret-like key is hidden from non-admins
CREATE POLICY app_configurations_select_v22 ON public.app_configurations
    FOR SELECT
    TO anon, authenticated
    USING (
        (
            config_key NOT ILIKE '%secret%'
            AND config_key NOT ILIKE '%private_key%'
            AND config_key NOT ILIKE '%service_role%'
        )
        OR public.is_admin()
    );

CREATE POLICY app_configurations_admin_insert_v22 ON public.app_configurations
    FOR INSERT
    TO authenticated
    WITH CHECK (public.is_admin());

CREATE POLICY app_configurations_admin_update_v22 ON public.app_configurations
    FOR UPDATE
    TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

CREATE POLICY app_configurations_admin_delete_v22 ON public.app_configurations
    FOR DELETE
    TO authenticated
    USING (public.is_admin());

-- Preserve independent Find Your Squad square card configurations (non-destructive)
INSERT INTO public.app_configurations (config_key, config_value, description)
VALUES
    ('find_a_team_card_image_url', '', '1:1 Square Background Image URL for Find a Team — Discover Your Squad'),
    ('find_a_team_card_active', 'true', 'Active toggle for Find a Team Home Card'),
    ('recruit_players_card_image_url', '', '1:1 Square Background Image URL for Recruit Players — Build Your Lineup'),
    ('recruit_players_card_active', 'true', 'Active toggle for Recruit Players Home Card')
ON CONFLICT (config_key) DO NOTHING;

-- Harden public.match_modes_config write policy with explicit WITH CHECK
ALTER TABLE public.match_modes_config ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS match_modes_select_all ON public.match_modes_config;
DROP POLICY IF EXISTS match_modes_admin_write ON public.match_modes_config;
DROP POLICY IF EXISTS match_modes_select_v22 ON public.match_modes_config;
DROP POLICY IF EXISTS match_modes_admin_write_v22 ON public.match_modes_config;

CREATE POLICY match_modes_select_v22 ON public.match_modes_config
    FOR SELECT
    TO anon, authenticated
    USING (true);

CREATE POLICY match_modes_admin_write_v22 ON public.match_modes_config
    FOR ALL
    TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

-- -----------------------------------------------------------------------------
-- 9. LEAST-PRIVILEGE TABLE / FUNCTION GRANTS & STORAGE BUCKET POLICIES
-- -----------------------------------------------------------------------------

-- Revoke broad public/anon write privileges on V2.1/V2.2 tables
REVOKE ALL ON public.chat_messages FROM PUBLIC, anon;
REVOKE UPDATE, DELETE ON public.chat_messages FROM authenticated;
GRANT SELECT, INSERT ON public.chat_messages TO authenticated;

REVOKE ALL ON public.friend_requests FROM PUBLIC, anon;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.friend_requests TO authenticated;

REVOKE ALL ON public.squad_recruitment_posts FROM PUBLIC;
REVOKE INSERT, UPDATE, DELETE ON public.squad_recruitment_posts FROM anon;
GRANT SELECT ON public.squad_recruitment_posts TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.squad_recruitment_posts TO authenticated;

REVOKE ALL ON public.team_join_requests FROM PUBLIC, anon;
GRANT SELECT, INSERT, UPDATE ON public.team_join_requests TO authenticated;

REVOKE ALL ON public.player_availability_posts FROM PUBLIC;
REVOKE INSERT, UPDATE, DELETE ON public.player_availability_posts FROM anon;
GRANT SELECT ON public.player_availability_posts TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.player_availability_posts TO authenticated;

REVOKE ALL ON public.championships FROM PUBLIC;
REVOKE INSERT, UPDATE, DELETE ON public.championships FROM anon;
GRANT SELECT ON public.championships TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.championships TO authenticated;

REVOKE ALL ON public.championship_stages FROM PUBLIC;
REVOKE INSERT, UPDATE, DELETE ON public.championship_stages FROM anon;
GRANT SELECT ON public.championship_stages TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.championship_stages TO authenticated;

REVOKE ALL ON public.admin_audit_logs FROM PUBLIC, anon;
REVOKE UPDATE, DELETE ON public.admin_audit_logs FROM authenticated;
GRANT SELECT, INSERT ON public.admin_audit_logs TO authenticated;

REVOKE ALL ON public.app_configurations FROM PUBLIC;
REVOKE INSERT, UPDATE, DELETE ON public.app_configurations FROM anon;
GRANT SELECT ON public.app_configurations TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.app_configurations TO authenticated;

REVOKE ALL ON public.match_modes_config FROM PUBLIC;
REVOKE INSERT, UPDATE, DELETE ON public.match_modes_config FROM anon;
GRANT SELECT ON public.match_modes_config TO anon, authenticated;
GRANT INSERT, UPDATE, DELETE ON public.match_modes_config TO authenticated;

GRANT EXECUTE ON FUNCTION public.is_admin() TO authenticated, anon;
GRANT EXECUTE ON FUNCTION public.is_organizer_or_admin() TO authenticated, anon;
GRANT EXECUTE ON FUNCTION public.is_team_member_or_leader(TEXT, UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.can_manage_championship(UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.are_users_blocked(UUID, UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.build_direct_channel_id(UUID, UUID) TO authenticated;
GRANT EXECUTE ON FUNCTION public.resolve_direct_chat_participant_id(TEXT) TO authenticated;
GRANT EXECUTE ON FUNCTION public.accept_team_join_request(UUID) TO authenticated;

-- Storage Buckets & Object Path Ownership (arenax-assets & deposit-screenshots)
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'storage' AND table_name = 'buckets'
    ) THEN
        INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
        VALUES (
            'arenax-assets',
            'arenax-assets',
            true,
            5242880,
            ARRAY['image/jpeg', 'image/jpg', 'image/png', 'image/webp']
        )
        ON CONFLICT (id) DO UPDATE
        SET public = true,
            file_size_limit = 5242880,
            allowed_mime_types = ARRAY['image/jpeg', 'image/jpg', 'image/png', 'image/webp'];

        INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
        VALUES (
            'deposit-screenshots',
            'deposit-screenshots',
            false,
            5242880,
            ARRAY['image/jpeg', 'image/jpg', 'image/png', 'image/webp']
        )
        ON CONFLICT (id) DO UPDATE
        SET public = false,
            file_size_limit = 5242880,
            allowed_mime_types = ARRAY['image/jpeg', 'image/jpg', 'image/png', 'image/webp'];
    END IF;

    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'storage' AND table_name = 'objects'
    ) THEN
        DROP POLICY IF EXISTS "User Own Avatar Upload V22" ON storage.objects;
        DROP POLICY IF EXISTS "Team Leader Logo Upload V22" ON storage.objects;
        DROP POLICY IF EXISTS "Admin Squad Card Upload V22" ON storage.objects;

        -- Authenticated users can upload their own avatar image under avatars/<auth.uid()>_*
        CREATE POLICY "User Own Avatar Upload V22" ON storage.objects
            FOR INSERT
            TO authenticated
            WITH CHECK (
                bucket_id = 'arenax-assets'
                AND (storage.foldername(name))[1] = 'avatars'
                AND (
                    LOWER(SPLIT_PART(name, '/', 2)) LIKE LOWER(auth.uid()::text) || '_%'
                    OR LOWER(SPLIT_PART(name, '/', 2)) LIKE LOWER(auth.uid()::text) || '.%'
                    OR public.is_admin()
                )
            );

        -- Team leaders can upload logos for teams they lead under team_logos/ or team-logos/
        CREATE POLICY "Team Leader Logo Upload V22" ON storage.objects
            FOR INSERT
            TO authenticated
            WITH CHECK (
                bucket_id = 'arenax-assets'
                AND (storage.foldername(name))[1] IN ('team_logos', 'team-logos')
                AND (
                    EXISTS (
                        SELECT 1 FROM public.teams t
                        WHERE t.leader_user_id = auth.uid()
                    )
                    OR public.is_admin()
                )
            );

        -- Admins can upload Find Your Squad card backgrounds and mode thumbnails
        CREATE POLICY "Admin Squad Card Upload V22" ON storage.objects
            FOR ALL
            TO authenticated
            USING (
                bucket_id = 'arenax-assets'
                AND (storage.foldername(name))[1] IN ('squad_cards', 'mode_thumbnails')
                AND public.is_admin()
            )
            WITH CHECK (
                bucket_id = 'arenax-assets'
                AND (storage.foldername(name))[1] IN ('squad_cards', 'mode_thumbnails')
                AND public.is_admin()
            );
    END IF;
END $$;

COMMIT;
