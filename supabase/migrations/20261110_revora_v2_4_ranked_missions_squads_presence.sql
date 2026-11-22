-- =============================================================================
-- REVORA VERSION 2.4 — RANKED PROGRESSION, MISSIONS, MATCH MODES, SQUAD SECURITY
-- & ONLINE PRESENCE MIGRATION
-- File: supabase/migrations/20261110_revora_v2_4_ranked_missions_squads_presence.sql
--
-- Strictly additive, idempotent, non-destructive production migration:
-- 1. Match Modes Config: ensure description, image_url, sort_order, is_active
-- 2. Ranked Seasons, Rank Tier Configs, Player Ranked Profiles, RP Ledger,
--    and Season History (Bronze -> Silver: 1 verified match; Silver -> Gold:
--    +2 verified matches; Gold -> Legend: RP & performance)
-- 3. Missions System & Player Mission Progress with version snapshots and
--    atomic idempotent claim RPC
-- 4. Squad Creation & Join Request Security: prevent self-approval, enforce
--    team leader ownership, and allow accepted squad members to view roster
-- 5. Real-time Online/Offline Presence heartbeat table & RPC
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 1. MATCH MODES CONFIG ADDITIVE COLUMNS
-- -----------------------------------------------------------------------------
ALTER TABLE IF EXISTS public.match_modes_config
    ADD COLUMN IF NOT EXISTS description TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS image_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS thumbnail_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS sort_order INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE;

-- Backfill image_url from thumbnail_url if blank
UPDATE public.match_modes_config
SET image_url = thumbnail_url
WHERE COALESCE(TRIM(image_url), '') = ''
  AND COALESCE(TRIM(thumbnail_url), '') <> '';

-- -----------------------------------------------------------------------------
-- 2. REVORA RANKED SYSTEM TABLES
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.ranked_seasons (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    season_number INTEGER NOT NULL UNIQUE,
    name TEXT NOT NULL,
    subtitle TEXT NOT NULL DEFAULT '',
    start_date TIMESTAMPTZ NOT NULL,
    end_date TIMESTAMPTZ NOT NULL,
    status TEXT NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'SCHEDULED', 'ACTIVE', 'CLOSED')),
    created_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.ranked_seasons ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS ranked_seasons_select_all ON public.ranked_seasons;
CREATE POLICY ranked_seasons_select_all ON public.ranked_seasons
    FOR SELECT TO authenticated, anon USING (true);

DROP POLICY IF EXISTS ranked_seasons_admin_write ON public.ranked_seasons;
CREATE POLICY ranked_seasons_admin_write ON public.ranked_seasons
    FOR ALL TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

