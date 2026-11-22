-- =============================================================================
-- REVORA PRODUCTION RECONCILIATION MIGRATION (COMPLETE & VERIFIED)
-- File: supabase/migrations/20261026_revora_production_reconciliation.sql
--
-- Purpose:
--   Reconciles the live Supabase PostgreSQL database with the finalized Revora
--   Android application across all security, ownership, wallet, notification,
--   banner, and storage subsystems.
--
-- Safety Guarantees:
--   1. Idempotent & Non-Destructive: Preserves all existing users, wallets,
--      ledger entries, deposits, withdrawals, tournaments, and registrations.
--   2. Strict Least-Privilege Room Credential Security:
--      - Revokes table-level SELECT and TRUNCATE from PUBLIC, anon, authenticated
--        on public.tournaments and public.tournament_matches before granting
--        column-level SELECT ONLY on non-sensitive columns.
--      - Explicitly revokes SELECT on room_id and room_password from PUBLIC, anon,
--        and authenticated.
--      - Protects access via security-definer RPCs `get_tournament_room_access`
--        and `get_tournament_match_room_access`.
--   3. Per-Tournament Organizer Ownership (`organizer_id UUID`):
--      - Safely converts public.tournaments.organizer_id to UUID if existing
--        as TEXT, validating existing values and attaching foreign key.
--      - Enforces ownership server-side via trigger, helper functions, and
--        strict RLS policies.
--   4. Financial & Reward Integrity:
--      - Drops obsolete 20261011 function overloads.
--      - Ensures `cancel_tournament`, `cancel_tournament_match`,
--        `distribute_match_results_and_rewards`, and
--        `admin_mark_withdrawal_processing` use consistent integer AC units,
--        strict registration validation, and idempotency protection.
-- =============================================================================

BEGIN;

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- =============================================================================
-- 0. DROP OBSOLETE 20261011 FUNCTION OVERLOADS & LEGACY PERMISSIVE POLICIES
-- =============================================================================

DROP FUNCTION IF EXISTS public.process_verified_deposit(TEXT, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.deduct_tournament_entry_fee(UUID, TEXT, INT, TEXT);
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'wallet_tx_type') THEN
        EXECUTE 'DROP FUNCTION IF EXISTS public.credit_tournament_reward(UUID, TEXT, INT, wallet_tx_type, TEXT, TEXT)';
    END IF;
END;
$$;

DROP POLICY IF EXISTS "Users can initiate deposit order" ON public.wallet_deposits;
DROP POLICY IF EXISTS "Admins can manage refund requests" ON public.refund_requests;

-- Revoke dangerous TRUNCATE privileges that `GRANT ALL` in 20261014 gave to authenticated
REVOKE TRUNCATE, REFERENCES, TRIGGER ON ALL TABLES IN SCHEMA public FROM PUBLIC, anon, authenticated;

-- =============================================================================
-- 1. USERS SCHEMA HARDENING & ATOMIC SIGN-UP TRIGGER
-- =============================================================================

ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS mobile_number TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS is_banned BOOLEAN NOT NULL DEFAULT false;

-- Backfill mobile_number from auth.users metadata if blank
UPDATE public.users u
SET mobile_number = COALESCE(
        NULLIF(TRIM(au.raw_user_meta_data->>'mobile_number'), ''),
        NULLIF(TRIM(au.raw_user_meta_data->>'phone'), ''),
        u.mobile_number
    ),
    updated_at = timezone('utc'::text, now())
FROM auth.users au
WHERE u.id = au.id
  AND (u.mobile_number IS NULL OR TRIM(u.mobile_number) = '')
  AND (
      NULLIF(TRIM(au.raw_user_meta_data->>'mobile_number'), '') IS NOT NULL
      OR NULLIF(TRIM(au.raw_user_meta_data->>'phone'), '') IS NOT NULL
  );

CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    RETURN EXISTS (
        SELECT 1
        FROM public.users
        WHERE id = auth.uid()
          AND role = 'ADMIN'
          AND is_banned = false
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.is_organizer_or_admin()
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    RETURN EXISTS (
        SELECT 1
        FROM public.users
        WHERE id = auth.uid()
          AND role IN ('ADMIN', 'ORGANIZER')
          AND is_banned = false
    );
END;
$$;

CREATE OR REPLACE FUNCTION public.handle_new_auth_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_raw_meta JSONB := COALESCE(new.raw_user_meta_data, '{}'::jsonb);
    v_full_name TEXT := COALESCE(v_raw_meta->>'full_name', v_raw_meta->>'name', '');
    v_requested_username TEXT := COALESCE(v_raw_meta->>'username', '');
    v_base_username TEXT;
    v_final_username TEXT;
    v_attempts INT := 0;
    v_ign TEXT := COALESCE(v_raw_meta->>'free_fire_ign', 'Survivor');
    v_uid TEXT := COALESCE(v_raw_meta->>'free_fire_uid', '');
    v_mode TEXT := COALESCE(v_raw_meta->>'preferred_mode', 'SQUAD');
    v_team TEXT := COALESCE(v_raw_meta->>'team_name', '');
    v_mobile TEXT := COALESCE(
        NULLIF(TRIM(v_raw_meta->>'mobile_number'), ''),
        NULLIF(TRIM(v_raw_meta->>'phone'), ''),
        COALESCE(new.phone, '')
    );
BEGIN
    IF v_mode NOT IN ('SOLO', 'DUO', 'SQUAD') THEN
        v_mode := 'SQUAD';
    END IF;

    IF v_requested_username IS NULL OR length(trim(v_requested_username)) < 3 THEN
        v_base_username := 'player_' || substring(replace(new.id::text, '-', ''), 1, 8);
    ELSE
        v_base_username := regexp_replace(trim(v_requested_username), '[^a-zA-Z0-9_-]', '', 'g');
        IF length(v_base_username) < 3 THEN
            v_base_username := 'player_' || substring(replace(new.id::text, '-', ''), 1, 8);
        END IF;
    END IF;

    v_final_username := v_base_username;
    WHILE EXISTS (SELECT 1 FROM public.users WHERE username = v_final_username AND id != new.id) AND v_attempts < 20 LOOP
        v_attempts := v_attempts + 1;
        v_final_username := substring(v_base_username from 1 for 18) || '_' || substring(md5(new.id::text || v_attempts::text) from 1 for 4);
    END LOOP;

    INSERT INTO public.users (
        id, email, full_name, username, free_fire_ign, free_fire_uid,
        preferred_mode, team_name, mobile_number, role, wallet_balance, created_at, updated_at
    ) VALUES (
        new.id,
        COALESCE(new.email, ''),
        v_full_name,
        v_final_username,
        v_ign,
        v_uid,
        v_mode,
        v_team,
        v_mobile,
        'PLAYER',
        0,
        timezone('utc'::text, now()),
        timezone('utc'::text, now())
    )
    ON CONFLICT (id) DO UPDATE SET
        email = CASE WHEN EXCLUDED.email <> '' THEN EXCLUDED.email ELSE public.users.email END,
        mobile_number = CASE WHEN EXCLUDED.mobile_number <> '' THEN EXCLUDED.mobile_number ELSE public.users.mobile_number END,
        updated_at = timezone('utc'::text, now());

    INSERT INTO public.wallet_accounts (
        user_id, currency_code, available_balance, pending_balance, created_at, updated_at
    ) VALUES (
        new.id, 'AC', 0, 0, timezone('utc'::text, now()), timezone('utc'::text, now())
    )
    ON CONFLICT (user_id, currency_code) DO NOTHING;

    RETURN new;
END;
$$;

REVOKE ALL ON FUNCTION public.handle_new_auth_user() FROM PUBLIC, anon, authenticated;

-- Protect sensitive columns on public.users from self-modification
CREATE OR REPLACE FUNCTION public.protect_user_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_is_trusted_fin TEXT := current_setting('arenax.financial_operation', true);
    v_is_trusted_admin TEXT := current_setting('arenax.trusted_admin_action', true);
    v_jwt_role TEXT := COALESCE(auth.jwt() ->> 'role', '');
    v_is_superuser BOOLEAN := (
        session_user IN ('postgres', 'supabase_admin', 'supabase_auth_admin')
        OR v_jwt_role = 'service_role'
    );
BEGIN
    IF NEW.id IS DISTINCT FROM OLD.id THEN
        RAISE EXCEPTION 'Unauthorized: Cannot modify user primary key.';
    END IF;

    IF v_is_superuser THEN
        NEW.updated_at := timezone('utc'::text, now());
        RETURN NEW;
    END IF;

    IF NEW.role IS DISTINCT FROM OLD.role THEN
        IF NOT (v_is_trusted_admin = 'true' AND public.is_admin()) THEN
            RAISE EXCEPTION 'Unauthorized: You cannot change your account role.';
        END IF;
    END IF;

    IF NEW.wallet_balance IS DISTINCT FROM OLD.wallet_balance THEN
        IF v_is_trusted_fin IS DISTINCT FROM 'true' THEN
            IF public.is_admin() THEN
                RAISE EXCEPTION 'Direct wallet_balance edits are prohibited. Use official wallet RPCs.';
            ELSE
                RAISE EXCEPTION 'Unauthorized: Direct wallet balance modification is forbidden.';
            END IF;
        END IF;
    END IF;

    IF NEW.is_banned IS DISTINCT FROM OLD.is_banned THEN
        IF NOT public.is_admin() THEN
            RAISE EXCEPTION 'Unauthorized: Cannot alter account ban status.';
        END IF;
    END IF;

    IF NEW.booyah_count IS DISTINCT FROM OLD.booyah_count
       OR NEW.total_matches IS DISTINCT FROM OLD.total_matches
       OR NEW.total_kills IS DISTINCT FROM OLD.total_kills THEN
        IF v_is_trusted_fin IS DISTINCT FROM 'true' AND NOT public.is_admin() THEN
            RAISE EXCEPTION 'Unauthorized: Combat statistics are managed exclusively by match result verification.';
        END IF;
    END IF;

    NEW.updated_at := timezone('utc'::text, now());
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.protect_user_fields() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_protect_user_fields ON public.users;
CREATE TRIGGER trg_protect_user_fields
    BEFORE UPDATE ON public.users
    FOR EACH ROW
    EXECUTE FUNCTION public.protect_user_fields();

-- =============================================================================
-- 2. WALLET SETTINGS SOCIAL & SUPPORT COLUMNS + ADMIN UPSERT POLICY
-- =============================================================================

ALTER TABLE public.wallet_settings
    ADD COLUMN IF NOT EXISTS support_email TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS whatsapp_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS telegram_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS instagram_url TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS youtube_url TEXT NOT NULL DEFAULT '';

INSERT INTO public.wallet_settings (
    id, conversion_rate, min_deposit_inr, max_deposit_inr,
    min_withdrawal_ac, max_withdrawal_ac, is_deposit_enabled,
    is_withdrawal_enabled, is_coin_entry_enabled, is_reward_credit_enabled,
    admin_upi_id, admin_payee_name, admin_qr_code_url,
    deposit_instructions, withdrawal_instructions, updated_at
) VALUES (
    'default', 10, 10, 5000,
    100, 10000, true,
    true, true, true,
    'revora.esports@upi', 'Revora Official', '',
    'Send INR via UPI to our official VPA and enter the 12-digit UTR / Reference number for verification.',
    'Withdrawals are processed within 2-24 hours directly to your submitted UPI ID.',
    timezone('utc'::text, now())
) ON CONFLICT (id) DO NOTHING;

GRANT SELECT ON public.wallet_settings TO anon, authenticated, service_role;
GRANT INSERT, UPDATE ON public.wallet_settings TO authenticated, service_role;

DROP POLICY IF EXISTS "Anyone can view wallet settings" ON public.wallet_settings;
CREATE POLICY "Anyone can view wallet settings"
    ON public.wallet_settings FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "Only Admins can modify wallet settings" ON public.wallet_settings;
CREATE POLICY "Only Admins can modify wallet settings"
    ON public.wallet_settings FOR ALL
    TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

-- =============================================================================
-- 3. TOURNAMENT OWNERSHIP (`organizer_id UUID`) & STRICT AUTHORIZATION
-- =============================================================================

-- Safely inspect and convert `organizer_id` to UUID on `public.tournaments`
DO $$
DECLARE
    v_col_type TEXT;
BEGIN
    SELECT data_type INTO v_col_type
    FROM information_schema.columns
    WHERE table_schema = 'public'
      AND table_name = 'tournaments'
      AND column_name = 'organizer_id';

    IF v_col_type IS NULL THEN
        ALTER TABLE public.tournaments
            ADD COLUMN IF NOT EXISTS organizer_id UUID REFERENCES public.users(id) ON DELETE SET NULL;
    ELSIF v_col_type <> 'uuid' THEN
        -- Drop dependent view temporarily if it references organizer_id
        DROP VIEW IF EXISTS public.tournaments_public;

        -- Clean non-UUID values or values not present in public.users before converting TEXT -> UUID
        UPDATE public.tournaments
        SET organizer_id = NULL
        WHERE organizer_id IS NOT NULL
          AND (
              TRIM(organizer_id::text) !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
              OR NOT EXISTS (
                  SELECT 1 FROM public.users u WHERE u.id::text = TRIM(public.tournaments.organizer_id::text)
              )
          );

        ALTER TABLE public.tournaments
            ALTER COLUMN organizer_id TYPE UUID
            USING CASE
                WHEN organizer_id IS NOT NULL
                     AND TRIM(organizer_id::text) ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                THEN TRIM(organizer_id::text)::UUID
                ELSE NULL
            END;
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'fk_tournaments_organizer_id'
          AND conrelid = 'public.tournaments'::regclass
    ) THEN
        ALTER TABLE public.tournaments
            ADD CONSTRAINT fk_tournaments_organizer_id
            FOREIGN KEY (organizer_id) REFERENCES public.users(id) ON DELETE SET NULL;
    END IF;
END;
$$;

CREATE INDEX IF NOT EXISTS idx_tournaments_organizer_id
    ON public.tournaments(organizer_id);

-- Server-side tournament creation idempotency key (never keyed on title alone so distinct tournaments may share a title)
ALTER TABLE public.tournaments
    ADD COLUMN IF NOT EXISTS idempotency_key TEXT;

UPDATE public.tournaments
SET idempotency_key = id::text
WHERE idempotency_key IS NULL OR btrim(idempotency_key) = '';

CREATE UNIQUE INDEX IF NOT EXISTS uq_tournaments_idempotency_key
    ON public.tournaments(idempotency_key)
    WHERE idempotency_key IS NOT NULL AND btrim(idempotency_key) <> '';

-- Expand tournament_matches.status CHECK constraint to support 'READY'
ALTER TABLE public.tournament_matches
    DROP CONSTRAINT IF EXISTS tournament_matches_status_check;

ALTER TABLE public.tournament_matches
    CHECK (status IN ('PENDING', 'READY', 'LIVE', 'FINISHED', 'ABANDONED'));

-- Enforce uniqueness of match_number per tournament to prevent duplicate match generation
CREATE UNIQUE INDEX IF NOT EXISTS uq_tournament_matches_tournament_match_number
    ON public.tournament_matches(tournament_id, match_number);

