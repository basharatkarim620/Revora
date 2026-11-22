-- =============================================================================
-- REVORA VERSION 2.0 — PHONE PERSISTENCE, STORAGE & WITHDRAWAL HARDENING
-- File: supabase/migrations/20261025_revora_v2_phone_storage_withdrawal_hardening.sql
--
-- Purpose:
--   1. Adds `mobile_number` column to `public.users` (if missing), backfills it
--      from `auth.users.raw_user_meta_data`, and updates `handle_new_auth_user()`
--      and `public_player_profiles` so sign-up phone numbers persist reliably.
--   2. Adds `public.admin_mark_withdrawal_processing(UUID)` with row-level
--      locking (`FOR UPDATE`) so withdrawal processing state is server-persisted
--      and protected against concurrent/duplicate admin actions.
--   3. Ensures `public.wallet_settings` default row exists and hardens
--      `arenax-assets` / `revora-assets` Storage RLS policies (`WITH CHECK`) so
--      Admin QR code (`admin_qr/`), home banner (`home_banners/`), and
--      tournament thumbnail (`tournament-banners/`) uploads & upserts succeed.
--
-- Safety:
--   - Strictly additive and idempotent (`IF NOT EXISTS`, `CREATE OR REPLACE`).
--   - Does NOT drop tables, truncate data, or alter wallet balances.
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 1. SIGN-UP PHONE NUMBER PERSISTENCE ON public.users
-- -----------------------------------------------------------------------------

ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS mobile_number TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS is_banned BOOLEAN NOT NULL DEFAULT false;

-- Backfill existing users whose mobile_number was stored in auth.users metadata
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

-- Update atomic user provisioning trigger function to persist mobile_number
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

    IF NOT EXISTS (SELECT 1 FROM public.users WHERE id = new.id) THEN
        RAISE EXCEPTION 'Signup provisioning failed: user profile was not created for % (auth transaction aborted)', new.id;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM public.wallet_accounts WHERE user_id = new.id AND currency_code = 'AC') THEN
        RAISE EXCEPTION 'Signup provisioning failed: wallet account was not created for % (auth transaction aborted)', new.id;
    END IF;

    RETURN new;
END;
$$;

REVOKE ALL ON FUNCTION public.handle_new_auth_user() FROM PUBLIC, anon, authenticated;

-- -----------------------------------------------------------------------------
-- 2. ATOMIC ADMIN WITHDRAWAL PROCESSING RPC
-- -----------------------------------------------------------------------------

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

REVOKE ALL ON FUNCTION public.admin_mark_withdrawal_processing(UUID) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_mark_withdrawal_processing(UUID) TO authenticated, service_role;

-- -----------------------------------------------------------------------------
-- 3. STORAGE BUCKET & WALLET SETTINGS UPSERT / QR UPLOAD HARDENING
-- -----------------------------------------------------------------------------

-- Ensure default wallet_settings row exists and allow Admin INSERT + UPDATE (upsert)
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

DROP POLICY IF EXISTS "Only Admins can modify wallet settings" ON public.wallet_settings;
CREATE POLICY "Only Admins can modify wallet settings"
    ON public.wallet_settings FOR ALL
    TO authenticated
    USING (public.is_admin())
    WITH CHECK (public.is_admin());

-- Ensure public storage bucket 'arenax-assets' exists with explicit INSERT/UPDATE WITH CHECK
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'arenax-assets',
    'arenax-assets',
    true,
    5242880,
    ARRAY['image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO UPDATE SET
    public = true,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS "Public read access for arenax-assets" ON storage.objects;
CREATE POLICY "Public read access for arenax-assets"
    ON storage.objects FOR SELECT
    USING (bucket_id IN ('arenax-assets', 'revora-assets'));

DROP POLICY IF EXISTS "Authenticated users can upload payment proofs"
ON storage.objects;

DROP POLICY IF EXISTS "Admins can update or delete storage assets"
ON storage.objects;

DROP POLICY IF EXISTS "Authenticated users can upload to revora-assets"
ON storage.objects;

DROP POLICY IF EXISTS "Admins and Organizers can modify revora-assets"
ON storage.objects;

DROP POLICY IF EXISTS "Admins and Organizers can upload and upsert public assets" ON storage.objects;
CREATE POLICY "Admins and Organizers can upload and upsert public assets"
    ON storage.objects FOR ALL
    TO authenticated
    USING (
        bucket_id IN ('arenax-assets', 'revora-assets')
        AND EXISTS (
            SELECT 1 FROM public.users
            WHERE users.id = auth.uid()
              AND users.role IN ('ADMIN', 'ORGANIZER')
              AND users.is_banned = false
        )
    )
    WITH CHECK (
        bucket_id IN ('arenax-assets', 'revora-assets')
        AND EXISTS (
            SELECT 1 FROM public.users
            WHERE users.id = auth.uid()
              AND users.role IN ('ADMIN', 'ORGANIZER')
              AND users.is_banned = false
        )
    );

COMMIT;
