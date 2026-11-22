package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.example.data.local.ArenaXDatabase
import com.example.data.local.UserNotificationEntity
import com.example.data.remote.supabase.SupabaseDataSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * Handles incoming Firebase Cloud Messaging (FCM) messages and token refreshes.
 *
 * Privacy & Security Guarantees:
 * - Does not display sensitive room passwords, financial credentials, or private user details on lock screens.
 * - Sets NotificationCompat.VISIBILITY_PRIVATE.
 * - Uses validated destination routes only.
 * - Local token storage only; no unauthenticated token distribution.
 */
class RevoraFirebaseMessagingService : FirebaseMessagingService() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels(this)
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "New FCM device token generated")
        RevoraFcmTokenManager.saveToken(this, token)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = ArenaXDatabase.getInstance(this@RevoraFirebaseMessagingService).arenaXDao()
                val user = dao.getCurrentUserOnce()
                if (user != null) {
                    val deviceId = RevoraFcmTokenManager.getOrCreateDeviceId(this@RevoraFirebaseMessagingService)
                    val model = RevoraFcmTokenManager.getDeviceModel()
                    SupabaseDataSource().registerDeviceToken(deviceId, token, model)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to auto-register refreshed token with Supabase: ${e.message}")
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d(TAG, "FCM message received from: ${remoteMessage.from}")

        val data = remoteMessage.data

        // Prefer notification payload if provided, fallback to data payload
        val rawTitle = remoteMessage.notification?.title ?: data["title"] ?: "Revora Esports"
        val rawBody = remoteMessage.notification?.body ?: data["body"] ?: data["message"] ?: "New update available"

        val sanitizedTitle = sanitizeNotificationText(rawTitle)
        val sanitizedBody = sanitizeNotificationText(rawBody)

        val rawDest = data["destination"] ?: data["route"] ?: data["tab"]
        val destination = sanitizeDestination(rawDest)
        val rawEntityId = (data["entity_id"] ?: data["tournament_id"] ?: data["tournamentId"] ?: "").trim()
        val notificationId = (data["notification_id"] ?: data["notificationId"] ?: "").trim()
        val notificationType = (data["notification_type"] ?: data["type"] ?: "GENERAL").trim()

        // Extract optional structured chat routing metadata from data or pipe-delimited entity_id
        var chatChannelType = (data["chat_channel_type"] ?: "").trim()
        var chatChannelId = (data["chat_channel_id"] ?: "").trim()
        var senderId = (data["sender_id"] ?: "").trim()
        var senderName = (data["sender_name"] ?: "").trim()
        if (rawEntityId.contains("|")) {
            val parts = rawEntityId.split("|")
            if (chatChannelType.isBlank()) chatChannelType = parts.getOrNull(0)?.trim().orEmpty()
            if (chatChannelId.isBlank()) chatChannelId = parts.getOrNull(1)?.trim().orEmpty()
            if (senderId.isBlank()) senderId = parts.getOrNull(2)?.trim().orEmpty()
            if (senderName.isBlank() && parts.size > 3) {
                senderName = parts.subList(3, parts.size).joinToString("|").trim()
            }
        }
        if (chatChannelType.isBlank()) {
            chatChannelType = when (destination) {
                "direct_chat" -> "DIRECT"
                "squad_chat" -> "TEAM"
                "global_chat" -> "GLOBAL"
                else -> ""
            }
        }

        val tournamentId = if (chatChannelType.equals("TOURNAMENT", ignoreCase = true)) {
            chatChannelId
        } else if (!rawEntityId.contains("|")) {
            rawEntityId
        } else {
            ""
        }

        val isDeletedFlag = (data["is_deleted"] ?: "").trim().equals("true", ignoreCase = true)
        val channelId = resolveChannelId(data["channel"] ?: notificationType.ifBlank { destination })
        val targetUserId = data["user_id"]?.trim().orEmpty()

        // Ensure persistent preferences, block list, and deleted-message registry are loaded in background process
        runCatching { com.example.data.remote.SupabaseConfig.initNotificationPreferences(applicationContext) }
        runCatching { com.example.data.remote.SupabaseConfig.initBlockedUsersState(applicationContext) }
        runCatching { com.example.data.remote.SupabaseConfig.initDeletedMessagesState(applicationContext) }

        if (notificationId.isNotBlank() && !markNotificationDisplayedOnce(notificationId)) {
            Log.d(TAG, "Skipping duplicate FCM notification already displayed: $notificationId")
            return
        }

        // Cache incoming notification locally into Room and display only if scoped to current user
        CoroutineScope(Dispatchers.IO).launch {
            var shouldDisplay = true
            try {
                val dao = ArenaXDatabase.getInstance(this@RevoraFirebaseMessagingService).arenaXDao()
                val currentUser = dao.getCurrentUserOnce()
                val currentUserId = currentUser?.id.orEmpty()

                if (
                    targetUserId.isNotBlank() &&
                    (currentUser == null || !currentUser.id.equals(targetUserId, ignoreCase = true))
                ) {
                    Log.w(TAG, "Skipping FCM notification intended for another user session")
                    shouldDisplay = false
                } else if (
                    shouldSuppressChatPushNotification(
                        currentUserId = currentUserId,
                        senderId = senderId,
                        senderName = senderName,
                        chatChannelType = chatChannelType,
                        chatChannelId = chatChannelId,
                        messageBody = sanitizedBody,
                        isDeleted = isDeletedFlag,
                        messageId = notificationId
                    )
                ) {
                    Log.d(TAG, "Suppressed chat push notification (self/deleted/blocked/muted)")
                    shouldDisplay = false
                } else if (currentUser != null) {
                    val notificationEntity = UserNotificationEntity(
                        id = notificationId.ifBlank { UUID.randomUUID().toString() },
                        userId = currentUser.id,
                        notificationType = notificationType.ifBlank { "GENERAL" },
                        title = sanitizedTitle,
                        body = sanitizedBody,
                        destination = destination,
                        entityId = rawEntityId.ifBlank { tournamentId },
                        isRead = false,
                        createdAt = System.currentTimeMillis()
                    )
                    dao.insertNotifications(listOf(notificationEntity))
                    RevoraForegroundSyncBridge.notifySignal(notificationType, destination)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to cache incoming notification to Room: ${e.message}")
            }

            if (shouldDisplay) {
                showNotification(
                    title = sanitizedTitle,
                    body = sanitizedBody,
                    destination = destination,
                    tournamentId = tournamentId,
                    channelId = channelId,
                    notificationId = notificationId,
                    chatChannelType = chatChannelType,
                    chatChannelId = chatChannelId,
                    peerIgn = senderName,
                    peerUserId = senderId
                )
            }
        }
    }

    private fun showNotification(
        title: String,
        body: String,
        destination: String,
        tournamentId: String,
        channelId: String,
        notificationId: String = "",
        chatChannelType: String = "",
        chatChannelId: String = "",
        peerIgn: String = "",
        peerUserId: String = ""
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Notification skipped: POST_NOTIFICATIONS permission not granted")
                return
            }
        }

        createNotificationChannels(this)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_DESTINATION, destination)
            if (tournamentId.isNotBlank()) {
                putExtra(EXTRA_TOURNAMENT_ID, tournamentId)
            }
            if (notificationId.isNotBlank()) {
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            if (chatChannelType.isNotBlank()) {
                putExtra(EXTRA_CHAT_CHANNEL_TYPE, chatChannelType)
            }
            if (chatChannelId.isNotBlank()) {
                putExtra(EXTRA_CHAT_CHANNEL_ID, chatChannelId)
            }
            if (peerIgn.isNotBlank()) {
                putExtra(EXTRA_CHAT_PEER_IGN, peerIgn)
            }
            if (peerUserId.isNotBlank()) {
                putExtra(EXTRA_CHAT_PEER_USER_ID, peerUserId)
            }
        }

        val requestCode = computeNotificationId(notificationId)
        val pendingIntent = PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationBuilder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_revora_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE) // Protect sensitive details on lock screen
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val notificationManager = NotificationManagerCompat.from(this)
        try {
            if (notificationId.isNotBlank()) {
                notificationManager.notify(notificationId, requestCode, notificationBuilder.build())
            } else {
                notificationManager.notify(requestCode, notificationBuilder.build())
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission revoked: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Error displaying FCM notification: ${e.message}", e)
        }
    }

    companion object {
        private const val TAG = "Revora_FCM"
        private val notificationIdCounter = AtomicInteger(1000)
        private const val MAX_RECENT_NOTIFICATION_IDS = 200
        private val recentNotificationIds = LinkedHashSet<String>()

        const val EXTRA_DESTINATION = "extra_notification_destination"
        const val EXTRA_TOURNAMENT_ID = "extra_notification_tournament_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_CHAT_CHANNEL_TYPE = "extra_chat_channel_type"
        const val EXTRA_CHAT_CHANNEL_ID = "extra_chat_channel_id"
        const val EXTRA_CHAT_PEER_IGN = "extra_chat_peer_ign"
        const val EXTRA_CHAT_PEER_USER_ID = "extra_chat_peer_user_id"

        const val CHANNEL_TOURNAMENTS = "revora_tournaments"
        const val CHANNEL_ROOM_CREDENTIALS = "revora_room_credentials"
        const val CHANNEL_CHAT_MESSAGES = "revora_chat_messages"
        const val CHANNEL_GENERAL = "revora_general_alerts"

        // Whitelist of valid Revora destinations
        private val VALID_DESTINATIONS = setOf(
            "home",
            "tournaments",
            "wallet",
            "my_games",
            "chat",
            "direct_chat",
            "squad_chat",
            "global_chat",
            "support",
            "profile",
            "tournament_detail",
            "room",
            "notifications",
            "admin_deposits",
            "admin_withdrawals",
            "squad_finder",
            "find_team",
            "recruit_players",
            "squad_invitations",
            "squad_join_requests",
            "squad"
        )

        /**
         * Evaluates whether an incoming chat push notification should be suppressed:
         * 1. Never notify the sender of their own message.
         * 2. Never notify for soft-deleted messages or deleted placeholders.
         * 3. Never notify for Direct Chat messages when either user has blocked the other.
         * 4. Respect per-channel mute settings (Global Chat mute, Squad Chat mute, Direct peer mute, or Master push toggle).
         */
        fun shouldSuppressChatPushNotification(
            currentUserId: String?,
            senderId: String?,
            senderName: String?,
            chatChannelType: String?,
            chatChannelId: String?,
            messageBody: String?,
            isDeleted: Boolean = false,
            messageId: String? = null
        ): Boolean {
            val meId = currentUserId?.trim().orEmpty()
            val cleanSenderId = senderId?.trim().orEmpty()
            val cleanSenderName = senderName?.trim().orEmpty()
            val cleanType = chatChannelType?.trim()?.uppercase().orEmpty()
            val cleanChannelId = chatChannelId?.trim().orEmpty()
            val cleanBody = messageBody?.trim().orEmpty()

            // 1. Do not notify the sender about their own messages
            if (meId.isNotBlank() && cleanSenderId.isNotBlank() && meId.equals(cleanSenderId, ignoreCase = true)) {
                return true
            }

            // 2. Deleted messages must not generate notifications
            if (isDeleted ||
                cleanBody.equals("This message was deleted by the user.", ignoreCase = true) ||
                cleanBody.equals("This message was deleted by the admin.", ignoreCase = true) ||
                com.example.data.remote.SupabaseConfig.isMessagePermanentlyDeleted(messageId)
            ) {
                return true
            }

            // 3. Blocked users must not trigger Direct Chat notifications
            if (cleanType in setOf("DIRECT", "PERSONAL") || cleanChannelId.startsWith("dm_", ignoreCase = true)) {
                if (com.example.data.remote.SupabaseConfig.isEitherBlocked(cleanSenderId, cleanSenderName)) {
                    return true
                }
            }

            // 4. Respect per-channel and master mute preferences
            if (cleanType.isNotBlank()) {
                val prefs = com.example.data.remote.SupabaseConfig.notificationPreferences.value
                val peerKey = cleanSenderName.ifBlank { cleanSenderId }
                if (prefs.isChannelMuted(cleanType, cleanChannelId, peerKey) ||
                    (cleanSenderId.isNotBlank() && prefs.isChannelMuted(cleanType, cleanChannelId, cleanSenderId))
                ) {
                    return true
                }
            }

            return false
        }

        /**
         * Returns true if [notificationId] has not been displayed recently and records it;
         * returns false if it was already displayed (preventing duplicate system tray alerts).
         */
        @Synchronized
        fun markNotificationDisplayedOnce(notificationId: String): Boolean {
            val clean = notificationId.trim()
            if (clean.isEmpty()) return true
            if (recentNotificationIds.contains(clean)) {
                return false
            }
            if (recentNotificationIds.size >= MAX_RECENT_NOTIFICATION_IDS) {
                val oldest = recentNotificationIds.iterator().next()
                recentNotificationIds.remove(oldest)
            }
            recentNotificationIds.add(clean)
            return true
        }

        @Synchronized
        fun resetDeduplicationCacheForTesting() {
            recentNotificationIds.clear()
        }

        fun computeNotificationId(notificationId: String?): Int {
            val clean = notificationId?.trim().orEmpty()
            return if (clean.isNotEmpty()) {
                clean.hashCode() and 0x7FFFFFFF
            } else {
                notificationIdCounter.incrementAndGet()
            }
        }

        fun sanitizeDestination(raw: String?): String {
            val clean = raw?.trim()?.lowercase().orEmpty()
            val normalized = when (clean) {
                "my_matches", "matches" -> "my_games"
                "team_invitation", "squad_invitation", "team_invitations" -> "squad_invitations"
                "team_join_request", "join_request", "team_join_requests" -> "squad_join_requests"
                "find_squad" -> "squad_finder"
                else -> clean
            }
            return if (VALID_DESTINATIONS.contains(normalized)) normalized else "home"
        }

        /**
         * Sanitizes notification texts so passwords, PINs, or raw secrets are never broadcast on the lock screen.
         */
        fun sanitizeNotificationText(text: String): String {
            var sanitized = text
            val sensitiveWords = listOf("password:", "room password:", "password is", "pin:", "otp:")
            for (word in sensitiveWords) {
                if (sanitized.contains(word, ignoreCase = true)) {
                    val idx = sanitized.indexOf(word, ignoreCase = true)
                    sanitized = sanitized.substring(0, idx + word.length) + " [Hidden for Security]"
                }
            }
            return sanitized.trim()
        }

        fun resolveChannelId(type: String?): String {
            val clean = type?.lowercase()?.trim().orEmpty()
            return when {
                clean == "revora_room_credentials" ||
                    clean in setOf("room", "room_credentials", "room_access", "match_room") ||
                    clean.contains("room") -> CHANNEL_ROOM_CREDENTIALS
                clean == "revora_chat_messages" ||
                    clean in setOf(
                        "chat",
                        "direct_chat",
                        "squad_chat",
                        "global_chat",
                        "direct_chat_message",
                        "squad_chat_message",
                        "global_chat_message"
                    ) ||
                    clean.contains("chat") -> CHANNEL_CHAT_MESSAGES
                clean == "revora_tournaments" ||
                    clean in setOf(
                        "tournament",
                        "match",
                        "tournaments",
                        "tournament_detail",
                        "my_games",
                        "my_matches",
                        "registration",
                        "tour",
                        "announcement",
                        "broadcast",
                        "admin_broadcast"
                    ) ||
                    clean.contains("tour") ||
                    clean.contains("reg") ||
                    clean.contains("announce") ||
                    clean.contains("broadcast") -> CHANNEL_TOURNAMENTS
                else -> CHANNEL_GENERAL
            }
        }

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return

                val tournamentChannel = NotificationChannel(
                    CHANNEL_TOURNAMENTS,
                    "Tournaments & Announcements",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Live tournament schedule, official broadcasts, registrations, and match alerts"
                    enableLights(true)
                    lightColor = Color.parseColor("#FF5722") // FireOrange
                    enableVibration(true)
                }

                val roomChannel = NotificationChannel(
                    CHANNEL_ROOM_CREDENTIALS,
                    "Match Room Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when your tournament room ID and credentials are released"
                    enableLights(true)
                    lightColor = Color.parseColor("#00E5FF") // ElectricCyan
                    enableVibration(true)
                }

                val chatChannel = NotificationChannel(
                    CHANNEL_CHAT_MESSAGES,
                    "Chat Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Direct messages, squad chat messages, and community chat notifications"
                    enableLights(true)
                    lightColor = Color.parseColor("#00E5FF")
                    enableVibration(true)
                }

                val generalChannel = NotificationChannel(
                    CHANNEL_GENERAL,
                    "General Announcements",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Revora community updates, wallet notifications, and support alerts"
                    enableLights(true)
                    enableVibration(true)
                }

                notificationManager.createNotificationChannels(
                    listOf(tournamentChannel, roomChannel, chatChannel, generalChannel)
                )
            }
        }
    }
}

object RevoraForegroundSyncBridge {
    @Volatile
    private var listener: ((notificationType: String, destination: String) -> Unit)? = null

    fun setListener(callback: ((notificationType: String, destination: String) -> Unit)?) {
        listener = callback
    }

    fun notifySignal(notificationType: String, destination: String) {
        runCatching { listener?.invoke(notificationType, destination) }
    }
}