-- Authoritative Ownership Helper
CREATE OR REPLACE FUNCTION public.can_manage_tournament(p_tournament_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_role TEXT;
    v_banned BOOLEAN;
BEGIN
    IF v_uid IS NULL OR p_tournament_id IS NULL THEN
        RETURN false;
    END IF;

    SELECT role, is_banned
    INTO v_role, v_banned
    FROM public.users
    WHERE id = v_uid;

    IF v_role IS NULL OR COALESCE(v_banned, false) = true THEN
        RETURN false;
    END IF;

    IF v_role = 'ADMIN' THEN
        RETURN EXISTS (SELECT 1 FROM public.tournaments WHERE id = p_tournament_id);
    END IF;

    IF v_role = 'ORGANIZER' THEN
        RETURN EXISTS (
            SELECT 1
            FROM public.tournaments t
            WHERE t.id = p_tournament_id
              AND t.organizer_id IS NOT NULL
              AND t.organizer_id = v_uid
        );
    END IF;

    RETURN false;
END;
$$;

CREATE OR REPLACE FUNCTION public.can_manage_tournament(p_tournament_id TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_tour_uuid UUID;
BEGIN
    IF p_tournament_id IS NULL OR TRIM(p_tournament_id) = '' THEN
        RETURN false;
    END IF;
    BEGIN
        v_tour_uuid := p_tournament_id::UUID;
    EXCEPTION WHEN OTHERS THEN
        RETURN false;
    END;
    RETURN public.can_manage_tournament(v_tour_uuid);
END;
$$;

-- Trigger to enforce tournament ownership rules
CREATE OR REPLACE FUNCTION public.enforce_tournament_organizer_ownership()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_role TEXT;
    v_banned BOOLEAN;
    v_jwt_role TEXT := COALESCE(auth.jwt() ->> 'role', '');
    v_is_reg_slot_op TEXT := current_setting('arenax.registration_slot_operation', true);
BEGIN
    IF session_user IN ('postgres', 'supabase_admin') OR v_jwt_role = 'service_role' THEN
        NEW.updated_at := timezone('utc'::text, now());
        RETURN NEW;
    END IF;

    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required to create or modify tournaments.';
    END IF;

    SELECT role, is_banned
    INTO v_role, v_banned
    FROM public.users
    WHERE id = v_uid;

    -- Allow controlled registered_slots increment performed inside deduct_tournament_entry_fee()
    IF TG_OP = 'UPDATE'
       AND v_is_reg_slot_op = 'true'
       AND v_role IS NOT NULL
       AND COALESCE(v_banned, false) = false
       AND NEW.registered_slots = OLD.registered_slots + 1
       AND NEW.id IS NOT DISTINCT FROM OLD.id
       AND NEW.title IS NOT DISTINCT FROM OLD.title
       AND NEW.game_mode IS NOT DISTINCT FROM OLD.game_mode
       AND NEW.map IS NOT DISTINCT FROM OLD.map
       AND NEW.match_type IS NOT DISTINCT FROM OLD.match_type
       AND NEW.entry_fee_ac IS NOT DISTINCT FROM OLD.entry_fee_ac
       AND NEW.prize_pool_ac IS NOT DISTINCT FROM OLD.prize_pool_ac
       AND NEW.per_kill_ac IS NOT DISTINCT FROM OLD.per_kill_ac
       AND NEW.max_slots IS NOT DISTINCT FROM OLD.max_slots
       AND NEW.status IS NOT DISTINCT FROM OLD.status
       AND NEW.start_time IS NOT DISTINCT FROM OLD.start_time
       AND NEW.room_id IS NOT DISTINCT FROM OLD.room_id
       AND NEW.room_password IS NOT DISTINCT FROM OLD.room_password
       AND NEW.room_released IS NOT DISTINCT FROM OLD.room_released
       AND NEW.rules IS NOT DISTINCT FROM OLD.rules
       AND NEW.banner_url IS NOT DISTINCT FROM OLD.banner_url
       AND NEW.reward_notes IS NOT DISTINCT FROM OLD.reward_notes
       AND NEW.organizer_id IS NOT DISTINCT FROM OLD.organizer_id
       AND EXISTS (
           SELECT 1
           FROM public.registrations r
           WHERE r.tournament_id = OLD.id
             AND r.user_id = v_uid
             AND r.status = 'CONFIRMED'
       )
    THEN
        NEW.updated_at := timezone('utc'::text, now());
        RETURN NEW;
    END IF;

    IF v_role IS NULL OR COALESCE(v_banned, false) = true OR v_role NOT IN ('ADMIN', 'ORGANIZER') THEN
        RAISE EXCEPTION 'Unauthorized: Only active Administrators or Organizers can manage tournaments.';
    END IF;

    IF TG_OP = 'INSERT' THEN
        IF NEW.status = 'CANCELLED' THEN
            RAISE EXCEPTION 'Cannot create a tournament directly in CANCELLED status.';
        END IF;

        NEW.idempotency_key := COALESCE(NULLIF(btrim(NEW.idempotency_key), ''), NEW.id::text);

        IF v_role = 'ORGANIZER' THEN
            NEW.organizer_id := v_uid;
        ELSIF v_role = 'ADMIN' THEN
            IF NEW.organizer_id IS NOT NULL THEN
                IF NOT EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = NEW.organizer_id
                      AND u.role IN ('ADMIN', 'ORGANIZER')
                      AND u.is_banned = false
                ) THEN
                    RAISE EXCEPTION 'Invalid organizer_id: Target user must be an active ADMIN or ORGANIZER.';
                END IF;
            ELSE
                NEW.organizer_id := v_uid;
            END IF;
        END IF;
        NEW.updated_at := timezone('utc'::text, now());
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        -- Unconditionally prevent reopening a cancelled tournament
        IF OLD.status = 'CANCELLED' AND NEW.status IS DISTINCT FROM OLD.status THEN
            RAISE EXCEPTION 'Cancelled tournaments cannot be reopened.';
        END IF;

        -- Prevent direct cancellation bypassing cancel_tournament() RPC
        IF NEW.status = 'CANCELLED'
           AND NEW.status IS DISTINCT FROM OLD.status
           AND (
               current_setting('arenax.cancellation_operation', true) IS DISTINCT FROM 'true'
               OR NOT public.can_manage_tournament(OLD.id)
           )
        THEN
            RAISE EXCEPTION 'Direct tournament cancellation is forbidden. You must call cancel_tournament() to ensure participant entry fees are refunded.';
        END IF;

        -- Prevent changing entry_fee_ac after participants have registered
        IF NEW.entry_fee_ac IS DISTINCT FROM OLD.entry_fee_ac
           AND (
               OLD.registered_slots > 0
               OR EXISTS (
                   SELECT 1
                   FROM public.registrations r
                   WHERE r.tournament_id = OLD.id
                     AND r.status = 'CONFIRMED'
               )
           )
        THEN
            RAISE EXCEPTION 'Cannot change entry_fee_ac after participants have registered.';
        END IF;

        IF v_role = 'ORGANIZER' THEN
            IF OLD.organizer_id IS NULL OR OLD.organizer_id <> v_uid THEN
                RAISE EXCEPTION 'Unauthorized: Organizers can only modify tournaments assigned to them.';
            END IF;
            IF NEW.organizer_id IS DISTINCT FROM OLD.organizer_id THEN
                RAISE EXCEPTION 'Unauthorized: Only Administrators can reassign tournament ownership.';
            END IF;
        ELSIF v_role = 'ADMIN' THEN
            IF NEW.organizer_id IS DISTINCT FROM OLD.organizer_id AND NEW.organizer_id IS NOT NULL THEN
                IF NOT EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = NEW.organizer_id
                      AND u.role IN ('ADMIN', 'ORGANIZER')
                      AND u.is_banned = false
                ) THEN
                    RAISE EXCEPTION 'Invalid organizer_id: Target user must be an active ADMIN or ORGANIZER.';
                END IF;
            END IF;
        END IF;
        NEW.updated_at := timezone('utc'::text, now());
        RETURN NEW;
    END IF;

    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_tournament_organizer_ownership() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_enforce_tournament_organizer_ownership ON public.tournaments;
CREATE TRIGGER trg_enforce_tournament_organizer_ownership
    BEFORE INSERT OR UPDATE ON public.tournaments
    FOR EACH ROW
    EXECUTE FUNCTION public.enforce_tournament_organizer_ownership();

-- Drop legacy broad policies on `public.tournaments` and replace with ownership-scoped RLS
DROP POLICY IF EXISTS "Anyone can view tournaments" ON public.tournaments;
DROP POLICY IF EXISTS "Only Admins can modify tournaments" ON public.tournaments;
DROP POLICY IF EXISTS "Public can view tournaments" ON public.tournaments;
DROP POLICY IF EXISTS "Admins and Organizers can manage tournaments" ON public.tournaments;
DROP POLICY IF EXISTS "tournaments_select_public" ON public.tournaments;
DROP POLICY IF EXISTS "tournaments_insert_authorized" ON public.tournaments;
DROP POLICY IF EXISTS "tournaments_update_authorized" ON public.tournaments;
DROP POLICY IF EXISTS "tournaments_delete_authorized" ON public.tournaments;

CREATE POLICY "tournaments_select_public"
    ON public.tournaments FOR SELECT
    USING (true);

CREATE POLICY "tournaments_insert_authorized"
    ON public.tournaments FOR INSERT
    TO authenticated
    WITH CHECK (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND (organizer_id IS NULL OR organizer_id = auth.uid())
        )
    );

CREATE POLICY "tournaments_update_authorized"
    ON public.tournaments FOR UPDATE
    TO authenticated
    USING (public.can_manage_tournament(id))
    WITH CHECK (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND organizer_id = auth.uid()
        )
    );

CREATE POLICY "tournaments_delete_authorized"
    ON public.tournaments FOR DELETE
    TO authenticated
    USING (public.can_manage_tournament(id));

-- Drop legacy broad policies on `public.tournament_matches` and replace with parent-ownership RLS
DROP POLICY IF EXISTS "Anyone can view tournament matches" ON public.tournament_matches;
DROP POLICY IF EXISTS "Only Admins can modify tournament matches" ON public.tournament_matches;
DROP POLICY IF EXISTS "Public can view tournament matches" ON public.tournament_matches;
DROP POLICY IF EXISTS "Admins and Organizers can manage matches" ON public.tournament_matches;
DROP POLICY IF EXISTS "tournament_matches_select_public" ON public.tournament_matches;
DROP POLICY IF EXISTS "tournament_matches_insert_authorized" ON public.tournament_matches;
DROP POLICY IF EXISTS "tournament_matches_update_authorized" ON public.tournament_matches;
DROP POLICY IF EXISTS "tournament_matches_delete_authorized" ON public.tournament_matches;

CREATE POLICY "tournament_matches_select_public"
    ON public.tournament_matches FOR SELECT
    USING (true);

CREATE POLICY "tournament_matches_insert_authorized"
    ON public.tournament_matches FOR INSERT
    TO authenticated
    WITH CHECK (public.can_manage_tournament(tournament_id));

CREATE POLICY "tournament_matches_update_authorized"
    ON public.tournament_matches FOR UPDATE
    TO authenticated
    USING (public.can_manage_tournament(tournament_id))
    WITH CHECK (public.can_manage_tournament(tournament_id));

CREATE POLICY "tournament_matches_delete_authorized"
    ON public.tournament_matches FOR DELETE
    TO authenticated
    USING (public.can_manage_tournament(tournament_id));

