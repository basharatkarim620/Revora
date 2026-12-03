-- ============================================================================
-- REVORA v1.2.6 PART 2 — READ-ONLY REVORA AI CONTEXT & CHAT INDEXES
-- File: supabase/migrations/20261202_revora_v1_2_6_part2_revora_ai.sql
--
-- Notes:
--   - Additive and strictly non-destructive (no drops, no destructive alters).
--   - Uses exact production column names from tournaments, championships,
--     tournament_matches, tournament_results, and chat_messages.
--   - Exposes ONLY public, non-sensitive tournament/championship/match fields
--     (never exposes room credentials, emails, phones, UPI/UTR, or private chats).
--   - Designed to support `supabase/functions/revora-ai-assistant/index.ts`.
-- ============================================================================

-- 1. Helpful read indexes for fast chat & public schedule lookups
CREATE INDEX IF NOT EXISTS idx_chat_messages_channel_created_at
    ON public.chat_messages (channel_type, channel_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_tournaments_status_start_time
    ON public.tournaments (status, start_time ASC);

CREATE INDEX IF NOT EXISTS idx_championships_status_created_at
    ON public.championships (status, created_at DESC);

-- 2. Strictly read-only STABLE helper RPC returning public non-PII tournament &
--    championship overview JSON for authenticated Revora AI queries.
CREATE OR REPLACE FUNCTION public.get_revora_ai_public_snapshot()
RETURNS jsonb
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = public
AS $$
    SELECT jsonb_build_object(
        'read_only', true,
        'generated_at', now(),
        'tournaments', COALESCE((
            SELECT jsonb_agg(t_row)
            FROM (
                SELECT
                    t.id,
                    t.title,
                    t.game_mode,
                    t.match_type,
                    t.map,
                    t.entry_fee_ac,
                    t.prize_pool_ac,
                    t.per_kill_ac,
                    t.max_slots,
                    t.registered_slots,
                    t.status,
                    t.start_time
                FROM public.tournaments t
                WHERE UPPER(COALESCE(t.status, '')) NOT IN ('DRAFT', 'CANCELLED')
                ORDER BY t.start_time ASC NULLS LAST
                LIMIT 20
            ) t_row
        ), '[]'::jsonb),
        'championships', COALESCE((
            SELECT jsonb_agg(c_row)
            FROM (
                SELECT
                    c.id,
                    COALESCE(NULLIF(to_jsonb(c)->>'name', ''), to_jsonb(c)->>'title', '') AS title,
                    COALESCE(to_jsonb(c)->>'subtitle', '') AS subtitle,
                    COALESCE(to_jsonb(c)->>'game_mode', 'SQUAD') AS game_mode,
                    COALESCE(to_jsonb(c)->>'match_type', to_jsonb(c)->>'format', 'MULTI_STAGE') AS match_type,
                    COALESCE(to_jsonb(c)->>'map_name', 'Prime Arena') AS map_name,
                    COALESCE((to_jsonb(c)->>'entry_fee_ac')::int, 0) AS entry_fee_ac,
                    COALESCE(
                        NULLIF((to_jsonb(c)->>'prize_pool_ac')::int, 0),
                        ROUND(COALESCE((to_jsonb(c)->>'total_prize_pool_inr')::numeric, 0))::int,
                        0
                    ) AS prize_pool_ac,
                    COALESCE(NULLIF(to_jsonb(c)->>'max_teams', '')::int, 12) AS max_teams,
                    COALESCE(NULLIF(to_jsonb(c)->>'stage_count', '')::int, 1) AS stage_count,
                    COALESCE(NULLIF(to_jsonb(c)->>'expected_match_count', '')::int, 1) AS expected_match_count,
                    COALESCE((to_jsonb(c)->>'registered_teams')::int, 0) AS registered_teams,
                    c.status,
                    to_jsonb(c)->>'start_time' AS start_time
                FROM public.championships c
                WHERE UPPER(COALESCE(c.status, '')) NOT IN ('DRAFT', 'CANCELLED')
                ORDER BY c.created_at DESC NULLS LAST
                LIMIT 12
            ) c_row
        ), '[]'::jsonb)
    );
$$;

REVOKE ALL ON FUNCTION public.get_revora_ai_public_snapshot() FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.get_revora_ai_public_snapshot() TO authenticated;
