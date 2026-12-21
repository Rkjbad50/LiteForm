package com.liteform.app.engine.image

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

enum class CompressFormat(val extension: String, val mimeType: String, val label: String) {
    SAME(extension = "", mimeType = "", label = "Same"),
    JPEG(extension = "jpg", mimeType = "image/jpeg", label = "JPEG"),
    WEBP(extension = "webp", mimeType = "image/webp", label = "WebP"),
    PNG(extension = "png", mimeType = "image/png", label = "PNG")
}

fun resolveActualFormat(requested: CompressFormat, mimeType: String, displayName: String): CompressFormat {
    if (requested != CompressFormat.SAME) return requested
    val lowerMime = mimeType.lowercase()
    val lowerExt = displayName.substringAfterLast('.', "").lowercase()
    return when {
        lowerMime.contains("png") || lowerExt == "png" -> CompressFormat.PNG
        lowerMime.contains("webp") || lowerExt == "webp" -> CompressFormat.WEBP
        else -> CompressFormat.JPEG
    }
}

data class CompressResult(
    val bytes: ByteArray,
    val qualityUsed: Int,
    val width: Int,
    val height: Int,
    val belowMinWithoutUpscale: Boolean,
    val targetReached: Boolean,
    val note: String? = null
)

class ImageCompressor {

