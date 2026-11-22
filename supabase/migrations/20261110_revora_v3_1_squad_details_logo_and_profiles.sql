-- ============================================================================
-- REVORA V3.1 — SAFE IDEMPOTENT PRODUCTION MIGRATION
-- Squad Details, Squad Profile Image Upload/Removal & Public Player Profiles
-- ============================================================================
-- Rules enforced:
-- 1. Zero destructive operations (NO DROP TABLE, NO TRUNCATE, NO DELETE).
-- 2. Preserves all existing users, squads, memberships, messages, and wallets.
-- 3. Enforces strict Squad Leader / Admin authorization for squad image updates.
-- 4. Exposes only public player profile fields (never email, phone, or wallet).
-- ============================================================================

BEGIN;

-- 1. Ensure public.teams has logo_url and description columns
ALTER TABLE IF EXISTS public.teams
    ADD COLUMN IF NOT EXISTS logo_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS description TEXT NOT NULL DEFAULT '';

-- 2. Ensure public.squad_recruitment_posts has team_logo_url column
ALTER TABLE IF EXISTS public.squad_recruitment_posts
    ADD COLUMN IF NOT EXISTS team_logo_url TEXT NOT NULL DEFAULT '';

-- 3. Ensure Squad Leader or Admin can update their own team row (including logo_url & description)
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public'
          AND tablename = 'teams'
          AND policyname = 'teams_update_leader_or_admin_v31'
    ) THEN
        CREATE POLICY teams_update_leader_or_admin_v31
            ON public.teams
            FOR UPDATE
            TO authenticated
            USING (
                leader_user_id = auth.uid()
                OR EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = auth.uid()
                      AND UPPER(COALESCE(u.role, '')) IN ('ADMIN', 'SUPER_ADMIN')
                )
            )
            WITH CHECK (
                leader_user_id = auth.uid()
                OR EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = auth.uid()
                      AND UPPER(COALESCE(u.role, '')) IN ('ADMIN', 'SUPER_ADMIN')
                )
            );
    END IF;
END $$;

-- 4. Ensure authenticated users can read teams and team_members for Squad Details & Find Your Squad
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public'
          AND tablename = 'teams'
          AND policyname = 'teams_select_authenticated_v31'
    ) THEN
        CREATE POLICY teams_select_authenticated_v31
            ON public.teams
            FOR SELECT
            TO authenticated
            USING (true);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public'
          AND tablename = 'team_members'
          AND policyname = 'team_members_select_authenticated_v31'
    ) THEN
        CREATE POLICY team_members_select_authenticated_v31
            ON public.team_members
            FOR SELECT
            TO authenticated
            USING (true);
    END IF;
END $$;

-- 5. Safe Public Player Profiles View (Never exposes email, mobile_number, or wallet data)
CREATE OR REPLACE VIEW public.public_player_profiles AS
SELECT
    u.id,
    COALESCE(u.username, '') AS username,
    COALESCE(u.full_name, '') AS full_name,
    COALESCE(u.free_fire_ign, '') AS free_fire_ign,
    COALESCE(u.free_fire_uid, '') AS free_fire_uid,
    COALESCE(u.avatar_url, '') AS avatar_url,
    COALESCE(u.preferred_mode, 'BR Squad') AS preferred_mode,
    COALESCE(u.team_name, '') AS team_name,
    COALESCE(u.role, 'PLAYER') AS role,
    COALESCE(u.total_matches, 0) AS total_matches,
    COALESCE(u.total_kills, 0) AS total_kills,
    COALESCE(u.booyah_count, 0) AS booyah_count,
    u.created_at
FROM public.users u;

GRANT SELECT ON public.public_player_profiles TO authenticated;
GRANT SELECT ON public.public_player_profiles TO anon;

-- 6. Authoritative RPC for Squad Leader / Admin to update or remove Squad Profile Image & Description
CREATE OR REPLACE FUNCTION public.update_squad_logo_and_details(
    p_team_id UUID,
    p_logo_url TEXT DEFAULT '',
    p_description TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_is_admin BOOLEAN := false;
    v_team RECORD;
    v_clean_logo TEXT := COALESCE(BTRIM(p_logo_url), '');
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Authentication required.';
    END IF;

    SELECT EXISTS (
        SELECT 1 FROM public.users u
        WHERE u.id = v_caller_id
          AND UPPER(COALESCE(u.role, '')) IN ('ADMIN', 'SUPER_ADMIN')
    ) INTO v_is_admin;

    SELECT * INTO v_team
    FROM public.teams
    WHERE id = p_team_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Squad not found.';
    END IF;

    IF v_team.leader_user_id <> v_caller_id AND NOT v_is_admin THEN
        RAISE EXCEPTION 'Unauthorized: Only the Squad Leader or an Admin can update the squad profile image.';
    END IF;

    UPDATE public.teams
    SET logo_url = v_clean_logo,
        description = COALESCE(p_description, description)
    WHERE id = p_team_id;

    -- Keep squad_recruitment_posts.team_logo_url synchronized
    UPDATE public.squad_recruitment_posts
    SET team_logo_url = v_clean_logo,
        updated_at = NOW()
    WHERE team_id = p_team_id;

    RETURN jsonb_build_object(
        'status', 'success',
        'team_id', p_team_id,
        'logo_url', v_clean_logo,
        'description', COALESCE(p_description, v_team.description, '')
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.update_squad_logo_and_details(UUID, TEXT, TEXT) TO authenticated;

COMMIT;
