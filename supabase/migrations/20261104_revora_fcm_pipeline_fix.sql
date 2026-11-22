-- ============================================================================
-- REVORA ESPORTS PLATFORM — FCM PUSH PIPELINE & OUTBOX RELIABILITY FIX
-- File: supabase/migrations/20261104_revora_fcm_pipeline_fix.sql
--
-- Fixes applied:
--   1. Deduplicates active FCM tokens in `public.user_device_tokens` and updates
--      `public.register_device_token` so reinstalling or clearing app data (which
--      generates a new `device_id` for the same `fcm_token`) deactivates any older
--      rows sharing the same `fcm_token`.
--   2. Updates `public.enqueue_notification` so in-app notifications (`user_notifications`)
--      are always created for all recipients (preserving in-app history and unread counts),
--      while `fcm_notification_queue` outbox jobs are only inserted for users who have at
--      least one active device token in `public.user_device_tokens` (preventing tokenless
--      accounts from starving the FCM worker queue during Admin Broadcasts).
--   3. Marks existing stuck `PENDING` outbox rows for users with zero active device tokens
--      as `FAILED` so the outbox backlog is immediately cleared.
--   4. Updates `public.admin_broadcast_announcement` to return both `recipients_count`
--      and `push_queued_count`.
--   5. Adds an automatic `pg_net` database trigger (when the `pg_net` extension is enabled)
--      to invoke `/functions/v1/send-fcm` asynchronously whenever new `PENDING` outbox
--      jobs are inserted.
-- ============================================================================

BEGIN;

-- 1. Clean up any existing duplicate active fcm_token rows (keep only the newest row active per fcm_token)
WITH ranked_tokens AS (
    SELECT
        id,
        ROW_NUMBER() OVER (
            PARTITION BY fcm_token
            ORDER BY updated_at DESC, created_at DESC, id DESC
        ) AS rn
    FROM public.user_device_tokens
    WHERE is_active = true
)
UPDATE public.user_device_tokens udt
SET is_active = false,
    updated_at = timezone('utc'::text, now())
FROM ranked_tokens rt
WHERE udt.id = rt.id
  AND rt.rn > 1;

-- 2. Mark existing stuck PENDING outbox rows for users without any active device token as FAILED
UPDATE public.fcm_notification_queue q
SET status = 'FAILED',
    last_error = 'No active devices registered for user',
    updated_at = timezone('utc'::text, now())
WHERE q.status = 'PENDING'
  AND NOT EXISTS (
      SELECT 1
      FROM public.user_device_tokens udt
      WHERE udt.user_id = q.target_user_id
        AND udt.is_active = true
  );

-- 2b. Deduplicate any historical duplicate notification_id rows in fcm_notification_queue
--     and enforce a unique index on notification_id for strict outbox idempotency.
WITH ranked_queue AS (
    SELECT id,
           row_number() OVER (
               PARTITION BY notification_id
               ORDER BY created_at ASC, id ASC
           ) AS rn
    FROM public.fcm_notification_queue
)
DELETE FROM public.fcm_notification_queue q
USING ranked_queue rq
WHERE q.id = rq.id
  AND rq.rn > 1;

CREATE UNIQUE INDEX IF NOT EXISTS idx_fcm_queue_notification_id_unique
    ON public.fcm_notification_queue(notification_id);

