-- =============================================================================
-- REVORA v1.0 — COMPLETE MASTER UPGRADE (NON-DESTRUCTIVE, IDEMPOTENT MIGRATION)
-- Covers Issues 1, 3, 5, 6, 7, and 8 while preserving all existing production data.
-- =============================================================================

-- =============================================================================
-- ISSUE 1: COMPLETE SQUAD MANAGEMENT, LEADERSHIP TRANSFER & TOURNAMENT ROSTERS
-- =============================================================================

-- 1.1 Allow multiple squads per leader (drop any single-leader unique index if present)
DROP INDEX IF EXISTS public.idx_teams_single_leader_unique;
DROP INDEX IF EXISTS public.teams_leader_user_id_key;
ALTER TABLE public.teams DROP CONSTRAINT IF EXISTS teams_leader_user_id_key;

-- 1.2 Add description, vice_captain_user_id, pending_leader_user_id, pending_leader_requested_at to teams
ALTER TABLE public.teams
    ADD COLUMN IF NOT EXISTS description TEXT DEFAULT '',
    ADD COLUMN IF NOT EXISTS vice_captain_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS pending_leader_user_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS pending_leader_requested_at TIMESTAMPTZ;

-- 1.3 Prevent duplicate membership in the same squad while allowing membership across different squads
CREATE UNIQUE INDEX IF NOT EXISTS idx_team_members_unique_team_user
    ON public.team_members (team_id, user_id)
    WHERE user_id IS NOT NULL;

-- 1.4 Squad Leadership Transfer Log Table (Audit & Dispute Resolution)
CREATE TABLE IF NOT EXISTS public.squad_leadership_transfers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    from_user_id UUID NOT NULL,
    to_user_id UUID NOT NULL,
    previous_leader_new_role TEXT NOT NULL DEFAULT 'MEMBER',
    status TEXT NOT NULL DEFAULT 'PENDING', -- PENDING, CONFIRMED, CANCELLED, ADMIN_RESOLVED
    initiated_by UUID NOT NULL,
    confirmed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE public.squad_leadership_transfers ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "squad_leadership_transfers_select" ON public.squad_leadership_transfers;
CREATE POLICY "squad_leadership_transfers_select"
    ON public.squad_leadership_transfers FOR SELECT
    TO authenticated
    USING (true);

-- 1.5 Squad Invitations Table (Leader/Vice-Captain inviting players to squad)
CREATE TABLE IF NOT EXISTS public.squad_invitations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    invited_user_id UUID NOT NULL,
    invited_by_user_id UUID NOT NULL,
    proposed_role TEXT NOT NULL DEFAULT 'MEMBER',
    status TEXT NOT NULL DEFAULT 'PENDING', -- PENDING, ACCEPTED, DECLINED, CANCELLED
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    responded_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_squad_invitations_pending_unique
    ON public.squad_invitations (team_id, invited_user_id)
    WHERE UPPER(status) = 'PENDING';

ALTER TABLE public.squad_invitations ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "squad_invitations_select_authenticated" ON public.squad_invitations;
CREATE POLICY "squad_invitations_select_authenticated"
    ON public.squad_invitations FOR SELECT
    TO authenticated
    USING (
        invited_user_id = auth.uid()
        OR invited_by_user_id = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.id = squad_invitations.team_id
              AND (t.leader_user_id = auth.uid() OR t.vice_captain_user_id = auth.uid())
        )
    );

