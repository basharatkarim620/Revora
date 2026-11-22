package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Image processing and optimization engine for Revora:
 *
 * Presets:
 * - Profile picture: 512 × 512
 * - Chat image: 1280 × 1280
 * - Chat thumbnail: 320 × 320
 * - Match-mode image: 512 × 512
 *
 * Capabilities:
 * - Safe bounds probing + power-of-two `inSampleSize` decoding (prevents OOM on large camera photos)
 * - MIME & magic-byte validation (`image/jpeg`, `image/png`, `image/webp`)
 * - Source file size limit validation (up to 25 MB input, compressed to <= 900 KB for chat)
 * - Aspect ratio preserving downscaling
 * - EXIF orientation correction
 * - Format-aware JPEG / PNG / WebP compression + thumbnail generation
 */
object ImageOptimizer {

    private const val TAG = "ImageOptimizer"
    const val MAX_RAW_INPUT_BYTES: Long = 25L * 1024L * 1024L // 25 MB raw picker limit

    val SUPPORTED_CHAT_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    )

    enum class Preset(val maxDimension: Int, val quality: Int, val targetMaxBytes: Int) {
        PROFILE_PICTURE(maxDimension = 512, quality = 85, targetMaxBytes = 350_000),
        CHAT_IMAGE(maxDimension = 1280, quality = 80, targetMaxBytes = 900_000),
        CHAT_THUMBNAIL(maxDimension = 320, quality = 70, targetMaxBytes = 80_000),
        MATCH_MODE(maxDimension = 512, quality = 85, targetMaxBytes = 350_000);

        val maxWidth: Int get() = maxDimension
        val maxHeight: Int get() = maxDimension
    }

    data class OptimizedImageResult(
        val fullImageBytes: ByteArray,
        val thumbnailBytes: ByteArray,
        val mimeType: String = "image/jpeg",
        val fullWidth: Int,
        val fullHeight: Int,
        val fileExtension: String = extensionForMimeType(mimeType)
    ) {
        val width: Int get() = fullWidth
        val height: Int get() = fullHeight

        companion object {
            fun extensionForMimeType(mime: String): String = when (mime.trim().lowercase()) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
        }
    }

    fun detectMagicMimeType(bytes: ByteArray): String? {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "image/jpeg"
        }
        if (bytes.size >= 8 &&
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
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        return null
    }

    fun scaleDownPreservingAspectRatio(
        source: Bitmap,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap {
        val maxDim = min(maxWidth, maxHeight)
        return scaleToMaxDimension(source, maxDim)
    }

    fun optimizeBitmap(
        source: Bitmap,
        preset: Preset = Preset.CHAT_IMAGE,
        preferredMimeType: String = "image/jpeg"
    ): OptimizedImageResult {
        val normalizedMime = normalizeSupportedMimeType(preferredMimeType)
        val scaledFull = scaleToMaxDimension(source, preset.maxDimension)
        val (fullBytes, actualMime) = compressBitmapWithMime(
            bitmap = scaledFull,
            preferredMime = normalizedMime,
            initialQuality = preset.quality,
            maxBytes = preset.targetMaxBytes
        )
        val scaledThumb = scaleToMaxDimension(source, Preset.CHAT_THUMBNAIL.maxDimension)
        val thumbBytes = compressToJpegBytes(
            bitmap = scaledThumb,
            initialQuality = Preset.CHAT_THUMBNAIL.quality,
            maxBytes = Preset.CHAT_THUMBNAIL.targetMaxBytes
        )
        return OptimizedImageResult(
            fullImageBytes = fullBytes,
            thumbnailBytes = thumbBytes,
            mimeType = actualMime,
            fullWidth = scaledFull.width,
            fullHeight = scaledFull.height,
            fileExtension = OptimizedImageResult.extensionForMimeType(actualMime)
        )
    }

    /**
     * Validates, reads, downsamples, and optimizes a user-selected image URI for chat sending.
     * Returns a descriptive [Result] and logs the exact underlying cause if anything fails.
     */
    fun prepareChatImageFromUri(
        context: Context,
        uri: Uri,
        preset: Preset = Preset.CHAT_IMAGE
    ): Result<OptimizedImageResult> {
        return try {
            val resolver = context.contentResolver
            val resolverMime = runCatching { resolver.getType(uri)?.trim()?.lowercase() }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: inferMimeTypeFromUriExtension(uri)
            if (!resolverMime.isNullOrBlank() &&
                !resolverMime.startsWith("image/") &&
                resolverMime !in SUPPORTED_CHAT_MIME_TYPES
            ) {
                Log.e(TAG, "Rejected chat attachment URI=$uri due to unsupported ContentResolver MIME=$resolverMime")
                return Result.failure(IllegalArgumentException("Unsupported image format ($resolverMime). Please select a JPG, PNG, or WebP image."))
            }

            // Probe declared file size when available before reading into memory
            val declaredSize = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                    } else -1L
                } ?: -1L
            }.getOrDefault(-1L)

            if (declaredSize > MAX_RAW_INPUT_BYTES) {
                Log.e(TAG, "Rejected chat attachment URI=$uri because file size ($declaredSize bytes) exceeds $MAX_RAW_INPUT_BYTES bytes")
                return Result.failure(IllegalArgumentException("Selected image is too large (max 25 MB). Please choose a smaller image."))
            }

            val rawBytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RAW_INPUT_BYTES) {
                        Log.e(TAG, "Rejected chat attachment URI=$uri while streaming: exceeded $MAX_RAW_INPUT_BYTES bytes")
                        return Result.failure(IllegalArgumentException("Selected image is too large (max 25 MB). Please choose a smaller image."))
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: run {
                Log.e(TAG, "ContentResolver.openInputStream returned null for URI=$uri")
                return Result.failure(IllegalArgumentException("Could not open selected image. Please try another photo."))
            }

            if (rawBytes.isEmpty()) {
                Log.e(TAG, "Selected image stream was empty (0 bytes) for URI=$uri")
                return Result.failure(IllegalArgumentException("Selected image is empty or unreadable."))
            }

            val magicMime = detectMagicMimeType(rawBytes)
            if (magicMime == null) {
                Log.e(TAG, "Unsupported or unrecognized image header for URI=$uri (magicMime=null, resolverMime=$resolverMime)")
                return Result.failure(IllegalArgumentException("Unsupported image format. Please select a JPG, PNG, or WebP image."))
            }
            val effectiveMime = when {
                magicMime == "image/webp" || resolverMime == "image/webp" -> "image/webp"
                magicMime == "image/png" || resolverMime == "image/png" -> "image/png"
                else -> magicMime
            }
            if (normalizeSupportedMimeType(effectiveMime) !in SUPPORTED_CHAT_MIME_TYPES) {
                Log.e(TAG, "Unsupported image MIME for URI=$uri (effectiveMime=$effectiveMime)")
                return Result.failure(IllegalArgumentException("Unsupported image format. Please select a JPG, PNG, or WebP image."))
            }

            val orientation: Int = runCatching {
                val ex = ExifInterface(ByteArrayInputStream(rawBytes))
                ex.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val optimized = optimizeBytes(
                rawBytes = rawBytes,
                preset = preset,
                orientation = orientation,
                preferredMimeType = normalizeSupportedMimeType(effectiveMime)
            ) ?: run {
                Log.e(TAG, "BitmapFactory failed to decode/optimize image bytes (${rawBytes.size} bytes) for URI=$uri")
                return Result.failure(IllegalArgumentException("Could not decode the selected image. Please choose a valid JPG, PNG, or WebP file."))
            }

            Result.success(optimized)
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "OutOfMemoryError while optimizing chat image from URI=$uri", e)
            Result.failure(Exception("Selected image resolution is too large for device memory. Please choose a smaller image."))
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException reading URI=$uri: ${e.message}", e)
            Result.failure(Exception("Permission denied while reading the selected image. Please re-select the photo."))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error reading/optimizing URI=$uri: ${e.message}", e)
            Result.failure(Exception("Could not read selected image. Please try again.", e))
        }
    }

    fun readAndOptimizeFromUri(
        context: Context,
        uri: Uri,
        preset: Preset = Preset.CHAT_IMAGE
    ): OptimizedImageResult? {
        return prepareChatImageFromUri(context, uri, preset).getOrNull()
    }

    fun optimizeBytes(
        rawBytes: ByteArray,
        preset: Preset,
        orientation: Int = ExifInterface.ORIENTATION_NORMAL,
        preferredMimeType: String? = null
    ): OptimizedImageResult? {
        if (rawBytes.isEmpty()) return null
        return try {
            val detectedMime = normalizeSupportedMimeType(preferredMimeType ?: detectMagicMimeType(rawBytes))

            // 1. Probe dimensions first without allocating pixel memory
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOptions)

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(
                    rawWidth = boundsOptions.outWidth,
                    rawHeight = boundsOptions.outHeight,
                    reqMaxDimension = preset.maxDimension * 2
                )
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOptions)
                ?: return null

            val orientedBitmap = applyExifOrientation(decoded, orientation)

            // 2. Full Image scaled according to preset
            val scaledFull = scaleToMaxDimension(orientedBitmap, preset.maxDimension)
            val (fullBytes, actualMime) = compressBitmapWithMime(
                bitmap = scaledFull,
                preferredMime = detectedMime,
                initialQuality = preset.quality,
                maxBytes = preset.targetMaxBytes
            )

            // 3. Thumbnail image (320 x 320 for chat previews)
            val scaledThumb = scaleToMaxDimension(orientedBitmap, Preset.CHAT_THUMBNAIL.maxDimension)
            val thumbBytes = compressToJpegBytes(
                bitmap = scaledThumb,
                initialQuality = Preset.CHAT_THUMBNAIL.quality,
                maxBytes = Preset.CHAT_THUMBNAIL.targetMaxBytes
            )

            OptimizedImageResult(
                fullImageBytes = fullBytes,
                thumbnailBytes = thumbBytes,
                mimeType = actualMime,
                fullWidth = scaledFull.width,
                fullHeight = scaledFull.height,
                fileExtension = OptimizedImageResult.extensionForMimeType(actualMime)
            )
        } catch (e: Throwable) {
            Log.e(TAG, "optimizeBytes failed (${rawBytes.size} bytes): ${e.message}", e)
            null
        }
    }

    fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, reqMaxDimension: Int): Int {
        var inSampleSize = 1
        if (rawWidth <= 0 || rawHeight <= 0 || reqMaxDimension <= 0) return 1
        if (rawHeight > reqMaxDimension || rawWidth > reqMaxDimension) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while ((halfHeight / inSampleSize) >= reqMaxDimension && (halfWidth / inSampleSize) >= reqMaxDimension) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun inferMimeTypeFromUriExtension(uri: Uri): String? {
        val seg = (uri.lastPathSegment ?: uri.path ?: uri.toString())
            .substringBefore('?')
            .substringAfterLast('.', "")
            .trim()
            .lowercase()
        return when (seg) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "jpg", "jpeg" -> "image/jpeg"
            else -> null
        }
    }

    private fun normalizeSupportedMimeType(rawMime: String?): String {
        return when (rawMime?.trim()?.lowercase()) {
            "image/png" -> "image/png"
            "image/webp" -> "image/webp"
            "image/jpg", "image/jpeg" -> "image/jpeg"
            else -> "image/jpeg"
        }
    }

    private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = min(maxDim.toFloat() / width.toFloat(), maxDim.toFloat() / height.toFloat())
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Throwable) {
            bitmap
        }
    }

    private fun compressBitmapWithMime(
        bitmap: Bitmap,
        preferredMime: String,
        initialQuality: Int,
        maxBytes: Int
    ): Pair<ByteArray, String> {
        when (preferredMime) {
            "image/webp" -> {
                val webpBytes = compressToWebpBytes(bitmap, initialQuality, maxBytes)
                if (webpBytes.isNotEmpty()) {
                    return webpBytes to "image/webp"
                }
            }
            "image/png" -> {
                val pngOut = ByteArrayOutputStream()
                val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                val pngBytes = pngOut.toByteArray()
                if (ok && pngBytes.isNotEmpty() && pngBytes.size <= maxBytes) {
                    return pngBytes to "image/png"
                }
                // If lossless PNG exceeds the target budget, fall back to JPEG to keep uploads fast and under limit
            }
        }
        return compressToJpegBytes(bitmap, initialQuality, maxBytes) to "image/jpeg"
    }

    @Suppress("DEPRECATION")
    private fun compressToWebpBytes(bitmap: Bitmap, initialQuality: Int, maxBytes: Int): ByteArray {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        val qualities = intArrayOf(initialQuality, 75, 60, 45, 30)
        for (q in qualities) {
            val out = ByteArrayOutputStream()
            val ok = bitmap.compress(format, q, out)
            val res = out.toByteArray()
            if (ok && res.isNotEmpty() && (res.size <= maxBytes || q == 30)) {
                return res
            }
        }
        return ByteArray(0)
    }

    private fun compressToJpegBytes(bitmap: Bitmap, initialQuality: Int, maxBytes: Int): ByteArray {
        val qualities = intArrayOf(initialQuality, 75, 60, 45, 30)
        for (q in qualities) {
            val out = ByteArrayOutputStream()
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, q, out)
            val res = out.toByteArray()
            if (ok && res.isNotEmpty() && (res.size <= maxBytes || q == 30)) {
                return res
            }
        }
        val fallback = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 60, fallback)
        return fallback.toByteArray()
    }
}
