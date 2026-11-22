package com.example.data.remote.storage

import com.example.data.remote.RevoraErrorHandler
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.supabase.SupabaseDataSource
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Categorizes Revora media assets into Public CDN delivery vs Private signed-access delivery.
 *
 * Prepared for hybrid AWS S3 + CloudFront (public assets via CloudFront, private assets via
 * short-lived signed S3 URLs) while preserving full backward compatibility with existing
 * Supabase Storage URLs.
 */
enum class RevoraMediaCategory(
    val folder: String,
    val isPublicDelivery: Boolean,
    val maxBytes: Int = 5 * 1024 * 1024
) {
    AVATAR(folder = "avatars", isPublicDelivery = true),
    TEAM_LOGO(folder = "team-logos", isPublicDelivery = true),
    TOURNAMENT_BANNER(folder = "tournament-banners", isPublicDelivery = true),
    CHAMPIONSHIP_BANNER(folder = "championship-banners", isPublicDelivery = true),
    HOME_BANNER(folder = "home_banners", isPublicDelivery = true),
    MATCH_MODE_IMAGE(folder = "match_modes", isPublicDelivery = true),
    SQUAD_CARD_IMAGE(folder = "squad_cards", isPublicDelivery = true),
    ADMIN_QR(folder = "admin_qr", isPublicDelivery = true),
    CHAT_IMAGE(folder = "chat", isPublicDelivery = false, maxBytes = 4 * 1024 * 1024),
    DEPOSIT_SCREENSHOT(folder = "deposit_screenshots", isPublicDelivery = false),
    DISPUTE_SCREENSHOT(folder = "dispute_screenshots", isPublicDelivery = false);

    val isPrivate: Boolean
        get() = !isPublicDelivery

    companion object {
        fun fromFolder(rawFolder: String): RevoraMediaCategory {
            val clean = rawFolder.trim().trim('/').lowercase()
            return when (clean) {
                "avatars", "avatar", "profile_pictures" -> AVATAR
                "team-logos", "team_logos" -> TEAM_LOGO
                "tournament-banners", "tournament_banners" -> TOURNAMENT_BANNER
                "championship-banners", "championship_banners" -> CHAMPIONSHIP_BANNER
                "home_banners", "home-banners" -> HOME_BANNER
                "match_modes", "match-modes" -> MATCH_MODE_IMAGE
                "squad_cards", "squad-cards" -> SQUAD_CARD_IMAGE
                "admin_qr", "admin-qr" -> ADMIN_QR
                "chat_images", "chat-images", "chat" -> CHAT_IMAGE
                "deposit_screenshots", "deposit-screenshots" -> DEPOSIT_SCREENSHOT
                "dispute_screenshots", "dispute-screenshots" -> DISPUTE_SCREENSHOT
                else -> TOURNAMENT_BANNER
            }
        }

        fun fromLegacyFolder(rawFolder: String): RevoraMediaCategory = fromFolder(rawFolder)
    }
}

/**
 * Response contract returned by the deployed Supabase Edge Function (`/functions/v1/revora-media`,
 * JWT verification enabled) for E2E Object Storage (`revora-production-media`, `Delhi-NCR`,
 * `https://objectstore.e2enetworks.net`).
 *
 * Deployed `revora-media` response fields:
 * - `upload_url`
 * - `download_url`
 * - `object_key`
 * - `expires_in_seconds`
 * - `required_upload_content_type`
 *
 * Notice: No E2E access keys, secret keys, or Supabase service-role credentials ever exist on the client.
 */
@Serializable
data class PresignedUploadTicket(
    @SerialName("upload_url")
    val uploadUrl: String = "",
    @SerialName("download_url")
    val downloadUrl: String = "",
    @SerialName("object_key")
    val objectKey: String = "",
    @SerialName("expires_in_seconds")
    val expiresInSeconds: Int = 0,
    @SerialName("required_upload_content_type")
    val requiredUploadContentType: String = "image/jpeg",
    @SerialName("public_url")
    val publicUrl: String = "",
    @SerialName("signed_url")
    val signedUrl: String = "",
    @SerialName("storage_key")
    val storageKey: String = "",
    @SerialName("provider")
    val provider: String = "E2E_OBJECT_STORAGE",
    @SerialName("content_type")
    val contentType: String = "image/jpeg",
    @SerialName("headers")
    val headers: Map<String, String> = emptyMap(),
    val isPrivate: Boolean = false
) {
    val resolvedDownloadUrl: String
        get() = downloadUrl.ifBlank { publicUrl.ifBlank { signedUrl } }

    val resolvedObjectKey: String
        get() = objectKey.ifBlank { storageKey }

    val resolvedUploadContentType: String
        get() = requiredUploadContentType.ifBlank { contentType.ifBlank { "image/jpeg" } }
}

/**
 * Clean storage abstraction layer for Revora media uploads and URL resolution.
 *
 * Supports:
 * 1. Existing Supabase Storage public (`arenax-assets`) and private (`deposit-screenshots`, `file`) URLs.
 * 2. E2E Object Storage (`revora-production-media`, `https://objectstore.e2enetworks.net`) presigned
 *    upload/download URLs issued by `/functions/v1/revora-media`.
 */
