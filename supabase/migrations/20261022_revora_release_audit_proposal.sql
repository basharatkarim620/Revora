-- =============================================================================
-- REVORA — POST-IMPLEMENTATION RELEASE AUDIT SQL PROPOSAL (DO NOT AUTO-DEPLOY)
-- =============================================================================
-- IMPORTANT:
-- This file is a reviewable SQL migration proposal prepared during the Release
-- Safety Audit. It has NOT been deployed to the live Supabase project.
-- Review and approve before executing in the Supabase SQL Editor.
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 1. A1: Dedicated Participant Roster Column on public.registrations
-- -----------------------------------------------------------------------------
-- Previously, Duo/Squad roster details were serialized into `contact_phone`.
-- While the Android client now uses `RosterCodec` (`RV1|...`) to safely preserve
-- contact phone numbers and backward compatibility without schema breaks, adding
-- a dedicated `participant_roster JSONB` column separates contact telemetry from
-- structured squad participant records.
ALTER TABLE public.registrations
    ADD COLUMN IF NOT EXISTS participant_roster JSONB DEFAULT '[]'::jsonb;

COMMENT ON COLUMN public.registrations.participant_roster IS
    'Structured JSONB array of Duo/Squad participant entries (slot, ign, gameUid, isCaptain).';

-- -----------------------------------------------------------------------------
-- 2. A1/A4: Fix cancel_tournament Refund Filter ('PAID' vs 'COMPLETED')
-- -----------------------------------------------------------------------------
-- `deduct_tournament_entry_fee` inserts registrations with `payment_status = 'COMPLETED'`,
-- whereas the previous `cancel_tournament` RPC only refunded rows where
-- `payment_status = 'PAID'`. Expanding the check to `IN ('PAID', 'COMPLETED')`
-- ensures paid registrations are refunded atomically if a tournament is cancelled.
CREATE OR REPLACE FUNCTION public.cancel_tournament(
    p_tournament_id UUID,
    p_reason TEXT DEFAULT 'Cancelled by organizer'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_tournament RECORD;
    v_reg RECORD;
    v_refunded_count INT := 0;
    v_total_refunded NUMERIC(12, 2) := 0;
BEGIN
    IF NOT public.is_admin_or_organizer() THEN
        RAISE EXCEPTION 'Forbidden: Only admins or organizers can cancel tournaments';
    END IF;

    SELECT * INTO v_tournament
    FROM public.tournaments
    WHERE id = p_tournament_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Tournament not found: %', p_tournament_id;
    END IF;

    IF v_tournament.status = 'CANCELLED' THEN
        RETURN jsonb_build_object(
            'status', 'already_cancelled',
            'tournament_id', p_tournament_id,
            'refunded_count', 0,
            'total_refunded', 0
        );
    END IF;

    IF v_tournament.status = 'COMPLETED' THEN
        RAISE EXCEPTION 'Cannot cancel a completed tournament';
    END IF;

    FOR v_reg IN
        SELECT *
        FROM public.registrations
        WHERE tournament_id = p_tournament_id
          AND status IN ('CONFIRMED', 'PENDING', 'REGISTERED')
          AND payment_status IN ('PAID', 'COMPLETED')
        FOR UPDATE
    LOOP
        IF COALESCE(v_tournament.entry_fee, 0) > 0 THEN
            UPDATE public.users
            SET wallet_balance = wallet_balance + v_tournament.entry_fee,
                updated_at = NOW()
            WHERE id = v_reg.user_id;

            INSERT INTO public.transactions (
                user_id,
                type,
                amount,
                currency,
                status,
                reference_id,
                description,
                created_at
            ) VALUES (
                v_reg.user_id,
                'ENTRY_FEE_REFUND',
                v_tournament.entry_fee,
                'Coins',
                'COMPLETED',
                p_tournament_id::text,
                'Refund for cancelled tournament: ' || v_tournament.title || ' (' || COALESCE(NULLIF(TRIM(p_reason), ''), 'Cancelled') || ')',
                NOW()
            );

            v_total_refunded := v_total_refunded + v_tournament.entry_fee;
        END IF;

        UPDATE public.registrations
        SET status = 'CANCELLED',
            payment_status = CASE
                WHEN COALESCE(v_tournament.entry_fee, 0) > 0 THEN 'REFUNDED'
                ELSE payment_status
            END
        WHERE id = v_reg.id;

        v_refunded_count := v_refunded_count + 1;
    END LOOP;

    UPDATE public.tournaments
    SET status = 'CANCELLED',
        current_players = 0,
        room_id = NULL,
        room_password = NULL,
        updated_at = NOW()
    WHERE id = p_tournament_id;

    RETURN jsonb_build_object(
        'status', 'cancelled',
        'tournament_id', p_tournament_id,
        'refunded_count', v_refunded_count,
        'total_refunded', v_total_refunded
    );
END;
$$;

-- -----------------------------------------------------------------------------
-- 3. A2: Support Desk RLS Fix on public.chat_messages
-- -----------------------------------------------------------------------------
-- Fixes two critical RLS issues in `chat_messages`:
-- 1) Ordinary users could not read admin replies on their own support ticket
--    because `SELECT` checked `sender_id = auth.uid()` instead of ticket ownership.
-- 2) Ordinary users could insert `SUPPORT` messages with an arbitrary `channel_id`
--    because `INSERT` did not verify ownership of the target `support_tickets` row.

