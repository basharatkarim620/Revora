// ============================================================================
// REVORA ESPORTS PLATFORM — TRUSTED SERVER-SIDE FCM HTTP V1 DISPATCHER
// File: supabase/functions/send-fcm/index.ts
//
// Capabilities:
//   - Zero-client-secret architecture: Private Firebase Service Account credentials
//     remain strictly within Supabase Edge Runtime environment.
//   - Native Web Crypto RS256 JWT signing for Google OAuth2 (no external npm dependencies).
//   - Supports both separate environment secrets (FIREBASE_PROJECT_ID, FIREBASE_CLIENT_EMAIL,
//     FIREBASE_PRIVATE_KEY) and unified JSON (FIREBASE_SERVICE_ACCOUNT_KEY).
//   - Strict 3-tier caller authorization:
//       1. Trusted server-side service_role key (constant-time comparison)
//       2. Trusted webhook/dispatch secret header (constant-time comparison, min 16 chars)
//       3. Verified Supabase Auth JWT that passes an explicit server-side ADMIN role check
//          in public.users (ordinary PLAYER and ORGANIZER JWTs are rejected with HTTP 403).
//   - Ignores request body payloads completely: cannot be used to send arbitrary messages.
//   - Bulk-cleans PENDING items for users with zero active device tokens to prevent queue starvation.
//   - Atomic concurrency-safe queue item claiming and per-user FCM token deduplication.
//   - Dispatches via modern Firebase Cloud Messaging HTTP v1 API with Android 12+ monochrome icon
//     (ic_revora_logo), notification tag deduplication, and high-importance channel routing.
//   - Deactivates tokens strictly on UNREGISTERED / 404 / SENDER_ID_MISMATCH / invalid token errors
//     and schedules exponential backoff retries with jitter for transient failures.
// ============================================================================

import { serve } from "https://deno.land/std@0.177.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2.39.0";

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
}

// In-memory Google OAuth token cache
let cachedToken: { accessToken: string; expiresAt: number } | null = null;

/**
 * Constant-time string comparison (without length-based early return)
 * to prevent timing side-channel attacks on secret and token checks.
 */
function timingSafeEqual(a: string, b: string): boolean {
  if (!a || !b) return false;
  const encoder = new TextEncoder();
  const aBytes = encoder.encode(a);
  const bBytes = encoder.encode(b);
  const maxLen = Math.max(aBytes.length, bBytes.length);
  let mismatch = aBytes.length ^ bBytes.length;
  for (let i = 0; i < maxLen; i++) {
    const byteA = i < aBytes.length ? aBytes[i] : 0;
    const byteB = i < bBytes.length ? bBytes[i] : 0;
    mismatch |= byteA ^ byteB;
  }
  return mismatch === 0;
}

function stripSurroundingQuotes(val: string): string {
  const trimmed = val.trim();
  if (
    (trimmed.startsWith('"') && trimmed.endsWith('"')) ||
    (trimmed.startsWith("'") && trimmed.endsWith("'"))
  ) {
    return trimmed.slice(1, -1).trim();
  }
  return trimmed;
}

/**
 * Resolves Firebase service account credentials supporting:
 * 1. Separate secrets (FIREBASE_PROJECT_ID, FIREBASE_CLIENT_EMAIL, FIREBASE_PRIVATE_KEY)
 * 2. Unified JSON string or base64-encoded JSON (FIREBASE_SERVICE_ACCOUNT_KEY / GOOGLE_APPLICATION_CREDENTIALS_JSON)
 */