interface RevoraStorageProvider {
    fun validateImagePayload(
        imageBytes: ByteArray,
        fileName: String,
        category: RevoraMediaCategory
    ): Result<String>

    fun resolveDisplayUrl(rawUrlOrStorageKey: String, isPrivateAsset: Boolean = false): String

    suspend fun uploadMedia(
        category: RevoraMediaCategory,
        fileName: String,
        imageBytes: ByteArray,
        userId: String = "authenticated"
    ): Result<String>

    suspend fun uploadChatMedia(
        userId: String,
        channelType: String,
        channelId: String,
        fileName: String,
        imageBytes: ByteArray
    ): Result<String> {
        val safeFileName = HybridRevoraStorageProvider.sanitizeFileName(fileName)
        val storagePath = SupabaseConfig.buildChatMediaStoragePath(
            userId = userId.ifBlank { "authenticated" },
            channelType = channelType,
            channelId = channelId,
            fileName = safeFileName
        )
        return uploadMedia(
            category = RevoraMediaCategory.CHAT_IMAGE,
            fileName = storagePath,
            imageBytes = imageBytes,
            userId = userId
        )
    }
}

/**
 * Production implementation of [RevoraStorageProvider] that validates image payloads,
 * supports backend-issued presigned upload tickets from `/functions/v1/revora-media`,
 * and preserves full compatibility with existing Supabase Storage buckets (`arenax-assets`,
 * `deposit-screenshots`, and private chat media bucket `file`).
 */
