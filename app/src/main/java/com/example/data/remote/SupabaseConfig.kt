package com.example.data.remote

import android.util.Log
import com.example.BuildConfig

/**
 * Configuration contract for Supabase Backend (Auth, PostgreSQL DB, Realtime, Edge Functions).
 * Authoritatively reads public credentials from BuildConfig generated via Secrets Gradle Plugin / .env.
 * Privileged keys (service_role) and database passwords are never included.
 */
object SupabaseConfig {

    const val AUTH_REDIRECT_SCHEME = "com.aistudio.revora.tqrvsm"
    const val AUTH_REDIRECT_HOST = "login-callback"
    const val AUTH_REDIRECT_URL = "$AUTH_REDIRECT_SCHEME://$AUTH_REDIRECT_HOST"

    const val PUBLIC_ASSETS_BUCKET = "arenax-assets"
    const val PRIVATE_DEPOSIT_BUCKET = "deposit-screenshots"
    const val PRIVATE_CHAT_MEDIA_BUCKET = "file"

    data class StorageObjectRef(
        val bucket: String,
        val path: String
    )

    /**
     * Parses a private storage reference (`storage://<bucket>/<path>` or
     * `<supabaseUrl>/storage/v1/object/authenticated/<bucket>/<path>`) into [StorageObjectRef].
     */
    fun parsePrivateStorageReference(rawUrlOrPath: String?): StorageObjectRef? {
        val raw = rawUrlOrPath
            ?.trim()
            ?.removeSurrounding("\"")
            ?.removeSurrounding("'")
            ?.trim()
            .orEmpty()
        if (raw.isEmpty()) return null
        if (raw.startsWith("storage://", ignoreCase = true)) {
            val withoutScheme = raw.substring("storage://".length).substringBefore("?").trim('/')
            val slashIdx = withoutScheme.indexOf('/')
            if (slashIdx <= 0 || slashIdx >= withoutScheme.length - 1) return null
            val bucket = withoutScheme.substring(0, slashIdx).trim()
            val path = withoutScheme.substring(slashIdx + 1).trim('/')
            return if (bucket.isNotBlank() && path.isNotBlank()) {
                StorageObjectRef(bucket = bucket, path = path)
            } else {
                null
            }
        }
        val authMarker = "/storage/v1/object/authenticated/"
        val authIdx = raw.indexOf(authMarker, ignoreCase = true)
        if (authIdx >= 0) {
            val after = raw.substring(authIdx + authMarker.length).substringBefore("?").trim('/')
            val slashIdx = after.indexOf('/')
            if (slashIdx <= 0 || slashIdx >= after.length - 1) return null
            val bucket = after.substring(0, slashIdx).trim()
            val path = after.substring(slashIdx + 1).trim('/')
            return if (bucket.isNotBlank() && path.isNotBlank()) {
                StorageObjectRef(bucket = bucket, path = path)
            } else {
                null
            }
        }
        return null
    }

    /**
     * Builds an authenticated Supabase Storage REST endpoint URL for private buckets (`file`, `deposit-screenshots`).
     * Requires `Authorization: Bearer <access_token>` and `apikey: <anon_key>` headers when fetched.
     */
    fun buildAuthenticatedStorageUrl(
        bucket: String = PRIVATE_CHAT_MEDIA_BUCKET,
        path: String,
        baseSupabaseUrl: String = supabaseUrl
    ): String {
        val cleanBase = cleanUrl(baseSupabaseUrl)
        val cleanBucket = bucket.trim().trim('/')
        val cleanPath = path.trim().trim('/').removePrefix("$cleanBucket/").trimStart('/').replace(" ", "%20")
        if (cleanBase.isBlank() || cleanBucket.isBlank() || cleanPath.isBlank()) return ""
        return "$cleanBase/storage/v1/object/authenticated/$cleanBucket/$cleanPath"
    }

    fun isAuthenticatedStorageUrl(rawUrl: String?, baseSupabaseUrl: String = supabaseUrl): Boolean {
        val u = rawUrl?.trim().orEmpty()
        if (u.isEmpty()) return false
        val cleanBase = cleanUrl(baseSupabaseUrl)
        return u.contains("/storage/v1/object/authenticated/", ignoreCase = true) &&
            (cleanBase.isBlank() || u.startsWith(cleanBase, ignoreCase = true) || u.contains(".supabase.co", ignoreCase = true))
    }

