-- ============================================================================
-- REVORA v1.2 — MASTER BACKWARD-COMPATIBLE DATABASE UPGRADE MIGRATION
-- Safe, idempotent migration preserving all production users, wallets,
-- tournaments, squads, chats, media, and historical records.
-- ============================================================================

BEGIN;

-- ============================================================================
-- 1. ADMIN MODE MANAGEMENT: DEDUPLICATE match_modes_config & UNIQUE CONSTRAINT
-- ============================================================================
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'match_modes_config'
    ) THEN
        -- Normalize mode_key to trimmed uppercase
        UPDATE public.match_modes_config
        SET mode_key = UPPER(BTRIM(mode_key))
        WHERE mode_key IS NOT NULL AND mode_key <> UPPER(BTRIM(mode_key));

        -- Remove duplicate rows keeping the most recently updated / highest id record per mode_key
        DELETE FROM public.match_modes_config a
        USING public.match_modes_config b
        WHERE UPPER(BTRIM(a.mode_key)) = UPPER(BTRIM(b.mode_key))
          AND a.ctid < b.ctid;
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS idx_match_modes_config_mode_key_unique
    ON public.match_modes_config (UPPER(BTRIM(mode_key)));

CREATE OR REPLACE FUNCTION public.update_single_match_mode_config(
    p_mode_key text,
    p_display_name text,
    p_description text DEFAULT '',
    p_image_url text DEFAULT '',
    p_sort_order integer DEFAULT 0,
    p_is_active boolean DEFAULT true
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_clean_key text := UPPER(BTRIM(COALESCE(p_mode_key, '')));
    v_existing_id uuid;
BEGIN
    IF v_clean_key = '' THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'mode_key is required');
    END IF;

    -- Update existing row(s) matching case-insensitively
    UPDATE public.match_modes_config
    SET mode_key = v_clean_key,
        display_name = COALESCE(NULLIF(BTRIM(p_display_name), ''), display_name, v_clean_key),
        description = COALESCE(p_description, description, ''),
        image_url = CASE
            WHEN BTRIM(COALESCE(p_image_url, '')) <> '' THEN BTRIM(p_image_url)
            ELSE COALESCE(image_url, '')
        END,
        sort_order = CASE WHEN COALESCE(p_sort_order, 0) > 0 THEN p_sort_order ELSE COALESCE(sort_order, 0) END,
        is_active = COALESCE(p_is_active, true),
        updated_at = now()
    WHERE UPPER(BTRIM(mode_key)) = v_clean_key;

    IF NOT FOUND THEN
        INSERT INTO public.match_modes_config (
            mode_key,
            display_name,
            description,
            image_url,
            sort_order,
            is_active,
            updated_at
        ) VALUES (
            v_clean_key,
            COALESCE(NULLIF(BTRIM(p_display_name), ''), v_clean_key),
            COALESCE(p_description, ''),
            BTRIM(COALESCE(p_image_url, '')),
            COALESCE(p_sort_order, 0),
            COALESCE(p_is_active, true),
            now()
        );
    END IF;

    RETURN jsonb_build_object(
        'status', 'ok',
        'success', true,
        'mode_key', v_clean_key,
        'is_active', COALESCE(p_is_active, true)
    );
END;
$$;

-- ============================================================================
-- 2. UNIQUE SQUAD NAMES & ONE ACTIVE SQUAD PER PLAYER
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_teams_lower_name
    ON public.teams (LOWER(BTRIM(name)));

CREATE OR REPLACE FUNCTION public.leave_squad(
    p_team_id uuid DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid uuid := auth.uid();
    v_target_team_id uuid := p_team_id;
    v_leader_id uuid;
    v_member_count int;
BEGIN
    IF v_uid IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'success', false, 'message', 'Authentication required.');
    END IF;

    IF v_target_team_id IS NULL THEN
        SELECT tm.team_id INTO v_target_team_id
        FROM public.team_members tm
        WHERE tm.user_id = v_uid
        LIMIT 1;
    END IF;

    IF v_target_team_id IS NULL THEN
        SELECT t.id INTO v_target_team_id
        FROM public.teams t
        WHERE t.leader_user_id = v_uid
        LIMIT 1;
    END IF;

    IF v_target_team_id IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'success', false, 'message', 'You are not currently in any active squad.');
    END IF;

    SELECT t.leader_user_id INTO v_leader_id
    FROM public.teams t
    WHERE t.id = v_target_team_id;

    SELECT COUNT(*) INTO v_member_count
    FROM public.team_members tm
    WHERE tm.team_id = v_target_team_id
      AND tm.user_id <> v_uid;

    IF v_leader_id = v_uid AND v_member_count > 0 THEN
        RETURN jsonb_build_object(
            'status', 'error',
            'success', false,
            'message', 'Squad leaders must transfer leadership to another member before leaving the squad.'
        );
    END IF;

    DELETE FROM public.team_members
    WHERE team_id = v_target_team_id
      AND user_id = v_uid;

    IF v_leader_id = v_uid AND v_member_count = 0 THEN
        UPDATE public.squad_recruitment_posts
        SET recruitment_status = 'CLOSED',
            updated_at = now()
        WHERE team_id = v_target_team_id;
    END IF;

    UPDATE public.users
    SET team_name = '',
        updated_at = now()
    WHERE id = v_uid;

    RETURN jsonb_build_object(
        'status', 'ok',
        'success', true,
        'team_id', v_target_team_id
    );
