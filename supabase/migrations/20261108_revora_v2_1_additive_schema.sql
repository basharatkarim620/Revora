-- =============================================================================
-- REVORA VERSION 2.1 — COMPLETE ADDITIVE SCHEMA & RLS MIGRATION
-- Safe, idempotent, non-destructive additive schema for Version 2.1:
-- 1. Safe additive image columns on users (avatar_url) and teams (logo_url)
-- 2. match_modes_config (14 Approved Match Modes configuration & thumbnails)
-- 3. championships & championship_stages (Multi-stage Esports Championships)
-- 4. squad_recruitment_posts & player_availability_posts (Find Your Squad)
-- 5. friend_requests (Player Connections & Block status)
-- 6. admin_audit_logs & app_configurations (Control Center & App Config)
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. SAFE ADDITIVE IMAGE COLUMNS ON EXISTING TABLES
-- -----------------------------------------------------------------------------
ALTER TABLE IF EXISTS public.users
    ADD COLUMN IF NOT EXISTS avatar_url TEXT NOT NULL DEFAULT '';

ALTER TABLE IF EXISTS public.teams
    ADD COLUMN IF NOT EXISTS logo_url TEXT NOT NULL DEFAULT '';

-- -----------------------------------------------------------------------------
-- 2. MATCH MODES CONFIGURATION (14 Official Modes)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.match_modes_config (
    mode_key TEXT PRIMARY KEY,
    display_name TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'BR',
    thumbnail_url TEXT NOT NULL DEFAULT '',
    display_order INTEGER NOT NULL DEFAULT 1,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.match_modes_config
    ADD COLUMN IF NOT EXISTS thumbnail_url TEXT NOT NULL DEFAULT '';

ALTER TABLE public.match_modes_config ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'match_modes_config' AND policyname = 'match_modes_select_all'
    ) THEN
        CREATE POLICY match_modes_select_all ON public.match_modes_config
            FOR SELECT USING (true);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'match_modes_config' AND policyname = 'match_modes_admin_write'
    ) THEN
        CREATE POLICY match_modes_admin_write ON public.match_modes_config
            FOR ALL USING (
                EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = auth.uid() AND u.role = 'ADMIN'
                )
            );
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 3. ESPORTS CHAMPIONSHIPS & CHAMPIONSHIP STAGES
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.championships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tournament_id UUID REFERENCES public.tournaments(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    subtitle TEXT NOT NULL DEFAULT '',
    cover_image_url TEXT NOT NULL DEFAULT '',
    format TEXT NOT NULL DEFAULT 'MULTI_STAGE_POINTS',
    total_prize_pool_inr NUMERIC(12, 2) NOT NULL DEFAULT 0,
    max_teams INTEGER NOT NULL DEFAULT 12,
    stage_count INTEGER NOT NULL DEFAULT 3,
    status TEXT NOT NULL DEFAULT 'REGISTRATION_OPEN' CHECK (status IN ('DRAFT', 'REGISTRATION_OPEN', 'ONGOING', 'COMPLETED', 'CANCELLED')),
    organizer_id UUID REFERENCES public.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_championships_status ON public.championships(status);
CREATE INDEX IF NOT EXISTS idx_championships_tournament_id ON public.championships(tournament_id);

ALTER TABLE public.championships ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'championships' AND policyname = 'championships_select_all'
    ) THEN
        CREATE POLICY championships_select_all ON public.championships
            FOR SELECT USING (true);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'championships' AND policyname = 'championships_admin_org_write'
    ) THEN
        CREATE POLICY championships_admin_org_write ON public.championships
            FOR ALL USING (
                EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = auth.uid() AND (u.role = 'ADMIN' OR (u.role = 'ORGANIZER' AND organizer_id = auth.uid()))
                )
            );
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.championship_stages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    championship_id UUID NOT NULL REFERENCES public.championships(id) ON DELETE CASCADE,
    stage_number INTEGER NOT NULL DEFAULT 1,
    stage_name TEXT NOT NULL DEFAULT 'QUALIFIERS',
    advancement_rule TEXT NOT NULL DEFAULT 'Top teams advance by cumulative points',
    match_count INTEGER NOT NULL DEFAULT 1,
    status TEXT NOT NULL DEFAULT 'UPCOMING' CHECK (status IN ('UPCOMING', 'ACTIVE', 'COMPLETED')),
    start_time TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (championship_id, stage_number)
);

CREATE INDEX IF NOT EXISTS idx_championship_stages_champ_id ON public.championship_stages(championship_id);