    /**
     * Builds the canonical UID-scoped storage object path inside the private `file` bucket:
     * `chat/<uploader_uid>/<channel_type_lower>/<channel_id>/<sanitized_file_name>`
     */
    fun buildChatMediaStoragePath(
        userId: String,
        channelType: String,
        channelId: String,
        fileName: String
    ): String {
        val cleanUid = userId.trim().trim('/').replace(Regex("[^a-zA-Z0-9_-]"), "")
        val rawType = channelType.trim().uppercase()
        val normType = when (rawType) {
            "DIRECT", "PERSONAL" -> "direct"
            "TEAM", "SQUAD" -> "team"
            "TOURNAMENT", "GROUP" -> "tournament"
            "SUPPORT" -> "support"
            else -> "global"
        }
        val rawChannel = when (normType) {
            "global" -> "global_community"
            "direct" -> channelId.trim().lowercase()
            else -> channelId.trim()
        }
        val safeChannel = rawChannel
            .trim('/')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "global_community" }
        val safeFile = fileName
            .trim()
            .trim('/')
            .substringAfterLast('/')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "chat_${System.currentTimeMillis()}.jpg" }
        return "chat/$cleanUid/$normType/$safeChannel/$safeFile"
    }

    // E2E Object Storage & Supabase Edge Function (`revora-media`) constants
    const val E2E_PRODUCTION_MEDIA_BUCKET = "revora-production-media"
    const val E2E_OBJECT_STORAGE_REGION = "Delhi-NCR"
    const val E2E_OBJECT_STORAGE_ENDPOINT = "https://objectstore.e2enetworks.net"
    const val REVORA_MEDIA_EDGE_FUNCTION = "revora-media"
    const val REVORA_MEDIA_ACTION_CREATE_TEST_URLS = "create_test_urls"
    const val REVORA_AI_EDGE_FUNCTION = "revora-ai-assistant"

    fun isE2EObjectStorageUrl(raw: String?): Boolean {
        val u = raw?.trim().orEmpty()
        if (u.isEmpty()) return false
        return u.contains("objectstore.e2enetworks.net", ignoreCase = true) ||
            u.contains(E2E_PRODUCTION_MEDIA_BUCKET, ignoreCase = true)
    }

    fun cleanUrl(raw: String): String {
        var u = raw.trim().removeSurrounding("\"").removeSurrounding("'").trim()
        while (u.endsWith("/")) {
            u = u.removeSuffix("/")
        }
        val suffixes = listOf("/rest/v1", "/auth/v1", "/storage/v1", "/realtime/v1")
        var stripped = true
        while (stripped) {
            stripped = false
            for (s in suffixes) {
                if (u.endsWith(s, ignoreCase = true)) {
                    u = u.substring(0, u.length - s.length).trimEnd('/')
                    stripped = true
                }
            }
        }
        return u
    }

    fun isLocalDeviceUri(raw: String?): Boolean {
        val u = raw?.trim().orEmpty()
        if (u.isEmpty()) return false
        return u.startsWith("content://", ignoreCase = true) ||
                u.startsWith("file://", ignoreCase = true) ||
                u.startsWith("android.resource://", ignoreCase = true)
    }

    fun isValidRemoteHttpUrl(raw: String?): Boolean {
        val u = raw?.trim().orEmpty()
        if (u.isEmpty() || isLocalDeviceUri(u)) return false
        return u.startsWith("https://", ignoreCase = true) ||
                u.startsWith("http://", ignoreCase = true)
    }

    const val LEGACY_PUBLIC_ASSETS_BUCKET = "revora-assets"
    val KNOWN_PUBLIC_BUCKETS = listOf(
        PUBLIC_ASSETS_BUCKET,
        LEGACY_PUBLIC_ASSETS_BUCKET,
        E2E_PRODUCTION_MEDIA_BUCKET,
        "banners",
        "tournament-banners",
        "team-logos",
        "avatars"
    )

    fun extractStoragePathFromPublicUrl(rawUrl: String?, bucketName: String = PUBLIC_ASSETS_BUCKET): String {
        val u = rawUrl?.trim().orEmpty()
        if (u.isEmpty()) return ""
        parsePrivateStorageReference(u)?.let { ref ->
            return "${ref.bucket}/${ref.path}"
        }
        if (isE2EObjectStorageUrl(u)) {
            val marker = "/$E2E_PRODUCTION_MEDIA_BUCKET/"
            val idx = u.indexOf(marker, ignoreCase = true)
            if (idx >= 0) {
                return u.substring(idx + marker.length).substringBefore("?").trim('/')
            }
            return u.substringAfter(".net/", "").substringBefore("?").trim('/')
        }
        val bucketsToCheck = (listOf(bucketName) + KNOWN_PUBLIC_BUCKETS).distinct()
        for (b in bucketsToCheck) {
            val marker = "/storage/v1/object/public/$b/"
            val idx = u.indexOf(marker, ignoreCase = true)
            if (idx >= 0) {
                return u.substring(idx + marker.length).substringBefore("?").trim('/')
            }
            val relMarker = "storage/v1/object/public/$b/"
            val relIdx = u.indexOf(relMarker, ignoreCase = true)
            if (relIdx >= 0) {
                return u.substring(relIdx + relMarker.length).substringBefore("?").trim('/')
            }
        }
        if (!u.contains("://")) {
            var cleaned = u.trim('/')
            for (b in bucketsToCheck) {
                if (cleaned.startsWith("$b/", ignoreCase = true)) {
                    cleaned = cleaned.substring(b.length + 1).trim('/')
                }
            }
            return cleaned
        }
        return ""
    }

    fun normalizeStoragePublicUrl(
        rawUrlOrPath: String?,
        defaultBucket: String = PUBLIC_ASSETS_BUCKET,
        baseSupabaseUrl: String = supabaseUrl
    ): String {
        val raw = rawUrlOrPath
            ?.trim()
            ?.removeSurrounding("\"")
            ?.removeSurrounding("'")
            ?.trim()
            .orEmpty()
        if (raw.isEmpty() || raw.equals("null", ignoreCase = true) || isLocalDeviceUri(raw)) return ""
        if (raw.startsWith("storage://", ignoreCase = true)) return raw

        val cleanBase = cleanUrl(baseSupabaseUrl)
        if (raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true)) {
            if (isE2EObjectStorageUrl(raw)) {
                return raw.replace(" ", "%20")
            }
            val upgraded = if (raw.startsWith("http://", ignoreCase = true) && raw.contains(".supabase.co", ignoreCase = true)) {
                "https://" + raw.substring(7)
            } else {
                raw
            }
            return upgraded
                .replace("/rest/v1/storage/v1/", "/storage/v1/", ignoreCase = true)
                .replace("/auth/v1/storage/v1/", "/storage/v1/", ignoreCase = true)
                .replace("//storage/v1/object/public/", "/storage/v1/object/public/", ignoreCase = true)
                .replace("//storage/v1/object/authenticated/", "/storage/v1/object/authenticated/", ignoreCase = true)
                .replace(" ", "%20")
        }
        val strippedSlash = raw.removePrefix("/")
        if (strippedSlash.startsWith("storage/v1/object/public/", ignoreCase = true) ||
            strippedSlash.startsWith("storage/v1/object/authenticated/", ignoreCase = true)
        ) {
            return if (cleanBase.isNotBlank()) "$cleanBase/${strippedSlash.replace(" ", "%20")}" else ""
        }
        val effectiveBucket = when {
            strippedSlash.startsWith("$PUBLIC_ASSETS_BUCKET/", ignoreCase = true) -> PUBLIC_ASSETS_BUCKET
            strippedSlash.startsWith("$LEGACY_PUBLIC_ASSETS_BUCKET/", ignoreCase = true) -> LEGACY_PUBLIC_ASSETS_BUCKET
            else -> defaultBucket
        }
        val cleanPath = strippedSlash
            .removePrefix("$PUBLIC_ASSETS_BUCKET/")
            .removePrefix("$LEGACY_PUBLIC_ASSETS_BUCKET/")
            .removePrefix("$defaultBucket/")
            .trimStart('/')
            .replace(" ", "%20")
        return if (cleanBase.isNotBlank() && cleanPath.isNotBlank()) {
            "$cleanBase/storage/v1/object/public/$effectiveBucket/$cleanPath"
        } else {
            ""
        }
    }

    fun decodeBuildConfigValue(raw: String): String {
        val trimmed = raw.trim().removeSurrounding("\"").removeSurrounding("'").trim()
        if (!trimmed.startsWith("enc:v1:")) return trimmed
        val hex = trimmed.removePrefix("enc:v1:").trim()
        if (hex.isEmpty() || hex.length % 2 != 0) return ""
        return runCatching {
            val mask = intArrayOf(0x52, 0x45, 0x56, 0x4F, 0x52, 0x41, 0x32, 0x36)
            val out = ByteArray(hex.length / 2)
            for (i in out.indices) {
                val byteVal = hex.substring(i * 2, i * 2 + 2).toInt(16)
                out[i] = (byteVal xor mask[i % mask.size]).toByte()
            }
            out.decodeToString()
        }.getOrDefault("")
    }

    val supabaseUrl: String
        get() {
            val decoded = decodeBuildConfigValue(BuildConfig.SUPABASE_URL)
            val cleaned = cleanUrl(decoded.ifBlank { "https://placeholder.supabase.co" })
            return when {
                cleaned.isBlank() -> "https://placeholder.supabase.co"
                cleaned.startsWith("https://", ignoreCase = true) || cleaned.startsWith("http://", ignoreCase = true) -> cleaned
                cleaned.contains(".") && !cleaned.contains(" ") -> "https://$cleaned"
                else -> "https://placeholder.supabase.co"
            }
        }

    val supabaseAnonKey: String
        get() = decodeBuildConfigValue(BuildConfig.SUPABASE_ANON_KEY)
            .trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .trim()
            .ifBlank { "placeholder-anon-key" }

    val googleWebClientId: String
        get() = decodeBuildConfigValue(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
            .trim()
            .ifBlank { "your-google-web-client-id.apps.googleusercontent.com" }

    val isUrlConfigured: Boolean
        get() = supabaseUrl.isNotBlank() &&
                !supabaseUrl.contains("placeholder.supabase.co", ignoreCase = true) &&
                !supabaseUrl.contains("your-project.supabase.co", ignoreCase = true)

    val isAnonKeyConfigured: Boolean
        get() = supabaseAnonKey.isNotBlank() &&
                !supabaseAnonKey.contains("placeholder-anon-key", ignoreCase = true) &&
                !supabaseAnonKey.contains("your-anon-key", ignoreCase = true)

    val isGoogleWebClientIdConfigured: Boolean
        get() = googleWebClientId.isNotBlank() &&
                googleWebClientId.endsWith(".apps.googleusercontent.com", ignoreCase = true) &&
                !googleWebClientId.contains("your-google-web-client-id", ignoreCase = true) &&
                !googleWebClientId.contains("placeholder", ignoreCase = true)

    val isLiveConfigured: Boolean
        get() = isUrlConfigured && isAnonKeyConfigured

    fun getMissingConfigVariables(): List<String> = buildList {
        if (!isUrlConfigured) add("SUPABASE_URL")
        if (!isAnonKeyConfigured) add("SUPABASE_ANON_KEY")
    }

    private val userAvatarById = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val userAvatarByIgn = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val userAvatarVersionById = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val teamLogoById = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val teamLogoByName = java.util.concurrent.ConcurrentHashMap<String, String>()

    val avatarCacheVersion = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val presenceVersion = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val rankedRegistryVersion = kotlinx.coroutines.flow.MutableStateFlow(0L)

    private val userPresenceById = java.util.concurrent.ConcurrentHashMap<String, com.example.util.UserPresenceDto>()
    private val userPresenceByIgn = java.util.concurrent.ConcurrentHashMap<String, com.example.util.UserPresenceDto>()

    private val userRankedById = java.util.concurrent.ConcurrentHashMap<String, com.example.util.PlayerRankedProfileDto>()
    private val userRankedByIgn = java.util.concurrent.ConcurrentHashMap<String, com.example.util.PlayerRankedProfileDto>()

    fun registerUserAvatar(userId: String?, ign: String?, rawAvatarUrl: String?, forceBustCache: Boolean = false) {
        val normalized = normalizeStoragePublicUrl(rawAvatarUrl)
        if (normalized.isBlank()) return
        val cleanId = userId?.trim().orEmpty()
        val cleanIgn = ign?.trim()?.lowercase().orEmpty()
        val previous = if (cleanId.isNotBlank()) userAvatarById[cleanId] else userAvatarByIgn[cleanIgn]
        val finalUrl = if (forceBustCache && !normalized.contains("X-Amz-Signature", ignoreCase = true)) {
            val ver = System.currentTimeMillis()
            val baseNoBust = normalized.replace(Regex("([?&])v=\\d+"), "").trimEnd('?', '&')
            val sep = if (baseNoBust.contains("?")) "&" else "?"
            "${baseNoBust}${sep}v=$ver"
        } else {
            normalized
        }
        if (cleanId.isNotBlank()) {
            userAvatarById[cleanId] = finalUrl
            userAvatarVersionById[cleanId] = System.currentTimeMillis()
        }
        if (cleanIgn.isNotBlank()) {
            userAvatarByIgn[cleanIgn] = finalUrl
        }
        if (forceBustCache || previous != finalUrl) {
            avatarCacheVersion.value = System.currentTimeMillis()
        }
    }

    fun getUserAvatar(userId: String?, ign: String? = null, directUrl: String? = null): String {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isNotBlank()) {
            userAvatarById[cleanId]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val cleanIgn = ign?.trim()?.lowercase().orEmpty()
        if (cleanIgn.isNotBlank()) {
            userAvatarByIgn[cleanIgn]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val directNorm = normalizeStoragePublicUrl(directUrl)
        if (directNorm.isNotBlank()) return directNorm
        return ""
    }

    fun registerUserPresence(userId: String?, ign: String? = null, presence: com.example.util.UserPresenceDto) {
        val cleanId = (userId ?: presence.userId).trim()
        val cleanIgn = ign?.trim()?.lowercase().orEmpty()
        if (cleanId.isNotBlank()) userPresenceById[cleanId] = presence
        if (cleanIgn.isNotBlank()) userPresenceByIgn[cleanIgn] = presence
        presenceVersion.value = System.currentTimeMillis()
    }

    fun isUserOnline(
        userId: String?,
        ign: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val cleanId = userId?.trim().orEmpty()
        if (cleanId.isNotBlank()) {
            userPresenceById[cleanId]?.let { return it.isCurrentlyOnline(nowMillis) }
        }
        val cleanIgn = ign?.trim()?.lowercase().orEmpty()
        if (cleanIgn.isNotBlank()) {
            userPresenceByIgn[cleanIgn]?.let { return it.isCurrentlyOnline(nowMillis) }
        }
        return false
    }

    /**
     * Registers a player's ranked profile strictly by permanent Auth UID (`users.id`).
     * Mutable identifiers (`ign`, `username`, `teamName`) are never used as ranked profile keys.
     */
    fun registerUserRankedProfile(
        userId: String?,
        ign: String? = null,
        profile: com.example.util.PlayerRankedProfileDto
    ) {
        val cleanId = (userId?.takeIf { it.isNotBlank() } ?: profile.userId).trim().lowercase()
        if (cleanId.isBlank()) return
        if (profile.isUnranked) {
            userRankedById.remove(cleanId)
        } else {
            userRankedById[cleanId] = profile.copy(userId = userId?.takeIf { it.isNotBlank() }?.trim() ?: profile.userId.trim())
        }
        rankedRegistryVersion.value = maxOf(rankedRegistryVersion.value + 1L, System.currentTimeMillis())
    }

    /**
     * Resolves a player's ranked profile strictly by permanent Auth UID (`users.id`).
     * Never falls back to mutable `ign`, `username`, or `teamName`, and returns `null` when missing.
     */
    fun getUserRankedProfile(
        userId: String?,
        ign: String? = null
    ): com.example.util.PlayerRankedProfileDto? {
        val cleanId = userId?.trim()?.lowercase().orEmpty()
        if (cleanId.isBlank()) return null
        return userRankedById[cleanId]?.takeUnless { it.isUnranked }
    }

    fun removeUserRankedProfile(userId: String?) {
        val cleanId = userId?.trim()?.lowercase().orEmpty()
        if (cleanId.isBlank()) return
        if (userRankedById.remove(cleanId) != null) {
            rankedRegistryVersion.value = maxOf(rankedRegistryVersion.value + 1L, System.currentTimeMillis())
        }
    }

    fun clearRankedProfilesForTesting() {
        userRankedById.clear()
        userRankedByIgn.clear()
        rankedRegistryVersion.value = maxOf(rankedRegistryVersion.value + 1L, System.currentTimeMillis())
    }

    val teamLogoCacheVersion = kotlinx.coroutines.flow.MutableStateFlow(0L)

    fun registerTeamLogo(
        teamId: String?,
        teamName: String?,
        rawLogoUrl: String?,
        forceBustCache: Boolean = false,
        allowClear: Boolean = false
    ) {
        val cleanId = teamId?.trim().orEmpty()
        val cleanName = teamName?.trim()?.lowercase().orEmpty()
        val rawTrimmed = rawLogoUrl?.trim().orEmpty()

        if (rawTrimmed.isBlank()) {
            if (allowClear) {
                if (cleanId.isNotBlank()) teamLogoById.remove(cleanId)
                if (cleanName.isNotBlank()) teamLogoByName.remove(cleanName)
                teamLogoCacheVersion.value = maxOf(teamLogoCacheVersion.value + 1L, System.currentTimeMillis())
            }
            return
        }

        val normalized = normalizeStoragePublicUrl(rawTrimmed).ifBlank { rawTrimmed }
        if (normalized.isBlank()) return

        val nextVersion = maxOf(teamLogoCacheVersion.value + 1L, System.currentTimeMillis())
        val finalUrl = if (forceBustCache && !normalized.contains("X-Amz-Signature", ignoreCase = true) && !normalized.contains("token=", ignoreCase = true)) {
            val base = normalized.replace(Regex("([?&])v=\\d+"), "").trimEnd('?', '&')
            val sep = if (base.contains("?")) "&" else "?"
            "${base}${sep}v=$nextVersion"
        } else {
            normalized
        }

        val prevById = if (cleanId.isNotBlank()) teamLogoById[cleanId] else null
        val prevByName = if (cleanName.isNotBlank()) teamLogoByName[cleanName] else null
        if (cleanId.isNotBlank()) teamLogoById[cleanId] = finalUrl
        if (cleanName.isNotBlank()) teamLogoByName[cleanName] = finalUrl
        if (forceBustCache || prevById != finalUrl || prevByName != finalUrl) {
            teamLogoCacheVersion.value = nextVersion
        }
    }

    fun getTeamLogo(teamId: String?, teamName: String? = null, directUrl: String? = null): String {
        val cleanId = teamId?.trim().orEmpty()
        if (cleanId.isNotBlank()) {
            teamLogoById[cleanId]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val cleanName = teamName?.trim()?.lowercase().orEmpty()
        if (cleanName.isNotBlank()) {
            teamLogoByName[cleanName]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val directNorm = normalizeStoragePublicUrl(directUrl)
        if (directNorm.isNotBlank()) return directNorm
        return ""
    }

    fun clearTeamLogoCacheForTesting() {
        teamLogoById.clear()
        teamLogoByName.clear()
        teamLogoCacheVersion.value = maxOf(teamLogoCacheVersion.value + 1L, System.currentTimeMillis())
    }

    /**
     * Deterministically resolves the OTHER participant's (userId, ign) in a 1-to-1 Personal Chat.
     * Guarantees:
     * - If logged-in user is User A in a conversation between A and B, returns User B (never A).
     * - If logged-in user is User B in a conversation between A and B, returns User A (never B).
     */
    fun resolveOtherDirectParticipant(
        channelId: String? = null,
        currentUserId: String? = null,
        currentUserIgn: String? = null,
        explicitPeerUserId: String? = null,
        explicitPeerIgn: String? = null,
        candidatePeerUserId: String? = null,
        candidatePeerIgn: String? = null,
        messageSenderId: String? = null,
        messageSenderName: String? = null,
        messagesPeerSenderIds: List<Pair<String, String>> = emptyList(),
        friendRequests: List<com.example.data.remote.dto.FriendRequestDto> = emptyList()
    ): Pair<String, String> {
        val meId = currentUserId?.trim().orEmpty()
        val meIgn = currentUserIgn?.trim().orEmpty()
        val effectiveExplicitId = explicitPeerUserId?.takeIf { it.isNotBlank() } ?: candidatePeerUserId
        val effectiveExplicitIgn = explicitPeerIgn?.takeIf { it.isNotBlank() } ?: candidatePeerIgn
        val effectiveMessagesPairs = if (messagesPeerSenderIds.isNotEmpty()) {
            messagesPeerSenderIds
        } else if (!messageSenderId.isNullOrBlank() || !messageSenderName.isNullOrBlank()) {
            listOf(messageSenderId.orEmpty() to messageSenderName.orEmpty())
        } else {
            emptyList()
        }

        fun isSelfToken(token: String?): Boolean {
            val clean = token?.trim().orEmpty()
            if (clean.isEmpty()) return true
            if (meId.isNotBlank() && clean.equals(meId, ignoreCase = true)) return true
            if (meIgn.isNotBlank() && clean.equals(meIgn, ignoreCase = true)) return true
            val normMeIgn = normalizeChatParticipantKey(meIgn)
            val normClean = normalizeChatParticipantKey(clean)
            if (normMeIgn.isNotBlank() && normClean == normMeIgn) return true
            return false
        }

        // 1. Extract the non-self token from channelId (`dm_<token1>__<token2>`)
        val channelPeerToken = run {
            val raw = channelId?.trim().orEmpty()
            val body = when {
                raw.startsWith("dm_", ignoreCase = true) -> raw.substring(3)
                raw.startsWith("DIRECT:", ignoreCase = true) -> raw.substring(7)
                else -> raw
            }
            val tokens = if (body.contains("__")) {
                body.split("__").map { it.trim() }.filter { it.isNotEmpty() }
            } else {
                listOf(body.trim()).filter { it.isNotEmpty() }
            }
            tokens.firstOrNull { !isSelfToken(it) }.orEmpty()
        }

        // 2. Resolve peer IGN (strictly non-self)
        val candidateIgn = when {
            !isSelfToken(effectiveExplicitIgn) -> effectiveExplicitIgn!!.trim()
            effectiveMessagesPairs.any { (_, sName) -> !isSelfToken(sName) } ->
                effectiveMessagesPairs.first { (_, sName) -> !isSelfToken(sName) }.second.trim()
            !isSelfToken(channelPeerToken) -> channelPeerToken
            else -> ""
        }

        // 3. Resolve peer User ID (strictly non-self)
        val directExplicitId = effectiveExplicitId?.trim().orEmpty().takeIf { !isSelfToken(it) }
        val msgSenderId = effectiveMessagesPairs
            .firstOrNull { (sId, _) -> !isSelfToken(sId) }
            ?.first?.trim()
            ?.takeIf { it.isNotBlank() }

        val friendRequestPeerId = friendRequests.firstNotNullOfOrNull { req ->
            val senderIsSelf = isSelfToken(req.effectiveSenderId) || isSelfToken(req.senderIgn)
            val recipientIsSelf = isSelfToken(req.effectiveRecipientId) || isSelfToken(req.recipientIgn)
            when {
                senderIsSelf && !recipientIsSelf -> {
                    val matchesPeer = candidateIgn.isBlank() ||
                        req.recipientIgn.equals(candidateIgn, ignoreCase = true) ||
                        normalizeChatParticipantKey(req.recipientIgn) == normalizeChatParticipantKey(candidateIgn) ||
                        req.effectiveRecipientId.equals(candidateIgn, ignoreCase = true)
                    if (matchesPeer) req.effectiveRecipientId.trim().takeIf { !isSelfToken(it) } else null
                }
                recipientIsSelf && !senderIsSelf -> {
                    val matchesPeer = candidateIgn.isBlank() ||
                        req.senderIgn.equals(candidateIgn, ignoreCase = true) ||
                        normalizeChatParticipantKey(req.senderIgn) == normalizeChatParticipantKey(candidateIgn) ||
                        req.effectiveSenderId.equals(candidateIgn, ignoreCase = true)
                    if (matchesPeer) req.effectiveSenderId.trim().takeIf { !isSelfToken(it) } else null
                }
                else -> null
            }
        }

        val resolvedPeerUserId = directExplicitId
            ?: msgSenderId
            ?: friendRequestPeerId
            ?: channelPeerToken.takeIf { com.example.util.TournamentUtils.isValidUuid(it) && !isSelfToken(it) }
            ?: ""

        val resolvedPeerIgn = if (candidateIgn.isNotBlank()) {
            candidateIgn
        } else {
            val fromFriendReq = friendRequests.firstNotNullOfOrNull { req ->
                when {
                    req.effectiveSenderId.equals(resolvedPeerUserId, ignoreCase = true) && !isSelfToken(req.senderIgn) -> req.senderIgn?.trim()
                    req.effectiveRecipientId.equals(resolvedPeerUserId, ignoreCase = true) && !isSelfToken(req.recipientIgn) -> req.recipientIgn?.trim()
                    else -> null
                }
            }
            fromFriendReq ?: channelPeerToken
        }

        return resolvedPeerUserId to resolvedPeerIgn
    }

    // --- Version 2.2: Find Your Squad Independent Square Card Configurations ---
    val findATeamCardImageUrl = kotlinx.coroutines.flow.MutableStateFlow("")
    val findATeamCardActive = kotlinx.coroutines.flow.MutableStateFlow(true)
    val recruitPlayersCardImageUrl = kotlinx.coroutines.flow.MutableStateFlow("")
    val recruitPlayersCardActive = kotlinx.coroutines.flow.MutableStateFlow(true)

    fun updateFindATeamCardConfig(rawImageUrl: String, isActive: Boolean) {
        val norm = normalizeStoragePublicUrl(rawImageUrl).ifBlank { rawImageUrl.trim() }
        findATeamCardImageUrl.value = norm
        findATeamCardActive.value = isActive
    }

    fun updateRecruitPlayersCardConfig(rawImageUrl: String, isActive: Boolean) {
        val norm = normalizeStoragePublicUrl(rawImageUrl).ifBlank { rawImageUrl.trim() }
        recruitPlayersCardImageUrl.value = norm
        recruitPlayersCardActive.value = isActive
    }

    // --- Version 2.2: Strict Personal 1-to-1 Chat & Backend Security Validators ---
    private val validDirectTokenRegex = Regex("^[a-z0-9_-]+$")

    private fun normalizeChatParticipantKey(raw: String?): String {
        val cleaned = raw?.trim()?.lowercase()?.replace(Regex("\\s+"), "_").orEmpty()
        if (cleaned.isEmpty() || !validDirectTokenRegex.matches(cleaned)) return ""
        return cleaned
    }

    /**
     * Validates that a channelId strictly adheres to the deterministic `dm_<peerA>__<peerB>` contract:
     * - Starts with `dm_`
     * - Contains exactly two non-blank alphanumeric/underscore/hyphen tokens separated by `__`
     * - No wildcards (`%`), slashes, or SQL patterns
     * - Two distinct participants (`peerA != peerB`)
     * - Alphabetically sorted (`peerA <= peerB`)
     */
    fun isValidDirectChannelFormat(channelId: String?): Boolean {
        val cleanChannel = channelId?.trim()?.lowercase().orEmpty()
        if (!cleanChannel.startsWith("dm_") || !cleanChannel.contains("__")) return false
        val body = cleanChannel.removePrefix("dm_")
        val parts = body.split("__")
        if (parts.size != 2) return false
        val p1 = parts[0].trim()
        val p2 = parts[1].trim()
        if (p1.isBlank() || p2.isBlank() || p1 == p2) return false
        if (!validDirectTokenRegex.matches(p1) || !validDirectTokenRegex.matches(p2)) return false
        return p1 <= p2
    }

    /**
     * Builds a deterministic, private 1-to-1 channel ID for two distinct users.
     * Both users compute the exact same channel ID regardless of who initiates the chat.
     */
    fun buildDirectChannelId(participantA: String?, participantB: String?): String {
        val a = normalizeChatParticipantKey(participantA)
        val b = normalizeChatParticipantKey(participantB)
        if (a.isBlank() || b.isBlank() || a == b) return ""
        val first = if (a <= b) a else b
        val second = if (a <= b) b else a
        return "dm_${first}__${second}"
    }

    /**
     * Verifies that the user is one of the two authorized participants of a private DIRECT chat channel,
     * validates canonical channel formatting, checks optional known-user registry and block list,
     * and prevents any third user from reading or writing to the channel.
     */
    fun isAuthorizedForDirectChannel(
        channelId: String?,
        userId: String?,
        userIgn: String? = null,
        knownValidUserKeys: Set<String>? = null,
        blockedPeerKeys: Set<String> = emptySet()
    ): Boolean {
        if (!isValidDirectChannelFormat(channelId)) return false
        val cleanChannel = channelId!!.trim().lowercase()
        val parts = cleanChannel.removePrefix("dm_").split("__")
        val p1 = parts[0].trim()
        val p2 = parts[1].trim()

        val normId = normalizeChatParticipantKey(userId)
        val normIgn = normalizeChatParticipantKey(userIgn)
        if (normId.isBlank() && normIgn.isBlank()) return false

        val matchesById = normId.isNotBlank() && (normId == p1 || normId == p2)
        val matchesByIgn = normIgn.isNotBlank() && (normIgn == p1 || normIgn == p2)
        if (!matchesById && !matchesByIgn) return false

        val peerKey = when {
            matchesById && p1 == normId -> p2
            matchesById && p2 == normId -> p1
            matchesByIgn && p1 == normIgn -> p2
            matchesByIgn && p2 == normIgn -> p1
            else -> ""
        }
        if (peerKey.isBlank() || peerKey == normId || (normIgn.isNotBlank() && peerKey == normIgn)) {
            return false
        }

        val normalizedBlocked = blockedPeerKeys.map { normalizeChatParticipantKey(it) }.filter { it.isNotBlank() }.toSet()
        if (peerKey in normalizedBlocked) return false

        if (knownValidUserKeys != null) {
            val normalizedKnown = knownValidUserKeys.map { normalizeChatParticipantKey(it) }.filter { it.isNotBlank() }.toSet()
            if (p1 !in normalizedKnown || p2 !in normalizedKnown) return false
        }
        return true
    }

    /**
     * Validates a Direct Chat message send attempt, enforcing:
     * 1. Authenticated user ID matches the message's senderId (prevents sender impersonation).
     * 2. Channel ID is a valid deterministic `dm_<peerA>__<peerB>` for the authenticated user and a distinct peer.
     * 3. Both participants exist in knownValidUserKeys (when provided) and neither has blocked the other.
     */
    fun canSendDirectMessage(
        channelId: String?,
        authenticatedUserId: String?,
        messageSenderId: String?,
        senderIgn: String? = null,
        knownValidUserKeys: Set<String>? = null,
        blockedPeerKeys: Set<String> = emptySet()
    ): Boolean {
        val authId = authenticatedUserId?.trim().orEmpty()
        val msgSender = messageSenderId?.trim().orEmpty()
        if (authId.isBlank() || msgSender.isBlank() || !authId.equals(msgSender, ignoreCase = true)) {
            return false
        }
        return isAuthorizedForDirectChannel(
            channelId = channelId,
            userId = authId,
            userIgn = senderIgn,
            knownValidUserKeys = knownValidUserKeys,
            blockedPeerKeys = blockedPeerKeys
        )
    }

    /**
     * Extracts the peer participant key from a private DIRECT channel ID given the current user's key(s).
     */
    fun extractPeerFromDirectChannel(channelId: String?, currentUserId: String?, currentUserIgn: String? = null): String {
        if (!isValidDirectChannelFormat(channelId)) return ""
        val cleanChannel = channelId!!.trim().lowercase()
        val parts = cleanChannel.removePrefix("dm_").split("__")
        val p1 = parts[0].trim()
        val p2 = parts[1].trim()
        val normId = normalizeChatParticipantKey(currentUserId)
        val normIgn = normalizeChatParticipantKey(currentUserIgn)
        return when {
            normId.isNotBlank() && p1 == normId -> p2
            normIgn.isNotBlank() && p1 == normIgn -> p2
            normId.isNotBlank() && p2 == normId -> p1
            normIgn.isNotBlank() && p2 == normIgn -> p1
            else -> ""
        }
    }

    /**
     * Validates Friend Request creation and state transitions matching `trg_enforce_friend_request_security`:
     * - Sender cannot friend-request themselves (`senderId != receiverId`).
     * - Duplicate or reverse-pair requests are rejected.
     * - Sender cannot accept or decline their own request (`PENDING -> ACCEPTED/DECLINED` requires `actorUserId == receiverId`).
     * - Sender can cancel their own pending request (`PENDING -> CANCELLED`).
     * - Non-participants cannot read or modify the request.
     * - Blocked connections reject new friend requests.
     */
    fun validateFriendRequestAction(
        actorUserId: String,
        senderUserId: String,
        receiverUserId: String,
        currentStatus: String?, // null when creating a new request
        targetStatus: String,
        existingPairStatuses: Map<Pair<String, String>, String> = emptyMap()
    ): Result<String> {
        val actor = actorUserId.trim()
        val sender = senderUserId.trim()
        val receiver = receiverUserId.trim()
        val target = targetStatus.trim().uppercase()

        if (actor.isBlank() || sender.isBlank() || receiver.isBlank()) {
            return Result.failure(Exception("Sender, receiver, and authenticated user IDs are required."))
        }
        if (sender.equals(receiver, ignoreCase = true)) {
            return Result.failure(Exception("You cannot send a friend request to yourself."))
        }

        val canonicalPair = if (sender.lowercase() <= receiver.lowercase()) {
            sender.lowercase() to receiver.lowercase()
        } else {
            receiver.lowercase() to sender.lowercase()
        }

        if (currentStatus == null) {
            if (!actor.equals(sender, ignoreCase = true)) {
                return Result.failure(Exception("Unauthorized: sender_user_id must match authenticated user."))
            }
            if (target != "PENDING" && target != "BLOCKED") {
                return Result.failure(Exception("New friend request must start in PENDING or BLOCKED status."))
            }
            val existingStatus = existingPairStatuses[canonicalPair]
                ?: existingPairStatuses[sender.lowercase() to receiver.lowercase()]
                ?: existingPairStatuses[receiver.lowercase() to sender.lowercase()]
            if (existingStatus != null) {
                if (existingStatus.equals("BLOCKED", ignoreCase = true)) {
                    return Result.failure(Exception("Cannot send a friend request because this connection is blocked."))
                }
                return Result.failure(Exception("A friend request or connection already exists between these players."))
            }
            return Result.success(target)
        }

        val current = currentStatus.trim().uppercase()
        val isSender = actor.equals(sender, ignoreCase = true)
        val isReceiver = actor.equals(receiver, ignoreCase = true)
        if (!isSender && !isReceiver) {
            return Result.failure(Exception("Unauthorized: Third-party users cannot modify this friend request."))
        }
        if (current == "BLOCKED" && target != "BLOCKED" && !isSender) {
            return Result.failure(Exception("Unauthorized: Only the user who initiated the block can unblock."))
        }

        return when (target) {
            "ACCEPTED", "DECLINED" -> {
                if (current != "PENDING") {
                    Result.failure(Exception("Only PENDING friend requests can be accepted or declined."))
                } else if (!isReceiver) {
                    Result.failure(Exception("Unauthorized: Only the receiver can accept or decline a friend request."))
                } else {
                    Result.success(target)
                }
            }
            "CANCELLED" -> {
                if (current != "PENDING") {
                    Result.failure(Exception("Only PENDING friend requests can be cancelled."))
                } else if (!isSender) {
                    Result.failure(Exception("Unauthorized: Only the sender can cancel their pending friend request."))
                } else {
                    Result.success(target)
                }
            }
            "BLOCKED" -> Result.success("BLOCKED")
            else -> Result.failure(Exception("Unsupported friend request transition: $current -> $target"))
        }
    }

    /**
     * Validates Squad Recruitment post ownership & capacity matching `trg_enforce_squad_recruitment_security`.
     */
    fun validateSquadRecruitmentManage(
        actorUserId: String,
        actorRole: String,
        postLeaderUserId: String,
        postTeamId: String,
        actualTeamLeaderUserId: String?,
        currentRosterCount: Int,
        requestedOpenSlots: Int
    ): Result<Int> {
        val actor = actorUserId.trim()
        val leader = postLeaderUserId.trim()
        val teamOwner = actualTeamLeaderUserId?.trim().orEmpty()
        val isAdmin = actorRole.trim().equals("ADMIN", ignoreCase = true) ||
            actorRole.trim().equals("SUPER_ADMIN", ignoreCase = true)

        if (actor.isBlank() || postTeamId.isBlank() || teamOwner.isBlank()) {
            return Result.failure(Exception("Valid team and authenticated leader are required."))
        }
        if (!leader.equals(teamOwner, ignoreCase = true)) {
            return Result.failure(Exception("Unauthorized: leader_user_id does not match the actual leader of team $postTeamId."))
        }
        if (!isAdmin && !actor.equals(teamOwner, ignoreCase = true)) {
            return Result.failure(Exception("Unauthorized: Only the verified team leader can manage recruitment posts for this team."))
        }
        val maxRemaining = (4 - currentRosterCount.coerceAtLeast(1)).coerceAtLeast(0)
        if (maxRemaining == 0) {
            return Result.failure(Exception("Squad is already full (4/4 members)."))
        }
        val effectiveSlots = requestedOpenSlots.coerceIn(1, maxRemaining)
        return Result.success(effectiveSlots)
    }

    /**
     * Validates Championship and Championship Stage write authorization matching `public.can_manage_championship`.
     */
    fun canManageChampionshipOrStage(
        actorUserId: String?,
        actorRole: String?,
        championshipOrganizerId: String?,
        targetOrganizerIdOnWrite: String? = championshipOrganizerId
    ): Boolean {
        val uid = actorUserId?.trim().orEmpty()
        val role = actorRole?.trim()?.uppercase().orEmpty()
        if (uid.isBlank()) return false
        if (role == "ADMIN" || role == "SUPER_ADMIN") return true
        if (role != "ORGANIZER") return false
        val owner = championshipOrganizerId?.trim().orEmpty()
        val targetOwner = targetOrganizerIdOnWrite?.trim().orEmpty()
        if (owner.isBlank() || !owner.equals(uid, ignoreCase = true)) return false
        if (targetOwner.isNotBlank() && !targetOwner.equals(uid, ignoreCase = true)) return false
        return true
    }

    /**
     * Validates Admin Audit Log creation matching `trg_enforce_admin_audit_log_integrity`.
     */
    fun validateAuditLogWrite(
        authenticatedUserId: String?,
        authenticatedRole: String?,
        actorUserIdInPayload: String?,
        actionType: String,
        operation: String = "INSERT"
    ): Result<Unit> {
        if (!operation.equals("INSERT", ignoreCase = true)) {
            return Result.failure(Exception("Security Violation: Audit logs are append-only and cannot be modified or deleted."))
        }
        val authId = authenticatedUserId?.trim().orEmpty()
        val payloadActor = actorUserIdInPayload?.trim().orEmpty()
        val role = authenticatedRole?.trim()?.uppercase().orEmpty()
        if (authId.isBlank() || payloadActor.isBlank() || !authId.equals(payloadActor, ignoreCase = true)) {
            return Result.failure(Exception("Security Violation: actor_user_id must match authenticated user."))
        }
        if (role != "ADMIN" && role != "SUPER_ADMIN" && role != "ORGANIZER") {
            return Result.failure(Exception("Unauthorized: Regular players cannot write admin audit logs."))
        }
        val act = actionType.trim().uppercase()
        val isAdminOnlyAction = act.startsWith("WALLET_") ||
            act.startsWith("DEPOSIT_") ||
            act.startsWith("WITHDRAWAL_") ||
            act.startsWith("APP_CONFIG_") ||
            act.startsWith("ROLE_") ||
            act.startsWith("HOME_BANNER_")
        if (role == "ORGANIZER" && isAdminOnlyAction) {
            return Result.failure(Exception("Unauthorized: Organizers cannot record Admin-only audit action ($actionType)."))
        }
        return Result.success(Unit)
    }

    /**
     * Validates App Configuration write access matching `app_configurations_admin_update_v22`.
     */
    fun canModifyAppConfiguration(actorUserId: String?, actorRole: String?): Boolean {
        val uid = actorUserId?.trim().orEmpty()
        val role = actorRole?.trim()?.uppercase().orEmpty()
        return uid.isNotBlank() && (role == "ADMIN" || role == "SUPER_ADMIN")
    }


    /**
     * Masks security credentials and query signatures (e.g. AWS S3/E2E X-Amz-Signature, token, apikey)
     * from URLs before displaying or logging them.
     */
    fun maskSignedUrl(rawUrl: String?): String {
        val u = rawUrl?.trim().orEmpty()
        if (u.isBlank()) return ""
        if (!u.contains("?")) return u
        val base = u.substringBefore("?")
        val query = u.substringAfter("?")
        val params = query.split("&")
        val maskedParams = params.map { param ->
            val key = param.substringBefore("=")
            val lower = key.lowercase()
            if (lower.contains("sig") || lower.contains("token") || lower.contains("key") ||
                lower.contains("auth") || lower.contains("credential") || lower.contains("secret")
            ) {
                "$key=***REDACTED***"
            } else {
                param
            }
        }
        return "$base?${maskedParams.joinToString("&")}"
    }

    /**
     * ISSUE 2 — Extracts a deterministic, stable image cache key from a raw URL or storage path.
     * Strips ephemeral signed URL query parameters (X-Amz-Signature, X-Amz-Date, token, Expires, etc.)
     * while preserving explicit upload version parameters (`v=`) so unchanged images remain cached in
     * both memory and disk across screen navigation, app restarts, and signed URL refreshes.
     */
    fun extractStableImageCacheKey(rawUrlOrPath: String?): String {
        val raw = rawUrlOrPath?.trim().orEmpty()
        if (raw.isBlank()) return ""
        val base = raw.substringBefore("?")
        val query = raw.substringAfter("?", "")
        val versionParam = query.split("&")
            .firstOrNull { it.startsWith("v=") }
            .orEmpty()
        val storagePath = extractStoragePathFromPublicUrl(base)
        val canonicalBase = if (storagePath.isNotBlank()) "revora_storage://$storagePath" else base
        return if (versionParam.isNotBlank()) "$canonicalBase?$versionParam" else canonicalBase
    }

    // --- ISSUE 1: Complete Squad Extended Metadata, Invitations & Tournament Roster Lock ---
    data class SquadExtendedMeta(
        val teamId: String,
        val description: String = "",
        val viceCaptainUserId: String = "",
        val viceCaptainIgn: String = "",
        val viceCaptainCanReviewRequests: Boolean = false,
        val pendingLeaderUserId: String = "",
        val pendingLeaderIgn: String = "",
        val pendingLeaderRequestedAt: String = ""
    )

    data class AdminSquadAuditEntry(
        val id: String = java.util.UUID.randomUUID().toString(),
        val action: String,
        val detail: String,
        val timestampMs: Long = System.currentTimeMillis()
    )

    private val _userBios = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String>>(emptyMap())
    val userBios: kotlinx.coroutines.flow.StateFlow<Map<String, String>> = _userBios

    private val _adminSquadAuditLogs = kotlinx.coroutines.flow.MutableStateFlow<List<AdminSquadAuditEntry>>(emptyList())
    val adminSquadAuditLogs: kotlinx.coroutines.flow.StateFlow<List<AdminSquadAuditEntry>> = _adminSquadAuditLogs

    fun registerUserBio(userId: String?, ign: String? = null, bio: String?, context: android.content.Context? = null) {
        val cleanBio = bio?.trim() ?: return
        val updates = mutableMapOf<String, String>()
        val cleanId = userId?.trim().orEmpty()
        val cleanIgn = ign?.trim()?.lowercase().orEmpty()
        if (cleanId.isNotBlank()) updates[cleanId] = cleanBio
        if (cleanIgn.isNotBlank()) updates["ign::$cleanIgn"] = cleanBio
        if (updates.isNotEmpty()) {
            _userBios.value = _userBios.value + updates
            if (context != null) {
                runCatching {
                    val editor = context.getSharedPreferences(PREFS_SEEN_MESSAGES, android.content.Context.MODE_PRIVATE).edit()
                    if (cleanId.isNotBlank()) editor.putString("user_bio::$cleanId", cleanBio)
                    if (cleanIgn.isNotBlank()) editor.putString("user_bio::ign::$cleanIgn", cleanBio)
                    editor.apply()
                }
            }
        }
    }

    fun getUserBio(userId: String?, ign: String? = null): String {
        val map = _userBios.value
        val byId = userId?.trim()?.takeIf { it.isNotBlank() }?.let { map[it] }.orEmpty()
        if (byId.isNotBlank()) return byId
        val byIgn = ign?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { map["ign::$it"] }.orEmpty()
        return byIgn
    }

    fun recordAdminSquadAudit(action: String, detail: String) {
        val entry = AdminSquadAuditEntry(action = action.trim(), detail = detail.trim())
        _adminSquadAuditLogs.value = (listOf(entry) + _adminSquadAuditLogs.value).take(100)
    }

    data class LockedTournamentRoster(
        val tournamentId: String,
        val squadId: String,
        val squadName: String,
        val squadTag: String = "",
        val leaderUserId: String,
        val leaderConfirmed: Boolean = true,
        val confirmedPlayerIds: Set<String> = emptySet(),
        val memberSnapshots: List<String> = emptyList(),
        val lockedAt: Long = System.currentTimeMillis()
    )

    private val _squadExtendedMetaById = kotlinx.coroutines.flow.MutableStateFlow<Map<String, SquadExtendedMeta>>(emptyMap())
    val squadExtendedMetaById: kotlinx.coroutines.flow.StateFlow<Map<String, SquadExtendedMeta>> = _squadExtendedMetaById

    private val _squadRecruitmentStatusById = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String>>(emptyMap())
    val squadRecruitmentStatusById: kotlinx.coroutines.flow.StateFlow<Map<String, String>> = _squadRecruitmentStatusById

    private val _lockedTournamentRosters = kotlinx.coroutines.flow.MutableStateFlow<Map<String, LockedTournamentRoster>>(emptyMap())
    val lockedTournamentRosters: kotlinx.coroutines.flow.StateFlow<Map<String, LockedTournamentRoster>> = _lockedTournamentRosters

    fun getSquadRecruitmentStatus(teamId: String?): String {
        val clean = teamId?.trim().orEmpty()
        return _squadRecruitmentStatusById.value[clean] ?: "OPEN"
    }

    fun updateSquadRecruitmentStatus(teamId: String?, status: String?) {
        val clean = teamId?.trim().orEmpty()
        if (clean.isBlank()) return
        val normalized = when (status?.trim()?.uppercase()) {
            "CLOSED", "PAUSED" -> "CLOSED"
            "FULL" -> "FULL"
            else -> "OPEN"
        }
        _squadRecruitmentStatusById.value = _squadRecruitmentStatusById.value + (clean to normalized)
    }

    fun getSquadExtendedMeta(teamId: String?): SquadExtendedMeta {
        val clean = teamId?.trim().orEmpty()
        return _squadExtendedMetaById.value[clean] ?: SquadExtendedMeta(teamId = clean)
    }

    fun updateSquadExtendedMeta(meta: SquadExtendedMeta) {
        val clean = meta.teamId.trim()
        if (clean.isBlank()) return
        _squadExtendedMetaById.value = _squadExtendedMetaById.value + (clean to meta.copy(teamId = clean))
    }

    fun updateSquadExtendedMeta(
        teamId: String,
        description: String? = null,
        viceCaptainUserId: String? = null,
        viceCaptainCanReviewRequests: Boolean? = null,
        pendingLeaderUserId: String? = null,
        pendingLeaderIgn: String? = null
    ) {
        val clean = teamId.trim()
        if (clean.isBlank()) return
        val current = getSquadExtendedMeta(clean)
        val updated = current.copy(
            description = description ?: current.description,
            viceCaptainUserId = viceCaptainUserId ?: current.viceCaptainUserId,
            viceCaptainCanReviewRequests = viceCaptainCanReviewRequests ?: current.viceCaptainCanReviewRequests,
            pendingLeaderUserId = pendingLeaderUserId ?: current.pendingLeaderUserId,
            pendingLeaderIgn = pendingLeaderIgn ?: current.pendingLeaderIgn
        )
        _squadExtendedMetaById.value = _squadExtendedMetaById.value + (clean to updated)
    }

    fun registerLockedTournamentRoster(roster: LockedTournamentRoster) {
        val key = "${roster.tournamentId}_${roster.squadId}"
        _lockedTournamentRosters.value = _lockedTournamentRosters.value + (key to roster)
    }

    // --- ISSUE 3: Instagram-Style Persistent Seen Messages ---
    private const val PREFS_SEEN_MESSAGES = "revora_seen_messages_v1"
    private val _conversationLastReadEpoch = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Long>>(emptyMap())
    val conversationLastReadEpoch: kotlinx.coroutines.flow.StateFlow<Map<String, Long>> = _conversationLastReadEpoch

    private val _peerLastSeenEpoch = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Long>>(emptyMap())
    val peerLastSeenEpoch: kotlinx.coroutines.flow.StateFlow<Map<String, Long>> = _peerLastSeenEpoch

    fun initPersistentSeenState(context: android.content.Context) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_SEEN_MESSAGES, android.content.Context.MODE_PRIVATE)
            val loadedOwn = mutableMapOf<String, Long>()
            val loadedPeer = mutableMapOf<String, Long>()
            val loadedBios = mutableMapOf<String, String>()
            for ((k, v) in prefs.all) {
                if (k.startsWith("user_bio::")) {
                    val strVal = (v as? String)?.trim().orEmpty()
                    if (strVal.isNotEmpty()) {
                        loadedBios[k.removePrefix("user_bio::")] = strVal
                    }
                    continue
                }
                val ts = (v as? Number)?.toLong() ?: continue
                if (k.startsWith("own_read::")) {
                    loadedOwn[k.removePrefix("own_read::")] = ts
                } else if (k.startsWith("peer_seen::")) {
                    loadedPeer[k.removePrefix("peer_seen::")] = ts
                }
            }
            if (loadedOwn.isNotEmpty()) {
                _conversationLastReadEpoch.value = _conversationLastReadEpoch.value + loadedOwn
            }
            if (loadedPeer.isNotEmpty()) {
                _peerLastSeenEpoch.value = _peerLastSeenEpoch.value + loadedPeer
            }
            if (loadedBios.isNotEmpty()) {
                _userBios.value = _userBios.value + loadedBios
            }
        }
    }

    fun markConversationSeen(
        channelKey: String,
        timestampMs: Long = System.currentTimeMillis(),
        context: android.content.Context? = null
    ) {
        val cleanKey = channelKey.trim().lowercase()
        if (cleanKey.isBlank()) return
        val existing = _conversationLastReadEpoch.value[cleanKey] ?: 0L
        val nextTs = maxOf(existing, timestampMs)
        _conversationLastReadEpoch.value = _conversationLastReadEpoch.value + (cleanKey to nextTs)
        if (context != null) {
            runCatching {
                context.getSharedPreferences(PREFS_SEEN_MESSAGES, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putLong("own_read::$cleanKey", nextTs)
                    .apply()
            }
        }
    }

    fun recordPeerSeenReceipt(
        channelKey: String,
        seenAtEpochMs: Long,
        context: android.content.Context? = null
    ) {
        val cleanKey = channelKey.trim().lowercase()
        if (cleanKey.isBlank() || seenAtEpochMs <= 0L) return
        val existing = _peerLastSeenEpoch.value[cleanKey] ?: 0L
        val nextTs = maxOf(existing, seenAtEpochMs)
        _peerLastSeenEpoch.value = _peerLastSeenEpoch.value + (cleanKey to nextTs)
        if (context != null) {
            runCatching {
                context.getSharedPreferences(PREFS_SEEN_MESSAGES, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putLong("peer_seen::$cleanKey", nextTs)
                    .apply()
            }
        }
    }

    fun getConversationLastRead(channelKey: String): Long {
        return _conversationLastReadEpoch.value[channelKey.trim().lowercase()] ?: 0L
    }

    fun getPeerLastSeen(channelKey: String): Long {
        return _peerLastSeenEpoch.value[channelKey.trim().lowercase()] ?: 0L
    }

    fun clearConversationSeenForTesting() {
        _conversationLastReadEpoch.value = emptyMap()
        _peerLastSeenEpoch.value = emptyMap()
    }

    // --- ISSUE 8: Persistent Notification Settings (Top-Right Bell & Mute Preferences) ---
    data class NotificationPreferencesState(
        val masterPushEnabled: Boolean = true,
        val globalChatMuted: Boolean = false,
        val mutedSquadIds: Set<String> = emptySet(),
        val mutedDirectPeerIds: Set<String> = emptySet(),
        val tournamentNotificationsEnabled: Boolean = true,
        val systemAnnouncementsEnabled: Boolean = true
    ) {
        fun isChannelMuted(channelType: String, channelId: String = "", peerKey: String = ""): Boolean {
            if (!masterPushEnabled) return true
            return when (channelType.trim().uppercase()) {
                "GLOBAL" -> globalChatMuted
                "TEAM", "SQUAD" -> channelId.trim().lowercase() in mutedSquadIds.map { it.lowercase() }
                "DIRECT", "PERSONAL" -> {
                    val normChannel = channelId.trim().lowercase()
                    val normPeer = peerKey.trim().lowercase()
                    mutedDirectPeerIds.any {
                        val m = it.trim().lowercase()
                        m.isNotBlank() && (m == normChannel || m == normPeer || normChannel.contains(m))
                    }
                }
                "TOURNAMENT" -> !tournamentNotificationsEnabled
                "SYSTEM", "SYSTEM_ANNOUNCEMENT" -> !systemAnnouncementsEnabled
                else -> false
            }
        }
    }

    private const val PREFS_NOTIFICATION_SETTINGS = "revora_notification_settings_v1"
    private val _notificationPreferences = kotlinx.coroutines.flow.MutableStateFlow(NotificationPreferencesState())
    val notificationPreferences: kotlinx.coroutines.flow.StateFlow<NotificationPreferencesState> = _notificationPreferences

    fun initNotificationPreferences(context: android.content.Context) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NOTIFICATION_SETTINGS, android.content.Context.MODE_PRIVATE)
            val master = prefs.getBoolean("master_push_enabled", true)
            val globalMuted = prefs.getBoolean("global_chat_muted", false)
            val squads = prefs.getStringSet("muted_squad_ids", emptySet())?.toSet().orEmpty()
            val peers = prefs.getStringSet("muted_direct_peer_ids", emptySet())?.toSet().orEmpty()
            val tourEnabled = prefs.getBoolean("tournament_notifications_enabled", true)
            val sysEnabled = prefs.getBoolean("system_announcements_enabled", true)
            _notificationPreferences.value = NotificationPreferencesState(
                masterPushEnabled = master,
                globalChatMuted = globalMuted,
                mutedSquadIds = squads,
                mutedDirectPeerIds = peers,
                tournamentNotificationsEnabled = tourEnabled,
                systemAnnouncementsEnabled = sysEnabled
            )
        }
    }

    fun updateNotificationPreferences(
        updated: NotificationPreferencesState,
        context: android.content.Context? = null
    ) {
        _notificationPreferences.value = updated
        if (context != null) {
            runCatching {
                context.getSharedPreferences(PREFS_NOTIFICATION_SETTINGS, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("master_push_enabled", updated.masterPushEnabled)
                    .putBoolean("global_chat_muted", updated.globalChatMuted)
                    .putStringSet("muted_squad_ids", updated.mutedSquadIds)
                    .putStringSet("muted_direct_peer_ids", updated.mutedDirectPeerIds)
                    .putBoolean("tournament_notifications_enabled", updated.tournamentNotificationsEnabled)
                    .putBoolean("system_announcements_enabled", updated.systemAnnouncementsEnabled)
                    .apply()
            }
        }
    }

    fun toggleGlobalChatMute(muted: Boolean, context: android.content.Context? = null) {
        val current = _notificationPreferences.value
        updateNotificationPreferences(current.copy(globalChatMuted = muted), context)
    }

    fun toggleSquadChatMute(teamId: String, muted: Boolean, context: android.content.Context? = null) {
        val clean = teamId.trim()
        if (clean.isBlank()) return
        val current = _notificationPreferences.value
        val nextSet = if (muted) {
            current.mutedSquadIds + clean
        } else {
            current.mutedSquadIds.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
        }
        updateNotificationPreferences(current.copy(mutedSquadIds = nextSet), context)
    }

    fun toggleDirectPeerMute(peerOrChannelKey: String, muted: Boolean, context: android.content.Context? = null) {
        val clean = peerOrChannelKey.trim()
        if (clean.isBlank()) return
        val current = _notificationPreferences.value
        val nextSet = if (muted) {
            current.mutedDirectPeerIds + clean
        } else {
            current.mutedDirectPeerIds.filterNot { it.equals(clean, ignoreCase = true) }.toSet()
        }
        updateNotificationPreferences(current.copy(mutedDirectPeerIds = nextSet), context)
    }

    fun isSquadChatMuted(teamId: String?): Boolean {
        val clean = teamId?.trim().orEmpty()
        if (clean.isBlank()) return false
        return _notificationPreferences.value.mutedSquadIds.any { it.equals(clean, ignoreCase = true) }
    }

    fun isDirectPeerMuted(peerOrChannelKey: String?): Boolean {
        val clean = peerOrChannelKey?.trim().orEmpty()
        if (clean.isBlank()) return false
        return _notificationPreferences.value.isChannelMuted("DIRECT", channelId = clean, peerKey = clean)
    }

    // --- ISSUE 1 (v1.0 Fix): Permanent Deleted Message Registry ---
    // Guarantees that once a message is confirmed deleted on the server (or observed deleted via
    // realtime/sync), no stale cache, race condition, or out-of-order sync can ever restore its content.
    private const val PREFS_DELETED_MESSAGES = "revora_deleted_messages_v1"
    private val _permanentlyDeletedMessageIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val permanentlyDeletedMessageIds: kotlinx.coroutines.flow.StateFlow<Set<String>> = _permanentlyDeletedMessageIds

    private val _deletedByAdminMessageIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val deletedByAdminMessageIds: kotlinx.coroutines.flow.StateFlow<Set<String>> = _deletedByAdminMessageIds

    fun initDeletedMessagesState(context: android.content.Context) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_DELETED_MESSAGES, android.content.Context.MODE_PRIVATE)
            val allDeleted = prefs.getStringSet("deleted_message_ids", emptySet())?.toSet().orEmpty()
            val adminDeleted = prefs.getStringSet("admin_deleted_message_ids", emptySet())?.toSet().orEmpty()
            if (allDeleted.isNotEmpty()) {
                _permanentlyDeletedMessageIds.value = _permanentlyDeletedMessageIds.value + allDeleted
            }
            if (adminDeleted.isNotEmpty()) {
                _deletedByAdminMessageIds.value = _deletedByAdminMessageIds.value + adminDeleted
            }
        }
    }

    fun markMessagePermanentlyDeleted(
        messageId: String,
        byAdmin: Boolean = false,
        context: android.content.Context? = null
    ) {
        val cleanId = messageId.trim()
        if (cleanId.isBlank()) return
        val nextAll = _permanentlyDeletedMessageIds.value + cleanId
        _permanentlyDeletedMessageIds.value = nextAll
        val nextAdmin = if (byAdmin) _deletedByAdminMessageIds.value + cleanId else _deletedByAdminMessageIds.value
        if (byAdmin) {
            _deletedByAdminMessageIds.value = nextAdmin
        }
        if (context != null) {
            runCatching {
                context.getSharedPreferences(PREFS_DELETED_MESSAGES, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("deleted_message_ids", nextAll)
                    .putStringSet("admin_deleted_message_ids", nextAdmin)
                    .apply()
            }
        }
    }

    fun isMessagePermanentlyDeleted(messageId: String?): Boolean {
        val cleanId = messageId?.trim().orEmpty()
        if (cleanId.isBlank()) return false
        return cleanId in _permanentlyDeletedMessageIds.value
    }

    fun isMessageDeletedByAdmin(messageId: String?): Boolean {
        val cleanId = messageId?.trim().orEmpty()
        if (cleanId.isBlank()) return false
        return cleanId in _deletedByAdminMessageIds.value
    }

    fun getDeletedPlaceholderForMessage(messageId: String?, currentMessageText: String? = null): String {
        val text = currentMessageText?.trim().orEmpty()
        if (text.equals("This message was deleted by the admin.", ignoreCase = true)) {
            return "This message was deleted by the admin."
        }
        if (isMessageDeletedByAdmin(messageId)) {
            return "This message was deleted by the admin."
        }
        return "This message was deleted by the user."
    }

    fun clearDeletedMessagesForTesting() {
        _permanentlyDeletedMessageIds.value = emptySet()
        _deletedByAdminMessageIds.value = emptySet()
    }

    // --- ISSUE 3 & 4 (v1.0 Fix): Instagram-Style User Blocking & Relationship State ---
    enum class FriendRelationshipStatus {
        NONE,
        REQUEST_SENT,
        REQUEST_RECEIVED,
        FRIENDS,
        BLOCKED_BY_ME,
        BLOCKED_BY_PEER
    }

    private const val PREFS_BLOCKED_USERS = "revora_blocked_users_v1"
    private val _blockedUserKeys = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val blockedUserKeys: kotlinx.coroutines.flow.StateFlow<Set<String>> = _blockedUserKeys
    val blockedUsersByMe: kotlinx.coroutines.flow.StateFlow<Set<String>> = _blockedUserKeys

    private val _blockedByPeerKeys = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val blockedByPeerKeys: kotlinx.coroutines.flow.StateFlow<Set<String>> = _blockedByPeerKeys
    val usersWhoBlockedMe: kotlinx.coroutines.flow.StateFlow<Set<String>> = _blockedByPeerKeys

    fun initBlockedUsersState(context: android.content.Context) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_BLOCKED_USERS, android.content.Context.MODE_PRIVATE)
            val blockedByMe = prefs.getStringSet("blocked_by_me_keys", emptySet())?.toSet().orEmpty()
            val blockedByPeer = prefs.getStringSet("blocked_by_peer_keys", emptySet())?.toSet().orEmpty()
            _blockedUserKeys.value = blockedByMe
            _blockedByPeerKeys.value = blockedByPeer
        }
    }

    fun blockUserLocal(
        targetUserId: String?,
        targetIgn: String? = null,
        context: android.content.Context? = null
    ) {
        val keysToAdd = buildSet {
            targetUserId?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { add(it) }
            targetIgn?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (keysToAdd.isEmpty()) return
        val nextSet = _blockedUserKeys.value + keysToAdd
        _blockedUserKeys.value = nextSet
        if (context != null) {
            runCatching {
                context.getSharedPreferences(PREFS_BLOCKED_USERS, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("blocked_by_me_keys", nextSet)
                    .apply()
            }
        }
    }

    fun unblockUserLocal(
        targetUserId: String?,
        targetIgn: String? = null,
        context: android.content.Context? = null
    ) {
        val keysToRemove = buildSet {
            targetUserId?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { add(it) }
            targetIgn?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (keysToRemove.isEmpty()) return
        val nextSet = _blockedUserKeys.value.filterNot { it.lowercase() in keysToRemove }.toSet()
        _blockedUserKeys.value = nextSet
        if (context != null) {
            runCatching {
                context.getSharedPreferences(PREFS_BLOCKED_USERS, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("blocked_by_me_keys", nextSet)
                    .apply()
            }
        }
    }

    fun syncBlockedUsersFromRequests(
        currentUserId: String?,
        currentIgn: String?,
        requests: List<com.example.data.remote.dto.FriendRequestDto>,
        context: android.content.Context? = null
    ) {
        val meId = currentUserId?.trim()?.lowercase().orEmpty()
        val meIgn = currentIgn?.trim()?.lowercase().orEmpty()
        if (meId.isBlank() && meIgn.isBlank()) return

        val serverBlockedByMe = mutableSetOf<String>()
        val serverBlockedByPeer = mutableSetOf<String>()

        for (req in requests) {
            if (!req.status.equals("BLOCKED", ignoreCase = true)) continue
            val fromId = req.effectiveSenderId.trim().lowercase()
            val fromIgn = req.senderIgn?.trim()?.lowercase().orEmpty()
            val toId = req.effectiveRecipientId.trim().lowercase()
            val toIgn = req.recipientIgn?.trim()?.lowercase().orEmpty()

            val senderIsMe = (meId.isNotBlank() && fromId == meId) || (meIgn.isNotBlank() && fromIgn == meIgn)
            val receiverIsMe = (meId.isNotBlank() && toId == meId) || (meIgn.isNotBlank() && toIgn == meIgn)

            if (senderIsMe && !receiverIsMe) {
                if (toId.isNotBlank()) serverBlockedByMe.add(toId)
                if (toIgn.isNotBlank()) serverBlockedByMe.add(toIgn)
            } else if (receiverIsMe && !senderIsMe) {
                if (fromId.isNotBlank()) serverBlockedByPeer.add(fromId)
                if (fromIgn.isNotBlank()) serverBlockedByPeer.add(fromIgn)
            }
        }

        // Merge with existing local blocks when server returned blocked rows, or update peer blocks
        val nextByMe = (_blockedUserKeys.value + serverBlockedByMe)
        _blockedUserKeys.value = nextByMe
        _blockedByPeerKeys.value = serverBlockedByPeer
        if (context != null) {
            runCatching {
                context.getSharedPreferences(PREFS_BLOCKED_USERS, android.content.Context.MODE_PRIVATE)
                    .edit()
                    .putStringSet("blocked_by_me_keys", nextByMe)
                    .putStringSet("blocked_by_peer_keys", serverBlockedByPeer)
                    .apply()
            }
        }
    }

    fun isBlockedByMe(userId: String?, ign: String? = null): Boolean {
        val cleanId = userId?.trim()?.lowercase().orEmpty()
        val cleanIgn = ign?.trim()?.lowercase().orEmpty()
        val current = _blockedUserKeys.value
        if (cleanId.isNotBlank() && current.any { it.equals(cleanId, ignoreCase = true) }) return true
        if (cleanIgn.isNotBlank() && current.any { it.equals(cleanIgn, ignoreCase = true) }) return true
        return false
    }

    fun isBlockedByPeer(userId: String?, ign: String? = null): Boolean {
        val cleanId = userId?.trim()?.lowercase().orEmpty()
        val cleanIgn = ign?.trim()?.lowercase().orEmpty()
        val current = _blockedByPeerKeys.value
        if (cleanId.isNotBlank() && current.any { it.equals(cleanId, ignoreCase = true) }) return true
        if (cleanIgn.isNotBlank() && current.any { it.equals(cleanIgn, ignoreCase = true) }) return true
        return false
    }

    fun isEitherBlocked(userId: String?, ign: String? = null): Boolean {
        return isBlockedByMe(userId, ign) || isBlockedByPeer(userId, ign)
    }

    fun markUserBlockedByMe(
        targetUserId: String?,
        targetIgn: String? = null,
        context: android.content.Context? = null
    ) = blockUserLocal(targetUserId, targetIgn, context)

    fun markUserUnblockedByMe(
        targetUserId: String?,
        targetIgn: String? = null,
        context: android.content.Context? = null
    ) = unblockUserLocal(targetUserId, targetIgn, context)

    fun isUserBlockedByMe(userId: String?, ign: String? = null): Boolean = isBlockedByMe(userId, ign)

    fun isUserBlockedEitherWay(userId: String?, ign: String? = null): Boolean = isEitherBlocked(userId, ign)

    fun clearBlockedUsersForTesting() {
        _blockedUserKeys.value = emptySet()
        _blockedByPeerKeys.value = emptySet()
    }

    /**
     * Deterministically resolves the relationship state between the current user and a target player:
     * - BLOCKED_BY_ME: Current user blocked target -> show "Unblock User", no Friend Request button
     * - BLOCKED_BY_PEER: Target blocked current user -> do not allow Friend Request or Direct Message
     * - FRIENDS: Accepted friendship -> show "Friends" badge, NO Friend Request button
     * - REQUEST_SENT: Pending request sent by current user -> show "Request Sent" (can cancel)
     * - REQUEST_RECEIVED: Pending request received from target -> show "Accept Request"
     * - NONE: No relationship or cancelled/declined -> show "Add Friend"
     */
    fun resolveFriendRelationship(
        currentUserId: String?,
        currentIgn: String? = null,
        targetUserId: String?,
        targetIgn: String?,
        friendRequests: List<com.example.data.remote.dto.FriendRequestDto> = emptyList(),
        isAlreadyFriendFlag: Boolean = false,
        currentUserIgn: String? = null
    ): FriendRelationshipStatus {
        val meId = currentUserId?.trim()?.lowercase().orEmpty()
        val meIgn = (currentIgn ?: currentUserIgn)?.trim()?.lowercase().orEmpty()
        val peerId = targetUserId?.trim()?.lowercase().orEmpty()
        val peerIgn = targetIgn?.trim()?.lowercase().orEmpty()

        if (isBlockedByMe(peerId, peerIgn)) {
            return FriendRelationshipStatus.BLOCKED_BY_ME
        }
        if (isBlockedByPeer(peerId, peerIgn)) {
            return FriendRelationshipStatus.BLOCKED_BY_PEER
        }

        fun matchesMe(id: String?, ign: String?): Boolean {
            val cId = id?.trim()?.lowercase().orEmpty()
            val cIgn = ign?.trim()?.lowercase().orEmpty()
            return (meId.isNotBlank() && (cId == meId || cIgn == meId)) ||
                (meIgn.isNotBlank() && (cIgn == meIgn || cId == meIgn))
        }

        fun matchesPeer(id: String?, ign: String?): Boolean {
            val cId = id?.trim()?.lowercase().orEmpty()
            val cIgn = ign?.trim()?.lowercase().orEmpty()
            return (peerId.isNotBlank() && (cId == peerId || cIgn == peerId)) ||
                (peerIgn.isNotBlank() && (cIgn == peerIgn || cId == peerIgn))
        }

        val matchingRows = friendRequests.filter { req ->
            (matchesMe(req.effectiveSenderId, req.senderIgn) && matchesPeer(req.effectiveRecipientId, req.recipientIgn)) ||
                (matchesPeer(req.effectiveSenderId, req.senderIgn) && matchesMe(req.effectiveRecipientId, req.recipientIgn))
        }

        // 1. Check BLOCKED in friendRequests
        val blockedRow = matchingRows.firstOrNull { it.status.equals("BLOCKED", ignoreCase = true) }
        if (blockedRow != null) {
            return if (matchesMe(blockedRow.effectiveSenderId, blockedRow.senderIgn)) {
                FriendRelationshipStatus.BLOCKED_BY_ME
            } else {
                FriendRelationshipStatus.BLOCKED_BY_PEER
            }
        }

        // 2. Check ACCEPTED in friendRequests or explicit friend flag
        if (isAlreadyFriendFlag || matchingRows.any { it.status.equals("ACCEPTED", ignoreCase = true) }) {
            return FriendRelationshipStatus.FRIENDS
        }

        // 3. Check PENDING in friendRequests
        val pendingReceived = matchingRows.firstOrNull {
            it.status.equals("PENDING", ignoreCase = true) &&
                matchesPeer(it.effectiveSenderId, it.senderIgn) &&
                matchesMe(it.effectiveRecipientId, it.recipientIgn)
        }
        if (pendingReceived != null) {
            return FriendRelationshipStatus.REQUEST_RECEIVED
        }

        val pendingSent = matchingRows.firstOrNull {
            it.status.equals("PENDING", ignoreCase = true) &&
                matchesMe(it.effectiveSenderId, it.senderIgn) &&
                matchesPeer(it.effectiveRecipientId, it.recipientIgn)
        }
        if (pendingSent != null) {
            return FriendRelationshipStatus.REQUEST_SENT
        }

        // 4. Otherwise (including DECLINED / CANCELLED / no row): NONE -> allow Add Friend
        return FriendRelationshipStatus.NONE
    }

    /**
     * Validates Supabase configuration at startup and logs which variable is missing
     * without ever logging the actual URL or key values.
     */
    fun validateConfiguration(): String? {
        val missing = getMissingConfigVariables()
        return if (missing.isEmpty()) {
            Log.i(
                "SupabaseConfig",
                "Startup validation passed: SUPABASE_URL=configured, SUPABASE_ANON_KEY=configured (buildType=${BuildConfig.BUILD_TYPE})"
            )
            null
        } else {
            val missingJoined = missing.joinToString(", ")
            val diagnostic = "Supabase backend credentials are not configured. Missing or invalid variable(s): $missingJoined. Please check $missingJoined in project secrets."
            Log.e(
                "SupabaseConfig",
                "Startup validation failed (buildType=${BuildConfig.BUILD_TYPE}): missing variable(s) [$missingJoined]"
            )
            diagnostic
        }
    }
}