function resolveFirebaseCredentials(): { credentials: ServiceAccount | null; error: string | null } {
  const rawUnified = (
    Deno.env.get("FIREBASE_SERVICE_ACCOUNT_KEY") ||
    Deno.env.get("GOOGLE_APPLICATION_CREDENTIALS_JSON") ||
    ""
  ).trim();

  if (rawUnified) {
    try {
      const unquoted = stripSurroundingQuotes(rawUnified);
      const jsonText = unquoted.startsWith("{") ? unquoted : atob(unquoted);
      const parsed = JSON.parse(jsonText);
      if (parsed.project_id && parsed.client_email && parsed.private_key) {
        const normalizedKey = stripSurroundingQuotes(String(parsed.private_key)).replace(/\\n/g, "\n");
        if (normalizedKey.includes("PRIVATE KEY")) {
          return {
            credentials: {
              project_id: stripSurroundingQuotes(String(parsed.project_id)),
              client_email: stripSurroundingQuotes(String(parsed.client_email)),
              private_key: normalizedKey,
            },
            error: null,
          };
        }
      }
    } catch {
      // Fall through to individual secret check before reporting error
    }
  }

  const projectId = stripSurroundingQuotes(Deno.env.get("FIREBASE_PROJECT_ID") || "");
  const clientEmail = stripSurroundingQuotes(Deno.env.get("FIREBASE_CLIENT_EMAIL") || "");
  const rawPrivateKey = stripSurroundingQuotes(Deno.env.get("FIREBASE_PRIVATE_KEY") || "");

  if (projectId && clientEmail && rawPrivateKey) {
    // Also support case where someone pasted the entire service account JSON into FIREBASE_PRIVATE_KEY
    if (rawPrivateKey.startsWith("{")) {
      try {
        const parsed = JSON.parse(rawPrivateKey);
        if (parsed.private_key) {
          const normalizedKey = stripSurroundingQuotes(String(parsed.private_key)).replace(/\\n/g, "\n");
          return {
            credentials: {
              project_id: stripSurroundingQuotes(String(parsed.project_id || projectId)),
              client_email: stripSurroundingQuotes(String(parsed.client_email || clientEmail)),
              private_key: normalizedKey,
            },
            error: null,
          };
        }
      } catch {
        // Ignore and validate as PEM below
      }
    }

    const normalizedKey = rawPrivateKey.replace(/\\n/g, "\n");
    if (!normalizedKey.includes("PRIVATE KEY")) {
      return {
        credentials: null,
        error: "Configuration Error: FIREBASE_PRIVATE_KEY is not a valid PEM RSA private key.",
      };
    }
    return {
      credentials: {
        project_id: projectId,
        client_email: clientEmail,
        private_key: normalizedKey,
      },
      error: null,
    };
  }

  if (rawUnified) {
    return {
      credentials: null,
      error: "Configuration Error: FIREBASE_SERVICE_ACCOUNT_KEY is not valid Service Account JSON or is missing project_id/client_email/private_key.",
    };
  }

  return {
    credentials: null,
    error:
      "Configuration Error: Missing Firebase credentials. Set FIREBASE_SERVICE_ACCOUNT_KEY (JSON) or FIREBASE_PROJECT_ID, FIREBASE_CLIENT_EMAIL, and FIREBASE_PRIVATE_KEY.",
  };
}

/**
 * Derives a Google OAuth2 Access Token for FCM HTTP v1 using Web Crypto RS256.
 */
async function getGoogleAccessToken(sa: ServiceAccount): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  if (cachedToken && cachedToken.expiresAt > now + 60) {
    return cachedToken.accessToken;
  }

  const header = { alg: "RS256", typ: "JWT" };
  const claimSet = {
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    exp: now + 3600,
    iat: now,
  };

  const base64UrlEncode = (obj: unknown) => {
    const jsonStr = typeof obj === "string" ? obj : JSON.stringify(obj);
    return btoa(jsonStr)
      .replace(/=/g, "")
      .replace(/\+/g, "-")
      .replace(/\//g, "_");
  };

  const unsignedToken = `${base64UrlEncode(header)}.${base64UrlEncode(claimSet)}`;

  const pemContents = sa.private_key
    .replace(/-----BEGIN (RSA )?PRIVATE KEY-----/g, "")
    .replace(/-----END (RSA )?PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const binaryKey = Uint8Array.from(atob(pemContents), (c) => c.charCodeAt(0));

  const cryptoKey = await crypto.subtle.importKey(
    "pkcs8",
    binaryKey.buffer,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );

  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    new TextEncoder().encode(unsignedToken)
  );

  const signedJwt = `${unsignedToken}.${btoa(
    String.fromCharCode(...new Uint8Array(signature))
  )
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")}`;

  const tokenResp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: signedJwt,
    }),
  });

  if (!tokenResp.ok) {
    const errText = await tokenResp.text();
    throw new Error(`Google OAuth2 token exchange failed: ${errText.substring(0, 200)}`);
  }

  const tokenData = await tokenResp.json();
  cachedToken = {
    accessToken: tokenData.access_token,
    expiresAt: now + (tokenData.expires_in || 3600),
  };

  return cachedToken.accessToken;
}