ALTER TABLE public.championship_stages ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'championship_stages' AND policyname = 'championship_stages_select_all'
    ) THEN
        CREATE POLICY championship_stages_select_all ON public.championship_stages
            FOR SELECT USING (true);
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 4. FIND YOUR SQUAD: SQUAD RECRUITMENT POSTS & PLAYER AVAILABILITY POSTS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.squad_recruitment_posts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    leader_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    team_name TEXT NOT NULL,
    team_tag TEXT NOT NULL DEFAULT '',
    team_logo_url TEXT NOT NULL DEFAULT '',
    game_mode TEXT NOT NULL DEFAULT 'BR Squad',
    team_type TEXT NOT NULL DEFAULT 'Competitive Squad',
    required_roles TEXT[] NOT NULL DEFAULT ARRAY['Assault', 'Rush', 'Sniper', 'Support', 'IGL'],
    playstyle_tags TEXT[] NOT NULL DEFAULT ARRAY['Active Mic', 'Daily Scrims'],
    open_slots INTEGER NOT NULL DEFAULT 2,
    recruitment_status TEXT NOT NULL DEFAULT 'OPEN' CHECK (recruitment_status IN ('OPEN', 'FULL', 'CLOSED')),
    description TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_squad_recruitment_status ON public.squad_recruitment_posts(recruitment_status, game_mode);

ALTER TABLE public.squad_recruitment_posts ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'squad_recruitment_posts' AND policyname = 'squad_recruitment_select_all'
    ) THEN
        CREATE POLICY squad_recruitment_select_all ON public.squad_recruitment_posts
            FOR SELECT USING (true);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'squad_recruitment_posts' AND policyname = 'squad_recruitment_leader_manage'
    ) THEN
        CREATE POLICY squad_recruitment_leader_manage ON public.squad_recruitment_posts
            FOR ALL USING (auth.uid() = leader_user_id)
            WITH CHECK (auth.uid() = leader_user_id);
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.player_availability_posts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES public.users(id) ON DELETE CASCADE,
    player_ign TEXT NOT NULL,
    player_uid TEXT NOT NULL DEFAULT '',
    avatar_url TEXT NOT NULL DEFAULT '',
    primary_role TEXT NOT NULL DEFAULT 'Assault' CHECK (primary_role IN ('Assault', 'Rush', 'Sniper', 'Support', 'IGL')),
    preferred_mode TEXT NOT NULL DEFAULT 'BR Squad',
    skill_tags TEXT[] NOT NULL DEFAULT ARRAY['Active Mic', 'Tournament Ready'],
    availability_status TEXT NOT NULL DEFAULT 'AVAILABLE' CHECK (availability_status IN ('AVAILABLE', 'IN_SQUAD', 'UNAVAILABLE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_player_availability_role ON public.player_availability_posts(availability_status, primary_role);

ALTER TABLE public.player_availability_posts ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'player_availability_posts' AND policyname = 'player_availability_select_all'
    ) THEN
        CREATE POLICY player_availability_select_all ON public.player_availability_posts
            FOR SELECT USING (true);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'player_availability_posts' AND policyname = 'player_availability_owner_manage'
    ) THEN
        CREATE POLICY player_availability_owner_manage ON public.player_availability_posts
            FOR ALL USING (auth.uid() = user_id)
            WITH CHECK (auth.uid() = user_id);
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 5. FRIEND REQUESTS & PLAYER CONNECTIONS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.friend_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    receiver_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'BLOCKED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (sender_user_id, receiver_user_id)
);

CREATE INDEX IF NOT EXISTS idx_friend_requests_receiver ON public.friend_requests(receiver_user_id, status);

ALTER TABLE public.friend_requests ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'friend_requests' AND policyname = 'friend_requests_participant_select'
    ) THEN
        CREATE POLICY friend_requests_participant_select ON public.friend_requests
            FOR SELECT USING (auth.uid() = sender_user_id OR auth.uid() = receiver_user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'friend_requests' AND policyname = 'friend_requests_sender_insert'
    ) THEN
        CREATE POLICY friend_requests_sender_insert ON public.friend_requests
            FOR INSERT WITH CHECK (auth.uid() = sender_user_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'friend_requests' AND policyname = 'friend_requests_participant_update'
    ) THEN
        CREATE POLICY friend_requests_participant_update ON public.friend_requests
            FOR UPDATE USING (auth.uid() = sender_user_id OR auth.uid() = receiver_user_id);
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 6. ADMIN AUDIT LOGS & APP CONFIGURATIONS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID REFERENCES public.users(id) ON DELETE SET NULL,
    action_type TEXT NOT NULL,
    entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL DEFAULT '',
    summary TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_created_at ON public.admin_audit_logs(created_at DESC);

ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'admin_audit_logs' AND policyname = 'admin_audit_logs_admin_select'
    ) THEN
        CREATE POLICY admin_audit_logs_admin_select ON public.admin_audit_logs
            FOR SELECT USING (
                EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = auth.uid() AND u.role = 'ADMIN'
                )
            );
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'admin_audit_logs' AND policyname = 'admin_audit_logs_staff_insert'
    ) THEN
        CREATE POLICY admin_audit_logs_staff_insert ON public.admin_audit_logs
            FOR INSERT WITH CHECK (
                EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = auth.uid() AND u.role IN ('ADMIN', 'ORGANIZER')
                )
            );
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.app_configurations (
    config_key TEXT PRIMARY KEY,
    config_value TEXT NOT NULL DEFAULT '',
    description TEXT NOT NULL DEFAULT '',
    updated_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.app_configurations ENABLE ROW LEVEL SECURITY;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'app_configurations' AND policyname = 'app_configurations_select_all'
    ) THEN
        CREATE POLICY app_configurations_select_all ON public.app_configurations
            FOR SELECT USING (true);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public' AND tablename = 'app_configurations' AND policyname = 'app_configurations_admin_write'
    ) THEN
        CREATE POLICY app_configurations_admin_write ON public.app_configurations
            FOR ALL USING (
                EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = auth.uid() AND u.role = 'ADMIN'
                )
            );
    END IF;