class HybridRevoraStorageProvider(
    private val presignedTicketProvider: (suspend (RevoraMediaCategory, String, String, Int) -> Result<PresignedUploadTicket>)? = null,
    private val presignedPutUploader: (suspend (PresignedUploadTicket, ByteArray, String) -> Result<String>)? = null,
    private val supabasePublicUploader: suspend (bucket: String, storagePath: String, bytes: ByteArray) -> Result<String>,
    private val supabasePrivateUploader: suspend (userId: String, fileName: String, bytes: ByteArray) -> Result<String>,
    private val usePresignedForProductionUploads: Boolean = presignedTicketProvider != null,
    private val supabaseChatMediaUploader: (suspend (storagePath: String, bytes: ByteArray) -> Result<String>)? = null
) : RevoraStorageProvider {

    constructor(
        remote: SupabaseDataSource,
        customPresignedUploader: (suspend (PresignedUploadTicket, ByteArray, String) -> Result<String>)? = null,
        enablePresignedProductionUploads: Boolean = false
    ) : this(
        presignedTicketProvider = { category, fileName, contentType, size ->
            remote.requestPresignedUploadTicket(category, fileName, contentType, size)
        },
        presignedPutUploader = customPresignedUploader ?: { ticket, bytes, contentType ->
            remote.uploadBytesToPresignedUrl(ticket, bytes, contentType)
        },
        supabasePublicUploader = { bucket, storagePath, bytes ->
            remote.uploadImageToStorage(bucket, storagePath, bytes)
        },
        supabasePrivateUploader = { userId, fileName, bytes ->
            remote.uploadPrivateDepositScreenshot(userId, fileName, bytes)
        },
        usePresignedForProductionUploads = enablePresignedProductionUploads || customPresignedUploader != null,
        supabaseChatMediaUploader = { storagePath, bytes ->
            remote.uploadPrivateChatImage(storagePath, bytes)
        }
    )

    override fun validateImagePayload(
        imageBytes: ByteArray,
        fileName: String,
        category: RevoraMediaCategory
    ): Result<String> {
        if (imageBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException(RevoraErrorHandler.MSG_UPLOAD_FAILURE))
        }
        if (imageBytes.size > category.maxBytes) {
            return Result.failure(
                IllegalArgumentException(RevoraErrorHandler.MSG_UPLOAD_FAILURE)
            )
        }
        val detectedMime = detectImageMimeType(imageBytes, fileName)
            ?: return Result.failure(IllegalArgumentException(RevoraErrorHandler.MSG_UPLOAD_FAILURE))
        return Result.success(detectedMime)
    }

    override fun resolveDisplayUrl(rawUrlOrStorageKey: String, isPrivateAsset: Boolean): String {
        val trimmed = rawUrlOrStorageKey.trim()
        if (trimmed.isBlank()) return ""
        SupabaseConfig.parsePrivateStorageReference(trimmed)?.let { ref ->
            return SupabaseConfig.buildAuthenticatedStorageUrl(ref.bucket, ref.path)
        }
        if (SupabaseConfig.isE2EObjectStorageUrl(trimmed)) {
            return trimmed.replace(" ", "%20")
        }
        if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return SupabaseConfig.normalizeStoragePublicUrl(trimmed)
        }
        return if (isPrivateAsset) {
            trimmed
        } else {
            SupabaseConfig.normalizeStoragePublicUrl(trimmed)
        }
    }

    override suspend fun uploadChatMedia(
        userId: String,
        channelType: String,
        channelId: String,
        fileName: String,
        imageBytes: ByteArray
    ): Result<String> {
        val safeFileName = sanitizeFileName(fileName)
        val mimeRes = validateImagePayload(imageBytes, safeFileName, RevoraMediaCategory.CHAT_IMAGE)
        if (mimeRes.isFailure) {
            return Result.failure(mimeRes.exceptionOrNull() ?: Exception(RevoraErrorHandler.MSG_UPLOAD_FAILURE))
        }
        val storagePath = SupabaseConfig.buildChatMediaStoragePath(
            userId = userId.ifBlank { "authenticated" },
            channelType = channelType,
            channelId = channelId,
            fileName = safeFileName
        )
        val chatUploader = supabaseChatMediaUploader
        if (chatUploader != null) {
            return chatUploader(storagePath, imageBytes)
        }
        return uploadMedia(
            category = RevoraMediaCategory.CHAT_IMAGE,
            fileName = storagePath,
            imageBytes = imageBytes,
            userId = userId
        )
    }

    override suspend fun uploadMedia(
        category: RevoraMediaCategory,
        fileName: String,
        imageBytes: ByteArray,
        userId: String
    ): Result<String> {
        val mimeRes = validateImagePayload(imageBytes, fileName, category)
        if (mimeRes.isFailure) {
            return Result.failure(mimeRes.exceptionOrNull() ?: Exception(RevoraErrorHandler.MSG_UPLOAD_FAILURE))
        }
        val contentType = mimeRes.getOrThrow()
        val safeFileName = sanitizeFileName(fileName.substringAfterLast('/'))

        // 1. When presigned production uploads are enabled (or in unit tests injecting a ticket provider),
        //    request a presigned ticket and upload with the required Content-Type header.
        val ticketFn = presignedTicketProvider
        val putFn = presignedPutUploader
        if (usePresignedForProductionUploads && ticketFn != null && putFn != null) {
            val ticketRes = runCatching {
                ticketFn(category, safeFileName, contentType, imageBytes.size)
            }.getOrNull()
            if (ticketRes != null && ticketRes.isSuccess) {
                val ticket = ticketRes.getOrThrow()
                if (ticket.uploadUrl.startsWith("https://", ignoreCase = true)) {
                    val effectiveUploadMime = ticket.resolvedUploadContentType.ifBlank { contentType }
                    val putRes = runCatching {
                        putFn(ticket, imageBytes, effectiveUploadMime)
                    }.getOrNull()
                    if (putRes != null && putRes.isSuccess) {
                        val finalUrl = putRes.getOrThrow().ifBlank {
                            if (category.isPublicDelivery) {
                                ticket.resolvedDownloadUrl.ifBlank { ticket.resolvedObjectKey }
                            } else {
                                ticket.signedUrl.ifBlank { ticket.resolvedDownloadUrl.ifBlank { ticket.resolvedObjectKey } }
                            }
                        }
                        if (finalUrl.isNotBlank()) {
                            return Result.success(finalUrl)
                        }
                    }
                }
            }
        }

        // 2. Primary / Fallback Supabase Storage path
        if (category == RevoraMediaCategory.CHAT_IMAGE) {
            val cleanUser = userId.trim().ifBlank { "authenticated" }
            val storagePath = if (fileName.trim().trim('/').startsWith("chat/")) {
                fileName.trim().trim('/')
            } else {
                SupabaseConfig.buildChatMediaStoragePath(
                    userId = cleanUser,
                    channelType = "GLOBAL",
                    channelId = "global_community",
                    fileName = safeFileName
                )
            }
            val chatUploader = supabaseChatMediaUploader
            return if (chatUploader != null) {
                chatUploader(storagePath, imageBytes)
            } else {
                supabasePublicUploader(SupabaseConfig.PRIVATE_CHAT_MEDIA_BUCKET, storagePath, imageBytes)
            }
        }

        return if (!category.isPublicDelivery) {
            supabasePrivateUploader(userId.ifBlank { "authenticated" }, safeFileName, imageBytes)
        } else {
            val storagePath = "${category.folder}/$safeFileName"
            supabasePublicUploader(SupabaseConfig.PUBLIC_ASSETS_BUCKET, storagePath, imageBytes)
        }
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

        fun sanitizeFileName(rawFileName: String): String {
            val cleaned = rawFileName.trim().trim('/')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "asset_${System.currentTimeMillis()}.jpg" }
            val ext = cleaned.substringAfterLast('.', "").lowercase()
            return if (ext in SUPPORTED_EXTENSIONS) cleaned else "$cleaned.jpg"
        }

        fun detectImageMimeType(bytes: ByteArray, fileName: String): String? {
            if (bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()
            ) {
                return "image/jpeg"
            }
            if (bytes.size >= 4 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            ) {
                return "image/png"
            }
            if (bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'I'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
            ) {
                return "image/webp"
            }
            val ext = fileName.substringAfterLast('.', "jpg").lowercase()
            return when (ext) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                "jpg", "jpeg", "" -> "image/jpeg"
                else -> null
            }
        }
    }
}