DROP POLICY IF EXISTS "chat_messages_select_scoped" ON public.chat_messages;
CREATE POLICY "chat_messages_select_scoped"
    ON public.chat_messages FOR SELECT
    TO authenticated
    USING (
        channel_type = 'GLOBAL'
        OR (
            channel_type = 'SUPPORT'
            AND (
                public.is_admin()
                OR EXISTS (
                    SELECT 1
                    FROM public.support_tickets st
                    WHERE st.id::text = chat_messages.channel_id
                      AND st.user_id = auth.uid()
                )
            )
        )
        OR (
            channel_type = 'SQUAD'
            AND (
                public.is_admin()
                OR EXISTS (
                    SELECT 1
                    FROM public.squad_members sm
                    WHERE sm.squad_id::text = chat_messages.channel_id
                      AND sm.user_id = auth.uid()
                )
            )
        )
        OR (
            channel_type = 'DIRECT'
            AND (
                sender_id = auth.uid()
                OR recipient_id = auth.uid()
                OR public.is_admin()
            )
        )
    );

DROP POLICY IF EXISTS "chat_messages_insert_own" ON public.chat_messages;
CREATE POLICY "chat_messages_insert_own"
    ON public.chat_messages FOR INSERT
    TO authenticated
    WITH CHECK (
        sender_id = auth.uid()
        AND (
            channel_type = 'GLOBAL'
            OR (
                channel_type = 'SUPPORT'
                AND (
                    public.is_admin()
                    OR EXISTS (
                        SELECT 1
                        FROM public.support_tickets st
                        WHERE st.id::text = chat_messages.channel_id
                          AND st.user_id = auth.uid()
                    )
                )
            )
            OR (
                channel_type = 'SQUAD'
                AND (
                    public.is_admin()
                    OR EXISTS (
                        SELECT 1
                        FROM public.squad_members sm
                        WHERE sm.squad_id::text = chat_messages.channel_id
                          AND sm.user_id = auth.uid()
                    )
                )
            )
            OR (
                channel_type = 'DIRECT'
                AND recipient_id IS NOT NULL
            )
        )
    );

-- -----------------------------------------------------------------------------
-- 4. A3: Private Storage Bucket for Deposit Screenshots
-- -----------------------------------------------------------------------------
-- Keeps promotional banners in public `arenax-assets` while isolating user
-- financial deposit screenshots in a private `deposit-screenshots` bucket.
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'deposit-screenshots',
    'deposit-screenshots',
    false,
    5242880,
    ARRAY['image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO UPDATE
SET public = false,
    file_size_limit = 5242880,
    allowed_mime_types = ARRAY['image/jpeg', 'image/png', 'image/webp'];

DROP POLICY IF EXISTS "deposit_screenshots_insert_own" ON storage.objects;
CREATE POLICY "deposit_screenshots_insert_own"
    ON storage.objects FOR INSERT
    TO authenticated
    WITH CHECK (
        bucket_id = 'deposit-screenshots'
        AND (storage.foldername(name))[1] = auth.uid()::text
    );

DROP POLICY IF EXISTS "deposit_screenshots_select_own_or_admin" ON storage.objects;
CREATE POLICY "deposit_screenshots_select_own_or_admin"
    ON storage.objects FOR SELECT
    TO authenticated
    USING (
        bucket_id = 'deposit-screenshots'
        AND (
            (storage.foldername(name))[1] = auth.uid()::text
            OR public.is_admin()
        )
    );

COMMIT;