-- 3. Harden register_device_token to enforce both device_id and fcm_token exclusivity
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
    v_clean_device_id TEXT := trim(coalesce(p_device_id, ''));
    v_clean_token TEXT := trim(coalesce(p_fcm_token, ''));
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: User is not authenticated';
    END IF;

    IF length(v_clean_device_id) < 4 OR length(v_clean_token) < 10 THEN
        RAISE EXCEPTION 'Invalid parameters: device_id and fcm_token are required';
    END IF;

    -- Deactivate any other row that shares this device_id (for another user)
    -- OR shares the exact same physical fcm_token (e.g. after app reinstall or account switch)
    UPDATE public.user_device_tokens
    SET is_active = false,
        updated_at = timezone('utc'::text, now())
    WHERE is_active = true
      AND (
          (device_id = v_clean_device_id AND user_id != v_user_id)
          OR (fcm_token = v_clean_token AND (user_id != v_user_id OR device_id != v_clean_device_id))
      );

    INSERT INTO public.user_device_tokens (
        user_id,
        device_id,
        fcm_token,
        device_model,
        platform,
        is_active,
        created_at,
        updated_at,
        last_seen_at
    ) VALUES (
        v_user_id,
        v_clean_device_id,
        v_clean_token,
        coalesce(trim(p_device_model), ''),
        'ANDROID',
        true,
        timezone('utc'::text, now()),
        timezone('utc'::text, now()),
        timezone('utc'::text, now())
    )
    ON CONFLICT (user_id, device_id) DO UPDATE SET
        fcm_token = EXCLUDED.fcm_token,
        device_model = CASE
            WHEN length(EXCLUDED.device_model) > 0 THEN EXCLUDED.device_model
            ELSE public.user_device_tokens.device_model
        END,
        is_active = true,
        updated_at = timezone('utc'::text, now()),
        last_seen_at = timezone('utc'::text, now());

    RETURN jsonb_build_object(
        'success', true,
        'message', 'Device token registered successfully'
    );
END;
$$;

-- 4. Update enqueue_notification so user_notifications is always populated, while
--    fcm_notification_queue is only populated when the user has at least one active token.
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
    v_has_active_device BOOLEAN := false;
BEGIN
    v_key := coalesce(
        p_idempotency_key,
        p_notification_type || ':' || p_user_id::text || ':' || coalesce(p_entity_id, '') || ':' || extract(epoch from now())::text
    );

    -- 1. Always insert in-app notification record (idempotent)
    INSERT INTO public.user_notifications (
        user_id,
        notification_type,
        title,
        body,
        destination,
        entity_id,
        is_read,
        created_at,
        idempotency_key
    ) VALUES (
        p_user_id,
        p_notification_type,
        p_title,
        p_body,
        coalesce(p_destination, 'home'),
        p_entity_id,
        false,
        timezone('utc'::text, now()),
        v_key
    )
    ON CONFLICT (idempotency_key) DO NOTHING
    RETURNING id INTO v_notif_id;

    -- 2. Only enqueue an FCM push outbox job if the notification is new AND the user has >= 1 active device token
    IF v_notif_id IS NOT NULL THEN
        SELECT EXISTS (
            SELECT 1
            FROM public.user_device_tokens udt
            WHERE udt.user_id = p_user_id
              AND udt.is_active = true
        ) INTO v_has_active_device;

        IF v_has_active_device THEN
            INSERT INTO public.fcm_notification_queue (
                notification_id,
                target_user_id,
                status,
                attempts,
                next_attempt_at,
                created_at,
                updated_at
            ) VALUES (
                v_notif_id,
                p_user_id,
                'PENDING',
                0,
                timezone('utc'::text, now()),
                timezone('utc'::text, now()),
                timezone('utc'::text, now())
            )
            ON CONFLICT (notification_id) DO NOTHING;
        END IF;
    END IF;

    RETURN v_notif_id;
END;
$$;

-- 5. Update admin_broadcast_announcement to report both total recipients and push-queued devices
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
    v_push_queued INT := 0;
    v_notif_id UUID;
    v_clean_title TEXT := trim(coalesce(p_title, ''));
    v_clean_body TEXT := trim(coalesce(p_body, ''));
    v_announcement_id TEXT;