/**
 * Resolves appropriate Android channel ID based on notification destination or category.
 * Announcements and tournament events use `revora_tournaments` (IMPORTANCE_HIGH) for heads-up display.
 */
function resolveChannelId(destination: string, type: string): string {
  const d = destination.toLowerCase().trim();
  const t = type.toLowerCase().trim();
  if (d === "room" || t.includes("room")) {
    return "revora_room_credentials";
  }
  if (
    d === "chat" ||
    d === "direct_chat" ||
    d === "squad_chat" ||
    d === "global_chat" ||
    t.includes("chat") ||
    t.includes("direct_message") ||
    t.includes("squad_message")
  ) {
    return "revora_chat_messages";
  }
  if (
    d === "tournaments" ||
    d === "tournament_detail" ||
    d === "my_games" ||
    d === "my_matches" ||
    t.includes("tour") ||
    t.includes("reg") ||
    t.includes("announce") ||
    t.includes("broadcast")
  ) {
    return "revora_tournaments";
  }
  return "revora_general_alerts";
}

/**
 * Determines whether an FCM HTTP v1 error indicates a permanently invalid or unregistered token.
 */
function isPermanentInvalidTokenError(status: number, respText: string): boolean {
  if (status === 404) return true;
  const upper = respText.toUpperCase();
  if (upper.includes("UNREGISTERED") || upper.includes("SENDER_ID_MISMATCH")) {
    return true;
  }
  const lower = respText.toLowerCase();
  return (
    lower.includes("not a valid fcm registration token") ||
    lower.includes("registration token is not a valid")
  );
}