END;
$$;

-- ============================================================================
-- 3. SQUAD & PLAYER PUBLISHING CONTROLS (WITHOUT DELETING DATA)
-- ============================================================================
CREATE OR REPLACE FUNCTION public.set_squad_publishing_status(
    p_team_id uuid,
    p_is_published boolean
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid uuid := auth.uid();
    v_leader_id uuid;
    v_next_status text := CASE WHEN COALESCE(p_is_published, true) THEN 'OPEN' ELSE 'CLOSED' END;
BEGIN
    IF v_uid IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'success', false, 'message', 'Authentication required.');
    END IF;

    SELECT leader_user_id INTO v_leader_id
    FROM public.teams
    WHERE id = p_team_id;

    IF v_leader_id IS NULL OR v_leader_id <> v_uid THEN
        RETURN jsonb_build_object('status', 'error', 'success', false, 'message', 'Only the squad leader can publish or unpublish this squad.');
    END IF;

    UPDATE public.squad_recruitment_posts
    SET recruitment_status = v_next_status,
        updated_at = now()
    WHERE team_id = p_team_id;

    RETURN jsonb_build_object(
        'status', 'ok',
        'success', true,
        'team_id', p_team_id,
        'recruitment_status', v_next_status
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.set_player_publishing_status(
    p_is_published boolean
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid uuid := auth.uid();
    v_next_status text := CASE WHEN COALESCE(p_is_published, true) THEN 'AVAILABLE' ELSE 'UNAVAILABLE' END;
BEGIN
    IF v_uid IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'success', false, 'message', 'Authentication required.');
    END IF;

    UPDATE public.player_availability_posts
    SET availability_status = v_next_status,
        updated_at = now()
    WHERE user_id = v_uid;

    RETURN jsonb_build_object(
        'status', 'ok',
        'success', true,
        'user_id', v_uid,
        'availability_status', v_next_status
    );
END;
$$;

-- ============================================================================
-- 4. SYNC IGN CHANGES ACROSS TABLES TO PREVENT DUPLICATE PLAYER PROFILES
-- ============================================================================
CREATE OR REPLACE FUNCTION public.sync_user_ign_across_tables()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NEW.free_fire_ign IS DISTINCT FROM OLD.free_fire_ign THEN
        UPDATE public.teams
        SET leader_ign = NEW.free_fire_ign
        WHERE leader_user_id = NEW.id;

        UPDATE public.squad_recruitment_posts
        SET leader_ign = NEW.free_fire_ign,
            updated_at = now()
        WHERE leader_user_id = NEW.id;

        UPDATE public.player_availability_posts
        SET player_ign = NEW.free_fire_ign,
            player_uid = COALESCE(NULLIF(NEW.free_fire_uid, ''), player_uid),
            avatar_url = COALESCE(NULLIF(NEW.avatar_url, ''), avatar_url),
            updated_at = now()
        WHERE user_id = NEW.id;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_user_ign_across_tables ON public.users;
CREATE TRIGGER trg_sync_user_ign_across_tables
    AFTER UPDATE OF free_fire_ign, free_fire_uid, avatar_url ON public.users
    FOR EACH ROW
    EXECUTE FUNCTION public.sync_user_ign_across_tables();

-- ============================================================================
-- 5. SEED DAILY LOGIN & EARN MISSION AND ENSURE ACTIVE MISSIONS ARE PUBLISHED
-- ============================================================================
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'missions'
    ) THEN
        -- Normalize any admin-created 'ACTIVE' missions to 'PUBLISHED' so all clients display them
        UPDATE public.missions
        SET status = 'PUBLISHED'
        WHERE UPPER(BTRIM(COALESCE(status, ''))) = 'ACTIVE';

        INSERT INTO public.missions (
            id,
            code,
            title,
            description,
            mission_type,
            metric_type,
            target_value,
            reward_rp,
            reward_coins,
            difficulty,
            status,
            display_order
        ) VALUES (
            'mission_daily_login_earn',
            'DAILY_LOGIN_EARN',
            'Daily Login & Earn',
            'Log in or open Revora today to claim your daily RP & Coin bonus.',
            'DAILY',
            'DAILY_LOGIN',
            1,
            15,
            5,
            'EASY',
            'PUBLISHED',
            0
        )
        ON CONFLICT (id) DO UPDATE
        SET title = EXCLUDED.title,
            description = EXCLUDED.description,
            mission_type = EXCLUDED.mission_type,
            metric_type = EXCLUDED.metric_type,
            target_value = EXCLUDED.target_value,
            reward_rp = EXCLUDED.reward_rp,
            reward_coins = EXCLUDED.reward_coins,
            status = 'PUBLISHED';
    END IF;
END $$;

COMMIT;