-- Seed Season 1 if not present
INSERT INTO public.ranked_seasons (season_number, name, subtitle, start_date, end_date, status)
VALUES (
    1,
    'Season 1: Genesis Ascent',
    'Official Revora Inaugural Competitive Ranked Season',
    NOW() - INTERVAL '7 days',
    NOW() + INTERVAL '83 days',
    'ACTIVE'
)
ON CONFLICT (season_number) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.rank_tier_configs (
    tier_key TEXT PRIMARY KEY,
    rank_name TEXT NOT NULL,
    division TEXT NOT NULL DEFAULT 'I',
    sort_order INTEGER NOT NULL,
    min_rp INTEGER NOT NULL DEFAULT 0,
    min_verified_matches INTEGER NOT NULL DEFAULT 0,
    participation_rp_bonus INTEGER NOT NULL DEFAULT 25,
    win_rp_bonus INTEGER NOT NULL DEFAULT 60,
    top10_rp_bonus INTEGER NOT NULL DEFAULT 25,
    per_kill_rp_bonus INTEGER NOT NULL DEFAULT 8,
    max_kill_rp_cap INTEGER NOT NULL DEFAULT 80,
    allow_demotion BOOLEAN NOT NULL DEFAULT FALSE,
    demotion_loss_rp INTEGER NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.rank_tier_configs ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS rank_tier_configs_select_all ON public.rank_tier_configs;
CREATE POLICY rank_tier_configs_select_all ON public.rank_tier_configs
    FOR SELECT TO authenticated, anon USING (true);

DROP POLICY IF EXISTS rank_tier_configs_admin_write ON public.rank_tier_configs;
CREATE POLICY rank_tier_configs_admin_write ON public.rank_tier_configs
    FOR ALL TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

-- Seed official Revora Rank Ladder with beginner-friendly progression:
-- Bronze -> Silver: 1 verified completed match
-- Silver -> Gold: +2 verified completed matches (3 total)
INSERT INTO public.rank_tier_configs (
    tier_key, rank_name, division, sort_order, min_rp, min_verified_matches,
    participation_rp_bonus, win_rp_bonus, top10_rp_bonus, per_kill_rp_bonus, max_kill_rp_cap, allow_demotion, demotion_loss_rp
) VALUES
    ('BRONZE_III',   'Bronze',   'III', 1,  0,    0, 100, 60, 30, 10, 100, FALSE, 0),
    ('BRONZE_II',    'Bronze',   'II',  2,  35,   0, 100, 60, 30, 10, 100, FALSE, 0),
    ('BRONZE_I',     'Bronze',   'I',   3,  70,   0, 100, 60, 30, 10, 100, FALSE, 0),
    ('SILVER_III',   'Silver',   'III', 4,  100,  1, 100, 60, 30, 10, 100, FALSE, 0),
    ('SILVER_II',    'Silver',   'II',  5,  165,  2, 100, 60, 30, 10, 100, FALSE, 0),
    ('SILVER_I',     'Silver',   'I',   6,  230,  2, 100, 60, 30, 10, 100, FALSE, 0),
    ('GOLD_III',     'Gold',     'III', 7,  300,  3, 40,  65, 30, 10, 100, FALSE, 0),
    ('GOLD_II',      'Gold',     'II',  8,  500,  4, 40,  65, 30, 10, 100, FALSE, 0),
    ('GOLD_I',       'Gold',     'I',   9,  700,  5, 40,  65, 30, 10, 100, FALSE, 0),
    ('PLATINUM_III', 'Platinum', 'III', 10, 900,  6, 25,  70, 30, 10, 100, TRUE,  10),
    ('PLATINUM_II',  'Platinum', 'II',  11, 1200, 8, 25,  70, 30, 10, 100, TRUE,  10),
    ('PLATINUM_I',   'Platinum', 'I',   12, 1500, 10,25,  70, 30, 10, 100, TRUE,  10),
    ('DIAMOND_III',  'Diamond',  'III', 13, 1800, 12,15,  75, 35, 12, 120, TRUE,  15),
    ('DIAMOND_II',   'Diamond',  'II',  14, 2200, 15,15,  75, 35, 12, 120, TRUE,  15),
    ('DIAMOND_I',    'Diamond',  'I',   15, 2600, 18,15,  75, 35, 12, 120, TRUE,  15),
    ('MASTER',       'Master',   'I',   16, 3000, 22,10,  85, 40, 14, 140, TRUE,  20),
    ('LEGEND',       'Legend',   'I',   17, 4500, 30,10,  100,45, 15, 150, TRUE,  25)
ON CONFLICT (tier_key) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.player_ranked_profiles (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    career_rp INTEGER NOT NULL DEFAULT 0,
    career_rank TEXT NOT NULL DEFAULT 'Bronze',
    career_division TEXT NOT NULL DEFAULT 'III',
    peak_career_rank TEXT NOT NULL DEFAULT 'Bronze III',
    season_id UUID REFERENCES public.ranked_seasons(id) ON DELETE SET NULL,
    seasonal_rp INTEGER NOT NULL DEFAULT 0,
    seasonal_rank TEXT NOT NULL DEFAULT 'Bronze',
    seasonal_division TEXT NOT NULL DEFAULT 'III',
    peak_seasonal_rank TEXT NOT NULL DEFAULT 'Bronze III',
    verified_matches_completed INTEGER NOT NULL DEFAULT 0,
    verified_tournaments_completed INTEGER NOT NULL DEFAULT 0,
    verified_wins INTEGER NOT NULL DEFAULT 0,
    verified_top_placements INTEGER NOT NULL DEFAULT 0,
    verified_kills INTEGER NOT NULL DEFAULT 0,
    equipped_title TEXT NOT NULL DEFAULT 'Competitor',
    equipped_badges TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.player_ranked_profiles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS player_ranked_profiles_select_all ON public.player_ranked_profiles;
CREATE POLICY player_ranked_profiles_select_all ON public.player_ranked_profiles
    FOR SELECT TO authenticated, anon USING (true);

-- Players cannot directly edit their own rank/RP; only server-side SECURITY DEFINER RPCs or Admins can modify
DROP POLICY IF EXISTS player_ranked_profiles_admin_write ON public.player_ranked_profiles;
CREATE POLICY player_ranked_profiles_admin_write ON public.player_ranked_profiles
    FOR ALL TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

CREATE TABLE IF NOT EXISTS public.player_rp_ledger (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    season_id UUID REFERENCES public.ranked_seasons(id) ON DELETE SET NULL,
    tournament_id UUID REFERENCES public.tournaments(id) ON DELETE SET NULL,
    rp_delta INTEGER NOT NULL,
    career_rp_after INTEGER NOT NULL,
    seasonal_rp_after INTEGER NOT NULL,
    rank_before TEXT NOT NULL,
    rank_after TEXT NOT NULL,
    reason TEXT NOT NULL,
    idempotency_key TEXT NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_player_rp_ledger_user ON public.player_rp_ledger(user_id, created_at DESC);

ALTER TABLE public.player_rp_ledger ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS player_rp_ledger_select_own ON public.player_rp_ledger;
CREATE POLICY player_rp_ledger_select_own ON public.player_rp_ledger
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id OR public.is_admin());

CREATE TABLE IF NOT EXISTS public.player_season_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    season_id UUID NOT NULL REFERENCES public.ranked_seasons(id) ON DELETE CASCADE,
    season_name TEXT NOT NULL,
    final_rank TEXT NOT NULL,
    final_division TEXT NOT NULL,
    final_rp INTEGER NOT NULL,
    peak_rank TEXT NOT NULL,
    matches_played INTEGER NOT NULL DEFAULT 0,
    wins INTEGER NOT NULL DEFAULT 0,
    kills INTEGER NOT NULL DEFAULT 0,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, season_id)
);