serve(async (req: Request) => {
  // CORS Preflight
  if (req.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Methods": "POST, OPTIONS",
        "Access-Control-Allow-Headers":
          "Authorization, Content-Type, apikey, x-webhook-secret, x-dispatch-secret",
      },
    });
  }

  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), {
      status: 405,
      headers: { "Content-Type": "application/json" },
    });
  }

  // Security: Request body payloads are intentionally never read or trusted for notification
  // content, recipients, or tokens. This function strictly drains server-authored rows in
  // public.fcm_notification_queue joined with public.user_notifications.

  // 1. Strict 3-Tier Caller Authorization:
  //    Tier 1: Trusted server-side service_role key (constant-time comparison)
  //    Tier 2: Trusted webhook / dispatch secret (constant-time comparison, min 16 chars)
  //    Tier 3: Verified Supabase Auth JWT that passes an explicit server-side ADMIN role
  //            check in public.users (ordinary PLAYER and ORGANIZER JWTs are rejected with HTTP 403).
  const authHeader = req.headers.get("Authorization") || "";
  const tokenMatch = authHeader.match(/^Bearer\s+(.+)$/i);
  const bearerToken = tokenMatch ? tokenMatch[1].trim() : "";
  const callerSecret = (
    req.headers.get("x-webhook-secret") ||
    req.headers.get("x-dispatch-secret") ||
    ""
  ).trim();

  const supabaseUrl = (Deno.env.get("SUPABASE_URL") || "").trim();
  const supabaseServiceKey = (Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") || "").trim();
  const supabaseAnonKey = (Deno.env.get("SUPABASE_ANON_KEY") || "").trim();
  const expectedWebhookSecret = (
    Deno.env.get("FCM_WEBHOOK_SECRET") ||
    Deno.env.get("FCM_DISPATCH_SECRET") ||
    ""
  ).trim();

  if (!supabaseUrl || !supabaseServiceKey) {
    return new Response(
      JSON.stringify({
        success: false,
        error: "Server configuration error: Missing SUPABASE_URL or SUPABASE_SERVICE_ROLE_KEY",
      }),
      { status: 500, headers: { "Content-Type": "application/json" } }
    );
  }

  const supabase = createClient(supabaseUrl, supabaseServiceKey);

  // Tier 1: Service-role key check (trusted server-side callers only)
  const isServiceRole =
    supabaseServiceKey.length > 0 &&
    bearerToken.length > 0 &&
    timingSafeEqual(bearerToken, supabaseServiceKey);

  // Tier 2: Webhook / dispatch secret check (constant-time, minimum 16 characters)
  const isWebhookAuthorized =
    expectedWebhookSecret.length >= 16 &&
    callerSecret.length >= 16 &&
    timingSafeEqual(callerSecret, expectedWebhookSecret);

  // Tier 3: Authenticated Supabase JWT + explicit server-side ADMIN role verification
  let isAuthorizedAdminJwt = false;
  let authMode: "SERVICE_ROLE" | "WEBHOOK_SECRET" | "ADMIN_JWT" = "SERVICE_ROLE";

  if (isServiceRole) {
    authMode = "SERVICE_ROLE";
  } else if (isWebhookAuthorized) {
    authMode = "WEBHOOK_SECRET";
  } else {
    // Neither service-role nor valid webhook secret matched.
    if (callerSecret.length > 0 && bearerToken.length === 0) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "Unauthorized: Invalid webhook/dispatch secret",
        }),
        { status: 401, headers: { "Content-Type": "application/json" } }
      );
    }

    if (bearerToken.length === 0) {
      return new Response(
        JSON.stringify({
          success: false,
          error:
            "Unauthorized: Missing credentials. Service-role key, webhook secret, or ADMIN JWT required",
        }),
        { status: 401, headers: { "Content-Type": "application/json" } }
      );
    }

    if (supabaseAnonKey.length > 0 && timingSafeEqual(bearerToken, supabaseAnonKey)) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "Unauthorized: Anonymous key cannot invoke notification queue dispatch",
        }),
        { status: 401, headers: { "Content-Type": "application/json" } }
      );
    }

    const { data: authData, error: authErr } = await supabase.auth.getUser(bearerToken);
    if (authErr || !authData?.user?.id) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "Unauthorized: Invalid or expired Supabase JWT",
        }),
        { status: 401, headers: { "Content-Type": "application/json" } }
      );
    }

    const { data: userProfile, error: profileErr } = await supabase
      .from("users")
      .select("id, role, is_banned")
      .eq("id", authData.user.id)
      .maybeSingle();

    if (profileErr || !userProfile) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "Forbidden: User profile not found or unauthorized",
        }),
        { status: 403, headers: { "Content-Type": "application/json" } }
      );
    }

    if (userProfile.is_banned === true || !(userProfile.is_banned === false)) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "Forbidden: Suspended accounts cannot invoke notification queue dispatch",
        }),
        { status: 403, headers: { "Content-Type": "application/json" } }
      );
    }

    const callerRole = String(userProfile.role || "").trim().toUpperCase();
    if (callerRole !== "ADMIN" || !(userProfile.role === "ADMIN")) {
      // Strictly reject ordinary PLAYER and ORGANIZER JWTs with HTTP 403
      return new Response(
        JSON.stringify({
          success: false,
          error: "Forbidden: Only ADMIN users may invoke global notification queue dispatch",
        }),
        { status: 403, headers: { "Content-Type": "application/json" } }
      );
    }

    isAuthorizedAdminJwt = true;
    authMode = "ADMIN_JWT";
  }

  if (!isServiceRole && !isWebhookAuthorized && !isAuthorizedAdminJwt) {
    return new Response(
      JSON.stringify({
        success: false,
        error: "Unauthorized",
      }),
      { status: 401, headers: { "Content-Type": "application/json" } }
    );
  }

  // 2. Load Firebase Credentials
  const { credentials: serviceAccount, error: credError } = resolveFirebaseCredentials();
  if (!serviceAccount || credError) {
    return new Response(
      JSON.stringify({ error: credError || "Invalid Firebase credentials configuration" }),
      { status: 500, headers: { "Content-Type": "application/json" } }
    );
  }

  try {
    const accessToken = await getGoogleAccessToken(serviceAccount);
    const projectId = serviceAccount.project_id;
    const nowIso = new Date().toISOString();

    // 3. Recover stuck PROCESSING jobs if a previous worker crashed (> 5 minutes old)
    const staleCutoffIso = new Date(Date.now() - 5 * 60 * 1000).toISOString();
    const { data: stuckJobs } = await supabase
      .from("fcm_notification_queue")
      .select("id, attempts, max_attempts")
      .eq("status", "PROCESSING")
      .lt("updated_at", staleCutoffIso)
      .limit(100);

    if (stuckJobs && stuckJobs.length > 0) {
      for (const stuck of stuckJobs) {
        const attempts = stuck.attempts || 1;
        const maxAttempts = stuck.max_attempts || 3;
        const exhausted = attempts >= maxAttempts;
        await supabase
          .from("fcm_notification_queue")
          .update({
            status: exhausted ? "DEAD_LETTER" : "PENDING",
            next_attempt_at: nowIso,
            last_error: "Recovered from stale PROCESSING state after worker timeout",
            updated_at: nowIso,
          })
          .eq("id", stuck.id)
          .eq("status", "PROCESSING");
      }
    }

    // 4. Fetch all currently active device tokens so we can:
    //    (a) immediately fail PENDING outbox rows for users with zero active devices (preventing queue starvation), and
    //    (b) dispatch notifications to users with active devices without N+1 queries.
    const { data: allActiveDevices, error: activeDevErr } = await supabase
      .from("user_device_tokens")
      .select("id, user_id, fcm_token, updated_at")
      .eq("is_active", true)
      .order("updated_at", { ascending: false });

    if (activeDevErr) {
      throw new Error(`Failed to query active device tokens: ${activeDevErr.message}`);
    }

    const devicesByUserId = new Map<string, Array<{ id: string; fcm_token: string }>>();
    const globallySeenTokens = new Set<string>();
    const duplicateDeviceIdsToDeactivate: string[] = [];

    for (const dev of allActiveDevices || []) {
      const cleanToken = String(dev.fcm_token || "").trim();
      const userId = String(dev.user_id || "").trim();
      if (!cleanToken || !userId) continue;

      if (globallySeenTokens.has(cleanToken)) {
        // Older row sharing the exact same physical FCM token; mark for deactivation to prevent duplicate pushes
        duplicateDeviceIdsToDeactivate.push(dev.id);
        continue;
      }
      globallySeenTokens.add(cleanToken);

      const list = devicesByUserId.get(userId) || [];
      list.push({ id: dev.id, fcm_token: cleanToken });
      devicesByUserId.set(userId, list);
    }

    if (duplicateDeviceIdsToDeactivate.length > 0) {
      await supabase
        .from("user_device_tokens")
        .update({ is_active: false, updated_at: nowIso })
        .in("id", duplicateDeviceIdsToDeactivate);
    }

    // 5. Fetch or claim pending items from queue (up to 200 items so broadcasts drain quickly)
    const { data: queueCandidates, error: queueError } = await supabase
      .from("fcm_notification_queue")
      .select("id, notification_id, target_user_id, attempts, max_attempts, user_notifications(*)")
      .eq("status", "PENDING")
      .lte("next_attempt_at", nowIso)
      .order("created_at", { ascending: true })
      .limit(200);

    if (queueError) {
      throw new Error(`Failed to query notification queue: ${queueError.message}`);
    }

    if (!queueCandidates || queueCandidates.length === 0) {
      return new Response(
        JSON.stringify({
          success: true,
          authMode,
          processed: 0,
          delivered: 0,
          failed: 0,
          skippedNoDevice: 0,
          remainingPending: 0,
          fcmProjectId: projectId,
          message: "No pending push notifications",
        }),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }

    // Partition candidates into tokenless users (bulk-fail immediately) vs active-device users
    const noDeviceQueueIds: string[] = [];
    const actionableCandidates: typeof queueCandidates = [];

    for (const candidate of queueCandidates) {
      const userDevs = devicesByUserId.get(String(candidate.target_user_id || ""));
      if (!userDevs || userDevs.length === 0) {
        noDeviceQueueIds.push(candidate.id);
      } else {
        actionableCandidates.push(candidate);
      }
    }

    if (noDeviceQueueIds.length > 0) {
      await supabase
        .from("fcm_notification_queue")
        .update({
          status: "FAILED",
          last_error: "No active devices registered for user",
          updated_at: nowIso,
        })
        .in("id", noDeviceQueueIds)
        .eq("status", "PENDING");
    }

    let processedCount = noDeviceQueueIds.length;
    let deliveredCount = 0;
    let failedCount = noDeviceQueueIds.length;
    const skippedNoDeviceCount = noDeviceQueueIds.length;
    let lastFcmResponseSample = "";

    for (const item of actionableCandidates) {
      const currentAttempt = (item.attempts || 0) + 1;
      const maxAttempts = item.max_attempts || 3;

      // Atomic concurrency-safe claiming: Only proceed if this instance transitions PENDING -> PROCESSING
      const { data: claimedItem } = await supabase
        .from("fcm_notification_queue")
        .update({
          status: "PROCESSING",
          attempts: currentAttempt,
          updated_at: new Date().toISOString(),
        })
        .eq("id", item.id)
        .eq("status", "PENDING")
        .select("id")
        .maybeSingle();

      if (!claimedItem) {
        continue;
      }

      processedCount++;
      const notifRaw = item.user_notifications;
      const notif = Array.isArray(notifRaw) ? notifRaw[0] : notifRaw;
      if (!notif) {
        failedCount++;
        await supabase
          .from("fcm_notification_queue")
          .update({
            status: "DEAD_LETTER",
            last_error: "Missing notification record",
            updated_at: new Date().toISOString(),
          })
          .eq("id", item.id)
          .eq("status", "PROCESSING");
        continue;
      }

      const devices = devicesByUserId.get(String(item.target_user_id || "")) || [];
      if (devices.length === 0) {
        failedCount++;
        await supabase
          .from("fcm_notification_queue")
          .update({
            status: "FAILED",
            last_error: "No active devices registered for user",
            updated_at: new Date().toISOString(),
          })
          .eq("id", item.id)
          .eq("status", "PROCESSING");
        continue;
      }

      const destination = String(notif.destination || "home");
      const notificationType = String(notif.notification_type || "GENERAL");
      const notificationId = String(notif.id || item.notification_id || "");
      const entityId = String(notif.entity_id || "");
      const title = String(notif.title || "Revora Esports");
      const body = String(notif.body || "");
      const channelId = resolveChannelId(destination, notificationType);

      // Parse optional structured chat routing metadata encoded in entity_id:
      // Format: "<CHAT_CHANNEL_TYPE>|<CHAT_CHANNEL_ID>|<SENDER_ID>|<SENDER_NAME>"
      let chatChannelType = "";
      let chatChannelId = "";
      let senderId = "";
      let senderName = "";
      if (entityId.includes("|")) {
        const parts = entityId.split("|");
        chatChannelType = String(parts[0] || "").trim();
        chatChannelId = String(parts[1] || "").trim();
        senderId = String(parts[2] || "").trim();
        senderName = String(parts.slice(3).join("|") || "").trim();
      }

      let hasSuccess = false;
      let allErrorsWerePermanentTokenFailures = true;
      let lastErrorMessage = "";

      for (const dev of devices) {
        const payload = {
          message: {
            token: dev.fcm_token,
            notification: {
              title,
              body,
            },
            data: {
              title,
              body,
              destination,
              tournament_id: chatChannelType === "TOURNAMENT" ? chatChannelId : entityId,
              entity_id: entityId,
              notification_id: notificationId,
              notification_type: notificationType,
              type: notificationType,
              channel: channelId,
              user_id: String(item.target_user_id || ""),
              chat_channel_type: chatChannelType,
              chat_channel_id: chatChannelId,
              sender_id: senderId,
              sender_name: senderName,
            },
            android: {
              priority: "HIGH",
              notification: {
                channel_id: channelId,
                icon: "ic_revora_logo",
                tag: notificationId || undefined,
                visibility: "PRIVATE",
                default_sound: true,
                default_vibrate_timings: true,
              },
            },
          },
        };

        try {
          const fcmResp = await fetch(
            `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
            {
              method: "POST",
              headers: {
                "Content-Type": "application/json",
                Authorization: `Bearer ${accessToken}`,
              },
              body: JSON.stringify(payload),
            }
          );

          const respText = await fcmResp.text();
          lastFcmResponseSample = `HTTP ${fcmResp.status}: ${respText.substring(0, 200)}`;

          if (fcmResp.ok) {
            hasSuccess = true;
            deliveredCount++;
          } else {
            lastErrorMessage = `HTTP ${fcmResp.status}: ${respText}`;

            // Deactivate strictly when token is unregistered or permanently invalid
            if (isPermanentInvalidTokenError(fcmResp.status, respText)) {
              await supabase
                .from("user_device_tokens")
                .update({ is_active: false, updated_at: new Date().toISOString() })
                .eq("id", dev.id);
            } else {
              allErrorsWerePermanentTokenFailures = false;
            }
          }
        } catch (fetchErr: unknown) {
          allErrorsWerePermanentTokenFailures = false;
          lastErrorMessage = fetchErr instanceof Error ? fetchErr.message : String(fetchErr);
        }
      }

      if (hasSuccess) {
        await supabase
          .from("fcm_notification_queue")
          .update({
            status: "DELIVERED",
            last_error: null,
            updated_at: new Date().toISOString(),
          })
          .eq("id", item.id)
          .eq("status", "PROCESSING");
      } else if (allErrorsWerePermanentTokenFailures) {
        // Every registered device token was permanently invalid and deactivated; do not schedule useless retries
        failedCount++;
        await supabase
          .from("fcm_notification_queue")
          .update({
            status: "FAILED",
            attempts: currentAttempt,
            last_error: (lastErrorMessage || "All device tokens permanently invalid").substring(0, 300),
            updated_at: new Date().toISOString(),
          })
          .eq("id", item.id)
          .eq("status", "PROCESSING");
      } else {
        failedCount++;
        const isExhausted = currentAttempt >= maxAttempts;
        const jitterMs = Math.floor(Math.random() * 5000);
        const nextAttempt = new Date(
          Date.now() + Math.pow(2, currentAttempt) * 60000 + jitterMs
        ).toISOString();

        await supabase
          .from("fcm_notification_queue")
          .update({
            status: isExhausted ? "DEAD_LETTER" : "PENDING",
            attempts: currentAttempt,
            next_attempt_at: nextAttempt,
            last_error: lastErrorMessage.substring(0, 300),
            updated_at: new Date().toISOString(),
          })
          .eq("id", item.id)
          .eq("status", "PROCESSING");
      }
    }

    const { count: remainingPendingCount } = await supabase
      .from("fcm_notification_queue")
      .select("id", { count: "exact", head: true })
      .eq("status", "PENDING")
      .lte("next_attempt_at", new Date().toISOString());

    return new Response(
      JSON.stringify({
        success: true,
        authMode,
        processed: processedCount,
        delivered: deliveredCount,
        failed: failedCount,
        skippedNoDevice: skippedNoDeviceCount,
        remainingPending: remainingPendingCount || 0,
        fcmProjectId: projectId,
        lastFcmResponse: lastFcmResponseSample || null,
      }),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );
  } catch (err: unknown) {
    const rawMessage = err instanceof Error ? err.message : String(err);
    const sanitized = rawMessage.replace(
      /Bearer\s+[A-Za-z0-9\-._~+/]+=*/gi,
      "Bearer [REDACTED]"
    );
    return new Response(
      JSON.stringify({ success: false, error: sanitized }),
      { status: 500, headers: { "Content-Type": "application/json" } }
    );
  }
});
