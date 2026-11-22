-- =============================================================================
-- REVORA 2026 — MISSIONS, SEASONS, RANK-TIERS & TRANSACTIONAL SEASON TRANSITION
-- File: supabase/migrations/20261116_revora_2026_missions_seasons_persistence_repair.sql
--
-- Strictly additive, idempotent, non-destructive production migration for
-- Supabase project `soqgylafkwrrvlvuwbhw`:
-- 1. Ensures compatibility columns and synchronization triggers on `ranked_seasons`
--    (`season_number`, `name`, `subtitle`, `start_date`, `end_date`, `status` <->
--     `season_key`, `display_name`, `starts_at`, `ends_at`, `is_active`).
-- 2. Ensures all 21 columns on `public.missions` exist with safe defaults and
--    non-restrictive metric/category checks for admin mission management.
-- 3. Implements `public.refresh_player_mission_progress()` to compute & upsert
--    server-authoritative mission progress for `auth.uid()` without overwriting
--    `CLAIMED` rows or inventing client-side progress.
-- 4. Hardens `public.claim_mission_reward(p_mission_id, p_period_key)` so that
--    `player_rp_ledger` idempotency insertion (`ON CONFLICT (idempotency_key) DO NOTHING`)
--    strictly gates any `career_rp` / `seasonal_rp` balance increment, preventing
--    double-RP awards on retry and synchronizing `public_player_profile_data`.
-- 5. Implements `public.transition_ranked_season(...)` as an admin-only,
--    transactional, idempotent RPC that locks the active season, archives player
--    standings into `player_season_history`, marks the old season completed/inactive,
--    activates the next season, resets only seasonal RP/rank state (preserving
--    Career RP and historical stats), and updates `public_player_profile_data`.
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 1. RANKED SEASONS COMPATIBILITY COLUMNS & BIDIRECTIONAL SYNC TRIGGER
-- -----------------------------------------------------------------------------
ALTER TABLE IF EXISTS public.ranked_seasons
    ADD COLUMN IF NOT EXISTS season_key TEXT,
    ADD COLUMN IF NOT EXISTS display_name TEXT,
    ADD COLUMN IF NOT EXISTS starts_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS ends_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS season_number INTEGER,
    ADD COLUMN IF NOT EXISTS name TEXT,
    ADD COLUMN IF NOT EXISTS subtitle TEXT NOT NULL DEFAULT 'Official Revora Competitive Ranked Season',
    ADD COLUMN IF NOT EXISTS start_date TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS end_date TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS status TEXT NOT NULL DEFAULT 'INACTIVE';