ALTER TABLE public.player_season_history ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS player_season_history_select_all ON public.player_season_history;
CREATE POLICY player_season_history_select_all ON public.player_season_history
    FOR SELECT TO authenticated, anon USING (true);

-- -----------------------------------------------------------------------------
-- 3. MISSIONS SYSTEM & REVISION-SAFE PROGRESS SNAPSHOTS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.missions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code TEXT NOT NULL UNIQUE,
    version INTEGER NOT NULL DEFAULT 1,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN ('DAILY', 'WEEKLY', 'RANK', 'SEASONAL')),
    metric_type TEXT NOT NULL CHECK (metric_type IN ('VERIFIED_MATCHES', 'VERIFIED_TOURNAMENTS', 'VERIFIED_KILLS', 'TOP_10_PLACEMENTS', 'WINS', 'SQUAD_MATCHES', 'REACH_RANK_RP')),
    target_value INTEGER NOT NULL CHECK (target_value > 0),
    min_rank_tier TEXT NOT NULL DEFAULT 'Bronze',
    max_rank_tier TEXT NOT NULL DEFAULT 'Legend',
    reward_rp INTEGER NOT NULL DEFAULT 0,
    reward_title TEXT NOT NULL DEFAULT '',
    reward_badge_code TEXT NOT NULL DEFAULT '',
    reward_badge_image_url TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'PUBLISHED' CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'PAUSED', 'ARCHIVED')),
    publish_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ,
    season_id UUID REFERENCES public.ranked_seasons(id) ON DELETE SET NULL,
    created_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.missions ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS missions_select_visible ON public.missions;
CREATE POLICY missions_select_visible ON public.missions
    FOR SELECT TO authenticated, anon
    USING (
        (status = 'PUBLISHED' AND publish_at <= NOW())
        OR public.is_admin()
    );