BEGIN
    IF v_admin_id IS NULL OR NOT public.is_admin() THEN
        RAISE EXCEPTION 'Unauthorized: Only Revora Administrators can broadcast announcements.';
    END IF;

    IF length(v_clean_title) < 3 OR length(v_clean_body) < 3 THEN
        RAISE EXCEPTION 'Title and message body are required.';
    END IF;

    v_announcement_id := 'announcement:' || gen_random_uuid()::text;

    FOR v_user IN
        SELECT u.id,
               EXISTS (
                   SELECT 1
                   FROM public.user_device_tokens udt
                   WHERE udt.user_id = u.id
                     AND udt.is_active = true
               ) AS has_active_device
        FROM public.users u
        WHERE coalesce(u.is_banned, false) = false
    LOOP
        v_notif_id := public.enqueue_notification(
            p_user_id := v_user.id,
            p_notification_type := 'ANNOUNCEMENT',
            p_title := v_clean_title,
            p_body := v_clean_body,
            p_destination := coalesce(nullif(trim(p_destination), ''), 'home'),
            p_entity_id := NULL,
            p_idempotency_key := v_announcement_id || ':' || v_user.id::text
        );
        IF v_notif_id IS NOT NULL THEN
            v_count := v_count + 1;
            IF v_user.has_active_device THEN
                v_push_queued := v_push_queued + 1;
            END IF;
        END IF;
    END LOOP;

    RETURN jsonb_build_object(
        'success', true,
        'recipients_count', v_count,
        'push_queued_count', v_push_queued,
        'message', 'Announcement broadcast queued successfully.'
    );
END;
$$;

-- 6. Enable pg_net extension (if permitted) and configure automatic server-side webhook trigger
DO $ext$
BEGIN
    CREATE EXTENSION IF NOT EXISTS pg_net;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'pg_net extension could not be enabled automatically: %', SQLERRM;
END;
$ext$;

DO $outer$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pg_net') THEN
        EXECUTE $sql$
            CREATE OR REPLACE FUNCTION public.trg_invoke_send_fcm_worker()
            RETURNS TRIGGER
            LANGUAGE plpgsql
            SECURITY DEFINER
            SET search_path = public, net
            AS $fn$
            DECLARE
                v_webhook_secret TEXT := '';
            BEGIN
                v_webhook_secret := coalesce(
                    nullif(trim(current_setting('app.settings.fcm_webhook_secret', true)), ''),
                    ''
                );

                -- Fallback to Supabase Vault if app.settings.fcm_webhook_secret GUC is not set
                IF length(v_webhook_secret) < 16 AND EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = 'vault'
                      AND table_name = 'decrypted_secrets'
                ) THEN
                    EXECUTE
                        'SELECT coalesce(decrypted_secret, '''') FROM vault.decrypted_secrets WHERE name IN (''FCM_WEBHOOK_SECRET'', ''fcm_webhook_secret'', ''FCM_DISPATCH_SECRET'') ORDER BY updated_at DESC LIMIT 1'
                    INTO v_webhook_secret;
                END IF;

                IF length(coalesce(v_webhook_secret, '')) >= 16 AND length(coalesce(current_setting('app.settings.fcm_edge_function_url', true), '')) > 0 THEN
                    PERFORM net.http_post(
                        url := current_setting('app.settings.fcm_edge_function_url', true),
                        headers := jsonb_build_object(
                            'Content-Type', 'application/json',
                            'x-webhook-secret', trim(v_webhook_secret)
                        ),
                        body := '{}'::jsonb
                    );
                END IF;
                RETURN NULL;
            EXCEPTION WHEN OTHERS THEN
                -- Never block the database transaction if async pg_net call fails
                RETURN NULL;
            END;
            $fn$;

            DROP TRIGGER IF EXISTS trg_fcm_queue_auto_dispatch ON public.fcm_notification_queue;
            CREATE TRIGGER trg_fcm_queue_auto_dispatch
                AFTER INSERT ON public.fcm_notification_queue
                FOR EACH STATEMENT
                EXECUTE FUNCTION public.trg_invoke_send_fcm_worker();
        $sql$;
    END IF;
END;
$outer$;

REVOKE ALL ON FUNCTION public.enqueue_notification(UUID, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.enqueue_notification(UUID, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) TO service_role;

REVOKE ALL ON FUNCTION public.register_device_token(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.register_device_token(TEXT, TEXT, TEXT) TO authenticated, service_role;

REVOKE ALL ON FUNCTION public.admin_broadcast_announcement(TEXT, TEXT, TEXT) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.admin_broadcast_announcement(TEXT, TEXT, TEXT) TO authenticated, service_role;

NOTIFY pgrst, 'reload schema';

COMMIT;