CREATE OR REPLACE FUNCTION public.sync_ranked_seasons_compatibility_columns()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_next_num INTEGER;
BEGIN
    -- Synchronize season_number & season_key
    IF NEW.season_number IS NULL OR NEW.season_number <= 0 THEN
        IF COALESCE(BTRIM(NEW.season_key), '') ~ '^[0-9]+$' THEN
            NEW.season_number := BTRIM(NEW.season_key)::integer;
        ELSIF COALESCE(BTRIM(NEW.season_key), '') ~* '^S([0-9]+)' THEN
            NEW.season_number := (regexp_match(BTRIM(NEW.season_key), '([0-9]+)'))[1]::integer;
        ELSE
            SELECT COALESCE(MAX(season_number), 0) + 1 INTO v_next_num FROM public.ranked_seasons WHERE id <> COALESCE(NEW.id, gen_random_uuid());
            NEW.season_number := COALESCE(v_next_num, 1);
        END IF;
    END IF;

    IF COALESCE(BTRIM(NEW.season_key), '') = '' THEN
        NEW.season_key := 'SEASON_' || NEW.season_number::text;
    END IF;

    -- Synchronize name & display_name
    IF COALESCE(BTRIM(NEW.display_name), '') = '' AND COALESCE(BTRIM(NEW.name), '') <> '' THEN
        NEW.display_name := BTRIM(NEW.name);
    ELSIF COALESCE(BTRIM(NEW.name), '') = '' AND COALESCE(BTRIM(NEW.display_name), '') <> '' THEN
        NEW.name := BTRIM(NEW.display_name);
    ELSIF COALESCE(BTRIM(NEW.name), '') = '' AND COALESCE(BTRIM(NEW.display_name), '') = '' THEN
        NEW.name := 'Season ' || NEW.season_number::text;
        NEW.display_name := NEW.name;
    END IF;

    -- Synchronize start_date & starts_at
    IF NEW.starts_at IS NULL AND NEW.start_date IS NOT NULL THEN
        NEW.starts_at := NEW.start_date;
    ELSIF NEW.start_date IS NULL AND NEW.starts_at IS NOT NULL THEN
        NEW.start_date := NEW.starts_at;
    ELSIF NEW.starts_at IS NULL AND NEW.start_date IS NULL THEN
        NEW.starts_at := NOW();
        NEW.start_date := NEW.starts_at;
    END IF;

    -- Synchronize end_date & ends_at
    IF NEW.ends_at IS NULL AND NEW.end_date IS NOT NULL THEN
        NEW.ends_at := NEW.end_date;
    ELSIF NEW.end_date IS NULL AND NEW.ends_at IS NOT NULL THEN
        NEW.end_date := NEW.ends_at;
    ELSIF NEW.ends_at IS NULL AND NEW.end_date IS NULL THEN
        NEW.ends_at := NEW.starts_at + INTERVAL '90 days';
        NEW.end_date := NEW.ends_at;
    END IF;

    -- Synchronize status & is_active
    IF UPPER(BTRIM(COALESCE(NEW.status, ''))) = 'ACTIVE' THEN
        NEW.is_active := TRUE;
        NEW.status := 'ACTIVE';
    ELSIF NEW.is_active IS TRUE AND UPPER(BTRIM(COALESCE(NEW.status, ''))) IN ('', 'INACTIVE', 'DRAFT', 'SCHEDULED') THEN
        NEW.status := 'ACTIVE';
    ELSE
        NEW.is_active := FALSE;
        IF COALESCE(BTRIM(NEW.status), '') = '' OR UPPER(BTRIM(NEW.status)) = 'ACTIVE' THEN
            NEW.status := 'CLOSED';
        ELSE
            NEW.status := UPPER(BTRIM(NEW.status));
        END IF;
    END IF;

    NEW.updated_at := NOW();
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_ranked_seasons_compat ON public.ranked_seasons;
CREATE TRIGGER trg_sync_ranked_seasons_compat
    BEFORE INSERT OR UPDATE ON public.ranked_seasons
    FOR EACH ROW
    EXECUTE FUNCTION public.sync_ranked_seasons_compatibility_columns();

-- Ensure single active season invariant when activating a season via direct admin upsert
CREATE OR REPLACE FUNCTION public.enforce_single_active_ranked_season()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NEW.is_active IS TRUE THEN
        UPDATE public.ranked_seasons
        SET is_active = FALSE,
            status = CASE WHEN UPPER(COALESCE(status, '')) = 'ACTIVE' THEN 'CLOSED' ELSE status END,
            updated_at = NOW()
        WHERE id <> NEW.id
          AND (is_active IS TRUE OR UPPER(COALESCE(status, '')) = 'ACTIVE');
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_enforce_single_active_ranked_season ON public.ranked_seasons;
CREATE TRIGGER trg_enforce_single_active_ranked_season
    AFTER INSERT OR UPDATE OF is_active, status ON public.ranked_seasons
    FOR EACH ROW
    WHEN (NEW.is_active IS TRUE)
    EXECUTE FUNCTION public.enforce_single_active_ranked_season();

