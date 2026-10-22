-- ============================================================================
-- REVORA ESPORTS PLATFORM — CANCELLATION, REFUNDS & HOME BANNERS MIGRATION
-- File: supabase/migrations/20261019_revora_cancellation_and_banners.sql
-- Description:
--   1. Creation of home_banners table with Row Level Security (RLS)
--   2. Storage policies for promotional banners
--   3. Secure, atomic server-side RPC for tournament cancellation with
--      automatic, idempotent participant AC refunds
--   4. Match cancellation RPC
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. HOME BANNERS TABLE
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.home_banners (
    id TEXT PRIMARY KEY,
    image_url TEXT NOT NULL,
    title TEXT NOT NULL,
    subtitle TEXT NOT NULL DEFAULT '',
    destination_type TEXT NOT NULL DEFAULT 'NONE', -- 'TOURNAMENT', 'WALLET', 'EXTERNAL', 'NONE'
    destination_value TEXT NOT NULL DEFAULT '',
    display_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    start_date TIMESTAMPTZ,
    end_date TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_home_banners_active_order ON public.home_banners(is_active, display_order);

-- Enable RLS
ALTER TABLE public.home_banners ENABLE ROW LEVEL SECURITY;

-- Everyone can read active banners within schedule
DROP POLICY IF EXISTS "Public can view active home banners" ON public.home_banners;
CREATE POLICY "Public can view active home banners"
    ON public.home_banners FOR SELECT
    USING (
        is_active = true
        AND (start_date IS NULL OR start_date <= timezone('utc'::text, now()))
        AND (end_date IS NULL OR end_date >= timezone('utc'::text, now()))
    );

-- Admins and Organizers can view all banners (including drafts and inactive)
DROP POLICY IF EXISTS "Admins and Organizers can view all banners" ON public.home_banners;
CREATE POLICY "Admins and Organizers can view all banners"
    ON public.home_banners FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.users
            WHERE users.id = auth.uid()
              AND users.role IN ('ADMIN', 'ORGANIZER')
        )
    );

-- Admins and Organizers can manage banners
DROP POLICY IF EXISTS "Admins and Organizers can manage home banners" ON public.home_banners;
CREATE POLICY "Admins and Organizers can manage home banners"
    ON public.home_banners FOR ALL
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.users
            WHERE users.id = auth.uid()
              AND users.role IN ('ADMIN', 'ORGANIZER')
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.users
            WHERE users.id = auth.uid()
              AND users.role IN ('ADMIN', 'ORGANIZER')
        )
    );

