package com.example.data.remote.dto

import com.example.util.DateTimeUtils
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

enum class ModerationActionType(
    val wireValue: String,
    val label: String
) {
    BAN_TEMPORARY("BAN_TEMPORARY", "Temporary Ban"),
    BAN_PERMANENT("BAN_PERMANENT", "Permanent Ban"),
    UNBAN("UNBAN", "Unban User");

    companion object {
        fun fromRaw(raw: String?): ModerationActionType {
            val norm = raw?.trim()?.uppercase().orEmpty()
            return when {
                "UNBAN" in norm || "LIFT" in norm || "RESTORE" in norm || norm == "ACTIVE" -> UNBAN
                "PERM" in norm || "PERMANENT" in norm -> BAN_PERMANENT
                "TEMP" in norm || "SUSPEND" in norm -> BAN_TEMPORARY
                else -> BAN_TEMPORARY
            }
        }
    }
}

@Serializable
data class ModerationStatusDto(
    @SerialName("user_id") val userId: String = "",
    @SerialName("is_banned") val isBanned: Boolean = false,
    @SerialName("is_restricted") val isRestricted: Boolean = false,
    @SerialName("status") val status: String = "ACTIVE", // ACTIVE, BANNED, SUSPENDED, TEMPORARY_BAN, PERMANENT_BAN, UNBANNED
    @SerialName("action_type") val actionType: String = "", // BAN_TEMPORARY, BAN_PERMANENT, UNBAN
    @SerialName("ban_type") val banType: String = "", // TEMPORARY, PERMANENT, NONE
    @SerialName("reason") val reason: String = "",
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("duration_hours") val durationHours: Int? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("acted_by") val actedBy: String? = null,
    @SerialName("acted_by_name") val actedByName: String? = null
) {
    val expiresAtMillis: Long?
        get() = expiresAt?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            val parsed = DateTimeUtils.parseIsoUTC(raw)
            if (parsed > 0L) parsed else null
        }

    val isPermanentBan: Boolean
        get() {
            val combined = "$status $actionType $banType".uppercase()
            if ("UNBAN" in combined || status.equals("ACTIVE", ignoreCase = true) || status.equals("CLEAN", ignoreCase = true)) {
                return false
            }
            if ("PERM" in combined) return true
            return (isBanned || isRestricted) && expiresAtMillis == null && "TEMP" !in combined
        }

    val isTemporaryBan: Boolean
        get() {
            if (isPermanentBan) return false
            val combined = "$status $actionType $banType".uppercase()
            if ("UNBAN" in combined || status.equals("ACTIVE", ignoreCase = true) || status.equals("CLEAN", ignoreCase = true)) {
                return false
            }
            return "TEMP" in combined || "SUSPEND" in combined || ((isBanned || isRestricted) && expiresAtMillis != null)
        }

    fun isCurrentlyRestricted(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val normStatus = status.trim().uppercase()
        if (normStatus == "ACTIVE" || normStatus == "CLEAN" || normStatus == "UNBANNED" || normStatus == "NONE") {
            return false
        }
        val flagged = isBanned || isRestricted ||
            "BAN" in normStatus || "SUSPEND" in normStatus || "RESTRICT" in normStatus ||
            "BAN" in actionType.uppercase()
        if (!flagged) return false

        val expMs = expiresAtMillis
        if (!isPermanentBan && expMs != null && expMs <= nowMillis) {
            return false
        }
        return true
    }

    fun remainingMillis(nowMillis: Long = System.currentTimeMillis()): Long? {
        if (!isCurrentlyRestricted(nowMillis) || isPermanentBan) return null
        val expMs = expiresAtMillis ?: return null
        return (expMs - nowMillis).coerceAtLeast(0L)
    }

    companion object {
        fun active(userId: String = ""): ModerationStatusDto = ModerationStatusDto(
            userId = userId,
            isBanned = false,
            isRestricted = false,
            status = "ACTIVE",
            actionType = "",
            banType = "NONE"
        )
    }
}

