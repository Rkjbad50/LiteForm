package com.liteform.app.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.liteform.app.engine.image.CompressFormat
import com.liteform.app.engine.image.ImageCompressor
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max

enum class PdfPageSize(val label: String) {
    A4("A4"),
    LETTER("Letter"),
    FIT_TO_IMAGE("Fit to image")
}

enum class PdfOrientation(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class PdfMargin(val label: String, val points: Float) {
    NONE("None", 0f),
    SMALL("Small", 18f),
    NORMAL("Normal", 36f)
}

enum class PdfFitMode(val label: String) {
    FIT_INSIDE("Fit inside"),
    FILL("Fill"),
    STRETCH("Stretch")
}

enum class PdfImageQuality(val label: String, val jpegQuality: Int, val maxEdgePx: Int) {
    HIGH("High", 90, 2400),
    MEDIUM("Medium", 75, 1600),
    LOW("Low", 55, 1100)
}

data class ImagesToPdfOptions(
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val orientation: PdfOrientation = PdfOrientation.AUTO,
    val margin: PdfMargin = PdfMargin.SMALL,
    val fitMode: PdfFitMode = PdfFitMode.FIT_INSIDE,
    val quality: PdfImageQuality = PdfImageQuality.HIGH,
    val targetMaxKb: Int? = null
)

data class ImagesToPdfResult(
    val bytes: ByteArray,
    val pageCount: Int,
    val targetReached: Boolean,
    val note: String? = null
)

class ImagesToPdf(
    private val imageCompressor: ImageCompressor = ImageCompressor()
) {

    fun createPdf(
        context: Context,
        imageUris: List<Uri>,
        options: ImagesToPdfOptions,
        pageRotationsDegrees: List<Int> = emptyList(),
        onProgress: (percent: Int, label: String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): ImagesToPdfResult {
        if (imageUris.isEmpty()) {
            throw IOException("Please select at least one image.")
        }
        PdfBoxInit.ensureInitialized(context)

        val maxKb = options.targetMaxKb?.takeIf { it > 0 }
        return if (maxKb == null) {
            val bytes = buildPdfBytes(
                context = context,
                imageUris = imageUris,
                options = options,
                pageRotationsDegrees = pageRotationsDegrees,
                perImageTargetKb = null,
                onProgress = onProgress,
                isCancelled = isCancelled
            )
            ImagesToPdfResult(
                bytes = bytes,
                pageCount = imageUris.size,
                targetReached = true
            )
        } else {
            val maxBytes = maxKb * 1000
            // Reserve ~4 KB for PDF structure + ~1.5 KB per page for xref/page dict overhead.
            val overheadBytes = 4096 + (imageUris.size * 1500)
            val usableBudgetBytes = (maxBytes - overheadBytes).coerceAtLeast(imageUris.size * 4000)
            var perImageKb = ((usableBudgetBytes / imageUris.size) / 1000).coerceAtLeast(4)

            var bestBytes: ByteArray? = null
            var attempt = 0
            val maxAttempts = 5

            while (attempt < maxAttempts) {
                if (isCancelled()) throw CancellationException("Cancelled")
                val attemptLabel = if (attempt == 0) {
                    "Fitting ${imageUris.size} pages into $maxKb KB…"
                } else {
                    "Tightening size (pass ${attempt + 1}/$maxAttempts)…"
                }
                onProgress(10 + attempt * 18, attemptLabel)

                val candidate = buildPdfBytes(
                    context = context,
                    imageUris = imageUris,
                    options = options,
                    pageRotationsDegrees = pageRotationsDegrees,
                    perImageTargetKb = perImageKb,
                    onProgress = { _, _ -> },
                    isCancelled = isCancelled
                )
                bestBytes = candidate
                if (candidate.size <= maxBytes) {
                    return ImagesToPdfResult(
                        bytes = candidate,
                        pageCount = imageUris.size,
                        targetReached = true,
                        note = "Fitted under $maxKb KB."
                    )
                }

                // Scale down per-image KB proportionally for the next pass.
                val ratio = (maxBytes.toDouble() / candidate.size.toDouble()) * 0.88
                val nextPerImageKb = (perImageKb * ratio).toInt().coerceAtLeast(3)
                if (nextPerImageKb >= perImageKb) break
                perImageKb = nextPerImageKb
                attempt++
            }

            val finalBytes = bestBytes ?: throw IOException("Could not build PDF.")
            val reached = finalBytes.size <= maxBytes
            ImagesToPdfResult(
                bytes = finalBytes,
                pageCount = imageUris.size,
                targetReached = reached,
                note = if (reached) null else "Could not reach $maxKb KB without losing readability."
            )
        }
    }

    private fun buildPdfBytes(
        context: Context,
        imageUris: List<Uri>,
        options: ImagesToPdfOptions,
        pageRotationsDegrees: List<Int>,
        perImageTargetKb: Int?,
        onProgress: (percent: Int, label: String) -> Unit,
        isCancelled: () -> Boolean
    ): ByteArray {
        val resolver = context.contentResolver
        val out = ByteArrayOutputStream()

        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { document ->
            imageUris.forEachIndexed { index, uri ->
                if (isCancelled()) throw CancellationException("Cancelled")
                onProgress((index * 90) / imageUris.size, "Placing page ${index + 1}/${imageUris.size}…")

                val extraRotation = ((pageRotationsDegrees.getOrNull(index) ?: 0) % 360 + 360) % 360
                val info = readImageDimensionsAndOrientation(resolver, uri)
                val (imgW, imgH) = info.uprightWidth to info.uprightHeight

                // High quality with no target size limit and no extra rotation: reuse raw upright JPEG bytes!
                val pdImage: PDImageXObject = if (
                    perImageTargetKb == null &&
                    extraRotation == 0 &&
                    options.quality == PdfImageQuality.HIGH &&
                    info.mimeType == "image/jpeg" &&
                    info.orientation == ExifInterface.ORIENTATION_NORMAL &&
                    max(imgW, imgH) <= options.quality.maxEdgePx
                ) {
                    val raw = resolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IOException("Could not open image ${index + 1}.")
                    JPEGFactory.createFromStream(document, ByteArrayInputStream(raw))
                } else {
                    val maxEdge = if (perImageTargetKb != null) {
                        minOf(options.quality.maxEdgePx, 1600)
                    } else {
                        options.quality.maxEdgePx
                    }
                    val compressed = imageCompressor.compress(
                        contentResolver = resolver,
                        input = uri,
                        targetMaxKb = perImageTargetKb,
                        fixedQuality = options.quality.jpegQuality,
                        format = CompressFormat.JPEG,
                        maxWidthPx = if (imgW >= imgH) maxEdge else null,
                        maxHeightPx = if (imgH > imgW) maxEdge else null,
                        keepExif = false,
                        isCancelled = isCancelled
                    )
                    val rotatedBytes = if (extraRotation != 0) {
                        rotateJpegBytes(compressed.bytes, extraRotation, options.quality.jpegQuality)
                    } else {
                        compressed.bytes
                    }
                    JPEGFactory.createFromStream(document, ByteArrayInputStream(rotatedBytes))
                }

                val pageRect = resolvePageRect(
                    options = options,
                    imgW = pdImage.width.toFloat(),
                    imgH = pdImage.height.toFloat()
                )
                val page = PDPage(pageRect)
                document.addPage(page)

                val margin = if (options.pageSize == PdfPageSize.FIT_TO_IMAGE) 0f else options.margin.points
                val availW = (pageRect.width - margin * 2f).coerceAtLeast(10f)
                val availH = (pageRect.height - margin * 2f).coerceAtLeast(10f)

                val (drawX, drawY, drawW, drawH) = computeDrawRect(
                    pageW = pageRect.width,
                    pageH = pageRect.height,
                    availX = margin,
                    availY = margin,
                    availW = availW,
                    availH = availH,
                    imgW = pdImage.width.toFloat(),
                    imgH = pdImage.height.toFloat(),
                    fitMode = options.fitMode
                )

                PDPageContentStream(document, page).use { cs ->
                    if (options.fitMode == PdfFitMode.FILL) {
                        cs.saveGraphicsState()
                        cs.addRect(margin, margin, availW, availH)
                        cs.clip()
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                        cs.restoreGraphicsState()
                    } else {
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                    }
                }
            }

            onProgress(95, "Writing PDF…")
            document.save(out)
        }

        return out.toByteArray()
    }

    private fun resolvePageRect(
        options: ImagesToPdfOptions,
        imgW: Float,
        imgH: Float
    ): PDRectangle {
        if (options.pageSize == PdfPageSize.FIT_TO_IMAGE) {
            return PDRectangle(imgW, imgH)
        }
        val base = when (options.pageSize) {
            PdfPageSize.A4 -> PDRectangle.A4
            PdfPageSize.LETTER -> PDRectangle.LETTER
            PdfPageSize.FIT_TO_IMAGE -> PDRectangle.A4
        }
        val wantLandscape = when (options.orientation) {
            PdfOrientation.AUTO -> imgW > imgH
            PdfOrientation.PORTRAIT -> false
            PdfOrientation.LANDSCAPE -> true
        }
        return if (wantLandscape) {
            PDRectangle(base.height, base.width)
        } else {
            PDRectangle(base.width, base.height)
        }
    }

    private data class DrawRect(val x: Float, val y: Float, val w: Float, val h: Float)

    private fun computeDrawRect(
        pageW: Float,
        pageH: Float,
        availX: Float,
        availY: Float,
        availW: Float,
        availH: Float,
        imgW: Float,
        imgH: Float,
        fitMode: PdfFitMode
    ): DrawRect {
        if (imgW <= 0f || imgH <= 0f) return DrawRect(availX, availY, availW, availH)
        return when (fitMode) {
            PdfFitMode.STRETCH -> DrawRect(availX, availY, availW, availH)
            PdfFitMode.FIT_INSIDE -> {
                val scale = minOf(availW / imgW, availH / imgH)
                val w = imgW * scale
                val h = imgH * scale
                val x = (pageW - w) / 2f
                val y = (pageH - h) / 2f
                DrawRect(x, y, w, h)
            }
            PdfFitMode.FILL -> {
                val scale = maxOf(availW / imgW, availH / imgH)
                val w = imgW * scale
                val h = imgH * scale
                val x = availX + (availW - w) / 2f
                val y = availY + (availH - h) / 2f
                DrawRect(x, y, w, h)
            }
        }
    }

    private fun rotateJpegBytes(jpegBytes: ByteArray, degrees: Int, quality: Int): ByteArray {
        val decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
            ?: return jpegBytes
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        return try {
            val out = ByteArrayOutputStream()
            rotated.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 95), out)
            out.toByteArray()
        } finally {
            if (rotated !== decoded) rotated.recycle()
            if (!decoded.isRecycled) decoded.recycle()
        }
    }

    private data class ImageMeta(
        val uprightWidth: Int,
        val uprightHeight: Int,
        val orientation: Int,
        val mimeType: String?
    )

    private fun readImageDimensionsAndOrientation(
        resolver: android.content.ContentResolver,
        uri: Uri
    ): ImageMeta {
        val orientation = try {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val stream = resolver.openInputStream(uri) ?: throw IOException("Could not open image.")
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IOException("One of the selected files is not a valid image.")
        }

        val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        val w = if (swapped) bounds.outHeight else bounds.outWidth
        val h = if (swapped) bounds.outWidth else bounds.outHeight
        return ImageMeta(
            uprightWidth = w,
            uprightHeight = h,
            orientation = orientation,
            mimeType = try { resolver.getType(uri) } catch (_: Exception) { null }
        )
    }
}