-- -----------------------------------------------------------------------------
-- 2. MISSIONS SCHEMA COMPLETENESS (ALL 21 DEPLOYED COLUMNS)
-- -----------------------------------------------------------------------------
ALTER TABLE IF EXISTS public.missions
    ADD COLUMN IF NOT EXISTS code TEXT,
    ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS title TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS description TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS category TEXT NOT NULL DEFAULT 'DAILY',
    ADD COLUMN IF NOT EXISTS metric_type TEXT NOT NULL DEFAULT 'VERIFIED_MATCHES',
    ADD COLUMN IF NOT EXISTS target_value INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS min_rank_tier TEXT NOT NULL DEFAULT 'Bronze',
    ADD COLUMN IF NOT EXISTS max_rank_tier TEXT NOT NULL DEFAULT 'Legend',
    ADD COLUMN IF NOT EXISTS reward_rp INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS reward_title TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS reward_badge_code TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS reward_badge_image_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS status TEXT NOT NULL DEFAULT 'PUBLISHED',
    ADD COLUMN IF NOT EXISTS publish_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS expires_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS season_id UUID REFERENCES public.ranked_seasons(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS created_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

-- Relax rigid metric_type check if present so DAILY_LOGIN and admin metric types work cleanly
ALTER TABLE IF EXISTS public.missions DROP CONSTRAINT IF EXISTS missions_metric_type_check;
ALTER TABLE IF EXISTS public.missions DROP CONSTRAINT IF EXISTS missions_category_check;
ALTER TABLE IF EXISTS public.missions DROP CONSTRAINT IF EXISTS missions_status_check;

-- -----------------------------------------------------------------------------
-- 3. SERVER-AUTHORITATIVE MISSION PROGRESS REFRESH RPC
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.refresh_player_mission_progress()
RETURNS SETOF public.player_mission_progress
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_profile RECORD;
    v_active_season_id TEXT := 'SEASONAL';
    v_today_key TEXT := 'DAILY_' || to_char(NOW() AT TIME ZONE 'UTC', 'YYYY-MM-DD');
    v_week_key TEXT := 'WEEKLY_' || to_char(NOW() AT TIME ZONE 'UTC', 'IYYY-IW');
    v_mission RECORD;
    v_period_key TEXT;
    v_metric_val INTEGER;
    v_target INTEGER;
    v_existing RECORD;
    v_next_status TEXT;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required to refresh mission progress.';
    END IF;

    SELECT id::text INTO v_active_season_id
    FROM public.ranked_seasons
    WHERE is_active IS TRUE OR UPPER(COALESCE(status, '')) = 'ACTIVE'
    ORDER BY starts_at DESC NULLS LAST, created_at DESC NULLS LAST
    LIMIT 1;

    v_active_season_id := COALESCE(NULLIF(BTRIM(v_active_season_id), ''), 'SEASONAL');

    SELECT
        COALESCE(career_rp, 0) AS career_rp,
        COALESCE(seasonal_rp, 0) AS seasonal_rp,
        COALESCE(verified_matches_completed, 0) AS verified_matches_completed,
        COALESCE(verified_tournaments_completed, 0) AS verified_tournaments_completed,
        COALESCE(verified_wins, 0) AS verified_wins,
        COALESCE(verified_top_placements, 0) AS verified_top_placements,
        COALESCE(verified_kills, 0) AS verified_kills
    INTO v_profile
    FROM public.player_ranked_profiles
    WHERE user_id = v_uid;

    IF NOT FOUND THEN
        SELECT
            0 AS career_rp,
            0 AS seasonal_rp,
            0 AS verified_matches_completed,
            0 AS verified_tournaments_completed,
            0 AS verified_wins,
            0 AS verified_top_placements,
            0 AS verified_kills
        INTO v_profile;
    END IF;

    FOR v_mission IN
        SELECT *
        FROM public.missions
        WHERE UPPER(BTRIM(COALESCE(status, 'PUBLISHED'))) IN ('PUBLISHED', 'ACTIVE')
          AND COALESCE(publish_at, NOW()) <= NOW()
          AND (expires_at IS NULL OR expires_at > NOW())
        ORDER BY created_at ASC
    LOOP
        v_period_key := CASE UPPER(BTRIM(COALESCE(v_mission.category, 'CAREER')))
            WHEN 'DAILY' THEN v_today_key
            WHEN 'WEEKLY' THEN v_week_key
            WHEN 'SEASONAL' THEN COALESCE(v_mission.season_id::text, v_active_season_id)
            ELSE 'CAREER'
        END;

        v_metric_val := CASE UPPER(BTRIM(COALESCE(v_mission.metric_type, 'VERIFIED_MATCHES')))
            WHEN 'DAILY_LOGIN' THEN 1
            WHEN 'LOGIN' THEN 1
            WHEN 'OPEN_APP' THEN 1
            WHEN 'VERIFIED_MATCHES' THEN v_profile.verified_matches_completed
            WHEN 'VERIFIED_TOURNAMENTS' THEN GREATEST(v_profile.verified_tournaments_completed, v_profile.verified_matches_completed)
            WHEN 'VERIFIED_KILLS' THEN v_profile.verified_kills
            WHEN 'TOP_10_PLACEMENTS' THEN v_profile.verified_top_placements
            WHEN 'WINS' THEN v_profile.verified_wins
            WHEN 'REACH_RANK_RP' THEN v_profile.career_rp
            ELSE v_profile.verified_matches_completed
        END;

        SELECT * INTO v_existing
        FROM public.player_mission_progress
        WHERE user_id = v_uid
          AND mission_id = v_mission.id
          AND period_key = v_period_key
        LIMIT 1;

        IF FOUND THEN
            -- Never downgrade a CLAIMED or EXPIRED mission
            IF UPPER(COALESCE(v_existing.status, '')) NOT IN ('CLAIMED', 'EXPIRED') THEN
                v_target := GREATEST(COALESCE(v_existing.target_value_snapshot, v_mission.target_value, 1), 1);
                v_metric_val := LEAST(GREATEST(COALESCE(v_existing.current_value, 0), v_metric_val), v_target);
                v_next_status := CASE
                    WHEN v_metric_val >= v_target THEN 'COMPLETED'
                    WHEN v_metric_val > 0 THEN 'IN_PROGRESS'
                    ELSE 'AVAILABLE'
                END;

                UPDATE public.player_mission_progress
                SET current_value = v_metric_val,
                    status = v_next_status,
                    completed_at = CASE
                        WHEN v_next_status = 'COMPLETED' AND completed_at IS NULL THEN NOW()
                        ELSE completed_at
                    END,
                    updated_at = NOW()
                WHERE id = v_existing.id;
            END IF;
        ELSE
            v_target := GREATEST(COALESCE(v_mission.target_value, 1), 1);
            v_metric_val := LEAST(GREATEST(v_metric_val, 0), v_target);
            v_next_status := CASE
                WHEN v_metric_val >= v_target THEN 'COMPLETED'
                WHEN v_metric_val > 0 THEN 'IN_PROGRESS'
                ELSE 'AVAILABLE'
            END;

            INSERT INTO public.player_mission_progress (
                user_id,
                mission_id,
                mission_version,
                period_key,
                current_value,
                target_value_snapshot,
                reward_rp_snapshot,
                reward_title_snapshot,
                reward_badge_snapshot,
                status,
                completed_at,
                updated_at
            ) VALUES (
                v_uid,
                v_mission.id,
                COALESCE(v_mission.version, 1),
                v_period_key,
                v_metric_val,
                v_target,
                COALESCE(v_mission.reward_rp, 0),
                COALESCE(v_mission.reward_title, ''),
                COALESCE(v_mission.reward_badge_code, ''),
                v_next_status,
                CASE WHEN v_next_status = 'COMPLETED' THEN NOW() ELSE NULL END,
                NOW()
            )
            ON CONFLICT (user_id, mission_id, period_key) DO NOTHING;
        END IF;
    END LOOP;

    RETURN QUERY
    SELECT *
    FROM public.player_mission_progress
    WHERE user_id = v_uid
    ORDER BY updated_at DESC;
END;
$$;

GRANT EXECUTE ON FUNCTION public.refresh_player_mission_progress() TO authenticated;

-- -----------------------------------------------------------------------------
-- 4. HARDENED IDEMPOTENT MISSION CLAIM RPC (LEDGER-GATED RP AWARD)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.claim_mission_reward(
    p_mission_id UUID,
    p_period_key TEXT DEFAULT 'CAREER'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_clean_period TEXT := COALESCE(NULLIF(BTRIM(p_period_key), ''), 'CAREER');
    v_prog RECORD;
    v_mission RECORD;
    v_profile RECORD;
    v_active_season_id UUID;
    v_reward_rp INTEGER := 0;
    v_new_career_rp INTEGER := 0;
    v_new_seasonal_rp INTEGER := 0;
    v_tier RECORD;
    v_idempotency_key TEXT;
    v_ledger_inserted BOOLEAN := FALSE;
    v_inserted_id UUID;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required to claim mission reward.';
    END IF;

    SELECT * INTO v_mission
    FROM public.missions
    WHERE id = p_mission_id;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Mission not found.';
    END IF;

    SELECT * INTO v_prog
    FROM public.player_mission_progress
    WHERE user_id = v_uid
      AND mission_id = p_mission_id
      AND period_key = v_clean_period
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Mission progress record not found for period %.', v_clean_period;
    END IF;

    IF UPPER(COALESCE(v_prog.status, '')) = 'CLAIMED' THEN
        RAISE EXCEPTION 'Mission reward has already been claimed.';
    END IF;

    IF UPPER(COALESCE(v_prog.status, '')) = 'EXPIRED' THEN
        RAISE EXCEPTION 'Mission has expired and can no longer be claimed.';
    END IF;

    IF COALESCE(v_prog.current_value, 0) < GREATEST(COALESCE(v_prog.target_value_snapshot, 1), 1) THEN
        RAISE EXCEPTION 'Mission requirement not yet completed (% / %).',
            COALESCE(v_prog.current_value, 0), GREATEST(COALESCE(v_prog.target_value_snapshot, 1), 1);
    END IF;

    -- Mark progress row as CLAIMED atomically
    UPDATE public.player_mission_progress
    SET status = 'CLAIMED',
        claimed_at = COALESCE(claimed_at, NOW()),
        updated_at = NOW()
    WHERE id = v_prog.id;

    v_reward_rp := GREATEST(COALESCE(v_prog.reward_rp_snapshot, v_mission.reward_rp, 0), 0);
    v_idempotency_key := 'mission_claim:' || v_uid::text || ':' || p_mission_id::text || ':' || v_clean_period;

    SELECT id INTO v_active_season_id
    FROM public.ranked_seasons
    WHERE is_active IS TRUE OR UPPER(COALESCE(status, '')) = 'ACTIVE'
    ORDER BY starts_at DESC NULLS LAST, created_at DESC NULLS LAST
    LIMIT 1;

    SELECT * INTO v_profile
    FROM public.player_ranked_profiles
    WHERE user_id = v_uid
    FOR UPDATE;

    -- Insert RP ledger entry FIRST with ON CONFLICT (idempotency_key) DO NOTHING.
    -- Only increment profile RP if the ledger insert actually succeeded (v_inserted_id IS NOT NULL).
    IF v_reward_rp > 0 THEN
        v_new_career_rp := COALESCE(v_profile.career_rp, 0) + v_reward_rp;
        v_new_seasonal_rp := CASE
            WHEN v_active_season_id IS NOT NULL THEN COALESCE(v_profile.seasonal_rp, 0) + v_reward_rp
            ELSE COALESCE(v_profile.seasonal_rp, 0)
        END;

        SELECT rank_name, division
        INTO v_tier
        FROM public.rank_tier_configs
        WHERE min_rp <= v_new_career_rp
        ORDER BY sort_order DESC, min_rp DESC
        LIMIT 1;

        INSERT INTO public.player_rp_ledger (
            user_id,
            season_id,
            rp_delta,
            career_rp_after,
            seasonal_rp_after,
            rank_before,
            rank_after,
            reason,
            idempotency_key,
            created_at
        ) VALUES (
            v_uid,
            v_active_season_id,
            v_reward_rp,
            v_new_career_rp,
            v_new_seasonal_rp,
            COALESCE(v_profile.current_rank, v_profile.career_rank, 'Unranked'),
            COALESCE(v_tier.rank_name, 'Bronze'),
            'Mission Claimed: ' || COALESCE(v_mission.title, v_mission.code),
            v_idempotency_key,
            NOW()
        )
        ON CONFLICT (idempotency_key) DO NOTHING
        RETURNING id INTO v_inserted_id;

        v_ledger_inserted := (v_inserted_id IS NOT NULL);
    END IF;

    IF v_ledger_inserted OR v_reward_rp = 0 THEN
        IF v_reward_rp = 0 THEN
            v_new_career_rp := COALESCE(v_profile.career_rp, 0);
            v_new_seasonal_rp := COALESCE(v_profile.seasonal_rp, 0);
        END IF;

        SELECT rank_name, division
        INTO v_tier
        FROM public.rank_tier_configs
        WHERE min_rp <= v_new_career_rp
        ORDER BY sort_order DESC, min_rp DESC
        LIMIT 1;

        INSERT INTO public.player_ranked_profiles (
            user_id,
            career_rp,
            seasonal_rp,
            season_id,
            current_rank,
            current_division,
            career_rank,
            career_division,
            equipped_title,
            equipped_badges,
            updated_at
        ) VALUES (
            v_uid,
            v_new_career_rp,
            v_new_seasonal_rp,
            v_active_season_id,
            COALESCE(v_tier.rank_name, 'Bronze'),
            CASE WHEN UPPER(COALESCE(v_tier.rank_name, 'BRONZE')) IN ('MASTER', 'LEGEND') THEN NULL ELSE COALESCE(v_tier.division, 'III') END,
            COALESCE(v_tier.rank_name, 'Bronze'),
            CASE WHEN UPPER(COALESCE(v_tier.rank_name, 'BRONZE')) IN ('MASTER', 'LEGEND') THEN '' ELSE COALESCE(v_tier.division, 'III') END,
            CASE WHEN COALESCE(BTRIM(v_prog.reward_title_snapshot), '') <> '' THEN BTRIM(v_prog.reward_title_snapshot) ELSE 'Competitor' END,
            CASE WHEN COALESCE(BTRIM(v_prog.reward_badge_snapshot), '') <> '' THEN ARRAY[BTRIM(v_prog.reward_badge_snapshot)] ELSE ARRAY[]::TEXT[] END,
            NOW()
        )
        ON CONFLICT (user_id) DO UPDATE
        SET career_rp = CASE WHEN v_ledger_inserted THEN v_new_career_rp ELSE public.player_ranked_profiles.career_rp END,
            seasonal_rp = CASE WHEN v_ledger_inserted THEN v_new_seasonal_rp ELSE public.player_ranked_profiles.seasonal_rp END,
            season_id = COALESCE(v_active_season_id, public.player_ranked_profiles.season_id),
            current_rank = CASE WHEN v_ledger_inserted THEN COALESCE(v_tier.rank_name, public.player_ranked_profiles.current_rank) ELSE public.player_ranked_profiles.current_rank END,
            current_division = CASE
                WHEN NOT v_ledger_inserted THEN public.player_ranked_profiles.current_division
                WHEN UPPER(COALESCE(v_tier.rank_name, '')) IN ('MASTER', 'LEGEND') THEN NULL
                ELSE COALESCE(v_tier.division, public.player_ranked_profiles.current_division)
            END,
            career_rank = CASE WHEN v_ledger_inserted THEN COALESCE(v_tier.rank_name, public.player_ranked_profiles.career_rank) ELSE public.player_ranked_profiles.career_rank END,
            career_division = CASE
                WHEN NOT v_ledger_inserted THEN public.player_ranked_profiles.career_division
                WHEN UPPER(COALESCE(v_tier.rank_name, '')) IN ('MASTER', 'LEGEND') THEN ''
                ELSE COALESCE(v_tier.division, public.player_ranked_profiles.career_division)
            END,
            equipped_title = CASE
                WHEN COALESCE(BTRIM(v_prog.reward_title_snapshot), '') <> '' AND public.player_ranked_profiles.equipped_title = 'Competitor'
                THEN BTRIM(v_prog.reward_title_snapshot)
                ELSE public.player_ranked_profiles.equipped_title
            END,
            equipped_badges = CASE
                WHEN COALESCE(BTRIM(v_prog.reward_badge_snapshot), '') <> '' AND NOT (BTRIM(v_prog.reward_badge_snapshot) = ANY(public.player_ranked_profiles.equipped_badges))
                THEN array_append(public.player_ranked_profiles.equipped_badges, BTRIM(v_prog.reward_badge_snapshot))
                ELSE public.player_ranked_profiles.equipped_badges
            END,
            updated_at = NOW();

        -- Synchronize public_player_profile_data if table exists
        IF EXISTS (
            SELECT 1 FROM information_schema.tables
            WHERE table_schema = 'public' AND table_name = 'public_player_profile_data'
        ) AND v_ledger_inserted THEN
            UPDATE public.public_player_profile_data
            SET career_rp = v_new_career_rp,
                seasonal_rp = v_new_seasonal_rp,
                current_rank = COALESCE(v_tier.rank_name, 'Bronze'),
                current_division = CASE WHEN UPPER(COALESCE(v_tier.rank_name, '')) IN ('MASTER', 'LEGEND') THEN NULL ELSE COALESCE(v_tier.division, 'III') END,
                ranked_updated_at = NOW()
            WHERE id = v_uid;
        END IF;
    END IF;

    RETURN jsonb_build_object(
        'status', 'success',
        'mission_id', p_mission_id,
        'period_key', v_clean_period,
        'reward_rp', CASE WHEN v_ledger_inserted THEN v_reward_rp ELSE 0 END,
        'career_rp', v_new_career_rp,
        'seasonal_rp', v_new_seasonal_rp,
        'claimed_at', NOW()
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.claim_mission_reward(UUID, TEXT) TO authenticated;

-- -----------------------------------------------------------------------------
-- 5. TRANSACTIONAL ADMIN SEASON TRANSITION RPC
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.transition_ranked_season(
    p_closing_season_id UUID DEFAULT NULL,
    p_next_season_id UUID DEFAULT NULL,
    p_next_season_number INTEGER DEFAULT NULL,
    p_next_season_key TEXT DEFAULT NULL,
    p_next_season_name TEXT DEFAULT NULL,
    p_next_season_subtitle TEXT DEFAULT 'Official Revora Competitive Ranked Season',
    p_next_starts_at TIMESTAMPTZ DEFAULT NOW(),
    p_next_ends_at TIMESTAMPTZ DEFAULT (NOW() + INTERVAL '90 days')
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_closing RECORD;
    v_next RECORD;
    v_resolved_next_num INTEGER;
    v_resolved_next_key TEXT;
    v_resolved_next_name TEXT;
    v_archived_count INTEGER := 0;
BEGIN
    IF v_uid IS NULL OR NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Administrator privileges are required to transition ranked seasons.';
    END IF;

    -- 1. Acquire transaction-level advisory lock to prevent concurrent season transitions
    PERFORM pg_advisory_xact_lock(2026111601);

    -- Lock currently active season (or explicitly requested closing season)
    IF p_closing_season_id IS NOT NULL THEN
        SELECT * INTO v_closing
        FROM public.ranked_seasons
        WHERE id = p_closing_season_id
        FOR UPDATE;
    ELSE
        SELECT * INTO v_closing
        FROM public.ranked_seasons
        WHERE is_active IS TRUE OR UPPER(COALESCE(status, '')) = 'ACTIVE'
        ORDER BY starts_at DESC NULLS LAST, created_at DESC NULLS LAST
        LIMIT 1
        FOR UPDATE;
    END IF;

    -- 2. Finalize and archive player rankings, seasonal RP, tiers, and statistics in player_season_history
    IF v_closing.id IS NOT NULL THEN
        INSERT INTO public.player_season_history (
            user_id,
            season_id,
            season_name,
            final_seasonal_rp,
            final_rp,
            final_rank,
            final_division,
            peak_rank,
            career_rp_at_close,
            matches_played,
            wins,
            kills,
            finalized_at,
            recorded_at
        )
        SELECT
            prp.user_id,
            v_closing.id,
            COALESCE(NULLIF(BTRIM(v_closing.display_name), ''), NULLIF(BTRIM(v_closing.name), ''), 'Season ' || COALESCE(v_closing.season_number::text, '1')),
            COALESCE(prp.seasonal_rp, 0),
            COALESCE(prp.seasonal_rp, 0),
            CASE
                WHEN COALESCE(prp.seasonal_rp, 0) <= 0 THEN 'Unranked'
                ELSE COALESCE(NULLIF(BTRIM(prp.seasonal_rank), ''), NULLIF(BTRIM(prp.current_rank), ''), 'Bronze')
            END,
            CASE
                WHEN COALESCE(prp.seasonal_rp, 0) <= 0 THEN ''
                ELSE COALESCE(prp.seasonal_division, prp.current_division, '')
            END,
            COALESCE(NULLIF(BTRIM(prp.peak_seasonal_rank), ''), 'Unranked'),
            COALESCE(prp.career_rp, 0),
            COALESCE(prp.verified_matches_completed, 0),
            COALESCE(prp.verified_wins, 0),
            COALESCE(prp.verified_kills, 0),
            NOW(),
            NOW()
        FROM public.player_ranked_profiles prp
        WHERE COALESCE(prp.career_rp, 0) > 0
           OR COALESCE(prp.seasonal_rp, 0) > 0
           OR COALESCE(prp.verified_matches_completed, 0) > 0
        ON CONFLICT (user_id, season_id) DO UPDATE
        SET final_seasonal_rp = EXCLUDED.final_seasonal_rp,
            final_rp = EXCLUDED.final_rp,
            final_rank = EXCLUDED.final_rank,
            final_division = EXCLUDED.final_division,
            career_rp_at_close = EXCLUDED.career_rp_at_close,
            matches_played = EXCLUDED.matches_played,
            wins = EXCLUDED.wins,
            kills = EXCLUDED.kills,
            finalized_at = NOW();

        GET DIAGNOSTICS v_archived_count = ROW_COUNT;

        -- 3. Mark the old season as completed/inactive
        UPDATE public.ranked_seasons
        SET status = 'CLOSED',
            is_active = FALSE,
            ends_at = LEAST(COALESCE(ends_at, NOW()), NOW()),
            end_date = LEAST(COALESCE(end_date, NOW()), NOW()),
            updated_at = NOW()
        WHERE id = v_closing.id;
    END IF;

    -- Ensure any other lingering active seasons are marked inactive before activating the next season
    UPDATE public.ranked_seasons
    SET status = 'CLOSED',
        is_active = FALSE,
        updated_at = NOW()
    WHERE (is_active IS TRUE OR UPPER(COALESCE(status, '')) = 'ACTIVE')
      AND (p_next_season_id IS NULL OR id <> p_next_season_id);

    -- 4. Resolve and activate the next season
    SELECT COALESCE(
        p_next_season_number,
        (SELECT COALESCE(MAX(season_number), 0) + 1 FROM public.ranked_seasons)
    ) INTO v_resolved_next_num;

    v_resolved_next_key := COALESCE(NULLIF(BTRIM(p_next_season_key), ''), 'SEASON_' || v_resolved_next_num::text);
    v_resolved_next_name := COALESCE(NULLIF(BTRIM(p_next_season_name), ''), 'Season ' || v_resolved_next_num::text || ': Competitive Ascent');

    IF p_next_season_id IS NOT NULL AND EXISTS (SELECT 1 FROM public.ranked_seasons WHERE id = p_next_season_id) THEN
        UPDATE public.ranked_seasons
        SET season_number = COALESCE(p_next_season_number, season_number, v_resolved_next_num),
            season_key = COALESCE(NULLIF(BTRIM(p_next_season_key), ''), season_key, v_resolved_next_key),
            name = COALESCE(NULLIF(BTRIM(p_next_season_name), ''), name, v_resolved_next_name),
            display_name = COALESCE(NULLIF(BTRIM(p_next_season_name), ''), display_name, v_resolved_next_name),
            subtitle = COALESCE(NULLIF(BTRIM(p_next_season_subtitle), ''), subtitle, 'Official Revora Competitive Ranked Season'),
            starts_at = COALESCE(p_next_starts_at, starts_at, NOW()),
            start_date = COALESCE(p_next_starts_at, start_date, NOW()),
            ends_at = COALESCE(p_next_ends_at, ends_at, NOW() + INTERVAL '90 days'),
            end_date = COALESCE(p_next_ends_at, end_date, NOW() + INTERVAL '90 days'),
            status = 'ACTIVE',
            is_active = TRUE,
            updated_at = NOW()
        WHERE id = p_next_season_id
        RETURNING * INTO v_next;
    ELSE
        INSERT INTO public.ranked_seasons (
            id,
            season_number,
            season_key,
            name,
            display_name,
            subtitle,
            start_date,
            starts_at,
            end_date,
            ends_at,
            status,
            is_active,
            created_by,
            created_at,
            updated_at
        ) VALUES (
            COALESCE(p_next_season_id, gen_random_uuid()),
            v_resolved_next_num,
            v_resolved_next_key,
            v_resolved_next_name,
            v_resolved_next_name,
            COALESCE(NULLIF(BTRIM(p_next_season_subtitle), ''), 'Official Revora Competitive Ranked Season'),
            COALESCE(p_next_starts_at, NOW()),
            COALESCE(p_next_starts_at, NOW()),
            COALESCE(p_next_ends_at, NOW() + INTERVAL '90 days'),
            COALESCE(p_next_ends_at, NOW() + INTERVAL '90 days'),
            'ACTIVE',
            TRUE,
            v_uid,
            NOW(),
            NOW()
        )
        ON CONFLICT (season_number) DO UPDATE
        SET season_key = EXCLUDED.season_key,
            name = EXCLUDED.name,
            display_name = EXCLUDED.display_name,
            subtitle = EXCLUDED.subtitle,
            start_date = EXCLUDED.start_date,
            starts_at = EXCLUDED.starts_at,
            end_date = EXCLUDED.end_date,
            ends_at = EXCLUDED.ends_at,
            status = 'ACTIVE',
            is_active = TRUE,
            updated_at = NOW()
        RETURNING * INTO v_next;
    END IF;

    IF v_next.id IS NULL OR v_next.is_active IS NOT TRUE THEN
        RAISE EXCEPTION 'Season transition aborted: Failed to activate the next ranked season.';
    END IF;

    -- 5. Reset ONLY seasonal RP and seasonal rank state (preserving Career RP, current_rank, and tournament stats)
    UPDATE public.player_ranked_profiles
    SET season_id = v_next.id,
        seasonal_rp = 0,
        seasonal_rank = 'Unranked',
        seasonal_division = '',
        peak_seasonal_rank = 'Unranked',
        updated_at = NOW();

    -- 6. Update public_player_profile_data seasonal_rp while preserving lifetime career_rp and current_rank
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'public_player_profile_data'
    ) THEN
        UPDATE public.public_player_profile_data
        SET seasonal_rp = 0,
            ranked_updated_at = CASE WHEN ranked_updated_at IS NOT NULL THEN NOW() ELSE NULL END;
    END IF;

    RETURN jsonb_build_object(
        'status', 'success',
        'closed_season_id', v_closing.id,
        'archived_players_count', v_archived_count,
        'active_season', to_jsonb(v_next)
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.transition_ranked_season(UUID, UUID, INTEGER, TEXT, TEXT, TEXT, TIMESTAMPTZ, TIMESTAMPTZ) TO authenticated;

COMMIT;