-- Admin RPC to assign or transfer tournament ownership
CREATE OR REPLACE FUNCTION public.admin_assign_tournament_organizer(
    p_tournament_id UUID,
    p_organizer_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin_id UUID := auth.uid();
    v_tourn public.tournaments%ROWTYPE;
    v_target_user public.users%ROWTYPE;
BEGIN
    IF NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Administrator privileges required to assign tournament organizers.';
    END IF;

    SELECT * INTO v_tourn
    FROM public.tournaments
    WHERE id = p_tournament_id
    FOR UPDATE;

    IF v_tourn.id IS NULL THEN
        RAISE EXCEPTION 'Tournament % not found.', p_tournament_id;
    END IF;

    IF p_organizer_id IS NOT NULL THEN
        SELECT * INTO v_target_user
        FROM public.users
        WHERE id = p_organizer_id;

        IF v_target_user.id IS NULL THEN
            RAISE EXCEPTION 'Target user % not found.', p_organizer_id;
        END IF;

        IF v_target_user.is_banned THEN
            RAISE EXCEPTION 'Cannot assign tournament to a banned user.';
        END IF;

        IF v_target_user.role NOT IN ('ADMIN', 'ORGANIZER') THEN
            RAISE EXCEPTION 'Target user must have ORGANIZER or ADMIN role (current role: %).', v_target_user.role;
        END IF;
    END IF;

    UPDATE public.tournaments
    SET organizer_id = p_organizer_id,
        updated_at = timezone('utc'::text, now())
    WHERE id = p_tournament_id;

    INSERT INTO public.financial_audit_logs (
        actor_id,
        action,
        target_entity,
        target_id,
        details
    ) VALUES (
        v_admin_id,
        'ASSIGN_TOURNAMENT_ORGANIZER',
        'tournaments',
        p_tournament_id,
        jsonb_build_object(
            'previous_organizer_id', v_tourn.organizer_id,
            'new_organizer_id', p_organizer_id,
            'tournament_title', v_tourn.title
        )
    );

    RETURN jsonb_build_object(
        'success', true,
        'tournament_id', p_tournament_id,
        'organizer_id', p_organizer_id
    );
END;
$$;

-- =============================================================================
-- 4. ROOM CREDENTIAL COLUMN-LEVEL PRIVILEGE SECURITY & PROTECTED RPCs
-- =============================================================================

-- First revoke ALL table-level privileges from PUBLIC, anon, and authenticated
-- so that table-level SELECT does not override column-level SELECT restrictions.
REVOKE ALL ON TABLE public.tournaments FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.tournament_matches FROM PUBLIC, anon, authenticated;

-- Grant SELECT ONLY on non-sensitive columns
GRANT SELECT (
    id,
    title,
    game_mode,
    map,
    match_type,
    entry_fee_ac,
    prize_pool_ac,
    per_kill_ac,
    max_slots,
    registered_slots,
    status,
    start_time,
    room_released,
    rules,
    banner_url,
    reward_notes,
    organizer_id,
    created_at,
    updated_at
) ON public.tournaments TO anon, authenticated;

GRANT INSERT, UPDATE, DELETE ON public.tournaments TO authenticated;
GRANT ALL ON TABLE public.tournaments TO service_role;

REVOKE SELECT (room_id, room_password) ON public.tournaments FROM PUBLIC, anon, authenticated;

GRANT SELECT (
    id,
    tournament_id,
    match_number,
    map_name,
    status,
    start_time,
    created_at
) ON public.tournament_matches TO anon, authenticated;

GRANT INSERT, UPDATE, DELETE ON public.tournament_matches TO authenticated;
GRANT ALL ON TABLE public.tournament_matches TO service_role;

REVOKE SELECT (room_id, room_password) ON public.tournament_matches FROM PUBLIC, anon, authenticated;

-- Protected RPC 1: `get_tournament_room_access(p_tournament_id UUID)`
CREATE OR REPLACE FUNCTION public.get_tournament_room_access(p_tournament_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_user_role TEXT;
    v_user_banned BOOLEAN := false;
    v_tourn public.tournaments%ROWTYPE;
    v_is_registered BOOLEAN := false;
    v_can_manage BOOLEAN := false;
    v_matches_json JSONB := '[]'::jsonb;
    v_any_match_released BOOLEAN := false;
    v_fallback_room_id TEXT := '';
    v_fallback_room_password TEXT := '';
BEGIN
    IF v_user_id IS NULL THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'message', 'Authentication required to view room credentials.'
        );
    END IF;

    SELECT * INTO v_tourn
    FROM public.tournaments
    WHERE id = p_tournament_id;

    IF v_tourn.id IS NULL THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'message', 'Tournament not found.'
        );
    END IF;

    SELECT role, COALESCE(is_banned, false)
    INTO v_user_role, v_user_banned
    FROM public.users
    WHERE id = v_user_id;

    IF v_user_banned THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'message', 'Account is suspended.'
        );
    END IF;

    v_can_manage := public.can_manage_tournament(p_tournament_id);

    -- 1. Authorized Management Access (Admin or Owning Organizer)
    IF v_can_manage THEN
        SELECT COALESCE(
            jsonb_agg(
                jsonb_build_object(
                    'match_id', m.id,
                    'match_number', m.match_number,
                    'status', m.status,
                    'room_id', COALESCE(m.room_id, ''),
                    'room_password', COALESCE(m.room_password, ''),
                    'room_released', (COALESCE(v_tourn.room_released, false) OR (m.status IN ('READY', 'LIVE') AND COALESCE(TRIM(m.room_id), '') <> ''))
                )
                ORDER BY m.match_number ASC
            ),
            '[]'::jsonb
        )
        INTO v_matches_json
        FROM public.tournament_matches m
        WHERE m.tournament_id = p_tournament_id;

        SELECT COALESCE(m.room_id, ''), COALESCE(m.room_password, '')
        INTO v_fallback_room_id, v_fallback_room_password
        FROM public.tournament_matches m
        WHERE m.tournament_id = p_tournament_id
          AND COALESCE(TRIM(m.room_id), '') <> ''
        ORDER BY m.match_number ASC
        LIMIT 1;

        RETURN jsonb_build_object(
            'authorized', true,
            'can_manage', true,
            'organizer_id', v_tourn.organizer_id,
            'room_id', CASE WHEN COALESCE(TRIM(v_tourn.room_id), '') <> '' THEN v_tourn.room_id ELSE COALESCE(v_fallback_room_id, '') END,
            'room_password', CASE WHEN COALESCE(TRIM(v_tourn.room_id), '') <> '' THEN COALESCE(v_tourn.room_password, '') ELSE COALESCE(v_fallback_room_password, '') END,
            'room_released', COALESCE(v_tourn.room_released, false),
            'matches', v_matches_json
        );
    END IF;

    -- 2. Never release credentials to players if tournament is CANCELLED
    IF v_tourn.status = 'CANCELLED' THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'can_manage', false,
            'organizer_id', v_tourn.organizer_id,
            'message', 'This tournament has been cancelled.'
        );
    END IF;

    -- 3. Check if caller is a confirmed participant
    SELECT EXISTS (
        SELECT 1
        FROM public.registrations r
        WHERE r.tournament_id = p_tournament_id
          AND r.user_id = v_user_id
          AND r.status = 'CONFIRMED'
    ) INTO v_is_registered;

    IF NOT v_is_registered THEN
        IF v_user_role = 'ORGANIZER' THEN
            RETURN jsonb_build_object(
                'authorized', false,
                'can_manage', false,
                'organizer_id', v_tourn.organizer_id,
                'message', 'Unauthorized: Organizers can only manage or view unreleased room credentials for their own assigned tournaments.'
            );
        END IF;

        RETURN jsonb_build_object(
            'authorized', false,
            'can_manage', false,
            'message', 'Only confirmed registered players can view room credentials.'
        );
    END IF;

    -- 4. Check release conditions for players
    SELECT EXISTS (
        SELECT 1
        FROM public.tournament_matches m
        WHERE m.tournament_id = p_tournament_id
          AND m.status IN ('READY', 'LIVE')
          AND COALESCE(TRIM(m.room_id), '') <> ''
    ) INTO v_any_match_released;

    IF NOT COALESCE(v_tourn.room_released, false) AND NOT v_any_match_released THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'can_manage', false,
            'message', 'Room ID and Password will be released 15 minutes before the match start time.'
        );
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'match_id', m.id,
                'match_number', m.match_number,
                'status', m.status,
                'room_id', CASE WHEN v_tourn.room_released OR m.status IN ('READY', 'LIVE') THEN COALESCE(m.room_id, '') ELSE '' END,
                'room_password', CASE WHEN v_tourn.room_released OR m.status IN ('READY', 'LIVE') THEN COALESCE(m.room_password, '') ELSE '' END,
                'room_released', (COALESCE(v_tourn.room_released, false) OR (m.status IN ('READY', 'LIVE') AND COALESCE(TRIM(m.room_id), '') <> ''))
            )
            ORDER BY m.match_number ASC
        ),
        '[]'::jsonb
    )
    INTO v_matches_json
    FROM public.tournament_matches m
    WHERE m.tournament_id = p_tournament_id;

    SELECT COALESCE(m.room_id, ''), COALESCE(m.room_password, '')
    INTO v_fallback_room_id, v_fallback_room_password
    FROM public.tournament_matches m
    WHERE m.tournament_id = p_tournament_id
      AND (v_tourn.room_released OR m.status IN ('READY', 'LIVE'))
      AND COALESCE(TRIM(m.room_id), '') <> ''
    ORDER BY m.match_number ASC
    LIMIT 1;

    RETURN jsonb_build_object(
        'authorized', true,
        'can_manage', false,
        'organizer_id', v_tourn.organizer_id,
        'room_id', CASE
            WHEN v_tourn.room_released AND COALESCE(TRIM(v_tourn.room_id), '') <> '' THEN v_tourn.room_id
            ELSE COALESCE(v_fallback_room_id, '')
        END,
        'room_password', CASE
            WHEN v_tourn.room_released AND COALESCE(TRIM(v_tourn.room_id), '') <> '' THEN COALESCE(v_tourn.room_password, '')
            ELSE COALESCE(v_fallback_room_password, '')
        END,
        'room_released', true,
        'matches', v_matches_json
    );
END;
$$;

-- Protected RPC 2: `get_tournament_match_room_access(p_tournament_id UUID, p_match_id UUID DEFAULT NULL)`
CREATE OR REPLACE FUNCTION public.get_tournament_match_room_access(
    p_tournament_id UUID,
    p_match_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_user_role TEXT;
    v_user_banned BOOLEAN := false;
    v_tourn public.tournaments%ROWTYPE;
    v_match public.tournament_matches%ROWTYPE;
    v_can_manage BOOLEAN := false;
    v_is_registered BOOLEAN := false;
    v_match_released BOOLEAN := false;
BEGIN
    IF v_user_id IS NULL THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'message', 'Authentication required to view match room credentials.'
        );
    END IF;

    IF p_match_id IS NULL THEN
        RETURN public.get_tournament_room_access(p_tournament_id);
    END IF;

    SELECT * INTO v_tourn
    FROM public.tournaments
    WHERE id = p_tournament_id;

    IF v_tourn.id IS NULL THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'message', 'Tournament not found.'
        );
    END IF;

    SELECT * INTO v_match
    FROM public.tournament_matches
    WHERE id = p_match_id
      AND tournament_id = p_tournament_id;

    IF v_match.id IS NULL THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'message', 'Match not found for this tournament.'
        );
    END IF;

    SELECT role, COALESCE(is_banned, false)
    INTO v_user_role, v_user_banned
    FROM public.users
    WHERE id = v_user_id;

    IF v_user_banned THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'message', 'Account is suspended.'
        );
    END IF;

    v_can_manage := public.can_manage_tournament(p_tournament_id);

    IF v_can_manage THEN
        RETURN jsonb_build_object(
            'authorized', true,
            'can_manage', true,
            'tournament_id', p_tournament_id,
            'organizer_id', v_tourn.organizer_id,
            'match_id', v_match.id,
            'match_number', v_match.match_number,
            'status', v_match.status,
            'room_id', CASE WHEN COALESCE(TRIM(v_match.room_id), '') <> '' THEN v_match.room_id ELSE COALESCE(v_tourn.room_id, '') END,
            'room_password', CASE WHEN COALESCE(TRIM(v_match.room_id), '') <> '' THEN v_match.room_password ELSE COALESCE(v_tourn.room_password, '') END,
            'room_released', (COALESCE(v_tourn.room_released, false) OR (v_match.status IN ('READY', 'LIVE') AND COALESCE(TRIM(v_match.room_id), '') <> ''))
        );
    END IF;

    IF v_tourn.status = 'CANCELLED' OR v_match.status = 'ABANDONED' THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'can_manage', false,
            'organizer_id', v_tourn.organizer_id,
            'message', 'This match or tournament has been cancelled.'
        );
    END IF;

    SELECT EXISTS (
        SELECT 1
        FROM public.registrations r
        WHERE r.tournament_id = p_tournament_id
          AND r.user_id = v_user_id
          AND r.status = 'CONFIRMED'
    ) INTO v_is_registered;

    IF NOT v_is_registered THEN
        IF v_user_role = 'ORGANIZER' THEN
            RETURN jsonb_build_object(
                'authorized', false,
                'can_manage', false,
                'organizer_id', v_tourn.organizer_id,
                'message', 'Unauthorized: Organizers can only manage or view unreleased match credentials for their own assigned tournaments.'
            );
        END IF;

        RETURN jsonb_build_object(
            'authorized', false,
            'can_manage', false,
            'message', 'Only confirmed registered players can view match room credentials.'
        );
    END IF;

    v_match_released := COALESCE(v_tourn.room_released, false)
        OR (v_match.status IN ('READY', 'LIVE') AND COALESCE(TRIM(v_match.room_id), '') <> '');

    IF NOT v_match_released THEN
        RETURN jsonb_build_object(
            'authorized', false,
            'can_manage', false,
            'message', 'Room ID and Password for this match have not been released yet.'
        );
    END IF;

    RETURN jsonb_build_object(
        'authorized', true,
        'can_manage', false,
        'tournament_id', p_tournament_id,
        'organizer_id', v_tourn.organizer_id,
        'match_id', v_match.id,
        'match_number', v_match.match_number,
        'status', v_match.status,
        'room_id', CASE WHEN COALESCE(TRIM(v_match.room_id), '') <> '' THEN v_match.room_id ELSE COALESCE(v_tourn.room_id, '') END,
        'room_password', CASE WHEN COALESCE(TRIM(v_match.room_id), '') <> '' THEN v_match.room_password ELSE COALESCE(v_tourn.room_password, '') END,
        'room_released', true
    );
END;
$$;

-- =============================================================================
-- 5. ATOMIC ADMIN WITHDRAWAL PROCESSING, CANCELLATION & REWARD DISTRIBUTION
-- =============================================================================