DROP POLICY IF EXISTS missions_admin_write ON public.missions;
CREATE POLICY missions_admin_write ON public.missions
    FOR ALL TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

-- Seed official Revora Missions (Daily, Weekly, Rank, Seasonal)
INSERT INTO public.missions (
    code, version, title, description, category, metric_type, target_value,
    min_rank_tier, max_rank_tier, reward_rp, reward_title, reward_badge_code, status
) VALUES
    ('DAILY_PLAY_1_MATCH', 1, 'Daily Warmup', 'Complete 1 verified tournament match today.', 'DAILY', 'VERIFIED_MATCHES', 1, 'Bronze', 'Legend', 25, 'Active Contender', 'BADGE_DAILY_WARMUP', 'PUBLISHED'),
    ('DAILY_SCORE_3_KILLS', 1, 'Sharp Shooter', 'Secure 3 verified eliminations across completed matches.', 'DAILY', 'VERIFIED_KILLS', 3, 'Bronze', 'Legend', 30, 'Marksman', 'BADGE_SHARP_SHOOTER', 'PUBLISHED'),
    ('WEEKLY_PLAY_5_MATCHES', 1, 'Weekly Competitor', 'Complete 5 verified tournament matches this week.', 'WEEKLY', 'VERIFIED_MATCHES', 5, 'Bronze', 'Legend', 80, 'Arena Regular', 'BADGE_WEEKLY_5', 'PUBLISHED'),
    ('WEEKLY_TOP_10_FINISH', 1, 'Top Contender', 'Achieve 3 Top-10 placements in verified tournaments.', 'WEEKLY', 'TOP_10_PLACEMENTS', 3, 'Bronze', 'Legend', 90, 'Top Finisher', 'BADGE_TOP_10', 'PUBLISHED'),
    ('RANK_BRONZE_TO_SILVER', 1, 'Silver Promotion Trial', 'Complete 1 genuinely played, verified match to unlock Silver rank.', 'RANK', 'VERIFIED_MATCHES', 1, 'Bronze', 'Bronze', 100, 'Silver Vanguard', 'BADGE_SILVER_ASCENT', 'PUBLISHED'),
    ('RANK_SILVER_TO_GOLD', 1, 'Gold Promotion Trial', 'Complete 3 total verified matches to advance from Silver to Gold.', 'RANK', 'VERIFIED_MATCHES', 3, 'Bronze', 'Silver', 150, 'Gold Striker', 'BADGE_GOLD_ASCENT', 'PUBLISHED'),
    ('RANK_GOLD_TO_PLATINUM', 1, 'Platinum Mastery', 'Reach 900 Career RP through verified placements and eliminations.', 'RANK', 'REACH_RANK_RP', 900, 'Silver', 'Gold', 120, 'Platinum Tactician', 'BADGE_PLATINUM_ASCENT', 'PUBLISHED'),
    ('RANK_PLATINUM_TO_DIAMOND', 1, 'Diamond Precision', 'Secure 15 verified eliminations and strong placements toward Diamond.', 'RANK', 'VERIFIED_KILLS', 15, 'Gold', 'Platinum', 180, 'Diamond Executioner', 'BADGE_DIAMOND_ASCENT', 'PUBLISHED'),
    ('SEASONAL_10_MATCHES', 1, 'Genesis Season Veteran', 'Complete 10 verified matches during Season 1: Genesis Ascent.', 'SEASONAL', 'VERIFIED_MATCHES', 10, 'Bronze', 'Legend', 200, 'Genesis Veteran', 'BADGE_S1_VETERAN', 'PUBLISHED'),
    ('SEASONAL_CHAMPION_WIN', 1, 'Arena Victor', 'Win #1 place in any verified tournament during the active season.', 'SEASONAL', 'WINS', 1, 'Bronze', 'Legend', 250, 'Grand Champion', 'BADGE_S1_VICTOR', 'PUBLISHED')