END $$;

-- Seed independent Find Your Squad square card configurations (idempotent)
INSERT INTO public.app_configurations (config_key, config_value, description)
VALUES
    ('find_a_team_card_image_url', '', '1:1 Square Background Image URL for Find a Team — Discover Your Squad'),
    ('find_a_team_card_active', 'true', 'Active toggle for Find a Team Home Card'),
    ('recruit_players_card_image_url', '', '1:1 Square Background Image URL for Recruit Players — Build Your Lineup'),
    ('recruit_players_card_active', 'true', 'Active toggle for Recruit Players Home Card')
ON CONFLICT (config_key) DO NOTHING;

-- -----------------------------------------------------------------------------
-- 7. CHAT MESSAGES STRICT PRIVACY (PERSONAL 1-TO-1 PRIVATE VS GLOBAL PUBLIC)
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'chat_messages'
    ) THEN
        ALTER TABLE public.chat_messages ENABLE ROW LEVEL SECURITY;

        -- Global chat is accessible to all authenticated users;
        -- Personal (DIRECT) chat is strictly private between the two participants in the deterministic dm_<peerA>__<peerB> channel.
        IF NOT EXISTS (
            SELECT 1 FROM pg_policies
            WHERE schemaname = 'public' AND tablename = 'chat_messages' AND policyname = 'chat_messages_strict_channel_visibility'
        ) THEN
            CREATE POLICY chat_messages_strict_channel_visibility ON public.chat_messages
                FOR SELECT USING (
                    channel_type = 'GLOBAL'
                    OR (
                        channel_type = 'DIRECT'
                        AND EXISTS (
                            SELECT 1 FROM public.users u
                            WHERE u.id = auth.uid()
                              AND (
                                  LOWER(channel_id) LIKE 'dm_' || LOWER(u.id::text) || '__%'
                                  OR LOWER(channel_id) LIKE 'dm_%__' || LOWER(u.id::text)
                                  OR LOWER(channel_id) LIKE 'dm_' || LOWER(REPLACE(COALESCE(u.free_fire_ign, ''), ' ', '_')) || '__%'
                                  OR LOWER(channel_id) LIKE 'dm_%__' || LOWER(REPLACE(COALESCE(u.free_fire_ign, ''), ' ', '_'))
                                  OR LOWER(sender_id) = LOWER(u.id::text)
                              )
                        )
                    )
                    OR (
                        channel_type = 'TEAM'
                        AND EXISTS (
                            SELECT 1 FROM public.teams t
                            WHERE t.id::text = channel_id
                        )
                    )
                );
        END IF;

        IF NOT EXISTS (
            SELECT 1 FROM pg_policies
            WHERE schemaname = 'public' AND tablename = 'chat_messages' AND policyname = 'chat_messages_strict_channel_insert'
        ) THEN
            CREATE POLICY chat_messages_strict_channel_insert ON public.chat_messages
                FOR INSERT WITH CHECK (
                    auth.uid() IS NOT NULL
                    AND (
                        channel_type = 'GLOBAL'
                        OR (
                            channel_type = 'DIRECT'
                            AND EXISTS (
                                SELECT 1 FROM public.users u
                                WHERE u.id = auth.uid()
                                  AND (
                                      LOWER(channel_id) LIKE 'dm_' || LOWER(u.id::text) || '__%'
                                      OR LOWER(channel_id) LIKE 'dm_%__' || LOWER(u.id::text)
                                      OR LOWER(channel_id) LIKE 'dm_' || LOWER(REPLACE(COALESCE(u.free_fire_ign, ''), ' ', '_')) || '__%'
                                      OR LOWER(channel_id) LIKE 'dm_%__' || LOWER(REPLACE(COALESCE(u.free_fire_ign, ''), ' ', '_'))
                                  )
                            )
                        )
                        OR channel_type = 'TEAM'
                    )
                );
        END IF;
    END IF;
END $$;