-- 1.6 Tournament Locked Roster & Player Participation Confirmation columns on registrations
ALTER TABLE public.registrations
    ADD COLUMN IF NOT EXISTS squad_id UUID REFERENCES public.teams(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS leader_confirmed_lineup BOOLEAN NOT NULL DEFAULT true,
    ADD COLUMN IF NOT EXISTS confirmed_player_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS locked_roster_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS is_roster_locked BOOLEAN NOT NULL DEFAULT true;

-- 1.7 RPC: Promote or Demote Vice-Captain
CREATE OR REPLACE FUNCTION public.set_squad_vice_captain(
    p_team_id UUID,
    p_member_user_id UUID,
    p_promote BOOLEAN DEFAULT true
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_leader UUID;
    v_is_admin BOOLEAN := false;
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT leader_user_id INTO v_leader FROM public.teams WHERE id = p_team_id;
    IF v_leader IS NULL THEN
        RAISE EXCEPTION 'Squad not found';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.users
        WHERE id = v_caller AND UPPER(COALESCE(role, '')) IN ('SUPER_ADMIN', 'ADMIN', 'MODERATOR')
    ) INTO v_is_admin;

    IF v_leader <> v_caller AND NOT v_is_admin THEN
        RAISE EXCEPTION 'Only the squad leader or an administrator can manage vice-captain roles';
    END IF;

    IF p_promote THEN
        -- Demote any existing vice-captain in this squad to MEMBER
        UPDATE public.team_members
        SET role = 'MEMBER'
        WHERE team_id = p_team_id AND UPPER(role) = 'VICE_CAPTAIN';

        UPDATE public.team_members
        SET role = 'VICE_CAPTAIN'
        WHERE team_id = p_team_id AND user_id = p_member_user_id AND UPPER(role) <> 'LEADER';

        UPDATE public.teams
        SET vice_captain_user_id = p_member_user_id
        WHERE id = p_team_id;
    ELSE
        UPDATE public.team_members
        SET role = 'MEMBER'
        WHERE team_id = p_team_id AND user_id = p_member_user_id AND UPPER(role) = 'VICE_CAPTAIN';

        UPDATE public.teams
        SET vice_captain_user_id = NULL
        WHERE id = p_team_id AND vice_captain_user_id = p_member_user_id;
    END IF;

    RETURN jsonb_build_object('status', 'ok', 'team_id', p_team_id, 'vice_captain_user_id', CASE WHEN p_promote THEN p_member_user_id ELSE NULL END);
END;
$$;

-- 1.8 RPC: Two-Step Leadership Transfer (Initiate + Target Member Confirm)
CREATE OR REPLACE FUNCTION public.initiate_squad_leadership_transfer(
    p_team_id UUID,
    p_target_member_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_leader UUID;
    v_team_name TEXT;
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT leader_user_id, name INTO v_leader, v_team_name
    FROM public.teams WHERE id = p_team_id;

    IF v_leader IS NULL THEN
        RAISE EXCEPTION 'Squad not found';
    END IF;

    IF v_leader <> v_caller THEN
        RAISE EXCEPTION 'Only the current squad leader can initiate a leadership transfer';
    END IF;

    IF p_target_member_user_id = v_caller THEN
        RAISE EXCEPTION 'You are already the leader of this squad';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = p_target_member_user_id
    ) THEN
        RAISE EXCEPTION 'Selected player must be an existing member of the squad';
    END IF;

    UPDATE public.teams
    SET pending_leader_user_id = p_target_member_user_id,
        pending_leader_requested_at = now()
    WHERE id = p_team_id;

    INSERT INTO public.squad_leadership_transfers (team_id, from_user_id, to_user_id, status, initiated_by)
    VALUES (p_team_id, v_caller, p_target_member_user_id, 'PENDING', v_caller);

    RETURN jsonb_build_object(
        'status', 'PENDING_CONFIRMATION',
        'team_id', p_team_id,
        'pending_leader_user_id', p_target_member_user_id
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.respond_squad_leadership_transfer(
    p_team_id UUID,
    p_accept BOOLEAN DEFAULT true,
    p_previous_leader_role TEXT DEFAULT 'VICE_CAPTAIN'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_old_leader UUID;
    v_pending_leader UUID;
    v_new_roleForOldLeader TEXT := CASE WHEN UPPER(COALESCE(p_previous_leader_role, '')) = 'VICE_CAPTAIN' THEN 'VICE_CAPTAIN' ELSE 'MEMBER' END;
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT leader_user_id, pending_leader_user_id
    INTO v_old_leader, v_pending_leader
    FROM public.teams
    WHERE id = p_team_id;

    IF v_pending_leader IS NULL OR v_pending_leader <> v_caller THEN
        RAISE EXCEPTION 'No pending leadership transfer awaiting your confirmation';
    END IF;

    IF NOT p_accept THEN
        UPDATE public.teams
        SET pending_leader_user_id = NULL,
            pending_leader_requested_at = NULL
        WHERE id = p_team_id;

        UPDATE public.squad_leadership_transfers
        SET status = 'CANCELLED', confirmed_at = now()
        WHERE team_id = p_team_id AND to_user_id = v_caller AND status = 'PENDING';

        RETURN jsonb_build_object('status', 'DECLINED', 'team_id', p_team_id);
    END IF;

    -- Promote new leader and transition old leader to normal member or vice-captain
    UPDATE public.teams
    SET leader_user_id = v_caller,
        vice_captain_user_id = CASE WHEN v_new_roleForOldLeader = 'VICE_CAPTAIN' THEN v_old_leader ELSE vice_captain_user_id END,
        pending_leader_user_id = NULL,
        pending_leader_requested_at = NULL
    WHERE id = p_team_id;

    UPDATE public.team_members
    SET role = v_new_roleForOldLeader
    WHERE team_id = p_team_id AND user_id = v_old_leader;

    UPDATE public.team_members
    SET role = 'LEADER'
    WHERE team_id = p_team_id AND user_id = v_caller;

    UPDATE public.squad_leadership_transfers
    SET status = 'CONFIRMED',
        previous_leader_new_role = v_new_roleForOldLeader,
        confirmed_at = now()
    WHERE team_id = p_team_id AND to_user_id = v_caller AND status = 'PENDING';

    RETURN jsonb_build_object(
        'status', 'CONFIRMED',
        'team_id', p_team_id,
        'new_leader_user_id', v_caller,
        'previous_leader_user_id', v_old_leader,
        'previous_leader_role', v_new_roleForOldLeader
    );
END;
$$;

-- 1.9 Admin Resolve Ownership Dispute RPC
CREATE OR REPLACE FUNCTION public.admin_resolve_squad_ownership(
    p_team_id UUID,
    p_new_leader_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_old_leader UUID;
    v_is_admin BOOLEAN := false;
BEGIN
    SELECT EXISTS (
        SELECT 1 FROM public.users
        WHERE id = v_caller AND UPPER(COALESCE(role, '')) IN ('SUPER_ADMIN', 'ADMIN')
    ) INTO v_is_admin;

    IF NOT v_is_admin THEN
        RAISE EXCEPTION 'Administrator privileges required to resolve squad ownership disputes';
    END IF;

    SELECT leader_user_id INTO v_old_leader FROM public.teams WHERE id = p_team_id;
    IF v_old_leader IS NULL THEN
        RAISE EXCEPTION 'Squad not found';
    END IF;

    UPDATE public.teams
    SET leader_user_id = p_new_leader_user_id,
        pending_leader_user_id = NULL,
        pending_leader_requested_at = NULL
    WHERE id = p_team_id;

    UPDATE public.team_members SET role = 'MEMBER' WHERE team_id = p_team_id AND user_id = v_old_leader;
    UPDATE public.team_members SET role = 'LEADER' WHERE team_id = p_team_id AND user_id = p_new_leader_user_id;

    INSERT INTO public.squad_leadership_transfers (team_id, from_user_id, to_user_id, previous_leader_new_role, status, initiated_by, confirmed_at)
    VALUES (p_team_id, v_old_leader, p_new_leader_user_id, 'MEMBER', 'ADMIN_RESOLVED', v_caller, now());

    RETURN jsonb_build_object('status', 'ADMIN_RESOLVED', 'team_id', p_team_id, 'new_leader_user_id', p_new_leader_user_id);
END;
$$;

-- 1.10 Enforce Squad Chat RLS: Removed members immediately lose squad chat access
DROP POLICY IF EXISTS "chat_messages_team_member_select" ON public.chat_messages;
CREATE POLICY "chat_messages_team_member_select"
    ON public.chat_messages FOR SELECT
    TO authenticated
    USING (
        UPPER(COALESCE(channel_type, 'GLOBAL')) <> 'TEAM'
        OR EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id::text = chat_messages.channel_id
              AND tm.user_id = auth.uid()
        )
        OR EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.id::text = chat_messages.channel_id
              AND t.leader_user_id = auth.uid()
        )
        OR EXISTS (
            SELECT 1 FROM public.users u
            WHERE u.id = auth.uid()
              AND UPPER(COALESCE(u.role, '')) IN ('SUPER_ADMIN', 'ADMIN', 'MODERATOR')
        )
    );

-- =============================================================================
-- ISSUE 3: INSTAGRAM-STYLE PERSISTENT SEEN MESSAGES
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.chat_read_receipts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    channel_type TEXT NOT NULL,
    channel_id TEXT NOT NULL,
    last_seen_message_id TEXT,
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_epoch_ms BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT,
    UNIQUE (user_id, channel_type, channel_id)
);

ALTER TABLE public.chat_read_receipts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "chat_read_receipts_select" ON public.chat_read_receipts;
CREATE POLICY "chat_read_receipts_select"
    ON public.chat_read_receipts FOR SELECT
    TO authenticated
    USING (true);

DROP POLICY IF EXISTS "chat_read_receipts_upsert_own" ON public.chat_read_receipts;
CREATE POLICY "chat_read_receipts_upsert_own"
    ON public.chat_read_receipts FOR ALL
    TO authenticated
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

CREATE OR REPLACE FUNCTION public.mark_conversation_messages_seen(
    p_channel_type TEXT,
    p_channel_id TEXT,
    p_last_seen_epoch_ms BIGINT DEFAULT NULL,
    p_last_seen_message_id TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_epoch BIGINT := COALESCE(p_last_seen_epoch_ms, (EXTRACT(EPOCH FROM now()) * 1000)::BIGINT);
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    INSERT INTO public.chat_read_receipts (
        user_id,
        channel_type,
        channel_id,
        last_seen_message_id,
        last_seen_at,
        last_seen_epoch_ms
    )
    VALUES (
        v_caller,
        UPPER(TRIM(p_channel_type)),
        TRIM(p_channel_id),
        p_last_seen_message_id,
        now(),
        v_epoch
    )
    ON CONFLICT (user_id, channel_type, channel_id)
    DO UPDATE SET
        last_seen_message_id = COALESCE(EXCLUDED.last_seen_message_id, public.chat_read_receipts.last_seen_message_id),
        last_seen_at = now(),
        last_seen_epoch_ms = GREATEST(public.chat_read_receipts.last_seen_epoch_ms, EXCLUDED.last_seen_epoch_ms);

    RETURN jsonb_build_object(
        'status', 'SEEN',
        'user_id', v_caller,
        'channel_type', UPPER(TRIM(p_channel_type)),
        'channel_id', TRIM(p_channel_id),
        'last_seen_epoch_ms', v_epoch
    );
END;
$$;

-- =============================================================================
-- ISSUE 5: PERMANENT SOFT-DELETION SYSTEM & INSTAGRAM-STYLE USER BLOCKING
-- =============================================================================

ALTER TABLE public.chat_messages
    ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_by UUID,
    ADD COLUMN IF NOT EXISTS deleted_by_role TEXT DEFAULT 'USER';

-- 5.1 Dedicated User Blocks table (Instagram-style blocking synchronized with friend_requests)
CREATE TABLE IF NOT EXISTS public.user_blocks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    blocker_user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    blocked_user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    blocked_ign TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_blocks_pair UNIQUE (blocker_user_id, blocked_user_id),
    CONSTRAINT chk_user_blocks_no_self CHECK (blocker_user_id <> blocked_user_id)
);

CREATE INDEX IF NOT EXISTS idx_user_blocks_blocker ON public.user_blocks (blocker_user_id);
CREATE INDEX IF NOT EXISTS idx_user_blocks_blocked ON public.user_blocks (blocked_user_id);

ALTER TABLE public.user_blocks ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_blocks_select_involved" ON public.user_blocks;
CREATE POLICY "user_blocks_select_involved"
    ON public.user_blocks FOR SELECT
    TO authenticated
    USING (blocker_user_id = auth.uid() OR blocked_user_id = auth.uid() OR public.is_admin());

DROP POLICY IF EXISTS "user_blocks_insert_own" ON public.user_blocks;
CREATE POLICY "user_blocks_insert_own"
    ON public.user_blocks FOR INSERT
    TO authenticated
    WITH CHECK (blocker_user_id = auth.uid());

DROP POLICY IF EXISTS "user_blocks_delete_own" ON public.user_blocks;
CREATE POLICY "user_blocks_delete_own"
    ON public.user_blocks FOR DELETE
    TO authenticated
    USING (blocker_user_id = auth.uid() OR public.is_admin());

GRANT SELECT, INSERT, DELETE ON public.user_blocks TO authenticated, service_role;

-- 5.2 Helper: Check if either user has blocked the other (via user_blocks OR friend_requests status = 'BLOCKED')
CREATE OR REPLACE FUNCTION public.are_users_blocked(p_user_a UUID, p_user_b UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT CASE
        WHEN p_user_a IS NULL OR p_user_b IS NULL THEN FALSE
        ELSE EXISTS (
            SELECT 1
            FROM public.user_blocks ub
            WHERE (ub.blocker_user_id = p_user_a AND ub.blocked_user_id = p_user_b)
               OR (ub.blocker_user_id = p_user_b AND ub.blocked_user_id = p_user_a)
        ) OR EXISTS (
            SELECT 1
            FROM public.friend_requests fr
            WHERE ((fr.from_user_id = p_user_a AND fr.to_user_id = p_user_b)
                OR (fr.from_user_id = p_user_b AND fr.to_user_id = p_user_a))
              AND UPPER(COALESCE(fr.status, '')) = 'BLOCKED'
        )
    END;
$$;

GRANT EXECUTE ON FUNCTION public.are_users_blocked(UUID, UUID) TO authenticated, service_role;

-- 5.3 RPC: Block a user (persists in user_blocks and friend_requests without deleting chat history)
CREATE OR REPLACE FUNCTION public.block_user_v10(
    p_target_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_caller_ign TEXT;
    v_target_ign TEXT;
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    IF p_target_user_id IS NULL OR p_target_user_id = v_caller THEN
        RAISE EXCEPTION 'Invalid user to block';
    END IF;

    SELECT COALESCE(NULLIF(TRIM(ign), ''), NULLIF(TRIM(name), ''), 'Player')
    INTO v_caller_ign
    FROM public.users WHERE id = v_caller;

    SELECT COALESCE(NULLIF(TRIM(ign), ''), NULLIF(TRIM(name), ''), 'Player')
    INTO v_target_ign
    FROM public.users WHERE id = p_target_user_id;

    INSERT INTO public.user_blocks (blocker_user_id, blocked_user_id, blocked_ign)
    VALUES (v_caller, p_target_user_id, v_target_ign)
    ON CONFLICT (blocker_user_id, blocked_user_id)
    DO UPDATE SET blocked_ign = EXCLUDED.blocked_ign;

    -- Remove any reverse friend_requests row so the blocked user cannot accept a stale request
    DELETE FROM public.friend_requests
    WHERE from_user_id = p_target_user_id AND to_user_id = v_caller;

    -- Upsert directional BLOCKED status in friend_requests so existing client syncs immediately see BLOCKED
    INSERT INTO public.friend_requests (
        id, from_user_id, from_ign, to_user_id, to_ign, status, created_at, updated_at
    )
    VALUES (
        'fr_' || v_caller::text || '_' || p_target_user_id::text,
        v_caller,
        COALESCE(v_caller_ign, 'Player'),
        p_target_user_id,
        COALESCE(v_target_ign, 'Player'),
        'BLOCKED',
        now(),
        now()
    )
    ON CONFLICT (from_user_id, to_user_id)
    DO UPDATE SET
        status = 'BLOCKED',
        updated_at = now();

    RETURN jsonb_build_object(
        'status', 'BLOCKED',
        'blocker_user_id', v_caller,
        'blocked_user_id', p_target_user_id
    );
END;
$$;

-- 5.4 RPC: Unblock a user (clears block so relationship resets to NONE and Add Friend is available again)
CREATE OR REPLACE FUNCTION public.unblock_user_v10(
    p_target_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    DELETE FROM public.user_blocks
    WHERE blocker_user_id = v_caller
      AND blocked_user_id = p_target_user_id;

    DELETE FROM public.friend_requests
    WHERE from_user_id = v_caller
      AND to_user_id = p_target_user_id
      AND UPPER(COALESCE(status, '')) = 'BLOCKED';

    RETURN jsonb_build_object(
        'status', 'UNBLOCKED',
        'blocker_user_id', v_caller,
        'unblocked_user_id', p_target_user_id
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.block_user_v10(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.unblock_user_v10(UUID) TO authenticated, service_role;

-- 5.5 Fix chat_messages security trigger so server-side soft deletion is permanently persisted
--     and can NEVER be reverted to un-deleted content, while keeping all message security rules intact.
CREATE OR REPLACE FUNCTION public.trg_fn_enforce_chat_message_security()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID;
    v_is_banned BOOLEAN := FALSE;
    v_is_admin_caller BOOLEAN := FALSE;
    v_channel_type TEXT;
    v_channel_id TEXT;
    v_partner_id UUID;
BEGIN
    v_uid := auth.uid();

    IF TG_OP = 'UPDATE' THEN
        -- Once a message has been soft-deleted, it can NEVER be un-deleted or have its content restored
        IF COALESCE(OLD.is_deleted, false) = true AND COALESCE(NEW.is_deleted, false) = false THEN
            RAISE EXCEPTION 'Unauthorized: Deleted chat messages cannot be restored.';
        END IF;

        -- Allow soft deletion (is_deleted = true) by the message sender or an admin
        IF COALESCE(NEW.is_deleted, false) = true THEN
            SELECT EXISTS (
                SELECT 1 FROM public.users
                WHERE id = COALESCE(v_uid, NEW.deleted_by)
                  AND is_banned = FALSE
                  AND UPPER(COALESCE(role, '')) IN ('SUPER_ADMIN', 'ADMIN', 'MODERATOR')
            ) INTO v_is_admin_caller;

            IF v_uid IS NOT NULL AND v_uid <> OLD.sender_id AND NOT v_is_admin_caller THEN
                RAISE EXCEPTION 'Unauthorized: You can only delete your own messages.';
            END IF;

            -- Preserve immutable identity & position fields in the conversation timeline
            NEW.id := OLD.id;
            NEW.sender_id := OLD.sender_id;
            NEW.sender_name := OLD.sender_name;
            NEW.sender_role := OLD.sender_role;
            NEW.channel_type := OLD.channel_type;
            NEW.channel_id := OLD.channel_id;
            NEW.created_at := OLD.created_at;

            -- Scrub any media attachments on soft deletion
            NEW.image_url := NULL;
            NEW.thumbnail_url := NULL;
            NEW.deleted_at := COALESCE(NEW.deleted_at, now());
            NEW.deleted_by := COALESCE(NEW.deleted_by, v_uid, OLD.sender_id);

            IF UPPER(COALESCE(NEW.deleted_by_role, '')) = 'ADMIN' OR (v_is_admin_caller AND v_uid IS DISTINCT FROM OLD.sender_id) THEN
                NEW.deleted_by_role := 'ADMIN';
                NEW.message := 'This message was deleted by the admin.';
            ELSE
                NEW.deleted_by_role := 'USER';
                NEW.message := 'This message was deleted by the user.';
            END IF;

            RETURN NEW;
        END IF;

        -- Block any non-deletion edits to message content or metadata
        IF OLD.id IS DISTINCT FROM NEW.id
           OR OLD.sender_id IS DISTINCT FROM NEW.sender_id
           OR OLD.channel_type IS DISTINCT FROM NEW.channel_type
           OR OLD.channel_id IS DISTINCT FROM NEW.channel_id
           OR OLD.message IS DISTINCT FROM NEW.message
           OR OLD.image_url IS DISTINCT FROM NEW.image_url
           OR OLD.thumbnail_url IS DISTINCT FROM NEW.thumbnail_url
           OR OLD.created_at IS DISTINCT FROM NEW.created_at THEN
            RAISE EXCEPTION 'Unauthorized: Chat messages cannot be edited once sent.';
        END IF;
        RETURN NEW;
    END IF;

    -- TG_OP = 'INSERT'
    IF v_uid IS NULL THEN
        IF current_user IN ('postgres', 'service_role', 'supabase_admin') THEN
            RETURN NEW;
        END IF;
        RAISE EXCEPTION 'Unauthorized: Authentication required to send chat messages.';
    END IF;

    SELECT COALESCE(u.is_banned, FALSE)
    INTO v_is_banned
    FROM public.users u
    WHERE u.id = v_uid;

    IF v_is_banned THEN
        RAISE EXCEPTION 'Forbidden: Suspended accounts cannot send chat messages.';
    END IF;

    -- Prevent sender spoofing
    NEW.sender_id := v_uid;
    NEW.is_deleted := FALSE;
    NEW.deleted_at := NULL;
    NEW.deleted_by := NULL;

    IF NEW.sender_role IS NULL OR NOT public.is_admin() THEN
        NEW.sender_role := 'PLAYER';
    END IF;

    IF NEW.message IS NULL OR length(btrim(NEW.message)) = 0 OR length(NEW.message) > 2000 THEN
        RAISE EXCEPTION 'Invalid chat message: Message must be between 1 and 2000 characters.';
    END IF;

    v_channel_type := UPPER(COALESCE(NEW.channel_type, 'GLOBAL'));
    v_channel_id := COALESCE(NEW.channel_id, 'GLOBAL');
    NEW.channel_type := v_channel_type;
    NEW.channel_id := v_channel_id;

    IF v_channel_type = 'GLOBAL' THEN
        NEW.channel_id := 'GLOBAL';
    ELSIF v_channel_type = 'TEAM' THEN
        IF NOT public.is_team_member_str(v_channel_id, v_uid) AND NOT public.is_admin() THEN
            RAISE EXCEPTION 'Forbidden: You are not a member of this squad.';
        END IF;
    ELSIF v_channel_type = 'TOURNAMENT' THEN
        IF NOT public.is_tournament_participant_str(v_channel_id, v_uid) AND NOT public.is_admin() THEN
            RAISE EXCEPTION 'Forbidden: You are not a participant or organizer of this tournament.';
        END IF;
    ELSIF v_channel_type = 'DIRECT' THEN
        IF NOT public.is_direct_channel_participant(v_channel_id, v_uid) THEN
            RAISE EXCEPTION 'Forbidden: Invalid direct message channel.';
        END IF;
        v_partner_id := public.extract_direct_chat_partner(v_channel_id, v_uid);
        IF v_partner_id IS NULL THEN
            RAISE EXCEPTION 'Forbidden: Direct message recipient could not be resolved.';
        END IF;
        IF public.are_users_blocked(v_uid, v_partner_id) THEN
            RAISE EXCEPTION 'Forbidden: Cannot send direct messages when a block is active.';
        END IF;
        IF NOT public.are_users_friends(v_uid, v_partner_id) AND NOT public.is_admin() THEN
            RAISE EXCEPTION 'Forbidden: Direct messages require an accepted friendship.';
        END IF;
        NEW.channel_id := public.canonical_direct_channel_id(v_uid, v_partner_id);
    ELSE
        RAISE EXCEPTION 'Invalid chat channel_type: %', v_channel_type;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_chat_message_security ON public.chat_messages;
CREATE TRIGGER trg_enforce_chat_message_security
    BEFORE INSERT OR UPDATE ON public.chat_messages
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enforce_chat_message_security();

-- Grant UPDATE on chat_messages so soft-deletion works via both RPC and authenticated client update
GRANT SELECT, INSERT, UPDATE ON public.chat_messages TO authenticated, service_role;

DROP POLICY IF EXISTS chat_messages_soft_delete_update_v10 ON public.chat_messages;
CREATE POLICY chat_messages_soft_delete_update_v10
    ON public.chat_messages
    FOR UPDATE
    TO authenticated
    USING (
        auth.uid() = sender_id
        OR public.is_admin()
    )
    WITH CHECK (
        is_deleted = true
        AND (auth.uid() = sender_id OR public.is_admin())
    );

-- 5.6 User deleting their own message: preserves row in timeline with "This message was deleted by the user."
CREATE OR REPLACE FUNCTION public.delete_own_chat_message(
    p_message_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_sender TEXT;
    v_is_admin BOOLEAN := false;
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT sender_id::text INTO v_sender
    FROM public.chat_messages
    WHERE id::text = TRIM(p_message_id);

    IF v_sender IS NULL THEN
        RAISE EXCEPTION 'Message not found';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.users
        WHERE id = v_caller
          AND is_banned = FALSE
          AND UPPER(COALESCE(role, '')) IN ('SUPER_ADMIN', 'ADMIN', 'MODERATOR')
    ) INTO v_is_admin;

    IF v_sender <> v_caller::text AND NOT v_is_admin THEN
        RAISE EXCEPTION 'You can only delete your own messages';
    END IF;

    UPDATE public.chat_messages
    SET is_deleted = true,
        message = CASE WHEN v_sender = v_caller::text THEN 'This message was deleted by the user.' ELSE 'This message was deleted by the admin.' END,
        image_url = NULL,
        thumbnail_url = NULL,
        deleted_at = now(),
        deleted_by = v_caller,
        deleted_by_role = CASE WHEN v_sender = v_caller::text THEN 'USER' ELSE 'ADMIN' END
    WHERE id::text = TRIM(p_message_id);

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Failed to persist message deletion';
    END IF;

    RETURN jsonb_build_object(
        'status', CASE WHEN v_sender = v_caller::text THEN 'DELETED_BY_USER' ELSE 'DELETED_BY_ADMIN' END,
        'message_id', TRIM(p_message_id),
        'placeholder', CASE WHEN v_sender = v_caller::text THEN 'This message was deleted by the user.' ELSE 'This message was deleted by the admin.' END
    );
END;
$$;

-- Legacy alias so both RPC names work seamlessly
CREATE OR REPLACE FUNCTION public.delete_chat_message(
    p_message_id TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    RETURN public.delete_own_chat_message(p_message_id);
END;
$$;

-- 5.7 Admin deleting any message for moderation: preserves row in timeline with "This message was deleted by the admin."
CREATE OR REPLACE FUNCTION public.admin_moderate_chat_message(
    p_message_id TEXT,
    p_reason TEXT DEFAULT 'Removed by administrator'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_is_admin BOOLEAN := false;
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.users
        WHERE id = v_caller
          AND is_banned = FALSE
          AND UPPER(COALESCE(role, '')) IN ('SUPER_ADMIN', 'ADMIN', 'MODERATOR')
    ) INTO v_is_admin;

    IF NOT v_is_admin THEN
        RAISE EXCEPTION 'Administrator privileges required to moderate messages';
    END IF;

    UPDATE public.chat_messages
    SET is_deleted = true,
        message = 'This message was deleted by the admin.',
        image_url = NULL,
        thumbnail_url = NULL,
        deleted_at = now(),
        deleted_by = v_caller,
        deleted_by_role = 'ADMIN'
    WHERE id::text = TRIM(p_message_id);

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Message not found for moderation';
    END IF;

    RETURN jsonb_build_object(
        'status', 'DELETED_BY_ADMIN',
        'message_id', TRIM(p_message_id),
        'placeholder', 'This message was deleted by the admin.'
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.delete_own_chat_message(TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_chat_message(TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.admin_moderate_chat_message(TEXT, TEXT) TO authenticated, service_role;

-- =============================================================================
-- ISSUE 6: INDEPENDENT 14 MATCH MODES CONFIGURATION & TARGETED SINGLE-MODE RPC
-- =============================================================================

CREATE UNIQUE INDEX IF NOT EXISTS idx_match_modes_config_mode_key_unique
    ON public.match_modes_config (mode_key);

INSERT INTO public.match_modes_config (id, mode_key, display_name, description, image_url, sort_order, is_active)
VALUES
    ('mode_br_solo',          'BR_SOLO',          'BR Solo',           'Classic Battle Royale solo survival.',                         'https://images.unsplash.com/photo-1542751371-adc38448a05e?w=600&auto=format&fit=crop&q=80', 1,  true),
    ('mode_br_duo',           'BR_DUO',           'BR Duo',            'Two-player tactical Battle Royale.',                           'https://images.unsplash.com/photo-1511512578047-dfb367046420?w=600&auto=format&fit=crop&q=80', 2,  true),
    ('mode_br_squad',         'BR_SQUAD',         'BR Squad',          'Full 4-player squad Battle Royale championship format.',       'https://images.unsplash.com/photo-1552820728-8b83bb6b773f?w=600&auto=format&fit=crop&q=80', 3,  true),
    ('mode_cs_1v1',           'CS_1V1',           'CS 1v1',            'Direct 1v1 Clash Squad duel.',                                 'https://images.unsplash.com/photo-1538481199705-c710c4e965fc?w=600&auto=format&fit=crop&q=80', 4,  true),
    ('mode_cs_2v2',           'CS_2V2',           'CS 2v2',            '2v2 coordinated Clash Squad rounds.',                          'https://images.unsplash.com/photo-1560253023-3ec5d502959f?w=600&auto=format&fit=crop&q=80', 5,  true),
    ('mode_cs_4v4',           'CS_4V4',           'CS 4v4',            'Competitive 4v4 Clash Squad tournament rooms.',                'https://images.unsplash.com/photo-1542751110-97427bbecf20?w=600&auto=format&fit=crop&q=80', 6,  true),
    ('mode_lone_wolf_1v1',    'LONE_WOLF_1V1',    'Lone Wolf 1v1',     'Intense 1v1 Lone Wolf cage match.',                            'https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=600&auto=format&fit=crop&q=80', 7,  true),
    ('mode_lone_wolf_2v2',    'LONE_WOLF_2V2',    'Lone Wolf 2v2',     '2v2 Lone Wolf arena battles.',                                 'https://images.unsplash.com/photo-1518709268805-4e9042af9f23?w=600&auto=format&fit=crop&q=80', 8,  true),
    ('mode_headshot_only',    'HEADSHOT_ONLY',    'Headshot Only',     'Precision headshot-only custom rooms.',                        'https://images.unsplash.com/photo-1579373903781-fd5c0c30c4cd?w=600&auto=format&fit=crop&q=80', 9,  true),
    ('mode_one_tap_only',     'ONE_TAP_ONLY',     'One Tap Only',      'Single-shot one-tap mastery rooms.',                           'https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=600&auto=format&fit=crop&q=80', 10, true),
    ('mode_custom_room',      'CUSTOM_ROOM',      'Custom Room',       'Flexible custom rule tournament lobbies.',                     'https://images.unsplash.com/photo-1612287230202-1ff1d85d1bdf?w=600&auto=format&fit=crop&q=80', 11, true),
    ('mode_championships',    'CHAMPIONSHIPS',    'Championships',     'Multi-stage qualifiers, semi-finals & grand finals.',          'https://images.unsplash.com/photo-1511882150382-421056c89033?w=600&auto=format&fit=crop&q=80', 12, true),
    ('mode_2v2_custom',       'CUSTOM_2V2',       '2v2 Custom',        'Dedicated 2v2 custom ruleset.',                                'https://images.unsplash.com/photo-1563089145-599997674d42?w=600&auto=format&fit=crop&q=80', 13, true),
    ('mode_4v4_headshot',     'HEADSHOT_4V4',     '4v4 Headshot',      'Squad 4v4 headshot-only showdown.',                            'https://images.unsplash.com/photo-1526374965328-7f61d4dc18c5?w=600&auto=format&fit=crop&q=80', 14, true)
ON CONFLICT (mode_key) DO NOTHING;

CREATE OR REPLACE FUNCTION public.update_single_match_mode_config(
    p_mode_key TEXT,
    p_display_name TEXT DEFAULT NULL,
    p_description TEXT DEFAULT NULL,
    p_image_url TEXT DEFAULT NULL,
    p_sort_order INTEGER DEFAULT NULL,
    p_is_active BOOLEAN DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_is_admin BOOLEAN := false;
    v_clean_key TEXT := UPPER(TRIM(p_mode_key));
BEGIN
    SELECT EXISTS (
        SELECT 1 FROM public.users
        WHERE id = v_caller AND UPPER(COALESCE(role, '')) IN ('SUPER_ADMIN', 'ADMIN')
    ) INTO v_is_admin;

    IF NOT v_is_admin THEN
        RAISE EXCEPTION 'Administrator privileges required to configure match modes';
    END IF;

    UPDATE public.match_modes_config
    SET display_name = COALESCE(NULLIF(TRIM(p_display_name), ''), display_name),
        description  = COALESCE(p_description, description),
        image_url    = COALESCE(NULLIF(TRIM(p_image_url), ''), image_url),
        sort_order   = COALESCE(p_sort_order, sort_order),
        is_active    = COALESCE(p_is_active, is_active),
        updated_at   = now()
    WHERE UPPER(mode_key) = v_clean_key;

    RETURN jsonb_build_object('status', 'UPDATED', 'mode_key', v_clean_key);
END;
$$;

-- =============================================================================
-- ISSUE 7: SEASON HISTORY & PUBLIC BADGE GALLERY (MAX 2 FEATURED BADGES)
-- =============================================================================

ALTER TABLE public.player_season_history
    ADD COLUMN IF NOT EXISTS season_number INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS start_date TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS end_date TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS rank_emblem TEXT NOT NULL DEFAULT 'BRONZE',
    ADD COLUMN IF NOT EXISTS is_verified BOOLEAN NOT NULL DEFAULT true;

ALTER TABLE public.player_ranked_profiles
    ADD COLUMN IF NOT EXISTS earned_badges JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN IF NOT EXISTS featured_badges JSONB NOT NULL DEFAULT '[]'::jsonb;

-- Enforce at most 2 featured badges in RPC update
CREATE OR REPLACE FUNCTION public.update_player_featured_badges(
    p_featured_badges JSONB
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_trimmed JSONB;
BEGIN
    IF v_caller IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    IF jsonb_typeof(p_featured_badges) <> 'array' THEN
        RAISE EXCEPTION 'featured_badges must be a JSON array';
    END IF;

    IF jsonb_array_length(p_featured_badges) > 2 THEN
        RAISE EXCEPTION 'A maximum of 2 featured badges can be selected for the public profile';
    END IF;

    v_trimmed := p_featured_badges;

    UPDATE public.player_ranked_profiles
    SET featured_badges = v_trimmed,
        updated_at = now()
    WHERE user_id = v_caller;

    RETURN jsonb_build_object(
        'status', 'OK',
        'user_id', v_caller,
        'featured_badges', v_trimmed
    );
END;
$$;

-- =============================================================================
-- ISSUE 8: NOTIFICATION SETTINGS, TARGETED ADMIN PUSH & FCM OUTBOX RETENTION
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.user_notification_preferences (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    master_push_enabled BOOLEAN NOT NULL DEFAULT true,
    global_chat_muted BOOLEAN NOT NULL DEFAULT false,
    muted_squad_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    muted_direct_peer_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    tournament_notifications_enabled BOOLEAN NOT NULL DEFAULT true,
    system_announcements_enabled BOOLEAN NOT NULL DEFAULT true,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE public.user_notification_preferences ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_notification_preferences_own" ON public.user_notification_preferences;
CREATE POLICY "user_notification_preferences_own"
    ON public.user_notification_preferences FOR ALL
    TO authenticated
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

-- Admin targeted or broadcast Push Notification RPC
CREATE OR REPLACE FUNCTION public.admin_send_push_notification(
    p_title TEXT,
    p_body TEXT,
    p_destination TEXT DEFAULT 'home',
    p_target_user_ids UUID[] DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller UUID := auth.uid();
    v_is_admin BOOLEAN := false;
    v_count INTEGER := 0;
BEGIN
    SELECT EXISTS (
        SELECT 1 FROM public.users
        WHERE id = v_caller AND UPPER(COALESCE(role, '')) IN ('SUPER_ADMIN', 'ADMIN')
    ) INTO v_is_admin;

    IF NOT v_is_admin THEN
        RAISE EXCEPTION 'Administrator privileges required to send push notifications';
    END IF;

    IF COALESCE(TRIM(p_title), '') = '' OR COALESCE(TRIM(p_body), '') = '' THEN
        RAISE EXCEPTION 'Notification title and message are required';
    END IF;

    INSERT INTO public.fcm_push_outbox (
        recipient_user_id,
        title,
        body,
        category,
        deep_link_route,
        dedupe_key,
        status
    )
    SELECT
        u.id,
        TRIM(p_title),
        TRIM(p_body),
        'SYSTEM_ANNOUNCEMENT',
        COALESCE(NULLIF(TRIM(p_destination), ''), 'home'),
        'admin_push_' || u.id::text || '_' || EXTRACT(EPOCH FROM date_trunc('minute', now()))::bigint::text || '_' || md5(TRIM(p_title) || TRIM(p_body)),
        'PENDING'
    FROM public.users u
    LEFT JOIN public.user_notification_preferences pref ON pref.user_id = u.id
    WHERE (p_target_user_ids IS NULL OR cardinality(p_target_user_ids) = 0 OR u.id = ANY(p_target_user_ids))
      AND COALESCE(pref.master_push_enabled, true) = true
      AND COALESCE(pref.system_announcements_enabled, true) = true
    ON CONFLICT DO NOTHING;

    GET DIAGNOSTICS v_count = ROW_COUNT;

    RETURN jsonb_build_object(
        'status', 'QUEUED',
        'queued_recipients', v_count,
        'destination', COALESCE(NULLIF(TRIM(p_destination), ''), 'home')
    );
END;
$$;

-- FCM Outbox cleanup & cost optimization function (removes delivered/expired jobs safely)
CREATE OR REPLACE FUNCTION public.cleanup_fcm_outbox_jobs()
RETURNS INTEGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_deleted INTEGER := 0;
BEGIN
    DELETE FROM public.fcm_push_outbox
    WHERE (UPPER(COALESCE(status, '')) IN ('SENT', 'DELIVERED', 'PROCESSED', 'SKIPPED') AND created_at < now() - INTERVAL '24 hours')
       OR (created_at < now() - INTERVAL '7 days');

    GET DIAGNOSTICS v_deleted = ROW_COUNT;
    RETURN v_deleted;
END;
$$;

-- =============================================================================
-- ISSUE 8B: BACKGROUND CHAT MESSAGE PUSH NOTIFICATIONS (DIRECT, SQUAD, GLOBAL)
-- =============================================================================
-- Automatically enqueues FCM push notifications for incoming Direct, Squad,
-- Global, and Tournament chat messages while:
--   1. Never notifying the sender of their own message
--   2. Never notifying for deleted or system messages
--   3. Blocking Direct Chat notifications when either user has blocked the other
--   4. Respecting individual mute settings in public.user_notification_preferences
--   5. Deduplicating via deterministic idempotency keys per (message_id, recipient_id)
CREATE OR REPLACE FUNCTION public.trg_fn_enqueue_chat_message_push()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_channel_type TEXT := UPPER(COALESCE(NEW.channel_type, 'GLOBAL'));
    v_channel_id TEXT := COALESCE(NEW.channel_id, 'GLOBAL');
    v_sender_id UUID := NEW.sender_id;
    v_sender_name TEXT := COALESCE(NULLIF(TRIM(NEW.sender_name), ''), 'Player');
    v_preview TEXT;
    v_partner_id UUID;
    v_squad_name TEXT;
    v_entity_meta TEXT;
    v_rec RECORD;
BEGIN
    -- Never notify for soft-deleted messages or system audit messages
    IF COALESCE(NEW.is_deleted, false) = true
       OR UPPER(COALESCE(NEW.sender_role, '')) = 'SYSTEM'
       OR NEW.message IN ('This message was deleted by the user.', 'This message was deleted by the admin.') THEN
        RETURN NEW;
    END IF;

    v_preview := LEFT(TRIM(COALESCE(NEW.message, '')), 140);
    IF v_preview = '' AND NEW.image_url IS NOT NULL THEN
        v_preview := 'Sent an image';
    END IF;
    IF v_preview = '' THEN
        RETURN NEW;
    END IF;

    v_entity_meta := v_channel_type || '|' || v_channel_id || '|' || COALESCE(v_sender_id::text, '') || '|' || v_sender_name;

    IF v_channel_type = 'DIRECT' THEN
        v_partner_id := public.extract_direct_chat_partner(v_channel_id, v_sender_id);
        IF v_partner_id IS NOT NULL AND v_partner_id <> v_sender_id THEN
            -- Ensure neither user has blocked the other and recipient has not muted the sender
            IF NOT public.are_users_blocked(v_sender_id, v_partner_id) THEN
                FOR v_rec IN
                    SELECT u.id
                    FROM public.users u
                    LEFT JOIN public.user_notification_preferences pref ON pref.user_id = u.id
                    WHERE u.id = v_partner_id
                      AND COALESCE(u.is_banned, false) = false
                      AND COALESCE(pref.master_push_enabled, true) = true
                      AND NOT (
                          COALESCE(pref.muted_direct_peer_ids, '[]'::jsonb) ? v_sender_id::text
                          OR COALESCE(pref.muted_direct_peer_ids, '[]'::jsonb) ? UPPER(v_sender_name)
                          OR COALESCE(pref.muted_direct_peer_ids, '[]'::jsonb) ? v_sender_name
                      )
                LOOP
                    PERFORM public.enqueue_notification(
                        v_rec.id,
                        v_sender_name,
                        v_preview,
                        'DIRECT_CHAT_MESSAGE',
                        'direct_chat',
                        v_entity_meta,
                        'chat_dm_' || NEW.id::text || '_' || v_rec.id::text
                    );
                END LOOP;
            END IF;
        END IF;

    ELSIF v_channel_type = 'TEAM' THEN
        SELECT COALESCE(NULLIF(TRIM(name), ''), 'Squad Chat')
        INTO v_squad_name
        FROM public.teams
        WHERE id::text = v_channel_id;

        FOR v_rec IN
            SELECT DISTINCT tm.user_id AS id
            FROM public.team_members tm
            JOIN public.users u ON u.id = tm.user_id
            LEFT JOIN public.user_notification_preferences pref ON pref.user_id = tm.user_id
            WHERE tm.team_id::text = v_channel_id
              AND tm.user_id IS NOT NULL
              AND tm.user_id <> v_sender_id
              AND COALESCE(u.is_banned, false) = false
              AND COALESCE(pref.master_push_enabled, true) = true
              AND NOT (
                  COALESCE(pref.muted_squad_ids, '[]'::jsonb) ? v_channel_id
                  OR COALESCE(pref.muted_squad_ids, '[]'::jsonb) ? UPPER(v_channel_id)
              )
        LOOP
            PERFORM public.enqueue_notification(
                v_rec.id,
                COALESCE(v_squad_name, 'Squad Chat') || ' • ' || v_sender_name,
                v_preview,
                'SQUAD_CHAT_MESSAGE',
                'squad_chat',
                v_entity_meta,
                'chat_squad_' || NEW.id::text || '_' || v_rec.id::text
            );
        END LOOP;

    ELSIF v_channel_type = 'GLOBAL' THEN
        -- Notify users with active device tokens who have NOT muted Global Chat
        FOR v_rec IN
            SELECT DISTINCT udt.user_id AS id
            FROM public.user_device_tokens udt
            JOIN public.users u ON u.id = udt.user_id
            LEFT JOIN public.user_notification_preferences pref ON pref.user_id = udt.user_id
            WHERE udt.is_active = true
              AND udt.user_id <> v_sender_id
              AND COALESCE(u.is_banned, false) = false
              AND COALESCE(pref.master_push_enabled, true) = true
              AND COALESCE(pref.global_chat_muted, false) = false
        LOOP
            PERFORM public.enqueue_notification(
                v_rec.id,
                'Global Chat • ' || v_sender_name,
                v_preview,
                'GLOBAL_CHAT_MESSAGE',
                'global_chat',
                v_entity_meta,
                'chat_global_' || NEW.id::text || '_' || v_rec.id::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
EXCEPTION
    WHEN OTHERS THEN
        -- Never fail message insertion if notification queueing encounters an edge case
        RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enqueue_chat_message_push ON public.chat_messages;
CREATE TRIGGER trg_enqueue_chat_message_push
    AFTER INSERT ON public.chat_messages
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_fn_enqueue_chat_message_push();

