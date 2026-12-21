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
import java.io.IOException
import kotlin.math.max

enum class OutputImageFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val supportsQuality: Boolean
) {
    JPEG("JPEG", "jpg", "image/jpeg", true),
    PNG("PNG", "png", "image/png", false),
    WEBP_LOSSY("WebP", "webp", "image/webp", true),
    WEBP_LOSSLESS("WebP lossless", "webp", "image/webp", false)
}

data class ConvertResult(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val format: OutputImageFormat
)

class ImageConverter(
    private val resizer: ImageResizer = ImageResizer()
) {

    fun supportedFormats(): List<OutputImageFormat> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            listOf(
                OutputImageFormat.JPEG,
                OutputImageFormat.PNG,
                OutputImageFormat.WEBP_LOSSY,
                OutputImageFormat.WEBP_LOSSLESS
            )
        } else {
            listOf(
                OutputImageFormat.JPEG,
                OutputImageFormat.PNG,
                OutputImageFormat.WEBP_LOSSY
            )
        }
    }

    fun convert(
        contentResolver: ContentResolver,
        input: Uri,
        format: OutputImageFormat,
        quality: Int = 85,
        resizeSpec: ResizeSpec = ResizeSpec(),
        jpegDpi: Int? = null,
        isCancelled: () -> Boolean = { false }
    ): ConvertResult {
        if (isCancelled()) throw CancellationException("Cancelled")

        val orientation = readExifOrientation(contentResolver, input)

        // Read bounds first (decodeStream returns null when inJustDecodeBounds = true).
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = contentResolver.openInputStream(input)
            ?: throw IOException("Could not open the selected image.")
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("This file does not look like a valid image.")
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, DEFAULT_MAX_EDGE)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val stream = contentResolver.openInputStream(input)
            ?: throw IOException("Could not open the selected image.")
        var working = stream.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: throw IOException("Could not decode the selected image.")

        try {
            if (isCancelled()) throw CancellationException("Cancelled")

            val rotated = applyExifOrientation(working, orientation)
            if (rotated !== working) {
                working.recycle()
                working = rotated
            }

            val resized = resizer.resize(working, resizeSpec)
            if (resized !== working) {
                working.recycle()
                working = resized
            }

            if (format == OutputImageFormat.JPEG && working.hasAlpha()) {
                val flat = flattenOntoWhite(working)
                working.recycle()
                working = flat
            }

            val androidFormat = when (format) {
                OutputImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
                OutputImageFormat.PNG -> Bitmap.CompressFormat.PNG
                OutputImageFormat.WEBP_LOSSY -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
                OutputImageFormat.WEBP_LOSSLESS -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
            }

            val out = ByteArrayOutputStream()
            val encodedQuality = if (format.supportsQuality) quality.coerceIn(30, 100) else 100
            if (!working.compress(androidFormat, encodedQuality, out)) {
                throw IOException("Failed to convert image to ${format.label}.")
            }

            val rawBytes = out.toByteArray()
            val finalBytes = if (format == OutputImageFormat.JPEG && jpegDpi != null && jpegDpi > 0) {
                setJpegJfifDpi(rawBytes, jpegDpi.coerceIn(72, 1200))
            } else {
                rawBytes
            }

            return ConvertResult(
                bytes = finalBytes,
                width = working.width,
                height = working.height,
                format = format
            )
        } finally {
            if (!working.isRecycled) {
                working.recycle()
            }
        }
    }

    /**
     * Updates or inserts JFIF APP0 density (DPI) header bytes in a JPEG byte array.
     * Pure byte-level operation requiring no external libraries.
     */
    fun setJpegJfifDpi(jpegBytes: ByteArray, dpi: Int): ByteArray {
        if (jpegBytes.size < 20) return jpegBytes
        // JPEG SOI marker: FF D8
        if ((jpegBytes[0].toInt() and 0xFF) != 0xFF || (jpegBytes[1].toInt() and 0xFF) != 0xD8) {
            return jpegBytes
        }
        val d = dpi.coerceIn(1, 65535)
        // Check if APP0 JFIF marker follows SOI directly: FF E0 xx xx 'J' 'F' 'I' 'F' 00
        val hasJfif = (jpegBytes[2].toInt() and 0xFF) == 0xFF &&
            (jpegBytes[3].toInt() and 0xFF) == 0xE0 &&
            jpegBytes[6] == 'J'.code.toByte() &&
            jpegBytes[7] == 'F'.code.toByte() &&
            jpegBytes[8] == 'I'.code.toByte() &&
            jpegBytes[9] == 'F'.code.toByte() &&
            jpegBytes[10] == 0.toByte()

        return if (hasJfif) {
            val copy = jpegBytes.copyOf()
            copy[13] = 1 // units: 1 = dots per inch
            copy[14] = ((d shr 8) and 0xFF).toByte()
            copy[15] = (d and 0xFF).toByte()
            copy[16] = ((d shr 8) and 0xFF).toByte()
            copy[17] = (d and 0xFF).toByte()
            copy
        } else {
            // Insert minimal 18-byte JFIF APP0 segment right after SOI
            val jfif = byteArrayOf(
                0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10,
                'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0x00,
                0x01, 0x02, // version 1.2
                0x01,       // units: dots per inch
                ((d shr 8) and 0xFF).toByte(), (d and 0xFF).toByte(),
                ((d shr 8) and 0xFF).toByte(), (d and 0xFF).toByte(),
                0x00, 0x00  // no thumbnail
            )
            ByteArray(jpegBytes.size + jfif.size).apply {
                System.arraycopy(jpegBytes, 0, this, 0, 2)
                System.arraycopy(jfif, 0, this, 2, jfif.size)
                System.arraycopy(jpegBytes, 2, this, 2 + jfif.size, jpegBytes.size - 2)
            }
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        val longest = max(width, height)
        if (longest > maxEdge) {
            while (longest / sample > maxEdge * 2) {
                sample *= 2
            }
        }
        return sample.coerceAtLeast(1)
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
                ExifInterface(stream).getAttributeInt(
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
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    companion object {
        private const val DEFAULT_MAX_EDGE = 4096
    }
}
