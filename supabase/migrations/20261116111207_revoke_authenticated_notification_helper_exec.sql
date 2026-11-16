-- Revoke direct API execution of an internal notification helper.
-- Authenticated callers must create notifications through guarded application RPCs.
-- SECURITY DEFINER callers owned by postgres retain access for their internal flow.
REVOKE EXECUTE ON FUNCTION public.create_revora_user_notification(uuid, text, text, text, text, text) FROM authenticated;