@Serializable
data class ModerationActionRecordDto(
    @SerialName("id") val id: String = "",
    @SerialName("target_user_id") val targetUserId: String = "",
    @SerialName("action_type") val actionType: String = "",
    @SerialName("reason") val reason: String = "",
    @SerialName("duration_hours") val durationHours: Int? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("is_active") val isActive: Boolean = false,
    @SerialName("revoked_at") val revokedAt: String? = null,
    @SerialName("created_by") val createdBy: String? = null,
    @SerialName("actor_name") val actorName: String? = null,
    @SerialName("created_at") val createdAt: String = ""
) {
    val parsedActionType: ModerationActionType
        get() = ModerationActionType.fromRaw(actionType)
}

object ModerationJsonParser {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private fun JsonObject.str(vararg keys: String): String {
        for (k in keys) {
            val v = this[k]?.let { el ->
                (el as? JsonPrimitive)?.contentOrNull
            }?.trim()
            if (!v.isNullOrBlank() && !v.equals("null", ignoreCase = true)) {
                return v
            }
        }
        return ""
    }

    private fun JsonObject.bool(vararg keys: String): Boolean? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.booleanOrNull?.let { return it }
            p.contentOrNull?.trim()?.lowercase()?.let { txt ->
                if (txt == "true" || txt == "t" || txt == "1") return true
                if (txt == "false" || txt == "f" || txt == "0") return false
            }
        }
        return null
    }

    private fun JsonObject.int(vararg keys: String): Int? {
        for (k in keys) {
            val p = this[k] as? JsonPrimitive ?: continue
            p.intOrNull?.let { return it }
            p.contentOrNull?.trim()?.toIntOrNull()?.let { return it }
        }
        return null
    }

    private fun unwrapObject(element: JsonElement?): JsonObject? {
        return when (element) {
            is JsonObject -> {
                (element["active_action"] as? JsonObject)
                    ?: (element["moderation_status"] as? JsonObject)
                    ?: (element["data"] as? JsonObject)
                    ?: element
            }
            is JsonArray -> element.firstOrNull()?.let { unwrapObject(it) }
            else -> null
        }
    }

    fun parseStatus(rawBody: String, fallbackUserId: String = ""): ModerationStatusDto {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "{}" || trimmed == "[]") {
            return ModerationStatusDto.active(fallbackUserId)
        }
        val rootEl = runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
            ?: return ModerationStatusDto.active(fallbackUserId)
        val topObj = rootEl as? JsonObject
        val obj = unwrapObject(rootEl) ?: return ModerationStatusDto.active(fallbackUserId)

        val userId = obj.str("user_id", "target_user_id", "id")
            .ifBlank { topObj?.str("user_id", "target_user_id").orEmpty() }
            .ifBlank { fallbackUserId }
        val actionType = obj.str("action_type", "action", "ban_type", "moderation_action")
        val banType = obj.str("ban_type", "restriction_type", "scope")
        val expiresAt = obj.str("expires_at", "banned_until", "suspended_until", "ends_at").ifBlank { null }
        val reason = obj.str("reason", "ban_reason", "moderation_reason", "message")
            .ifBlank { topObj?.str("reason", "ban_reason").orEmpty() }
        val createdAt = obj.str("created_at", "acted_at", "banned_at").ifBlank { null }
        val updatedAt = obj.str("updated_at").ifBlank { null }
        val actedBy = obj.str("created_by", "acted_by", "admin_id", "moderator_id").ifBlank { null }
        val actedByName = obj.str("actor_name", "acted_by_name", "admin_name", "moderator_name").ifBlank { null }
        val durationHours = obj.int("duration_hours", "hours")
            ?: topObj?.int("duration_hours", "hours")

        val explicitRestricted = obj.bool("is_restricted", "restricted", "is_banned", "banned", "active")
            ?: topObj?.bool("is_restricted", "restricted", "is_banned", "banned")
        val rawStatus = obj.str("status", "account_status", "moderation_status")
            .ifBlank { topObj?.str("status", "account_status").orEmpty() }

        val resolvedStatus = when {
            rawStatus.isNotBlank() && !rawStatus.equals("ok", ignoreCase = true) && !rawStatus.equals("success", ignoreCase = true) ->
                rawStatus.uppercase()
            explicitRestricted == false -> "ACTIVE"
            actionType.uppercase().contains("UNBAN") -> "ACTIVE"
            actionType.uppercase().contains("PERM") || banType.uppercase().contains("PERM") -> "PERMANENT_BAN"
            actionType.uppercase().contains("TEMP") || banType.uppercase().contains("TEMP") || !expiresAt.isNullOrBlank() -> "TEMPORARY_BAN"
            explicitRestricted == true -> "BANNED"
            else -> "ACTIVE"
        }

        val isBannedFlag = explicitRestricted ?: (
            resolvedStatus != "ACTIVE" &&
                resolvedStatus != "CLEAN" &&
                resolvedStatus != "UNBANNED" &&
                resolvedStatus != "NONE"
            )

        return ModerationStatusDto(
            userId = userId,
            isBanned = isBannedFlag,
            isRestricted = isBannedFlag,
            status = resolvedStatus,
            actionType = actionType,
            banType = banType,
            reason = reason,
            expiresAt = expiresAt,
            durationHours = durationHours,
            createdAt = createdAt,
            updatedAt = updatedAt,
            actedBy = actedBy,
            actedByName = actedByName
        )
    }

    fun parseActions(rawBody: String, fallbackTargetUserId: String = ""): List<ModerationActionRecordDto> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty() || trimmed == "null" || trimmed == "[]") return emptyList()
        val rootEl = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyList()
        val arr = when (rootEl) {
            is JsonArray -> rootEl
            is JsonObject -> {
                (rootEl["actions"] as? JsonArray)
                    ?: (rootEl["history"] as? JsonArray)
                    ?: (rootEl["items"] as? JsonArray)
                    ?: (rootEl["data"] as? JsonArray)
                    ?: JsonArray(emptyList())
            }
            else -> JsonArray(emptyList())
        }
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val actionType = obj.str("action_type", "action", "ban_type", "status")
            val id = obj.str("id", "action_id")
                .ifBlank { "${obj.str("created_at")}_$actionType" }
            val expiresAt = obj.str("expires_at", "banned_until", "suspended_until").ifBlank { null }
            val revokedAt = obj.str("revoked_at", "lifted_at", "unbanned_at").ifBlank { null }
            val explicitActive = obj.bool("is_active", "active")
            val expMs = expiresAt?.let { DateTimeUtils.parseIsoUTC(it) }?.takeIf { it > 0L }
            val computedActive = explicitActive ?: (
                revokedAt.isNullOrBlank() &&
                    !actionType.uppercase().contains("UNBAN") &&
                    (expMs == null || expMs > System.currentTimeMillis())
                )
            ModerationActionRecordDto(
                id = id,
                targetUserId = obj.str("target_user_id", "user_id").ifBlank { fallbackTargetUserId },
                actionType = actionType.ifBlank { "BAN_TEMPORARY" },
                reason = obj.str("reason", "ban_reason", "notes"),
                durationHours = obj.int("duration_hours", "hours"),
                expiresAt = expiresAt,
                isActive = computedActive,
                revokedAt = revokedAt,
                createdBy = obj.str("created_by", "acted_by", "admin_id", "moderator_id").ifBlank { null },
                actorName = obj.str("actor_name", "acted_by_name", "admin_name", "actor_ign", "actor_email").ifBlank { null },
                createdAt = obj.str("created_at", "acted_at")
            )
        }
    }
}