-- ----------------------------------------------------------------------------
-- 2. STORAGE POLICIES FOR REVORA ASSETS (BANNERS & DEPOSITS)
-- ----------------------------------------------------------------------------
-- Ensure storage bucket 'revora-assets' or 'arenax-assets' exists
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'revora-assets',
    'revora-assets',
    true,
    5242880, -- 5MB
    ARRAY['image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO UPDATE SET
    public = true,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

-- Public read access for banners
DROP POLICY IF EXISTS "Public read access for revora-assets" ON storage.objects;
CREATE POLICY "Public read access for revora-assets"
    ON storage.objects FOR SELECT
    USING (bucket_id IN ('revora-assets', 'arenax-assets'));

-- Authenticated upload access
DROP POLICY IF EXISTS "Authenticated users can upload to revora-assets" ON storage.objects;
CREATE POLICY "Authenticated users can upload to revora-assets"
    ON storage.objects FOR INSERT
    TO authenticated
    WITH CHECK (bucket_id IN ('revora-assets', 'arenax-assets'));

-- Admin and Organizer delete/update access
DROP POLICY IF EXISTS "Admins and Organizers can modify revora-assets" ON storage.objects;
CREATE POLICY "Admins and Organizers can modify revora-assets"
    ON storage.objects FOR ALL
    TO authenticated
    USING (
        bucket_id IN ('revora-assets', 'arenax-assets')
        AND EXISTS (
            SELECT 1 FROM public.users
            WHERE users.id = auth.uid()
              AND users.role IN ('ADMIN', 'ORGANIZER')
        )
    );

-- ----------------------------------------------------------------------------
-- 3. SERVER-SIDE RPC: CANCEL TOURNAMENT WITH AUTOMATIC ATOMIC REFUNDS
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.cancel_tournament(
    p_tournament_id TEXT,
    p_reason TEXT DEFAULT 'Cancelled by tournament organizer'
)
RETURNS JSONB AS $$
DECLARE
    v_operator_id UUID;
    v_operator_role TEXT;
    v_tour public.tournaments%ROWTYPE;
    v_reg RECORD;
    v_account_id UUID;
    v_refund_ac INT;
    v_refunded_count INT := 0;
    v_refunded_total_ac INT := 0;
    v_idempotency_key TEXT;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    -- 1. Authenticate calling user
    v_operator_id := auth.uid();
    IF v_operator_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required.';
    END IF;

    -- 2. Verify Admin or Organizer role
    SELECT role INTO v_operator_role
    FROM public.users
    WHERE id = v_operator_id;

    IF v_operator_role NOT IN ('ADMIN', 'ORGANIZER') THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators and Organizers can cancel tournaments.';
    END IF;

    -- 3. Fetch tournament with row-level lock
    SELECT * INTO v_tour
    FROM public.tournaments
    WHERE id = p_tournament_id
    FOR UPDATE;

    IF v_tour.id IS NULL THEN
        RAISE EXCEPTION 'Tournament % not found.', p_tournament_id;
    END IF;

    -- Organizers can only cancel their own tournaments (unless Admin)
    IF v_operator_role = 'ORGANIZER' AND v_tour.organizer_id IS NOT NULL AND v_tour.organizer_id != v_operator_id::text THEN
        RAISE EXCEPTION 'Unauthorized: Organizers can only cancel their own tournaments.';
    END IF;

    -- 4. Check tournament status
    IF v_tour.status = 'CANCELLED' THEN
        RETURN jsonb_build_object(
            'success', true,
            'status', 'ALREADY_CANCELLED',
            'message', 'Tournament is already cancelled.',
            'refunded_count', 0,
            'refunded_total_ac', 0
        );
    END IF;

    IF v_tour.status = 'COMPLETED' THEN
        RAISE EXCEPTION 'Cannot cancel a tournament that has already completed.';
    END IF;

    -- 5. Mark tournament as CANCELLED
    UPDATE public.tournaments
    SET status = 'CANCELLED',
        reward_notes = COALESCE(p_reason, 'Cancelled by organizer'),
        updated_at = v_now
    WHERE id = p_tournament_id;

    -- 6. Update all matches in the tournament to ABANDONED
    UPDATE public.tournament_matches
    SET status = 'ABANDONED',
        notes = COALESCE(p_reason, 'Tournament cancelled'),
        updated_at = v_now
    WHERE tournament_id = p_tournament_id;

    -- 7. Process automatic refunds for eligible participants
    FOR v_reg IN
        SELECT id, user_id, entry_fee_paid, status, payment_status
        FROM public.registrations
        WHERE tournament_id = p_tournament_id
          AND payment_status = 'PAID'
          AND status != 'CANCELLED'
        FOR UPDATE
    LOOP
        -- Calculate refund amount in AC (1 INR = 10 AC)
        v_refund_ac := (COALESCE(v_reg.entry_fee_paid, 0) * 10)::INT;

        IF v_refund_ac > 0 THEN
            v_idempotency_key := format('refund_cancel_%s_%s', p_tournament_id, v_reg.id);

            -- Ensure idempotency: only refund if not already credited in wallet ledger
            IF NOT EXISTS (SELECT 1 FROM public.wallet_ledger WHERE idempotency_key = v_idempotency_key) THEN
                -- Fetch or create participant's wallet
                v_account_id := public.get_or_create_wallet_account(v_reg.user_id);

                -- Increment wallet balance atomically
                UPDATE public.wallet_accounts
                SET available_balance = available_balance + v_refund_ac,
                    updated_at = v_now
                WHERE id = v_account_id;

                -- Insert immutable ledger record
                INSERT INTO public.wallet_ledger (
                    user_id,
                    wallet_account_id,
                    transaction_type,
                    direction,
                    amount,
                    currency_code,
                    status,
                    idempotency_key,
                    reference_type,
                    reference_id,
                    description,
                    metadata,
                    created_at,
                    processed_at
                ) VALUES (
                    v_reg.user_id,
                    v_account_id,
                    'REFUND',
                    'CREDIT',
                    v_refund_ac,
                    'AC',
                    'COMPLETED',
                    v_idempotency_key,
                    'TOURNAMENT_CANCELLATION',
                    p_tournament_id,
                    format('Refund for cancelled tournament: %s (+%s AC)', v_tour.name, v_refund_ac),
                    jsonb_build_object(
                        'tournament_id', p_tournament_id,
                        'registration_id', v_reg.id,
                        'cancellation_reason', p_reason,
                        'operator_id', v_operator_id
                    ),
                    v_now,
                    v_now
                );

                -- Financial audit log entry
                INSERT INTO public.financial_audit_logs (
                    action,
                    performed_by,
                    target_user_id,
                    amount_inr,
                    details
                ) VALUES (
                    'TOURNAMENT_CANCELLATION_REFUND',
                    v_operator_id,
                    v_reg.user_id,
                    (v_refund_ac / 10.0),
                    jsonb_build_object(
                        'tournament_id', p_tournament_id,
                        'registration_id', v_reg.id,
                        'coins_refunded', v_refund_ac,
                        'reason', p_reason
                    )
                );

                v_refunded_count := v_refunded_count + 1;
                v_refunded_total_ac := v_refunded_total_ac + v_refund_ac;
            END IF;
        END IF;

        -- Update registration record status
        UPDATE public.registrations
        SET status = 'CANCELLED',
            payment_status = 'REFUNDED'
        WHERE id = v_reg.id;
    END LOOP;

    RETURN jsonb_build_object(
        'success', true,
        'status', 'CANCELLED',
        'message', format('Tournament cancelled successfully. %s participant(s) refunded %s AC.', v_refunded_count, v_refunded_total_ac),
        'refunded_count', v_refunded_count,
        'refunded_total_ac', v_refunded_total_ac
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;

-- ----------------------------------------------------------------------------
-- 4. SERVER-SIDE RPC: CANCEL INDIVIDUAL MATCH
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.cancel_tournament_match(
    p_match_id TEXT,
    p_reason TEXT DEFAULT 'Match cancelled by organizer'
)
RETURNS JSONB AS $$
DECLARE
    v_operator_id UUID;
    v_operator_role TEXT;
    v_match public.tournament_matches%ROWTYPE;
BEGIN
    v_operator_id := auth.uid();
    IF v_operator_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required.';
    END IF;

    SELECT role INTO v_operator_role
    FROM public.users
    WHERE id = v_operator_id;

    IF v_operator_role NOT IN ('ADMIN', 'ORGANIZER') THEN
        RAISE EXCEPTION 'Unauthorized: Only Administrators and Organizers can cancel matches.';
    END IF;

    SELECT * INTO v_match
    FROM public.tournament_matches
    WHERE id = p_match_id
    FOR UPDATE;

    IF v_match.id IS NULL THEN
        RAISE EXCEPTION 'Match % not found.', p_match_id;
    END IF;

    UPDATE public.tournament_matches
    SET status = 'ABANDONED',
        notes = COALESCE(p_reason, 'Match cancelled'),
        updated_at = timezone('utc'::text, now())
    WHERE id = p_match_id;

    RETURN jsonb_build_object(
        'success', true,
        'match_id', p_match_id,
        'status', 'ABANDONED',
        'message', 'Match cancelled successfully.'
    );
END;
$$ LANGUAGE plpgsql SECURITY DEFINER;