CREATE OR REPLACE FUNCTION public.admin_mark_withdrawal_processing(p_withdrawal_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin_id UUID := auth.uid();
    v_wth public.wallet_withdrawals%ROWTYPE;
BEGIN
    IF NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Administrator privileges required.';
    END IF;

    SELECT * INTO v_wth
    FROM public.wallet_withdrawals
    WHERE id = p_withdrawal_id
    FOR UPDATE;

    IF v_wth.id IS NULL THEN
        RAISE EXCEPTION 'Withdrawal % not found.', p_withdrawal_id;
    END IF;

    IF v_wth.status = 'PROCESSING' THEN
        RETURN jsonb_build_object(
            'success', true,
            'status', 'PROCESSING',
            'message', 'Withdrawal is already marked as PROCESSING (idempotent).'
        );
    END IF;

    IF v_wth.status != 'PENDING' THEN
        RAISE EXCEPTION 'Withdrawal cannot be marked PROCESSING because current status is %.', v_wth.status;
    END IF;

    UPDATE public.wallet_withdrawals
    SET status = 'PROCESSING',
        processed_by = v_admin_id,
        updated_at = timezone('utc'::text, now())
    WHERE id = p_withdrawal_id;

    RETURN jsonb_build_object(
        'success', true,
        'status', 'PROCESSING',
        'withdrawal_id', p_withdrawal_id
    );
END;
$$;

-- Drop obsolete helper from 20261011 that lacked caller authorization checks
DROP FUNCTION IF EXISTS public.get_or_create_wallet_account(UUID);

-- Reconcile deduct_tournament_entry_fee so player registrations work seamlessly with
-- enforce_tournament_organizer_ownership() and support both UPCOMING and REGISTRATION_OPEN
CREATE OR REPLACE FUNCTION public.deduct_tournament_entry_fee(
    p_tournament_id UUID,
    p_team_name TEXT,
    p_leader_ign TEXT,
    p_leader_uid TEXT,
    p_teammate_uids TEXT,
    p_idempotency_key TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_user_banned BOOLEAN := false;
    v_tourn public.tournaments%ROWTYPE;
    v_account public.wallet_accounts%ROWTYPE;
    v_existing_reg public.registrations%ROWTYPE;
    v_slot INT;
    v_reg_id UUID;
    v_payment_status TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required to register for tournament.';
    END IF;

    SELECT COALESCE(is_banned, false)
    INTO v_user_banned
    FROM public.users
    WHERE id = v_user_id;

    IF v_user_banned THEN
        RAISE EXCEPTION 'Your account is suspended from registering for tournaments.';
    END IF;

    IF TRIM(COALESCE(p_idempotency_key, '')) = '' THEN
        RAISE EXCEPTION 'Idempotency key is required.';
    END IF;

    -- Lock tournament row to prevent slot race conditions
    SELECT * INTO v_tourn
    FROM public.tournaments
    WHERE id = p_tournament_id
    FOR UPDATE;

    IF v_tourn.id IS NULL THEN
        RAISE EXCEPTION 'Tournament not found.';
    END IF;

    -- Check idempotent replay or existing registration for this user
    SELECT * INTO v_existing_reg
    FROM public.registrations
    WHERE tournament_id = p_tournament_id
      AND user_id = v_user_id;

    IF v_existing_reg.id IS NOT NULL AND v_existing_reg.status = 'CONFIRMED' THEN
        RETURN jsonb_build_object(
            'success', true,
            'registration_id', v_existing_reg.id,
            'slot_number', v_existing_reg.slot_number,
            'entry_fee_deducted', v_tourn.entry_fee_ac,
            'message', 'Already registered for this tournament (idempotent).'
        );
    END IF;

    IF v_tourn.status NOT IN ('UPCOMING', 'REGISTRATION_OPEN') THEN
        RAISE EXCEPTION 'Registration is closed for this tournament (Status: %).', v_tourn.status;
    END IF;

    IF v_tourn.registered_slots >= v_tourn.max_slots THEN
        RAISE EXCEPTION 'Tournament is full (%/% slots taken).', v_tourn.registered_slots, v_tourn.max_slots;
    END IF;

    -- Handle Entry Fee Deduction if entry_fee_ac > 0
    IF v_tourn.entry_fee_ac > 0 THEN
        IF EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = p_idempotency_key) THEN
            RAISE EXCEPTION 'Duplicate registration payment key detected.';
        END IF;

        INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
        VALUES (v_user_id, 'AC', 0, 0)
        ON CONFLICT (user_id, currency_code) DO NOTHING;

        SELECT * INTO v_account
        FROM public.wallet_accounts
        WHERE user_id = v_user_id AND currency_code = 'AC'
        FOR UPDATE;

        IF v_account.available_balance < v_tourn.entry_fee_ac THEN
            RAISE EXCEPTION 'Insufficient Arena Coins. Required: % AC, Available: % AC.', v_tourn.entry_fee_ac, v_account.available_balance;
        END IF;

        UPDATE public.wallet_accounts
        SET available_balance = available_balance - v_tourn.entry_fee_ac,
            updated_at = timezone('utc'::text, now())
        WHERE id = v_account.id;

        PERFORM set_config('arenax.financial_operation', 'true', true);

        UPDATE public.users
        SET wallet_balance = wallet_balance - v_tourn.entry_fee_ac,
            updated_at = timezone('utc'::text, now())
        WHERE id = v_user_id;

        PERFORM set_config('arenax.financial_operation', 'false', true);

        INSERT INTO public.wallet_ledger (
            account_id,
            user_id,
            transaction_type,
            direction,
            amount,
            balance_before,
            balance_after,
            description,
            reference_id,
            idempotency_key
        ) VALUES (
            v_account.id,
            v_user_id,
            'TOURNAMENT_ENTRY',
            'DEBIT',
            v_tourn.entry_fee_ac,
            v_account.available_balance,
            v_account.available_balance - v_tourn.entry_fee_ac,
            format('Tournament Entry Fee: %s', v_tourn.title),
            p_tournament_id::text,
            p_idempotency_key
        );

        v_payment_status := 'PAID';
    ELSE
        v_payment_status := 'FREE';
    END IF;

    v_slot := v_tourn.registered_slots + 1;

    INSERT INTO public.registrations (
        tournament_id,
        user_id,
        team_name,
        leader_ign,
        leader_uid,
        teammate_uids,
        slot_number,
        status,
        payment_status
    ) VALUES (
        p_tournament_id,
        v_user_id,
        COALESCE(TRIM(p_team_name), ''),
        TRIM(p_leader_ign),
        TRIM(p_leader_uid),
        COALESCE(TRIM(p_teammate_uids), ''),
        v_slot,
        'CONFIRMED',
        v_payment_status
    )
    ON CONFLICT (tournament_id, user_id) DO UPDATE SET
        team_name = EXCLUDED.team_name,
        leader_ign = EXCLUDED.leader_ign,
        leader_uid = EXCLUDED.leader_uid,
        teammate_uids = EXCLUDED.teammate_uids,
        slot_number = EXCLUDED.slot_number,
        status = 'CONFIRMED',
        payment_status = EXCLUDED.payment_status
    RETURNING id INTO v_reg_id;

    PERFORM set_config('arenax.registration_slot_operation', 'true', true);

    UPDATE public.tournaments
    SET registered_slots = v_slot,
        updated_at = timezone('utc'::text, now())
    WHERE id = p_tournament_id;

    PERFORM set_config('arenax.registration_slot_operation', 'false', true);

    RETURN jsonb_build_object(
        'success', true,
        'registration_id', v_reg_id,
        'slot_number', v_slot,
        'entry_fee_deducted', v_tourn.entry_fee_ac
    );
END;
$$;

REVOKE ALL ON FUNCTION public.deduct_tournament_entry_fee(UUID, TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.deduct_tournament_entry_fee(UUID, TEXT, TEXT, TEXT, TEXT, TEXT) TO authenticated, service_role;

DROP FUNCTION IF EXISTS public.cancel_tournament(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.cancel_tournament(UUID, TEXT);

CREATE OR REPLACE FUNCTION public.cancel_tournament(
    p_tournament_id TEXT,
    p_reason TEXT DEFAULT 'Cancelled by organizer'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_tour_uuid UUID;
    v_tour RECORD;
    v_reg RECORD;
    v_account public.wallet_accounts%ROWTYPE;
    v_refund_ac INT;
    v_entry_debit_ac INT;
    v_refunded_count INT := 0;
    v_refunded_total_ac INT := 0;
    v_idempotency_key TEXT;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required to cancel tournament.';
    END IF;

    BEGIN
        v_tour_uuid := TRIM(p_tournament_id)::UUID;
    EXCEPTION WHEN OTHERS THEN
        RAISE EXCEPTION 'Invalid tournament UUID: %', p_tournament_id;
    END;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_tour_uuid
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Tournament not found: %', p_tournament_id;
    END IF;

    IF NOT public.can_manage_tournament(v_tour_uuid) THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators or the owning Organizer can cancel this tournament.';
    END IF;

    IF v_tour.status = 'CANCELLED' THEN
        RETURN jsonb_build_object(
            'status', 'success',
            'already_cancelled', true,
            'tournament_id', v_tour_uuid,
            'refunded_count', 0,
            'refunded_total_ac', 0,
            'message', 'Tournament is already cancelled.'
        );
    END IF;

    IF v_tour.status = 'COMPLETED' THEN
        RAISE EXCEPTION 'Completed tournaments cannot be cancelled.';
    END IF;

    PERFORM set_config('arenax.cancellation_operation', 'true', true);

    UPDATE public.tournaments
    SET status = 'CANCELLED',
        room_released = false,
        room_id = '',
        room_password = '',
        updated_at = timezone('utc'::text, now())
    WHERE id = v_tour_uuid;

    PERFORM set_config('arenax.cancellation_operation', 'false', true);

    UPDATE public.tournament_matches
    SET status = 'ABANDONED',
        room_id = '',
        room_password = ''
    WHERE tournament_id = v_tour_uuid
      AND status IN ('PENDING', 'READY', 'LIVE');

    UPDATE public.registrations
    SET status = 'CANCELLED'
    WHERE tournament_id = v_tour_uuid
      AND status = 'PENDING';

    v_refund_ac := COALESCE(v_tour.entry_fee_ac, 0);

    FOR v_reg IN
        SELECT *
        FROM public.registrations
        WHERE tournament_id = v_tour_uuid
          AND status = 'CONFIRMED'
        ORDER BY user_id ASC
        FOR UPDATE
    LOOP
        UPDATE public.registrations
        SET status = 'CANCELLED',
            payment_status = CASE
                WHEN COALESCE(v_reg.payment_status, '') = 'FREE' OR v_refund_ac = 0 THEN 'FREE'
                WHEN v_refund_ac > 0 THEN 'REFUNDED'
                ELSE payment_status
            END
        WHERE id = v_reg.id;

        IF COALESCE(v_reg.payment_status, '') = 'FREE' OR v_refund_ac = 0 THEN
            -- Free entry, no refund required
            NULL;
        ELSIF COALESCE(v_reg.payment_status, '') = 'REFUNDED'
           OR EXISTS (
               SELECT 1
               FROM public.refund_requests rr
               WHERE rr.registration_id = v_reg.id
                 AND rr.status = 'PROCESSED'
           )
        THEN
            -- Already refunded via individual refund request; do not double-refund
            NULL;
        ELSIF v_refund_ac > 0 THEN
            SELECT wl.amount
            INTO v_entry_debit_ac
            FROM public.wallet_ledger wl
            WHERE wl.user_id = v_reg.user_id
              AND wl.reference_id = v_tour_uuid::text
              AND wl.transaction_type::text = 'TOURNAMENT_ENTRY'
              AND wl.direction = 'DEBIT'
              AND wl.amount > 0
            ORDER BY wl.created_at DESC
            LIMIT 1;

            IF v_entry_debit_ac IS NULL OR v_entry_debit_ac <= 0 THEN
                RAISE EXCEPTION 'Refund integrity error: Cannot verify original paid entry debit in wallet_ledger for user %', v_reg.user_id;
            END IF;

            v_idempotency_key := 'cancel_refund_' || v_tour_uuid::text || '_' || v_reg.id::text;

            IF NOT EXISTS (
                SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = v_idempotency_key
            ) THEN
                INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
                VALUES (v_reg.user_id, 'AC', 0, 0)
                ON CONFLICT (user_id, currency_code) DO NOTHING;

                SELECT * INTO v_account
                FROM public.wallet_accounts
                WHERE user_id = v_reg.user_id AND currency_code = 'AC'
                FOR UPDATE;

                UPDATE public.wallet_accounts
                SET available_balance = available_balance + v_entry_debit_ac,
                    updated_at = timezone('utc'::text, now())
                WHERE id = v_account.id;

                PERFORM set_config('arenax.financial_operation', 'true', true);

                UPDATE public.users
                SET wallet_balance = wallet_balance + v_entry_debit_ac,
                    updated_at = timezone('utc'::text, now())
                WHERE id = v_reg.user_id;

                PERFORM set_config('arenax.financial_operation', 'false', true);

                INSERT INTO public.wallet_ledger (
                    account_id,
                    user_id,
                    transaction_type,
                    direction,
                    amount,
                    balance_before,
                    balance_after,
                    description,
                    reference_id,
                    idempotency_key,
                    created_at
                ) VALUES (
                    v_account.id,
                    v_reg.user_id,
                    'REFUND_CREDIT',
                    'CREDIT',
                    v_entry_debit_ac,
                    v_account.available_balance,
                    v_account.available_balance + v_entry_debit_ac,
                    'Tournament Cancelled Refund: ' || COALESCE(v_tour.title, 'Tournament') || ' (' || COALESCE(NULLIF(TRIM(p_reason), ''), 'Cancelled by organizer') || ')',
                    v_tour_uuid::text,
                    v_idempotency_key,
                    timezone('utc'::text, now())
                );

                v_refunded_count := v_refunded_count + 1;
                v_refunded_total_ac := v_refunded_total_ac + v_entry_debit_ac;

                PERFORM public.enqueue_notification(
                    p_user_id := v_reg.user_id,
                    p_notification_type := 'TOURNAMENT_CANCELLED',
                    p_title := 'Tournament Cancelled',
                    p_body := v_tour.title || ' has been cancelled.',
                    p_destination := 'wallet',
                    p_entity_id := v_tour_uuid::text,
                    p_idempotency_key := 'tour_cancelled:' || p_tournament_id::text || ':' || v_reg.user_id::text
                );
            END IF;
        END IF;
    END LOOP;

    INSERT INTO public.financial_audit_logs (
        actor_id, action, target_entity, target_id, details
    ) VALUES (
        v_caller_id,
        'CANCEL_TOURNAMENT',
        'tournaments',
        v_tour_uuid,
        jsonb_build_object(
            'reason', p_reason,
            'refunded_count', v_refunded_count,
            'refunded_total_ac', v_refunded_total_ac
        )
    );

    RETURN jsonb_build_object(
        'status', 'success',
        'already_cancelled', false,
        'tournament_id', v_tour_uuid,
        'refunded_count', v_refunded_count,
        'refunded_total_ac', v_refunded_total_ac,
        'message', format('Tournament cancelled. %s participant(s) refunded a total of %s AC.', v_refunded_count, v_refunded_total_ac)
    );
END;
$$;

-- Alias requested by production audit: cancel_tournament_with_refunds
CREATE OR REPLACE FUNCTION public.cancel_tournament_with_refunds(
    p_tournament_id TEXT,
    p_reason TEXT DEFAULT 'Cancelled by organizer'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    RETURN public.cancel_tournament(p_tournament_id, p_reason);
END;
$$;

CREATE OR REPLACE FUNCTION public.cancel_tournament_with_refunds(
    p_tournament_id UUID,
    p_reason TEXT DEFAULT 'Cancelled by organizer'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
BEGIN
    RETURN public.cancel_tournament(p_tournament_id::TEXT, p_reason);
END;
$$;

GRANT EXECUTE ON FUNCTION public.cancel_tournament_with_refunds(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.cancel_tournament_with_refunds(UUID, TEXT) TO authenticated, service_role;

DROP FUNCTION IF EXISTS public.cancel_tournament_match(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.cancel_tournament_match(UUID, TEXT);

-- NOTE ON INDIVIDUAL MATCH CANCELLATION REFUNDS:
-- In the Revora schema, entry fees (`tournaments.entry_fee_ac`), registrations (`registrations.tournament_id`),
-- and wallet ledger debits (`reference_id = tournament_id::text`) exist strictly at the parent tournament level.
-- `public.tournament_matches` has no `entry_fee_ac` column and `public.registrations` has no `match_id` column.
-- Therefore, cancelling an individual match marks the match `ABANDONED`, clears its room credentials, and records
-- an audit log without refunding the whole tournament entry fee. Whole-tournament refunds are handled exclusively
-- by `public.cancel_tournament()`.
CREATE OR REPLACE FUNCTION public.cancel_tournament_match(
    p_match_id TEXT,
    p_reason TEXT DEFAULT 'Match cancelled by organizer'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_match_uuid UUID;
    v_match RECORD;
    v_tour RECORD;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required to cancel match.';
    END IF;

    BEGIN
        v_match_uuid := TRIM(p_match_id)::UUID;
    EXCEPTION WHEN OTHERS THEN
        RAISE EXCEPTION 'Invalid match UUID: %', p_match_id;
    END;

    SELECT * INTO v_match
    FROM public.tournament_matches
    WHERE id = v_match_uuid
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Match not found: %', p_match_id;
    END IF;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_match.tournament_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Parent tournament not found for match: %', p_match_id;
    END IF;

    IF NOT public.can_manage_tournament(v_match.tournament_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators or the owning Organizer can cancel this match.';
    END IF;

    IF v_match.status = 'ABANDONED' THEN
        RETURN jsonb_build_object(
            'status', 'success',
            'already_cancelled', true,
            'match_id', v_match_uuid,
            'tournament_id', v_match.tournament_id,
            'message', 'Match is already cancelled.'
        );
    END IF;

    IF v_tour.status = 'COMPLETED' THEN
        RAISE EXCEPTION 'Cannot cancel a match belonging to a COMPLETED tournament.';
    END IF;

    IF v_match.status = 'FINISHED' OR EXISTS (
        SELECT 1
        FROM public.tournament_results tr
        WHERE tr.match_id = v_match_uuid
    ) THEN
        RAISE EXCEPTION 'Finished matches or matches with published results cannot be cancelled.';
    END IF;

    UPDATE public.tournament_matches
    SET status = 'ABANDONED',
        room_id = '',
        room_password = ''
    WHERE id = v_match_uuid;

    INSERT INTO public.financial_audit_logs (
        actor_id, action, target_entity, target_id, details
    ) VALUES (
        v_caller_id,
        'CANCEL_TOURNAMENT_MATCH',
        'tournament_matches',
        v_match_uuid,
        jsonb_build_object(
            'tournament_id', v_match.tournament_id,
            'match_number', v_match.match_number,
            'reason', COALESCE(NULLIF(TRIM(p_reason), ''), 'Match cancelled by organizer')
        )
    );

    RETURN jsonb_build_object(
        'status', 'success',
        'already_cancelled', false,
        'match_id', v_match_uuid,
        'tournament_id', v_match.tournament_id,
        'message', 'Match #' || v_match.match_number || ' has been cancelled.'
    );
END;
$$;

ALTER TABLE public.tournament_results
    ADD COLUMN IF NOT EXISTS match_id UUID REFERENCES public.tournament_matches(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS registration_id UUID REFERENCES public.registrations(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS placement_reward_ac INT NOT NULL DEFAULT 0 CHECK (placement_reward_ac >= 0),
    ADD COLUMN IF NOT EXISTS kill_reward_ac INT NOT NULL DEFAULT 0 CHECK (kill_reward_ac >= 0),
    ADD COLUMN IF NOT EXISTS total_reward_ac INT NOT NULL DEFAULT 0 CHECK (total_reward_ac >= 0),
    ADD COLUMN IF NOT EXISTS payout_status TEXT NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS idempotency_key TEXT;

ALTER TABLE public.tournament_results
    DROP CONSTRAINT IF EXISTS tournament_results_payout_status_check;

ALTER TABLE public.tournament_results
    ADD CONSTRAINT tournament_results_payout_status_check
    CHECK (payout_status IN ('PENDING', 'DISTRIBUTED', 'SKIPPED_ZERO', 'ALREADY_CREDITED', 'FAILED'));

CREATE INDEX IF NOT EXISTS idx_results_user ON public.tournament_results(user_id);
CREATE INDEX IF NOT EXISTS idx_results_match ON public.tournament_results(match_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_tournament_results_idempotency_key
    ON public.tournament_results(idempotency_key);

DROP POLICY IF EXISTS "Public can view tournament results" ON public.tournament_results;
CREATE POLICY "Public can view tournament results"
    ON public.tournament_results FOR SELECT
    USING (true);

DROP POLICY IF EXISTS "Only Admins can modify tournament results" ON public.tournament_results;
DROP POLICY IF EXISTS "Admins can manage tournament results" ON public.tournament_results;
DROP POLICY IF EXISTS "Admins and Organizers can manage tournament results" ON public.tournament_results;
CREATE POLICY "Organizers can manage own tournament results"
    ON public.tournament_results FOR ALL
    TO authenticated
    USING (public.can_manage_tournament(tournament_id))
    WITH CHECK (public.can_manage_tournament(tournament_id));

DROP FUNCTION IF EXISTS public.distribute_match_results_and_rewards(UUID, UUID, JSONB);
DROP FUNCTION IF EXISTS public.distribute_match_results_and_rewards(TEXT, TEXT, JSONB);

CREATE OR REPLACE FUNCTION public.distribute_match_results_and_rewards(
    p_tournament_id TEXT,
    p_match_id TEXT DEFAULT NULL,
    p_results JSONB DEFAULT '[]'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_operator_id UUID := auth.uid();
    v_tour public.tournaments%ROWTYPE;
    v_tour_uuid UUID;
    v_match_uuid UUID := NULL;
    v_match public.tournament_matches%ROWTYPE;
    v_match_key TEXT;
    v_reward_notes JSONB;
    v_enable_placement BOOLEAN := true;
    v_enable_kill BOOLEAN := true;
    v_per_kill_ac INT := 0;
    v_cap_kills INT := 20;
    v_placements JSONB := '{}'::jsonb;

    v_item JSONB;
    v_user_id UUID;
    v_resolved_reg_id UUID;
    v_participant_name TEXT;
    v_rank INT;
    v_kills INT;
    v_capped_kills INT;
    v_placement_ac INT;
    v_kill_ac INT;
    v_total_ac INT;
    v_idempotency_key TEXT;
    v_account public.wallet_accounts%ROWTYPE;
    v_payout_status TEXT;
    v_result_already_recorded BOOLEAN := false;

    v_credited_count INT := 0;
    v_total_distributed_ac INT := 0;
    v_results_output JSONB := '[]'::jsonb;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_operator_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required.';
    END IF;

    BEGIN
        v_tour_uuid := TRIM(p_tournament_id)::UUID;
    EXCEPTION WHEN OTHERS THEN
        RAISE EXCEPTION 'Invalid tournament UUID format: %', p_tournament_id;
    END;

    IF p_match_id IS NOT NULL AND TRIM(p_match_id) <> '' AND LOWER(TRIM(p_match_id)) <> 'main' THEN
        BEGIN
            v_match_uuid := TRIM(p_match_id)::UUID;
            v_match_key := v_match_uuid::text;
        EXCEPTION WHEN OTHERS THEN
            RAISE EXCEPTION 'Invalid match UUID format: %', p_match_id;
        END;
    ELSE
        v_match_uuid := NULL;
        v_match_key := 'main';
    END IF;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_tour_uuid
    FOR UPDATE;

    IF v_tour.id IS NULL THEN
        RAISE EXCEPTION 'Tournament % not found.', p_tournament_id;
    END IF;

    IF NOT public.can_manage_tournament(v_tour_uuid) THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators or the owning Organizer of this tournament can publish results and distribute rewards.';
    END IF;

    IF v_tour.status = 'CANCELLED' THEN
        RAISE EXCEPTION 'Cannot distribute results or rewards for a CANCELLED tournament.';
    END IF;

    IF v_match_uuid IS NOT NULL THEN
        SELECT * INTO v_match
        FROM public.tournament_matches
        WHERE id = v_match_uuid
          AND tournament_id = v_tour_uuid
        FOR UPDATE;

        IF v_match.id IS NULL THEN
            RAISE EXCEPTION 'Match % does not belong to tournament %.', v_match_uuid, v_tour_uuid;
        END IF;

        IF v_match.status = 'ABANDONED' THEN
            RAISE EXCEPTION 'Cannot distribute results or rewards for an ABANDONED match.';
        END IF;
    END IF;

    IF jsonb_typeof(p_results) IS DISTINCT FROM 'array' OR jsonb_array_length(p_results) = 0 THEN
        RAISE EXCEPTION 'Invalid p_results payload: expected a non-empty JSON array.';
    END IF;

    -- Reject elements with missing or blank user_id
    IF EXISTS (
        SELECT 1
        FROM jsonb_array_elements(p_results) AS elem
        WHERE COALESCE(TRIM(elem->>'user_id'), '') = ''
    ) THEN
        RAISE EXCEPTION 'Invalid p_results payload: every result entry must include a valid user_id.';
    END IF;

    -- Reject duplicate user_id entries inside the same payload
    IF EXISTS (
        SELECT 1
        FROM jsonb_array_elements(p_results) AS elem
        WHERE COALESCE(TRIM(elem->>'user_id'), '') <> ''
        GROUP BY LOWER(TRIM(elem->>'user_id'))
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate user_id detected in p_results payload. Each participant may appear at most once per match.';
    END IF;

    -- Validate rank and kills on every item before processing
    FOR v_item IN
        SELECT elem FROM jsonb_array_elements(p_results) AS elem
    LOOP
        BEGIN
            v_user_id := (TRIM(v_item->>'user_id'))::UUID;
        EXCEPTION WHEN OTHERS THEN
            RAISE EXCEPTION 'Invalid participant user_id UUID in p_results: %', v_item->>'user_id';
        END;

        BEGIN
            v_rank := (TRIM(v_item->>'rank'))::INT;
        EXCEPTION WHEN OTHERS THEN
            v_rank := NULL;
        END;

        IF v_rank IS NULL OR v_rank < 1 THEN
            RAISE EXCEPTION 'Invalid rank for user %: rank must be a positive integer (>= 1).', v_user_id;
        END IF;

        BEGIN
            v_kills := COALESCE(NULLIF(TRIM(v_item->>'kills'), '')::INT, 0);
        EXCEPTION WHEN OTHERS THEN
            v_kills := -1;
        END;

        IF v_kills < 0 THEN
            RAISE EXCEPTION 'Invalid kills for user %: kills must be a non-negative integer (>= 0).', v_user_id;
        END IF;
    END LOOP;

    -- Reject duplicate placement ranks inside the same payload
    IF EXISTS (
        SELECT 1
        FROM jsonb_array_elements(p_results) AS elem
        GROUP BY (TRIM(elem->>'rank'))::INT
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate rank detected in p_results payload. Each placement rank must be unique per match.';
    END IF;

    -- Parse authoritative reward configuration
    IF v_tour.reward_notes IS NOT NULL AND TRIM(v_tour.reward_notes) LIKE '{%}' THEN
        BEGIN
            v_reward_notes := v_tour.reward_notes::JSONB;
            v_enable_placement := COALESCE((v_reward_notes->>'enable_placement_rewards')::BOOLEAN, true);
            v_enable_kill := COALESCE((v_reward_notes->>'enable_per_kill_reward')::BOOLEAN, v_tour.per_kill_ac > 0);
            v_per_kill_ac := GREATEST(0, COALESCE((v_reward_notes->>'per_kill_ac')::INT, v_tour.per_kill_ac));
            v_cap_kills := CASE
                WHEN COALESCE((v_reward_notes->>'per_kill_cap')::INT, 20) > 0
                THEN (v_reward_notes->>'per_kill_cap')::INT
                ELSE 20
            END;
            v_placements := COALESCE(v_reward_notes->'placement_rewards', '{}'::jsonb);
            IF jsonb_typeof(v_placements) IS DISTINCT FROM 'object' THEN
                v_placements := '{}'::jsonb;
            END IF;
        EXCEPTION WHEN OTHERS THEN
            v_enable_placement := v_tour.prize_pool_ac > 0;
            v_enable_kill := v_tour.per_kill_ac > 0;
            v_per_kill_ac := GREATEST(0, v_tour.per_kill_ac);
            v_cap_kills := 20;
            v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
        END;
    ELSE
        v_enable_placement := v_tour.prize_pool_ac > 0;
        v_enable_kill := v_tour.per_kill_ac > 0;
        v_per_kill_ac := GREATEST(0, v_tour.per_kill_ac);
        v_cap_kills := 20;
        v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
    END IF;

    -- Iterate in deterministic UUID order to prevent deadlocks
    FOR v_item IN
        SELECT elem
        FROM jsonb_array_elements(p_results) AS elem
        WHERE COALESCE(TRIM(elem->>'user_id'), '') <> ''
        ORDER BY (elem->>'user_id')::UUID ASC
    LOOP
        v_user_id := (TRIM(v_item->>'user_id'))::UUID;
        v_participant_name := COALESCE(NULLIF(TRIM(v_item->>'participant_name'), ''), 'Participant');
        v_rank := (TRIM(v_item->>'rank'))::INT;
        v_kills := GREATEST(0, COALESCE(NULLIF(TRIM(v_item->>'kills'), '')::INT, 0));

        -- Strict registration check: user_id MUST have a CONFIRMED registration in this tournament
        SELECT r.id INTO v_resolved_reg_id
        FROM public.registrations r
        WHERE r.tournament_id = v_tour_uuid
          AND r.user_id = v_user_id
          AND r.status = 'CONFIRMED'
        LIMIT 1;

        IF v_resolved_reg_id IS NULL THEN
            RAISE EXCEPTION 'Security error: User % does not have a CONFIRMED registration in tournament %.', v_user_id, p_tournament_id;
        END IF;

        -- Prevent assigning the same placement rank to a different participant in the same match across calls
        IF EXISTS (
            SELECT 1
            FROM public.tournament_results tr
            WHERE tr.tournament_id = v_tour_uuid
              AND COALESCE(tr.match_id::text, 'main') = v_match_key
              AND tr.rank = v_rank
              AND tr.user_id IS DISTINCT FROM v_user_id
        ) THEN
            RAISE EXCEPTION 'Rank #% has already been awarded to another participant for this match.', v_rank;
        END IF;

        IF v_enable_placement AND v_rank > 0 AND v_placements ? v_rank::TEXT THEN
            BEGIN
                v_placement_ac := GREATEST(0, (v_placements->>v_rank::TEXT)::INT);
            EXCEPTION WHEN OTHERS THEN
                v_placement_ac := 0;
            END;
        ELSE
            v_placement_ac := 0;
        END IF;

        v_capped_kills := LEAST(v_kills, v_cap_kills);
        IF v_enable_kill AND v_kills > 0 AND v_per_kill_ac > 0 THEN
            v_kill_ac := GREATEST(0, v_capped_kills * v_per_kill_ac);
        ELSE
            v_kill_ac := 0;
        END IF;

        v_total_ac := v_placement_ac + v_kill_ac;
        v_idempotency_key := format('reward_%s_%s_%s', v_tour_uuid::text, v_match_key, v_user_id::text);

        SELECT EXISTS (
            SELECT 1
            FROM public.tournament_results
            WHERE idempotency_key = v_idempotency_key
              AND payout_status IN ('DISTRIBUTED', 'SKIPPED_ZERO', 'ALREADY_CREDITED')
        ) INTO v_result_already_recorded;

        IF v_result_already_recorded
           OR EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = v_idempotency_key)
        THEN
            v_payout_status := 'ALREADY_CREDITED';
        ELSIF v_total_ac > 0 THEN
            INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
            VALUES (v_user_id, 'AC', 0, 0)
            ON CONFLICT (user_id, currency_code) DO NOTHING;

            SELECT * INTO v_account
            FROM public.wallet_accounts
            WHERE user_id = v_user_id AND currency_code = 'AC'
            FOR UPDATE;

            UPDATE public.wallet_accounts
            SET available_balance = available_balance + v_total_ac,
                updated_at = v_now
            WHERE id = v_account.id;

            PERFORM set_config('arenax.financial_operation', 'true', true);

            UPDATE public.users
            SET wallet_balance = wallet_balance + v_total_ac,
                booyah_count = CASE
                    WHEN NOT v_result_already_recorded AND v_rank = 1 THEN booyah_count + 1
                    ELSE booyah_count
                END,
                total_kills = CASE
                    WHEN NOT v_result_already_recorded THEN total_kills + v_kills
                    ELSE total_kills
                END,
                total_matches = CASE
                    WHEN NOT v_result_already_recorded THEN total_matches + 1
                    ELSE total_matches
                END,
                updated_at = v_now
            WHERE id = v_user_id;

            PERFORM set_config('arenax.financial_operation', 'false', true);

            INSERT INTO public.wallet_ledger (
                account_id,
                user_id,
                transaction_type,
                direction,
                amount,
                balance_before,
                balance_after,
                description,
                reference_id,
                idempotency_key,
                created_at
            ) VALUES (
                v_account.id,
                v_user_id,
                'TOURNAMENT_REWARD',
                'CREDIT',
                v_total_ac,
                v_account.available_balance,
                v_account.available_balance + v_total_ac,
                format('Tournament Reward (%s: Rank #%s +%s AC, %s Kills +%s AC)', v_tour.title, v_rank, v_placement_ac, v_kills, v_kill_ac),
                v_tour_uuid::text,
                v_idempotency_key,
                v_now
            );

            INSERT INTO public.financial_audit_logs (
                actor_id,
                action,
                target_entity,
                target_id,
                details,
                created_at
            ) VALUES (
                v_operator_id,
                'TOURNAMENT_REWARD_CREDIT',
                'tournaments',
                v_tour_uuid,
                jsonb_build_object(
                    'tournament_id', v_tour_uuid,
                    'match_id', v_match_uuid,
                    'recipient_user_id', v_user_id,
                    'rank', v_rank,
                    'kills', v_kills,
                    'placement_reward_ac', v_placement_ac,
                    'kill_reward_ac', v_kill_ac,
                    'total_reward_ac', v_total_ac,
                    'idempotency_key', v_idempotency_key
                ),
                v_now
            );

            v_payout_status := 'DISTRIBUTED';
            v_credited_count := v_credited_count + 1;
            v_total_distributed_ac := v_total_distributed_ac + v_total_ac;
        ELSE
            v_payout_status := 'SKIPPED_ZERO';
            IF NOT v_result_already_recorded THEN
                PERFORM set_config('arenax.financial_operation', 'true', true);
                UPDATE public.users
                SET booyah_count = CASE WHEN v_rank = 1 THEN booyah_count + 1 ELSE booyah_count END,
                    total_kills = total_kills + v_kills,
                    total_matches = total_matches + 1,
                    updated_at = v_now
                WHERE id = v_user_id;
                PERFORM set_config('arenax.financial_operation', 'false', true);
            END IF;
        END IF;

        IF NOT v_result_already_recorded THEN
            INSERT INTO public.tournament_results (
                tournament_id,
                match_id,
                user_id,
                registration_id,
                winner_team_name,
                winner_leader_name,
                kills,
                rank,
                prize_amount_ac,
                placement_reward_ac,
                kill_reward_ac,
                total_reward_ac,
                payout_status,
                idempotency_key,
                created_at
            ) VALUES (
                v_tour_uuid,
                v_match_uuid,
                v_user_id,
                v_resolved_reg_id,
                v_participant_name,
                v_participant_name,
                v_kills,
                v_rank,
                v_total_ac,
                v_placement_ac,
                v_kill_ac,
                v_total_ac,
                v_payout_status,
                v_idempotency_key,
                v_now
            )
            ON CONFLICT (idempotency_key) DO NOTHING;
        END IF;

        v_results_output := v_results_output || jsonb_build_object(
            'user_id', v_user_id,
            'participant_name', v_participant_name,
            'rank', v_rank,
            'kills', v_kills,
            'placement_reward_ac', v_placement_ac,
            'kill_reward_ac', v_kill_ac,
            'total_reward_ac', v_total_ac,
            'payout_status', v_payout_status
        );
    END LOOP;

    IF v_match_uuid IS NOT NULL THEN
        UPDATE public.tournament_matches
        SET status = 'FINISHED'
        WHERE id = v_match_uuid;
    END IF;

    -- Mark parent tournament COMPLETED if main results submitted or no pending matches remain
    IF v_match_uuid IS NULL OR NOT EXISTS (
        SELECT 1
        FROM public.tournament_matches m
        WHERE m.tournament_id = v_tour_uuid
          AND m.status IN ('PENDING', 'READY', 'LIVE')
    ) THEN
        UPDATE public.tournaments
        SET status = 'COMPLETED',
            updated_at = v_now
        WHERE id = v_tour_uuid;
    END IF;

    RETURN jsonb_build_object(
        'success', true,
        'tournament_id', v_tour_uuid,
        'credited_participants', v_credited_count,
        'total_distributed_ac', v_total_distributed_ac,
        'participants', v_results_output
    );
END;
$$;

DROP FUNCTION IF EXISTS public.edit_tournament_results(TEXT, TEXT, JSONB);

CREATE OR REPLACE FUNCTION public.edit_tournament_results(
    p_tournament_id TEXT,
    p_match_id TEXT DEFAULT NULL,
    p_results JSONB DEFAULT '[]'::jsonb
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_operator_id UUID := auth.uid();
    v_tour public.tournaments%ROWTYPE;
    v_tour_uuid UUID;
    v_match_uuid UUID := NULL;
    v_match public.tournament_matches%ROWTYPE;
    v_match_key TEXT;
    v_reward_notes JSONB;
    v_enable_placement BOOLEAN := true;
    v_enable_kill BOOLEAN := true;
    v_per_kill_ac INT := 0;
    v_cap_kills INT := 20;
    v_placements JSONB := '{}'::jsonb;

    v_item JSONB;
    v_user_id UUID;
    v_resolved_reg_id UUID;
    v_participant_name TEXT;
    v_rank INT;
    v_kills INT;
    v_capped_kills INT;
    v_new_placement_ac INT;
    v_new_kill_ac INT;
    v_new_total_ac INT;
    v_old_total_ac INT := 0;
    v_old_kills INT := 0;
    v_old_rank INT := 0;
    v_delta_ac INT := 0;
    v_adj_idemp_key TEXT;
    v_account public.wallet_accounts%ROWTYPE;
    v_existing_result public.tournament_results%ROWTYPE;

    v_adjusted_count INT := 0;
    v_total_delta_ac INT := 0;
    v_results_output JSONB := '[]'::jsonb;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_revision_id TEXT := floor(extract(epoch from now()))::text;
BEGIN
    IF v_operator_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required.';
    END IF;

    BEGIN
        v_tour_uuid := TRIM(p_tournament_id)::UUID;
    EXCEPTION WHEN OTHERS THEN
        RAISE EXCEPTION 'Invalid tournament UUID format: %', p_tournament_id;
    END;

    IF p_match_id IS NOT NULL AND TRIM(p_match_id) <> '' AND LOWER(TRIM(p_match_id)) <> 'main' THEN
        BEGIN
            v_match_uuid := TRIM(p_match_id)::UUID;
            v_match_key := v_match_uuid::text;
        EXCEPTION WHEN OTHERS THEN
            RAISE EXCEPTION 'Invalid match UUID format: %', p_match_id;
        END;
    ELSE
        v_match_uuid := NULL;
        v_match_key := 'main';
    END IF;

    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = v_tour_uuid
    FOR UPDATE;

    IF v_tour.id IS NULL THEN
        RAISE EXCEPTION 'Tournament % not found.', p_tournament_id;
    END IF;

    IF NOT public.can_manage_tournament(v_tour_uuid) THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators or the owning Organizer can edit results.';
    END IF;

    IF v_tour.status = 'CANCELLED' THEN
        RAISE EXCEPTION 'Cannot edit results for a CANCELLED tournament.';
    END IF;

    IF jsonb_typeof(p_results) IS DISTINCT FROM 'array' OR jsonb_array_length(p_results) = 0 THEN
        RAISE EXCEPTION 'Invalid p_results payload: expected a non-empty JSON array.';
    END IF;

    -- Parse authoritative reward configuration
    IF v_tour.reward_notes IS NOT NULL AND TRIM(v_tour.reward_notes) LIKE '{%}' THEN
        BEGIN
            v_reward_notes := v_tour.reward_notes::JSONB;
            v_enable_placement := COALESCE((v_reward_notes->>'enable_placement_rewards')::BOOLEAN, true);
            v_enable_kill := COALESCE((v_reward_notes->>'enable_per_kill_reward')::BOOLEAN, v_tour.per_kill_ac > 0);
            v_per_kill_ac := GREATEST(0, COALESCE((v_reward_notes->>'per_kill_ac')::INT, v_tour.per_kill_ac));
            v_cap_kills := CASE
                WHEN COALESCE((v_reward_notes->>'per_kill_cap')::INT, 20) > 0
                THEN (v_reward_notes->>'per_kill_cap')::INT
                ELSE 20
            END;
            v_placements := COALESCE(v_reward_notes->'placement_rewards', '{}'::jsonb);
            IF jsonb_typeof(v_placements) IS DISTINCT FROM 'object' THEN
                v_placements := '{}'::jsonb;
            END IF;
        EXCEPTION WHEN OTHERS THEN
            v_enable_placement := v_tour.prize_pool_ac > 0;
            v_enable_kill := v_tour.per_kill_ac > 0;
            v_per_kill_ac := GREATEST(0, v_tour.per_kill_ac);
            v_cap_kills := 20;
            v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
        END;
    ELSE
        v_enable_placement := v_tour.prize_pool_ac > 0;
        v_enable_kill := v_tour.per_kill_ac > 0;
        v_per_kill_ac := GREATEST(0, v_tour.per_kill_ac);
        v_cap_kills := 20;
        v_placements := jsonb_build_object('1', (v_tour.prize_pool_ac * 0.6)::int, '2', (v_tour.prize_pool_ac * 0.3)::int);
    END IF;

    FOR v_item IN
        SELECT elem
        FROM jsonb_array_elements(p_results) AS elem
        WHERE COALESCE(TRIM(elem->>'user_id'), '') <> ''
        ORDER BY (elem->>'user_id')::UUID ASC
    LOOP
        v_user_id := (TRIM(v_item->>'user_id'))::UUID;
        v_participant_name := COALESCE(NULLIF(TRIM(v_item->>'participant_name'), ''), 'Participant');
        v_rank := (TRIM(v_item->>'rank'))::INT;
        v_kills := GREATEST(0, COALESCE(NULLIF(TRIM(v_item->>'kills'), '')::INT, 0));

        SELECT * INTO v_existing_result
        FROM public.tournament_results
        WHERE tournament_id = v_tour_uuid
          AND COALESCE(match_id::text, 'main') = v_match_key
          AND user_id = v_user_id
        LIMIT 1;

        IF v_existing_result.id IS NOT NULL THEN
            v_old_total_ac := COALESCE(v_existing_result.total_reward_ac, 0);
            v_old_kills := COALESCE(v_existing_result.kills, 0);
            v_old_rank := COALESCE(v_existing_result.rank, 0);
            v_resolved_reg_id := v_existing_result.registration_id;
        ELSE
            v_old_total_ac := 0;
            v_old_kills := 0;
            v_old_rank := 0;
            SELECT r.id INTO v_resolved_reg_id
            FROM public.registrations r
            WHERE r.tournament_id = v_tour_uuid AND r.user_id = v_user_id AND r.status = 'CONFIRMED'
            LIMIT 1;
        END IF;

        IF v_enable_placement AND v_rank > 0 AND v_placements ? v_rank::TEXT THEN
            BEGIN
                v_new_placement_ac := GREATEST(0, (v_placements->>v_rank::TEXT)::INT);
            EXCEPTION WHEN OTHERS THEN
                v_new_placement_ac := 0;
            END;
        ELSE
            v_new_placement_ac := 0;
        END IF;

        v_capped_kills := LEAST(v_kills, v_cap_kills);
        IF v_enable_kill AND v_kills > 0 AND v_per_kill_ac > 0 THEN
            v_new_kill_ac := GREATEST(0, v_capped_kills * v_per_kill_ac);
        ELSE
            v_new_kill_ac := 0;
        END IF;

        v_new_total_ac := v_new_placement_ac + v_new_kill_ac;
        v_delta_ac := v_new_total_ac - v_old_total_ac;

        -- Apply delta ledger adjustment if rewards changed
        IF v_delta_ac <> 0 THEN
            v_adj_idemp_key := format('reward_adj_%s_%s_%s_%s', v_tour_uuid::text, v_match_key, v_user_id::text, v_revision_id);

            INSERT INTO public.wallet_accounts (user_id, currency_code, available_balance, pending_balance)
            VALUES (v_user_id, 'AC', 0, 0)
            ON CONFLICT (user_id, currency_code) DO NOTHING;

            SELECT * INTO v_account
            FROM public.wallet_accounts
            WHERE user_id = v_user_id AND currency_code = 'AC'
            FOR UPDATE;

            IF v_delta_ac > 0 THEN
                UPDATE public.wallet_accounts
                SET available_balance = available_balance + v_delta_ac,
                    updated_at = v_now
                WHERE id = v_account.id;

                PERFORM set_config('arenax.financial_operation', 'true', true);

                UPDATE public.users
                SET wallet_balance = wallet_balance + v_delta_ac,
                    updated_at = v_now
                WHERE id = v_user_id;

                INSERT INTO public.wallet_ledger (
                    account_id,
                    type,
                    amount_ac,
                    description,
                    idempotency_key,
                    metadata,
                    created_at
                ) VALUES (
                    v_account.id,
                    'PRIZE_PAYOUT',
                    v_delta_ac,
                    format('Tournament Result Adjustment (+%s AC) for %s', v_delta_ac, v_tour.title),
                    v_adj_idemp_key,
                    jsonb_build_object(
                        'action', 'RESULT_EDIT_DELTA',
                        'tournament_id', v_tour_uuid,
                        'match_key', v_match_key,
                        'user_id', v_user_id,
                        'old_total_ac', v_old_total_ac,
                        'new_total_ac', v_new_total_ac,
                        'delta_ac', v_delta_ac
                    ),
                    v_now
                ) ON CONFLICT (idempotency_key) DO NOTHING;

                PERFORM set_config('arenax.financial_operation', 'false', true);
            ELSE
                -- Delta < 0: Downward adjustment
                UPDATE public.wallet_accounts
                SET available_balance = GREATEST(0, available_balance + v_delta_ac),
                    updated_at = v_now
                WHERE id = v_account.id;

                PERFORM set_config('arenax.financial_operation', 'true', true);

                UPDATE public.users
                SET wallet_balance = GREATEST(0, wallet_balance + v_delta_ac),
                    updated_at = v_now
                WHERE id = v_user_id;

                INSERT INTO public.wallet_ledger (
                    account_id,
                    type,
                    amount_ac,
                    description,
                    idempotency_key,
                    metadata,
                    created_at
                ) VALUES (
                    v_account.id,
                    'PRIZE_ADJUSTMENT',
                    v_delta_ac,
                    format('Tournament Result Correction (%s AC) for %s', v_delta_ac, v_tour.title),
                    v_adj_idemp_key,
                    jsonb_build_object(
                        'action', 'RESULT_EDIT_DELTA',
                        'tournament_id', v_tour_uuid,
                        'match_key', v_match_key,
                        'user_id', v_user_id,
                        'old_total_ac', v_old_total_ac,
                        'new_total_ac', v_new_total_ac,
                        'delta_ac', v_delta_ac
                    ),
                    v_now
                ) ON CONFLICT (idempotency_key) DO NOTHING;

                PERFORM set_config('arenax.financial_operation', 'false', true);
            END IF;

            v_adjusted_count := v_adjusted_count + 1;
            v_total_delta_ac := v_total_delta_ac + v_delta_ac;
        END IF;

        -- Update stats
        PERFORM set_config('arenax.financial_operation', 'true', true);
        UPDATE public.users
        SET booyah_count = GREATEST(0, booyah_count - (CASE WHEN v_old_rank = 1 THEN 1 ELSE 0 END) + (CASE WHEN v_rank = 1 THEN 1 ELSE 0 END)),
            total_kills = GREATEST(0, total_kills - v_old_kills + v_kills),
            updated_at = v_now
        WHERE id = v_user_id;
        PERFORM set_config('arenax.financial_operation', 'false', true);

        -- Update or insert tournament_results
        IF v_existing_result.id IS NOT NULL THEN
            UPDATE public.tournament_results
            SET rank = v_rank,
                kills = v_kills,
                prize_amount_ac = v_new_total_ac,
                placement_reward_ac = v_new_placement_ac,
                kill_reward_ac = v_new_kill_ac,
                total_reward_ac = v_new_total_ac,
                payout_status = 'DISTRIBUTED',
                updated_at = v_now
            WHERE id = v_existing_result.id;
        ELSE
            INSERT INTO public.tournament_results (
                tournament_id, match_id, user_id, registration_id,
                winner_team_name, winner_leader_name, kills, rank,
                prize_amount_ac, placement_reward_ac, kill_reward_ac, total_reward_ac,
                payout_status, idempotency_key, created_at
            ) VALUES (
                v_tour_uuid, v_match_uuid, v_user_id, v_resolved_reg_id,
                v_participant_name, v_participant_name, v_kills, v_rank,
                v_new_total_ac, v_new_placement_ac, v_new_kill_ac, v_new_total_ac,
                'DISTRIBUTED', format('reward_%s_%s_%s', v_tour_uuid::text, v_match_key, v_user_id::text), v_now
            ) ON CONFLICT (idempotency_key) DO UPDATE
            SET rank = v_rank,
                kills = v_kills,
                prize_amount_ac = v_new_total_ac,
                placement_reward_ac = v_new_placement_ac,
                kill_reward_ac = v_new_kill_ac,
                total_reward_ac = v_new_total_ac,
                updated_at = v_now;
        END IF;

        v_results_output := v_results_output || jsonb_build_object(
            'user_id', v_user_id,
            'participant_name', v_participant_name,
            'rank', v_rank,
            'kills', v_kills,
            'old_total_ac', v_old_total_ac,
            'new_total_ac', v_new_total_ac,
            'delta_ac', v_delta_ac
        );
    END LOOP;

    RETURN jsonb_build_object(
        'success', true,
        'tournament_id', v_tour_uuid,
        'adjusted_count', v_adjusted_count,
        'total_delta_ac', v_total_delta_ac,
        'participants', v_results_output
    );
END;
$$;

-- =============================================================================
-- 6. HOME BANNERS TABLE & RLS POLICIES
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.home_banners (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    image_url TEXT NOT NULL,
    storage_path TEXT NOT NULL DEFAULT '',
    title TEXT NOT NULL DEFAULT '',
    destination_type TEXT NOT NULL DEFAULT 'NONE',
    destination_value TEXT NOT NULL DEFAULT '',
    subtitle TEXT NOT NULL DEFAULT '',
    prize_pool_ac INT NOT NULL DEFAULT 0 CHECK (prize_pool_ac >= 0),
    entry_fee_ac INT NOT NULL DEFAULT 0 CHECK (entry_fee_ac >= 0),
    target_tournament_id TEXT,
    display_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

ALTER TABLE public.home_banners
    ADD COLUMN IF NOT EXISTS storage_path TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS destination_type TEXT NOT NULL DEFAULT 'NONE',
    ADD COLUMN IF NOT EXISTS destination_value TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS subtitle TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS prize_pool_ac INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS entry_fee_ac INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS target_tournament_id TEXT,
    ADD COLUMN IF NOT EXISTS display_order INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT true,
    ADD COLUMN IF NOT EXISTS created_by UUID REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now());

CREATE INDEX IF NOT EXISTS idx_home_banners_active_order
    ON public.home_banners(is_active, display_order ASC, created_at DESC);

ALTER TABLE public.home_banners ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Public can view active home banners" ON public.home_banners;
CREATE POLICY "Public can view active home banners"
    ON public.home_banners FOR SELECT
    USING (is_active = true);

DROP POLICY IF EXISTS "Admins and Organizers can view all banners" ON public.home_banners;
DROP POLICY IF EXISTS "Admins can view all home banners" ON public.home_banners;
CREATE POLICY "Admins can view all home banners"
    ON public.home_banners FOR SELECT
    TO authenticated
    USING (public.is_organizer_or_admin());

DROP POLICY IF EXISTS "Admins and Organizers can manage home banners" ON public.home_banners;
CREATE POLICY "Admins and Organizers can manage home banners"
    ON public.home_banners FOR ALL
    TO authenticated
    USING (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND (created_by IS NULL OR created_by = auth.uid())
        )
    )
    WITH CHECK (
        public.is_admin()
        OR (
            public.is_organizer_or_admin()
            AND (created_by IS NULL OR created_by = auth.uid())
        )
    );

REVOKE ALL ON TABLE public.home_banners FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.home_banners TO anon, authenticated, service_role;
GRANT INSERT, UPDATE, DELETE ON public.home_banners TO authenticated, service_role;

-- =============================================================================
-- 7. DEVICE TOKENS, NOTIFICATIONS & FCM PIPELINE
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.user_device_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    fcm_token TEXT NOT NULL,
    device_model TEXT NOT NULL DEFAULT '',
    platform TEXT NOT NULL DEFAULT 'ANDROID',
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_user_device UNIQUE (user_id, device_id)
);

CREATE INDEX IF NOT EXISTS idx_device_tokens_lookup ON public.user_device_tokens(user_id, is_active);
CREATE INDEX IF NOT EXISTS idx_device_tokens_fcm ON public.user_device_tokens(fcm_token);
CREATE INDEX IF NOT EXISTS idx_device_tokens_device_id ON public.user_device_tokens(device_id);

ALTER TABLE public.user_device_tokens ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_device_tokens_select_own" ON public.user_device_tokens;
CREATE POLICY "user_device_tokens_select_own" ON public.user_device_tokens
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_device_tokens_update_own" ON public.user_device_tokens;
CREATE POLICY "user_device_tokens_update_own" ON public.user_device_tokens
    FOR UPDATE TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_device_tokens_delete_own" ON public.user_device_tokens;
CREATE POLICY "user_device_tokens_delete_own" ON public.user_device_tokens
    FOR DELETE TO authenticated
    USING (auth.uid() = user_id);

CREATE TABLE IF NOT EXISTS public.user_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    notification_type TEXT NOT NULL,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    destination TEXT NOT NULL DEFAULT 'home',
    entity_id TEXT,
    is_read BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    read_at TIMESTAMPTZ,
    idempotency_key TEXT UNIQUE
);

CREATE INDEX IF NOT EXISTS idx_user_notifications_user_feed
    ON public.user_notifications(user_id, is_read, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_user_notifications_idempotency
    ON public.user_notifications(idempotency_key);

ALTER TABLE public.user_notifications ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_notifications_select_own" ON public.user_notifications;
CREATE POLICY "user_notifications_select_own" ON public.user_notifications
    FOR SELECT TO authenticated
    USING (auth.uid() = user_id);

DROP POLICY IF EXISTS "user_notifications_update_own" ON public.user_notifications;
CREATE POLICY "user_notifications_update_own" ON public.user_notifications
    FOR UPDATE TO authenticated
    USING (auth.uid() = user_id)
    WITH CHECK (auth.uid() = user_id);

CREATE TABLE IF NOT EXISTS public.fcm_notification_queue (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notification_id UUID NOT NULL REFERENCES public.user_notifications(id) ON DELETE CASCADE,
    target_user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PROCESSING', 'DELIVERED', 'FAILED', 'DEAD_LETTER')),
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 3,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_fcm_queue_poll
    ON public.fcm_notification_queue(status, next_attempt_at)
    WHERE status IN ('PENDING', 'FAILED');

ALTER TABLE public.fcm_notification_queue ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "fcm_queue_service_role" ON public.fcm_notification_queue;
CREATE POLICY "fcm_queue_service_role" ON public.fcm_notification_queue
    FOR ALL TO service_role
    USING (true)
    WITH CHECK (true);

CREATE OR REPLACE FUNCTION public.register_device_token(
    p_device_id TEXT,
    p_fcm_token TEXT,
    p_device_model TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_clean_device_id TEXT := trim(p_device_id);
    v_clean_token TEXT := trim(p_fcm_token);
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: User is not authenticated';
    END IF;

    IF length(v_clean_device_id) < 4 OR length(v_clean_token) < 10 THEN
        RAISE EXCEPTION 'Invalid parameters: device_id and fcm_token are required';
    END IF;

    UPDATE public.user_device_tokens
    SET is_active = false,
        updated_at = timezone('utc'::text, now())
    WHERE is_active = true
      AND (
          (device_id = v_clean_device_id AND user_id != v_user_id)
          OR (fcm_token = v_clean_token AND (user_id != v_user_id OR device_id != v_clean_device_id))
      );

    INSERT INTO public.user_device_tokens (
        user_id, device_id, fcm_token, device_model, platform,
        is_active, created_at, updated_at, last_seen_at
    ) VALUES (
        v_user_id, v_clean_device_id, v_clean_token, coalesce(trim(p_device_model), ''), 'ANDROID',
        true, timezone('utc'::text, now()), timezone('utc'::text, now()), timezone('utc'::text, now())
    )
    ON CONFLICT (user_id, device_id) DO UPDATE SET
        fcm_token = EXCLUDED.fcm_token,
        device_model = CASE WHEN length(EXCLUDED.device_model) > 0 THEN EXCLUDED.device_model ELSE public.user_device_tokens.device_model END,
        is_active = true,
        updated_at = timezone('utc'::text, now()),
        last_seen_at = timezone('utc'::text, now());

    RETURN jsonb_build_object('success', true, 'message', 'Device token registered successfully');
END;
$$;

CREATE OR REPLACE FUNCTION public.unregister_device_token(p_device_id TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_clean_device_id TEXT := trim(p_device_id);
    v_rows INT;
BEGIN
    IF v_user_id IS NULL THEN
        RETURN jsonb_build_object('success', true, 'message', 'Session inactive');
    END IF;

    UPDATE public.user_device_tokens
    SET is_active = false,
        updated_at = timezone('utc'::text, now())
    WHERE user_id = v_user_id AND device_id = v_clean_device_id;

    GET DIAGNOSTICS v_rows = ROW_COUNT;
    RETURN jsonb_build_object('success', true, 'message', 'Device token unregistered', 'deactivated_count', v_rows);
END;
$$;

CREATE OR REPLACE FUNCTION public.mark_notification_read(p_notification_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID := auth.uid();
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized';
    END IF;

    UPDATE public.user_notifications
    SET is_read = true,
        read_at = timezone('utc'::text, now())
    WHERE id = p_notification_id AND user_id = v_user_id;

    RETURN jsonb_build_object('success', true);
END;
$$;

CREATE OR REPLACE FUNCTION public.mark_all_notifications_read()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_count INT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized';
    END IF;

    UPDATE public.user_notifications
    SET is_read = true,
        read_at = timezone('utc'::text, now())
    WHERE user_id = v_user_id AND is_read = false;

    GET DIAGNOSTICS v_count = ROW_COUNT;
    RETURN jsonb_build_object('success', true, 'marked_count', v_count);
END;
$$;

CREATE OR REPLACE FUNCTION public.enqueue_notification(
    p_user_id UUID,
    p_notification_type TEXT,
    p_title TEXT,
    p_body TEXT,
    p_destination TEXT DEFAULT 'home',
    p_entity_id TEXT DEFAULT NULL,
    p_idempotency_key TEXT DEFAULT NULL
)
RETURNS UUID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_notif_id UUID;
    v_key TEXT;
BEGIN
    v_key := coalesce(
        p_idempotency_key,
        p_notification_type || ':' || p_user_id::text || ':' || coalesce(p_entity_id, '') || ':' || extract(epoch from now())::text
    );

    INSERT INTO public.user_notifications (
        user_id, notification_type, title, body, destination,
        entity_id, is_read, created_at, idempotency_key
    ) VALUES (
        p_user_id, p_notification_type, p_title, p_body, coalesce(p_destination, 'home'),
        p_entity_id, false, timezone('utc'::text, now()), v_key
    )
    ON CONFLICT (idempotency_key) DO NOTHING
    RETURNING id INTO v_notif_id;

    IF v_notif_id IS NOT NULL AND EXISTS (
        SELECT 1 FROM public.user_device_tokens udt
        WHERE udt.user_id = p_user_id AND udt.is_active = true
    ) THEN
        INSERT INTO public.fcm_notification_queue (
            notification_id, target_user_id, status, attempts,
            next_attempt_at, created_at, updated_at
        ) VALUES (
            v_notif_id, p_user_id, 'PENDING', 0,
            timezone('utc'::text, now()), timezone('utc'::text, now()), timezone('utc'::text, now())
        );
    END IF;

    RETURN v_notif_id;
END;
$$;

CREATE OR REPLACE FUNCTION public.admin_broadcast_announcement(
    p_title TEXT,
    p_body TEXT,
    p_destination TEXT DEFAULT 'home'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin_id UUID := auth.uid();
    v_user RECORD;
    v_count INT := 0;
    v_clean_title TEXT := trim(p_title);
    v_clean_body TEXT := trim(p_body);
    v_announcement_id TEXT;
BEGIN
    IF v_admin_id IS NULL OR NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Only Revora Administrators can broadcast announcements.';
    END IF;

    IF length(v_clean_title) < 3 OR length(v_clean_body) < 3 THEN
        RAISE EXCEPTION 'Title and message body are required.';
    END IF;

    v_announcement_id := 'announcement:' || gen_random_uuid()::text;

    FOR v_user IN SELECT id FROM public.users WHERE is_banned = false LOOP
        PERFORM public.enqueue_notification(
            p_user_id := v_user.id,
            p_notification_type := 'ANNOUNCEMENT',
            p_title := v_clean_title,
            p_body := v_clean_body,
            p_destination := coalesce(p_destination, 'home'),
            p_entity_id := NULL,
            p_idempotency_key := v_announcement_id || ':' || v_user.id::text
        );
        v_count := v_count + 1;
    END LOOP;

    RETURN jsonb_build_object(
        'success', true,
        'recipients_count', v_count,
        'message', 'Announcement broadcast queued successfully.'
    );
END;
$$;

-- Notification Triggers
CREATE OR REPLACE FUNCTION public.trg_notify_wallet_deposit()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin RECORD;
    v_amount_inr NUMERIC;
BEGIN
    v_amount_inr := round((NEW.amount_inr_paise / 100.0), 2);

    IF TG_OP = 'INSERT' AND NEW.status = 'PENDING' THEN
        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' AND is_banned = false LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_DEPOSIT_PENDING',
                p_title := 'Deposit Verification Pending',
                p_body := 'New deposit of ₹' || v_amount_inr::text || ' (UTR: ' || coalesce(NEW.utr_number, 'Pending') || ') awaiting review.',
                p_destination := 'profile',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_deposit_pending:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' AND OLD.status IS DISTINCT FROM NEW.status THEN
        IF NEW.status = 'APPROVED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_DEPOSIT_APPROVED',
                p_title := 'Deposit Approved! 🎉',
                p_body := 'Your deposit of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' Coins) has been verified and added to your wallet.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'deposit_approved:' || NEW.id::text
            );
        ELSIF NEW.status = 'REJECTED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_DEPOSIT_REJECTED',
                p_title := 'Deposit Not Verified',
                p_body := 'Your deposit submission was declined' || CASE WHEN NEW.rejection_reason IS NOT NULL AND length(NEW.rejection_reason) > 0 THEN ': ' || NEW.rejection_reason ELSE '. Please check details.' END,
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'deposit_rejected:' || NEW.id::text
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_wallet_deposit_notify ON public.wallet_deposits;
CREATE TRIGGER trg_wallet_deposit_notify
    AFTER INSERT OR UPDATE OF status
    ON public.wallet_deposits
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_wallet_deposit();

CREATE OR REPLACE FUNCTION public.trg_notify_wallet_withdrawal()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin RECORD;
    v_amount_inr NUMERIC;
    v_player_label TEXT;
BEGIN
    v_amount_inr := round((NEW.amount_inr_paise / 100.0), 2);

    IF TG_OP = 'INSERT' AND NEW.status = 'PENDING' THEN
        SELECT coalesce(nullif(trim(free_fire_ign), ''), nullif(trim(full_name), ''), 'Player')
        INTO v_player_label
        FROM public.users
        WHERE id = NEW.user_id;

        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' AND is_banned = false LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_WITHDRAWAL_PENDING',
                p_title := 'Withdrawal Request Pending',
                p_body := 'New payout request of ₹' || v_amount_inr::text || ' (' || NEW.coin_amount::text || ' AC) for ' || coalesce(v_player_label, 'Player') || '.',
                p_destination := 'profile',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_withdrawal_pending:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' AND OLD.status IS DISTINCT FROM NEW.status THEN
        IF NEW.status = 'COMPLETED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_WITHDRAWAL_COMPLETED',
                p_title := 'Payout Processed! 💸',
                p_body := 'Your payout of ₹' || v_amount_inr::text || ' has been successfully transferred to your UPI ID.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'withdrawal_completed:' || NEW.id::text
            );
        ELSIF NEW.status = 'REJECTED' THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'WALLET_WITHDRAWAL_REJECTED',
                p_title := 'Withdrawal Request Declined',
                p_body := 'Your withdrawal was declined and coins have been restored to your wallet.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'withdrawal_rejected:' || NEW.id::text
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_wallet_withdrawal_notify ON public.wallet_withdrawals;
CREATE TRIGGER trg_wallet_withdrawal_notify
    AFTER INSERT OR UPDATE OF status
    ON public.wallet_withdrawals
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_wallet_withdrawal();

CREATE OR REPLACE FUNCTION public.trg_notify_tournament_events()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_player RECORD;
BEGIN
    IF TG_OP = 'UPDATE' AND
       ((OLD.room_released IS FALSE AND NEW.room_released IS TRUE) OR
        (coalesce(OLD.room_id, '') = '' AND coalesce(NEW.room_id, '') <> '' AND NEW.room_released IS TRUE)) THEN

        FOR v_player IN
            SELECT user_id FROM public.registrations
            WHERE tournament_id = NEW.id AND status = 'CONFIRMED'
        LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_player.user_id,
                p_notification_type := 'ROOM_CREDENTIALS_READY',
                p_title := 'Match Room Ready! ⚔️',
                p_body := 'Room details for ' || NEW.title || ' are now live. Open Revora to view your Room ID and Password.',
                p_destination := 'room',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'room_released:' || NEW.id::text || ':' || v_player.user_id::text
            );
        END LOOP;
    END IF;

    IF TG_OP = 'UPDATE' AND OLD.status <> 'CANCELLED' AND NEW.status = 'CANCELLED' THEN
        FOR v_player IN
            SELECT user_id FROM public.registrations
            WHERE tournament_id = NEW.id AND status IN ('CONFIRMED', 'REGISTERED')
        LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_player.user_id,
                p_notification_type := 'TOURNAMENT_CANCELLED',
                p_title := 'Tournament Cancelled',
                p_body := NEW.title || ' has been cancelled. Any entry fees have been refunded to your wallet.',
                p_destination := 'wallet',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'tour_cancelled:' || NEW.id::text || ':' || v_player.user_id::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_tournament_notify ON public.tournaments;
CREATE TRIGGER trg_tournament_notify
    AFTER UPDATE OF room_released, room_id, status
    ON public.tournaments
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_tournament_events();

CREATE OR REPLACE FUNCTION public.trg_notify_match_credentials()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_player RECORD;
    v_tour_title TEXT;
BEGIN
    IF TG_OP = 'UPDATE' AND
       coalesce(OLD.room_id, '') = '' AND coalesce(NEW.room_id, '') <> '' THEN

        SELECT title INTO v_tour_title FROM public.tournaments WHERE id = NEW.tournament_id;

        FOR v_player IN
            SELECT user_id FROM public.registrations
            WHERE tournament_id = NEW.tournament_id AND status = 'CONFIRMED'
        LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_player.user_id,
                p_notification_type := 'ROOM_CREDENTIALS_READY',
                p_title := 'Match #' || NEW.match_number::text || ' Room Ready! ⚔️',
                p_body := 'Room details for ' || coalesce(v_tour_title, 'your tournament') || ' (Match #' || NEW.match_number::text || ') are now live. Open Revora to view your Room ID and Password.',
                p_destination := 'room',
                p_entity_id := NEW.tournament_id::text,
                p_idempotency_key := 'match_room_released:' || NEW.id::text || ':' || v_player.user_id::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_match_credentials_notify ON public.tournament_matches;
CREATE TRIGGER trg_match_credentials_notify
    AFTER UPDATE OF room_id, room_password
    ON public.tournament_matches
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_match_credentials();

CREATE OR REPLACE FUNCTION public.trg_notify_registration_confirmed()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_tour_title TEXT;
BEGIN
    IF (TG_OP = 'INSERT' AND NEW.status = 'CONFIRMED') OR
       (TG_OP = 'UPDATE' AND OLD.status <> 'CONFIRMED' AND NEW.status = 'CONFIRMED') THEN

        SELECT title INTO v_tour_title FROM public.tournaments WHERE id = NEW.tournament_id;

        PERFORM public.enqueue_notification(
            p_user_id := NEW.user_id,
            p_notification_type := 'REGISTRATION_CONFIRMED',
            p_title := 'Slot Confirmed! 🎮',
            p_body := 'You are registered for ' || coalesce(v_tour_title, 'the tournament') || ' (Slot #' || NEW.slot_number::text || '). Good luck!',
            p_destination := 'my_games',
            p_entity_id := NEW.tournament_id::text,
            p_idempotency_key := 'reg_confirmed:' || NEW.tournament_id::text || ':' || NEW.user_id::text
        );
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_registration_notify ON public.registrations;
CREATE TRIGGER trg_registration_notify
    AFTER INSERT OR UPDATE OF status
    ON public.registrations
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_registration_confirmed();

CREATE OR REPLACE FUNCTION public.trg_notify_support_ticket()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_admin RECORD;
    v_player_label TEXT;
BEGIN
    IF TG_OP = 'INSERT' THEN
        SELECT coalesce(nullif(trim(free_fire_ign), ''), nullif(trim(full_name), ''), 'Player')
        INTO v_player_label
        FROM public.users
        WHERE id = NEW.user_id;

        FOR v_admin IN SELECT id FROM public.users WHERE role = 'ADMIN' AND is_banned = false LOOP
            PERFORM public.enqueue_notification(
                p_user_id := v_admin.id,
                p_notification_type := 'ADMIN_TICKET_OPENED',
                p_title := 'New Support Ticket',
                p_body := 'Support ticket #' || substring(NEW.id::text, 1, 8) || ' (' || NEW.category || ') opened by ' || coalesce(v_player_label, 'Player') || '.',
                p_destination := 'support',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'admin_ticket_open:' || NEW.id::text || ':' || v_admin.id::text
            );
        END LOOP;
        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF (coalesce(OLD.admin_reply, '') IS DISTINCT FROM coalesce(NEW.admin_reply, '') AND length(trim(coalesce(NEW.admin_reply, ''))) > 0)
           OR (OLD.status IS DISTINCT FROM NEW.status AND NEW.status IN ('IN_PROGRESS', 'RESOLVED', 'CLOSED')) THEN
            PERFORM public.enqueue_notification(
                p_user_id := NEW.user_id,
                p_notification_type := 'SUPPORT_TICKET_UPDATED',
                p_title := 'Support Ticket Update 💬',
                p_body := 'Your support ticket "' || coalesce(NEW.subject, '#' || substring(NEW.id::text, 1, 8)) || '" has been updated (' || NEW.status || ').',
                p_destination := 'support',
                p_entity_id := NEW.id::text,
                p_idempotency_key := 'ticket_updated:' || NEW.id::text || ':' || NEW.status || ':' || md5(coalesce(NEW.admin_reply, ''))
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_support_ticket_notify ON public.support_tickets;
CREATE TRIGGER trg_support_ticket_notify
    AFTER INSERT OR UPDATE OF status, admin_reply
    ON public.support_tickets
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_support_ticket();

-- =============================================================================
-- 8. CHAT MESSAGES RLS HARDENING (SUPPORT, TEAM, GLOBAL)
-- =============================================================================

DROP POLICY IF EXISTS "Users can view channel messages" ON public.chat_messages;
DROP POLICY IF EXISTS "Users can send messages" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_select_scoped" ON public.chat_messages;
DROP POLICY IF EXISTS "chat_messages_insert_own" ON public.chat_messages;
DROP POLICY IF EXISTS "Users can view global and their team/support messages" ON public.chat_messages;
CREATE POLICY "Users can view global and their team/support messages"
    ON public.chat_messages FOR SELECT
    TO authenticated
    USING (
        channel_type = 'GLOBAL'
        OR sender_id = auth.uid()
        OR public.is_admin()
        OR (
            channel_type = 'TEAM'
            AND EXISTS (
                SELECT 1
                FROM public.team_members tm
                WHERE tm.team_id::text = chat_messages.channel_id
                  AND tm.user_id = auth.uid()
            )
        )
        OR (
            channel_type = 'SUPPORT'
            AND EXISTS (
                SELECT 1
                FROM public.support_tickets st
                WHERE st.id::text = chat_messages.channel_id
                  AND st.user_id = auth.uid()
            )
        )
    );

DROP POLICY IF EXISTS "Authenticated users can send messages" ON public.chat_messages;
CREATE POLICY "Authenticated users can send messages"
    ON public.chat_messages FOR INSERT
    TO authenticated
    WITH CHECK (
        auth.uid() = sender_id
        AND (
            channel_type = 'GLOBAL'
            OR public.is_admin()
            OR (
                channel_type = 'TEAM'
                AND EXISTS (
                    SELECT 1
                    FROM public.team_members tm
                    WHERE tm.team_id::text = chat_messages.channel_id
                      AND tm.user_id = auth.uid()
                )
            )
            OR (
                channel_type = 'SUPPORT'
                AND EXISTS (
                    SELECT 1
                    FROM public.support_tickets st
                    WHERE st.id::text = chat_messages.channel_id
                      AND st.user_id = auth.uid()
                )
            )
        )
    );

-- =============================================================================
-- 9. STORAGE BUCKETS & RLS POLICIES (PUBLIC ASSETS vs PRIVATE PAYMENT PROOFS)
-- =============================================================================

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('arenax-assets', 'arenax-assets', true, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('revora-assets', 'revora-assets', true, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp']),
    ('deposit-screenshots', 'deposit-screenshots', false, 5242880, ARRAY['image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO UPDATE SET
    public = EXCLUDED.public,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS "Public read access for arenax-assets" ON storage.objects;
DROP POLICY IF EXISTS "Public read access for revora-assets" ON storage.objects;
DROP POLICY IF EXISTS "Authenticated users can upload payment proofs" ON storage.objects;
DROP POLICY IF EXISTS "Admins can update or delete storage assets" ON storage.objects;
DROP POLICY IF EXISTS "Authenticated users can upload to revora-assets" ON storage.objects;
DROP POLICY IF EXISTS "Admins and Organizers can modify revora-assets" ON storage.objects;
DROP POLICY IF EXISTS "Admins and Organizers can upload and upsert public assets" ON storage.objects;
DROP POLICY IF EXISTS "deposit_screenshots_insert_own" ON storage.objects;
DROP POLICY IF EXISTS "deposit_screenshots_select_own_or_admin" ON storage.objects;
DROP POLICY IF EXISTS "Deposit screenshots owner and admin select" ON storage.objects;
DROP POLICY IF EXISTS "Deposit screenshots owner insert" ON storage.objects;

CREATE POLICY "Public read access for arenax-assets"
    ON storage.objects FOR SELECT
    USING (bucket_id IN ('arenax-assets', 'revora-assets'));

CREATE POLICY "Admins and Organizers can upload and upsert public assets"
    ON storage.objects FOR ALL
    TO authenticated
    USING (
        bucket_id IN ('arenax-assets', 'revora-assets')
        AND public.is_organizer_or_admin()
    )
    WITH CHECK (
        bucket_id IN ('arenax-assets', 'revora-assets')
        AND public.is_organizer_or_admin()
    );

-- Deposit screenshots path enforced strictly to `<auth.uid()>/<timestamp>_<filename>`
-- matching SupabaseDataSource.uploadDepositScreenshotBytes (`$cleanUser/${System.currentTimeMillis()}_$safeName`)
CREATE POLICY "Deposit screenshots owner and admin select"
    ON storage.objects FOR SELECT
    TO authenticated
    USING (
        bucket_id = 'deposit-screenshots'
        AND (
            public.is_admin()
            OR (
                (storage.foldername(name))[1] = auth.uid()::text
                AND COALESCE(array_length(storage.foldername(name), 1), 0) = 1
            )
        )
    );

CREATE POLICY "Deposit screenshots owner insert"
    ON storage.objects FOR INSERT
    TO authenticated
    WITH CHECK (
        bucket_id = 'deposit-screenshots'
        AND (storage.foldername(name))[1] = auth.uid()::text
        AND COALESCE(array_length(storage.foldername(name), 1), 0) = 1
    );

-- =============================================================================
-- 10. SAFE PUBLIC VIEWS & LEAST-PRIVILEGE FUNCTION / TABLE GRANTS
-- =============================================================================

DROP VIEW IF EXISTS public.public_player_profiles;
CREATE VIEW public.public_player_profiles
WITH (security_invoker = false) AS
SELECT
    id,
    username,
    free_fire_ign,
    free_fire_uid,
    preferred_mode,
    team_name,
    role,
    booyah_count,
    total_matches,
    total_kills,
    avatar_url,
    created_at
FROM public.users
WHERE is_banned = false;

DROP VIEW IF EXISTS public.tournaments_public;
CREATE OR REPLACE VIEW public.tournaments_public
WITH (security_invoker = false) AS
SELECT
    id,
    title,
    game_mode,
    map,
    match_type,
    entry_fee_ac,
    prize_pool_ac,
    per_kill_ac,
    max_slots,
    registered_slots,
    status,
    start_time,
    room_released,
    rules,
    banner_url,
    reward_notes,
    organizer_id,
    created_at,
    updated_at
FROM public.tournaments;

GRANT SELECT ON public.public_player_profiles TO anon, authenticated, service_role;
GRANT SELECT ON public.tournaments_public TO anon, authenticated, service_role;

REVOKE ALL ON TABLE public.user_device_tokens FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.user_notifications FROM PUBLIC, anon, authenticated;
REVOKE ALL ON TABLE public.fcm_notification_queue FROM PUBLIC, anon, authenticated;

GRANT SELECT, UPDATE, DELETE ON public.user_device_tokens TO authenticated;
GRANT SELECT, UPDATE ON public.user_notifications TO authenticated;
GRANT ALL ON TABLE public.user_device_tokens, public.user_notifications, public.fcm_notification_queue TO service_role;

REVOKE ALL ON FUNCTION public.enqueue_notification(UUID, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.enqueue_notification(UUID, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) TO service_role;

REVOKE ALL ON FUNCTION public.trg_notify_wallet_deposit() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_wallet_withdrawal() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_tournament_events() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_match_credentials() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_registration_confirmed() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.trg_notify_support_ticket() FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION public.is_admin() TO anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.is_organizer_or_admin() TO anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.can_manage_tournament(UUID) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.get_tournament_room_access(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_tournament_room_access(UUID) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.get_tournament_match_room_access(UUID, UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_tournament_match_room_access(UUID, UUID) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.admin_assign_tournament_organizer(UUID, UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_assign_tournament_organizer(UUID, UUID) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.admin_mark_withdrawal_processing(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_mark_withdrawal_processing(UUID) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.cancel_tournament(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.cancel_tournament(TEXT, TEXT) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.cancel_tournament_match(TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.cancel_tournament_match(TEXT, TEXT) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.distribute_match_results_and_rewards(TEXT, TEXT, JSONB) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.distribute_match_results_and_rewards(TEXT, TEXT, JSONB) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.edit_tournament_results(TEXT, TEXT, JSONB) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.edit_tournament_results(TEXT, TEXT, JSONB) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.register_device_token(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.register_device_token(TEXT, TEXT, TEXT) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.unregister_device_token(TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.unregister_device_token(TEXT) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.mark_notification_read(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_notification_read(UUID) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.mark_all_notifications_read() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_all_notifications_read() TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.admin_broadcast_announcement(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_broadcast_announcement(TEXT, TEXT, TEXT) TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';

COMMIT;