    /**
     * Pure binary search helper so target-size quality selection is directly unit-testable.
     * Searches [lowQuality, highQuality] to find bytes <= maxBytes (and >= minBytes when given).
     * Returns the best (bytes, qualityUsed) pair found.
     */
    fun findBestQuality(
        minBytes: Int?,
        maxBytes: Int,
        lowQuality: Int = 30,
        highQuality: Int = 95,
        isCancelled: () -> Boolean = { false },
        encodeAtQuality: (Int) -> ByteArray
    ): QualitySearchResult {
        var lo = lowQuality.coerceIn(1, 100)
        var hi = highQuality.coerceIn(lo, 100)

        var bestBytes: ByteArray? = null
        var bestQuality = lo

        // Check upper bound first — avoids unnecessary extra encodes if already under target.
        if (isCancelled()) throw CancellationException("Cancelled")
        val hiBytes = encodeAtQuality(hi)
        if (hiBytes.size <= maxBytes) {
            return QualitySearchResult(
                bytes = hiBytes,
                quality = hi,
                fitsUnderMax = true,
                fitsInRange = minBytes == null || hiBytes.size >= minBytes,
                smallerThanMinAtMaxQuality = minBytes != null && hiBytes.size < minBytes
            )
        }

        // Binary search between lo and hi - 1.
        hi -= 1
        while (lo <= hi) {
            if (isCancelled()) throw CancellationException("Cancelled")
            val mid = lo + (hi - lo) / 2
            val encoded = encodeAtQuality(mid)
            if (encoded.size <= maxBytes) {
                bestBytes = encoded
                bestQuality = mid
                // If we already hit >= minBytes and <= maxBytes, push higher only to maximize quality.
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }

        if (bestBytes != null) {
            return QualitySearchResult(
                bytes = bestBytes,
                quality = bestQuality,
                fitsUnderMax = true,
                fitsInRange = minBytes == null || bestBytes.size >= minBytes,
                smallerThanMinAtMaxQuality = false
            )
        }

        // Even at lowQuality the output exceeded maxBytes.
        if (isCancelled()) throw CancellationException("Cancelled")
        val floorBytes = encodeAtQuality(lowQuality.coerceIn(1, 100))
        return QualitySearchResult(
            bytes = floorBytes,
            quality = lowQuality.coerceIn(1, 100),
            fitsUnderMax = floorBytes.size <= maxBytes,
            fitsInRange = floorBytes.size <= maxBytes && (minBytes == null || floorBytes.size >= minBytes),
            smallerThanMinAtMaxQuality = false
        )
    }

    data class QualitySearchResult(
        val bytes: ByteArray,
        val quality: Int,
        val fitsUnderMax: Boolean,
        val fitsInRange: Boolean,
        val smallerThanMinAtMaxQuality: Boolean
    )

    fun compress(
        contentResolver: ContentResolver,
        input: Uri,
        targetMaxKb: Int? = null,
        targetMinKb: Int? = null,
        fixedQuality: Int = 85,
        format: CompressFormat = CompressFormat.JPEG,
        maxWidthPx: Int? = null,
        maxHeightPx: Int? = null,
        keepExif: Boolean = false,
        cacheDir: File? = null,
        isCancelled: () -> Boolean = { false }
    ): CompressResult {
        if (isCancelled()) throw CancellationException("Cancelled")

        val exifOrientation = readExifOrientation(contentResolver, input)
        val exifTags = if (keepExif && format == CompressFormat.JPEG) {
            readSafeExifTags(contentResolver, input)
        } else {
            emptyMap()
        }

        // 1. Read bounds only. (Note: decodeStream always returns null when inJustDecodeBounds = true.)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = contentResolver.openInputStream(input)
            ?: throw IOException("Could not open the selected image.")
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("This file does not look like a valid image.")
        }

        // 2. Compute safe sample size so huge photos (e.g., 12–48 MP) never OOM.
        val safeMaxDim = max(
            maxOf(maxWidthPx ?: 0, maxHeightPx ?: 0),
            0
        ).let { requested ->
            if (requested > 0) requested else DEFAULT_MAX_DECODE_EDGE
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, safeMaxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decodeStream = contentResolver.openInputStream(input)
            ?: throw IOException("Could not open the selected image.")
        var working: Bitmap = decodeStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw IOException("Could not decode the selected image.")

        try {
            if (isCancelled()) throw CancellationException("Cancelled")

            // 3. Apply EXIF rotation so rotated phone photos come out upright.
            val rotated = applyExifOrientation(working, exifOrientation)
            if (rotated !== working) {
                working.recycle()
                working = rotated
            }

            // 4. Respect optional max width / height without upscaling.
            val bounded = downscaleWithinBounds(working, maxWidthPx, maxHeightPx)
            if (bounded !== working) {
                working.recycle()
                working = bounded
            }

            // 5. Flatten transparency onto white when encoding as JPEG.
            if (format == CompressFormat.JPEG && working.hasAlpha()) {
                val flattened = flattenOntoWhite(working)
                working.recycle()
                working = flattened
            }

            val androidFormat = toAndroidCompressFormat(format)

            val result: CompressResult = if (format == CompressFormat.PNG) {
                if (targetMaxKb == null) {
                    val bytes = encodeBitmap(working, androidFormat, 100)
                    CompressResult(
                        bytes = bytes,
                        qualityUsed = 100,
                        width = working.width,
                        height = working.height,
                        belowMinWithoutUpscale = false,
                        targetReached = true,
                        note = "Lossless PNG"
                    )
                } else {
                    val maxBytes = targetMaxKb.coerceAtLeast(1) * 1000
                    val minBytes = targetMinKb?.takeIf { it > 0 }?.let { it * 1000 }
                    compressPngToTarget(
                        initialBitmap = working,
                        minBytes = minBytes,
                        maxBytes = maxBytes,
                        isCancelled = isCancelled
                    )
                }
            } else if (targetMaxKb == null) {
                val q = fixedQuality.coerceIn(30, 100)
                val bytes = encodeBitmap(working, androidFormat, q)
                CompressResult(
                    bytes = bytes,
                    qualityUsed = q,
                    width = working.width,
                    height = working.height,
                    belowMinWithoutUpscale = false,
                    targetReached = true
                )
            } else {
                // Use 1000 bytes/KB (SI) so output is strictly <= targetMaxKb in both
                // decimal file managers (Android) and binary (1024 B/KB) exam portals.
                val reserveForExif = if (keepExif && format == CompressFormat.JPEG && exifTags.isNotEmpty()) 1500 else 0
                val maxBytes = (targetMaxKb.coerceAtLeast(1) * 1000 - reserveForExif).coerceAtLeast(1000)
                val minBytes = targetMinKb?.takeIf { it > 0 }?.let { it * 1000 }
                compressToTarget(
                    initialBitmap = working,
                    androidFormat = androidFormat,
                    minBytes = minBytes,
                    maxBytes = maxBytes,
                    isCancelled = isCancelled
                )
            }

            val finalBytes = if (keepExif && format == CompressFormat.JPEG && exifTags.isNotEmpty() && cacheDir != null) {
                applyExifTags(result.bytes, exifTags, cacheDir)
            } else {
                result.bytes
            }

            return result.copy(bytes = finalBytes)
        } finally {
            if (!working.isRecycled) {
                working.recycle()
            }
        }
    }

    private fun compressToTarget(
        initialBitmap: Bitmap,
        androidFormat: Bitmap.CompressFormat,
        minBytes: Int?,
        maxBytes: Int,
        isCancelled: () -> Boolean
    ): CompressResult {
        var current = initialBitmap
        var ownsCurrent = false
        var scaleAttempts = 0

        try {
            while (true) {
                if (isCancelled()) throw CancellationException("Cancelled")

                val search = findBestQuality(
                    minBytes = minBytes,
                    maxBytes = maxBytes,
                    lowQuality = 30,
                    highQuality = 95,
                    isCancelled = isCancelled,
                    encodeAtQuality = { q -> encodeBitmap(current, androidFormat, q) }
                )

                if (search.smallerThanMinAtMaxQuality) {
                    return CompressResult(
                        bytes = search.bytes,
                        qualityUsed = search.quality,
                        width = current.width,
                        height = current.height,
                        belowMinWithoutUpscale = true,
                        targetReached = true,
                        note = "Already smaller than minimum KB (not upscaled)."
                    )
                }

                if (search.fitsUnderMax) {
                    val note = if (minBytes != null && !search.fitsInRange) {
                        "Reached under max KB, slightly below min KB."
                    } else {
                        null
                    }
                    return CompressResult(
                        bytes = search.bytes,
                        qualityUsed = search.quality,
                        width = current.width,
                        height = current.height,
                        belowMinWithoutUpscale = false,
                        targetReached = true,
                        note = note
                    )
                }

                // Still exceeds maxBytes at quality 30: downscale by 10% and retry.
                val nextW = (current.width * 0.9f).roundToInt()
                val nextH = (current.height * 0.9f).roundToInt()
                if (scaleAttempts >= MAX_DOWNSCALE_STEPS || nextW < MIN_EDGE_PX || nextH < MIN_EDGE_PX) {
                    return CompressResult(
                        bytes = search.bytes,
                        qualityUsed = search.quality,
                        width = current.width,
                        height = current.height,
                        belowMinWithoutUpscale = false,
                        targetReached = false,
                        note = "Could not reach target size at minimum quality and size."
                    )
                }

                val resized = Bitmap.createScaledBitmap(current, nextW, nextH, true)
                if (ownsCurrent && current !== resized) {
                    current.recycle()
                }
                current = resized
                ownsCurrent = true
                scaleAttempts++
            }
        } finally {
            if (ownsCurrent && !current.isRecycled) {
                current.recycle()
            }
        }
    }

    private fun encodeBitmap(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        quality: Int
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val ok = bitmap.compress(format, quality.coerceIn(1, 100), out)
        if (!ok) {
            throw IOException("Failed to encode image.")
        }
        return out.toByteArray()
    }

    private fun compressPngToTarget(
        initialBitmap: Bitmap,
        minBytes: Int?,
        maxBytes: Int,
        isCancelled: () -> Boolean
    ): CompressResult {
        var current = initialBitmap
        var ownsCurrent = false
        var scaleAttempts = 0

        try {
            while (true) {
                if (isCancelled()) throw CancellationException("Cancelled")
                val bytes = encodeBitmap(current, Bitmap.CompressFormat.PNG, 100)
                if (bytes.size <= maxBytes) {
                    val belowMin = minBytes != null && bytes.size < minBytes
                    return CompressResult(
                        bytes = bytes,
                        qualityUsed = 100,
                        width = current.width,
                        height = current.height,
                        belowMinWithoutUpscale = belowMin,
                        targetReached = true,
                        note = if (belowMin) "Already smaller than min KB (lossless PNG)." else "Lossless PNG"
                    )
                }

                val nextW = (current.width * 0.9f).roundToInt()
                val nextH = (current.height * 0.9f).roundToInt()
                if (scaleAttempts >= MAX_DOWNSCALE_STEPS || nextW < MIN_EDGE_PX || nextH < MIN_EDGE_PX) {
                    return CompressResult(
                        bytes = bytes,
                        qualityUsed = 100,
                        width = current.width,
                        height = current.height,
                        belowMinWithoutUpscale = false,
                        targetReached = false,
                        note = "PNG lossless reached minimum size; try JPEG/WebP for smaller KB."
                    )
                }

                val resized = Bitmap.createScaledBitmap(current, nextW, nextH, true)
                if (ownsCurrent && current !== resized) {
                    current.recycle()
                }
                current = resized
                ownsCurrent = true
                scaleAttempts++
            }
        } finally {
            if (ownsCurrent && !current.isRecycled) {
                current.recycle()
            }
        }
    }

    private fun toAndroidCompressFormat(format: CompressFormat): Bitmap.CompressFormat {
        return when (format) {
            CompressFormat.JPEG, CompressFormat.SAME -> Bitmap.CompressFormat.JPEG
            CompressFormat.PNG -> Bitmap.CompressFormat.PNG
            CompressFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sampleSize = 1
        val longest = max(width, height)
        if (longest > maxEdge) {
            val target = maxEdge * 2
            while (longest / sampleSize > target) {
                sampleSize *= 2
            }
        }
        return sampleSize.coerceAtLeast(1)
    }

    private fun downscaleWithinBounds(
        bitmap: Bitmap,
        maxWidthPx: Int?,
        maxHeightPx: Int?
    ): Bitmap {
        val wLimit = maxWidthPx?.takeIf { it > 0 } ?: Int.MAX_VALUE
        val hLimit = maxHeightPx?.takeIf { it > 0 } ?: Int.MAX_VALUE
        if (bitmap.width <= wLimit && bitmap.height <= hLimit) {
            return bitmap
        }
        val widthRatio = wLimit.toFloat() / bitmap.width.toFloat()
        val heightRatio = hLimit.toFloat() / bitmap.height.toFloat()
        val scale = minOf(widthRatio, heightRatio, 1f)
        val newW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val newH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun flattenOntoWhite(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return result
    }

    private fun readExifOrientation(contentResolver: ContentResolver, uri: Uri): Int {
        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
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
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun readSafeExifTags(
        contentResolver: ContentResolver,
        uri: Uri
    ): Map<String, String> {
        val tags = listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_WHITE_BALANCE
        )
        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                buildMap {
                    for (tag in tags) {
                        val value = exif.getAttribute(tag)
                        if (!value.isNullOrBlank()) put(tag, value)
                    }
                }
            } ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun applyExifTags(
        jpegBytes: ByteArray,
        tags: Map<String, String>,
        cacheDir: File
    ): ByteArray {
        val temp = File.createTempFile("exif_", ".jpg", cacheDir)
        return try {
            FileOutputStream(temp).use { it.write(jpegBytes) }
            val exif = ExifInterface(temp.absolutePath)
            tags.forEach { (k, v) -> exif.setAttribute(k, v) }
            // Pixels are already rotated upright.
            exif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL.toString()
            )
            exif.saveAttributes()
            temp.readBytes()
        } catch (_: Exception) {
            jpegBytes
        } finally {
            temp.delete()
        }
    }

    companion object {
        private const val DEFAULT_MAX_DECODE_EDGE = 4096
        private const val MAX_DOWNSCALE_STEPS = 18
        private const val MIN_EDGE_PX = 64
    }
}