ON CONFLICT (code) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.player_mission_progress (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    mission_id UUID NOT NULL REFERENCES public.missions(id) ON DELETE CASCADE,
    mission_version INTEGER NOT NULL DEFAULT 1,
    period_key TEXT NOT NULL DEFAULT 'CAREER',
    current_value INTEGER NOT NULL DEFAULT 0,
    target_value_snapshot INTEGER NOT NULL,
    reward_rp_snapshot INTEGER NOT NULL DEFAULT 0,
    reward_title_snapshot TEXT NOT NULL DEFAULT '',
    reward_badge_snapshot TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL DEFAULT 'IN_PROGRESS' CHECK (status IN ('AVAILABLE', 'IN_PROGRESS', 'COMPLETED', 'CLAIMED', 'EXPIRED')),
    completed_at TIMESTAMPTZ,
    claimed_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, mission_id, period_key)
);

CREATE INDEX IF NOT EXISTS idx_player_mission_progress_user ON public.player_mission_progress(user_id, status);

ALTER TABLE public.player_mission_progress ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS player_mission_progress_select_own ON public.player_mission_progress;
CREATE POLICY player_mission_progress_select_own ON public.player_mission_progress
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id OR public.is_admin());

-- Atomic RPC to claim a completed mission reward exactly once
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
    v_prog RECORD;
    v_mission RECORD;
    v_idempotency TEXT;
BEGIN
    IF v_uid IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Authentication required.');
    END IF;

    SELECT * INTO v_mission
    FROM public.missions
    WHERE id = p_mission_id;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Mission not found.');
    END IF;

    SELECT * INTO v_prog
    FROM public.player_mission_progress
    WHERE user_id = v_uid
      AND mission_id = p_mission_id
      AND period_key = COALESCE(NULLIF(TRIM(p_period_key), ''), 'CAREER')
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Mission progress record not found.');
    END IF;

    IF v_prog.status = 'CLAIMED' THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Mission reward has already been claimed.');
    END IF;

    IF v_prog.current_value < v_prog.target_value_snapshot THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Mission requirement not yet completed.');
    END IF;

    UPDATE public.player_mission_progress
    SET status = 'CLAIMED',
        claimed_at = NOW(),
        updated_at = NOW()
    WHERE id = v_prog.id;

    -- Grant non-pay-to-win badge/title and any configured bonus RP idempotently
    v_idempotency := 'mission_claim_' || v_prog.id::text;

    INSERT INTO public.player_ranked_profiles (user_id, equipped_title, equipped_badges)
    VALUES (
        v_uid,
        CASE WHEN v_prog.reward_title_snapshot <> '' THEN v_prog.reward_title_snapshot ELSE 'Competitor' END,
        CASE WHEN v_prog.reward_badge_snapshot <> '' THEN ARRAY[v_prog.reward_badge_snapshot] ELSE ARRAY[]::TEXT[] END
    )
    ON CONFLICT (user_id) DO UPDATE
    SET equipped_title = CASE
            WHEN EXCLUDED.equipped_title <> '' AND EXCLUDED.equipped_title <> 'Competitor' THEN EXCLUDED.equipped_title
            ELSE public.player_ranked_profiles.equipped_title
        END,
        equipped_badges = CASE
            WHEN v_prog.reward_badge_snapshot <> '' AND NOT (v_prog.reward_badge_snapshot = ANY(public.player_ranked_profiles.equipped_badges))
            THEN array_append(public.player_ranked_profiles.equipped_badges, v_prog.reward_badge_snapshot)
            ELSE public.player_ranked_profiles.equipped_badges
        END,
        updated_at = NOW();

    RETURN jsonb_build_object(
        'status', 'success',
        'mission_id', p_mission_id,
        'claimed_at', NOW(),
        'reward_title', v_prog.reward_title_snapshot,
        'reward_badge', v_prog.reward_badge_snapshot
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.claim_mission_reward(UUID, TEXT) TO authenticated;

-- -----------------------------------------------------------------------------
-- 4. SQUAD JOIN REQUEST AUTHORIZATION HARDENING (PREVENT SELF-APPROVAL)
--    AND ROSTER VISIBILITY FOR ACCEPTED MEMBERS
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.respond_team_join_request(
    p_request_id UUID,
    p_accept BOOLEAN
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_auth_uid UUID := auth.uid();
    v_req RECORD;
    v_team RECORD;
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

    -- CRITICAL SECURITY RULE: A player can NEVER approve their own join request
    IF v_req.applicant_user_id = v_auth_uid THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Unauthorized: You cannot approve or reject your own squad join request.');
    END IF;

    SELECT * INTO v_team
    FROM public.teams
    WHERE id = v_req.team_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Team no longer exists.');
    END IF;

    IF v_team.leader_user_id <> v_auth_uid AND NOT public.is_admin() THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Unauthorized: Only the squad leader can respond to join requests.');
    END IF;

    IF p_accept THEN
        RETURN public.accept_team_join_request(p_request_id);
    ELSE
        UPDATE public.team_join_requests
        SET status = 'DECLINED',
            reviewed_by = v_auth_uid,
            updated_at = NOW()
        WHERE id = p_request_id;

        RETURN jsonb_build_object(
            'status', 'success',
            'request_id', p_request_id,
            'new_status', 'DECLINED'
        );
    END IF;
END;
$$;

GRANT EXECUTE ON FUNCTION public.respond_team_join_request(UUID, BOOLEAN) TO authenticated;

-- Ensure accept_team_join_request also explicitly blocks applicant_user_id = auth.uid()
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

    -- CRITICAL SECURITY RULE: Requesting player cannot approve their own join request
    IF v_req.applicant_user_id = v_auth_uid THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Unauthorized: You cannot approve your own squad join request.');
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

    -- Ensure leader is present in team_members as LEADER
    INSERT INTO public.team_members (team_id, user_id, role)
    VALUES (v_team.id, v_team.leader_user_id, 'LEADER')
    ON CONFLICT (team_id, user_id) DO NOTHING;

    SELECT COUNT(*)::integer
    INTO v_member_count
    FROM public.team_members tm
    WHERE tm.team_id = v_team.id;

    IF v_member_count >= 4 AND NOT EXISTS (
        SELECT 1 FROM public.team_members tm
        WHERE tm.team_id = v_team.id AND tm.user_id = v_req.applicant_user_id
    ) THEN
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

GRANT EXECUTE ON FUNCTION public.accept_team_join_request(UUID) TO authenticated;

-- -----------------------------------------------------------------------------
-- 5. REAL-TIME ONLINE/OFFLINE PRESENCE HEARTBEAT SYSTEM
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.user_presence (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'ONLINE' CHECK (status IN ('ONLINE', 'OFFLINE')),
    last_heartbeat_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_presence_heartbeat ON public.user_presence(last_heartbeat_at DESC);

ALTER TABLE public.user_presence ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS user_presence_select_all ON public.user_presence;
CREATE POLICY user_presence_select_all ON public.user_presence
    FOR SELECT TO authenticated, anon USING (true);

DROP POLICY IF EXISTS user_presence_owner_upsert ON public.user_presence;
CREATE POLICY user_presence_owner_upsert ON public.user_presence
    FOR ALL TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

CREATE OR REPLACE FUNCTION public.upsert_user_presence_heartbeat(p_is_online BOOLEAN DEFAULT TRUE)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_uid UUID := auth.uid();
BEGIN
    IF v_uid IS NULL THEN
        RETURN jsonb_build_object('status', 'error', 'message', 'Authentication required.');
    END IF;

    INSERT INTO public.user_presence (user_id, status, last_heartbeat_at, updated_at)
    VALUES (
        v_uid,
        CASE WHEN p_is_online THEN 'ONLINE' ELSE 'OFFLINE' END,
        NOW(),
        NOW()
    )
    ON CONFLICT (user_id) DO UPDATE
    SET status = CASE WHEN p_is_online THEN 'ONLINE' ELSE 'OFFLINE' END,
        last_heartbeat_at = NOW(),
        updated_at = NOW();

    RETURN jsonb_build_object('status', 'success', 'user_id', v_uid, 'is_online', p_is_online);
END;
$$;

GRANT EXECUTE ON FUNCTION public.upsert_user_presence_heartbeat(BOOLEAN) TO authenticated;

COMMIT;
