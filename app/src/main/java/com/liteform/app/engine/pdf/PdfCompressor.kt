package com.liteform.app.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

enum class PdfCompressMode(
    val label: String,
    val description: String,
    val maxImageEdgePx: Int,
    val jpegQuality: Int,
    val stripMetadata: Boolean,
    val rasterizeDpi: Int? = null
) {
    RECOMMENDED(
        label = "Recommended",
        description = "Shrinks embedded images, keeps text sharp and selectable.",
        maxImageEdgePx = 1500,
        jpegQuality = 75,
        stripMetadata = false
    ),
    STRONG(
        label = "Strong",
        description = "Smaller file with lower image detail; removes metadata.",
        maxImageEdgePx = 1100,
        jpegQuality = 60,
        stripMetadata = true
    ),
    EXTREME(
        label = "Extreme",
        description = "Smallest file. Pages become images, so text cannot be selected.",
        maxImageEdgePx = 1000,
        jpegQuality = 55,
        stripMetadata = true,
        rasterizeDpi = 100
    )
}

data class PdfCompressResult(
    val bytes: ByteArray,
    val originalSizeBytes: Long,
    val pageCount: Int,
    val modeUsed: PdfCompressMode,
    val alreadyOptimized: Boolean,
    val targetReached: Boolean,
    val note: String? = null
)

class PdfCompressor {

    fun compress(
        context: Context,
        inputUri: Uri,
        mode: PdfCompressMode,
        targetMaxKb: Int? = null,
        onProgress: (percent: Int, label: String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): PdfCompressResult {
        PdfBoxInit.ensureInitialized(context)

        // Copy source PDF to a temp file so both PdfBox (temp-file buffered) and PdfRenderer can read it safely.
        val tempInput = File.createTempFile("pdf_in_", ".pdf", context.cacheDir)
        try {
            val inputStream = context.contentResolver.openInputStream(inputUri)
                ?: throw IOException("Could not open the selected PDF.")
            inputStream.use { input ->
                FileOutputStream(tempInput).use { out ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
            }
            val originalSize = tempInput.length()
            if (originalSize <= 0L) {
                throw IOException("The selected PDF is empty.")
            }

            if (targetMaxKb == null) {
                val (bytes, pages) = runSingleMode(context, tempInput, mode, onProgress, isCancelled)
                if (bytes.size.toLong() >= originalSize) {
                    return PdfCompressResult(
                        bytes = tempInput.readBytes(),
                        originalSizeBytes = originalSize,
                        pageCount = pages,
                        modeUsed = mode,
                        alreadyOptimized = true,
                        targetReached = false,
                        note = "Already optimized — kept original PDF."
                    )
                }
                return PdfCompressResult(
                    bytes = bytes,
                    originalSizeBytes = originalSize,
                    pageCount = pages,
                    modeUsed = mode,
                    alreadyOptimized = false,
                    targetReached = true,
                    note = "${mode.label} compression applied."
                )
            } else {
                val maxBytes = targetMaxKb.coerceAtLeast(1) * 1000
                if (originalSize <= maxBytes) {
                    val pages = readPageCount(tempInput)
                    return PdfCompressResult(
                        bytes = tempInput.readBytes(),
                        originalSizeBytes = originalSize,
                        pageCount = pages,
                        modeUsed = PdfCompressMode.RECOMMENDED,
                        alreadyOptimized = true,
                        targetReached = true,
                        note = "Already under $targetMaxKb KB — kept original PDF."
                    )
                }

                val order = listOf(
                    PdfCompressMode.RECOMMENDED,
                    PdfCompressMode.STRONG,
                    PdfCompressMode.EXTREME
                )
                var bestBytes: ByteArray? = null
                var bestMode = PdfCompressMode.RECOMMENDED
                var pageCount = 0

                for ((attemptIdx, candidateMode) in order.withIndex()) {
                    if (isCancelled()) throw CancellationException("Cancelled")
                    val basePct = attemptIdx * 33
                    val (bytes, pages) = runSingleMode(
                        context = context,
                        inputFile = tempInput,
                        mode = candidateMode,
                        onProgress = { pct, label ->
                            onProgress((basePct + (pct * 30) / 100).coerceIn(0, 99), "${candidateMode.label}: $label")
                        },
                        isCancelled = isCancelled
                    )
                    pageCount = pages
                    if (bestBytes == null || bytes.size < bestBytes.size) {
                        bestBytes = bytes
                        bestMode = candidateMode
                    }
                    if (bytes.size <= maxBytes) {
                        return PdfCompressResult(
                            bytes = bytes,
                            originalSizeBytes = originalSize,
                            pageCount = pageCount,
                            modeUsed = candidateMode,
                            alreadyOptimized = false,
                            targetReached = true,
                            note = "Reached target using ${candidateMode.label} mode."
                        )
                    }
                }

                val finalBytes = bestBytes ?: tempInput.readBytes()
                return if (finalBytes.size.toLong() >= originalSize) {
                    PdfCompressResult(
                        bytes = tempInput.readBytes(),
                        originalSizeBytes = originalSize,
                        pageCount = pageCount,
                        modeUsed = bestMode,
                        alreadyOptimized = true,
                        targetReached = false,
                        note = "Already optimized — could not shrink below $targetMaxKb KB."
                    )
                } else {
                    PdfCompressResult(
                        bytes = finalBytes,
                        originalSizeBytes = originalSize,
                        pageCount = pageCount,
                        modeUsed = bestMode,
                        alreadyOptimized = false,
                        targetReached = false,
                        note = "Used ${bestMode.label} mode (smallest possible); still above $targetMaxKb KB."
                    )
                }
            }
        } finally {
            tempInput.delete()
        }
    }

    private fun runSingleMode(
        context: Context,
        inputFile: File,
        mode: PdfCompressMode,
        onProgress: (percent: Int, label: String) -> Unit,
        isCancelled: () -> Boolean
    ): Pair<ByteArray, Int> {
        return if (mode == PdfCompressMode.EXTREME) {
            compressExtremeViaRenderer(inputFile, mode, onProgress, isCancelled)
        } else {
            compressImagesInPlace(inputFile, mode, onProgress, isCancelled)
        }
    }

    private fun compressImagesInPlace(
        inputFile: File,
        mode: PdfCompressMode,
        onProgress: (percent: Int, label: String) -> Unit,
        isCancelled: () -> Boolean
    ): Pair<ByteArray, Int> {
        val out = ByteArrayOutputStream()
        var pageCount = 0

        try {
            PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly()).use { document ->
                if (document.isEncrypted) {
                    throw IOException("This PDF is password protected. Unlock it first.")
                }

                if (mode.stripMetadata) {
                    document.documentInformation = PDDocumentInformation()
                    try {
                        document.documentCatalog.metadata = null
                    } catch (_: Exception) {
                        // ignore metadata clear error
                    }
                }

                pageCount = document.numberOfPages
                val visitedCos = HashSet<Int>()

                for (pageIndex in 0 until pageCount) {
                    if (isCancelled()) throw CancellationException("Cancelled")
                    onProgress((pageIndex * 90) / max(pageCount, 1), "Page ${pageIndex + 1}/$pageCount…")

                    val page = document.getPage(pageIndex)
                    val resources: PDResources? = page.resources
                    if (resources != null) {
                        for (name: COSName in resources.xObjectNames) {
                            if (isCancelled()) throw CancellationException("Cancelled")
                            val xObj = try {
                                resources.getXObject(name)
                            } catch (_: Exception) {
                                continue
                            }
                            if (xObj is PDImageXObject) {
                                val key = System.identityHashCode(xObj.cosObject)
                                if (!visitedCos.add(key)) continue

                                // Skip small images (icons/logos/lines) to avoid wasting time or quality.
                                if (xObj.width < 200 && xObj.height < 200) continue

                                val reencoded = reencodeImageObject(document, xObj, mode)
                                if (reencoded != null) {
                                    resources.put(name, reencoded)
                                }
                            }
                        }
                    }
                }

                onProgress(95, "Saving PDF…")
                document.save(out)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (_: Exception) {
            throw IOException("This PDF could not be opened. It may be corrupted or unsupported.")
        }

        return out.toByteArray() to pageCount
    }

    private fun reencodeImageObject(
        document: PDDocument,
        xObj: PDImageXObject,
        mode: PdfCompressMode
    ): PDImageXObject? {
        var bitmap: Bitmap? = null
        var scaled: Bitmap? = null
        var flattened: Bitmap? = null
        return try {
            val origBytes = try {
                xObj.createInputStream()?.use { it.readBytes() }
            } catch (_: Exception) {
                null
            }
            bitmap = xObj.image ?: return null

            val longest = max(bitmap.width, bitmap.height)
            val working: Bitmap = if (longest > mode.maxImageEdgePx) {
                val ratio = mode.maxImageEdgePx.toFloat() / longest.toFloat()
                val newW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
                val newH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
                scaled = Bitmap.createScaledBitmap(bitmap, newW, newH, true)
                scaled!!
            } else {
                bitmap
            }

            val finalBitmap = if (working.hasAlpha()) {
                flattened = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(flattened!!)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(working, 0f, 0f, null)
                flattened!!
            } else {
                working
            }

            val baos = ByteArrayOutputStream()
            if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, mode.jpegQuality, baos)) {
                return null
            }
            val newBytes = baos.toByteArray()

            // Only replace if genuinely smaller than original embedded stream.
            if (origBytes != null && origBytes.isNotEmpty() && newBytes.size >= origBytes.size) {
                return null
            }

            JPEGFactory.createFromStream(document, ByteArrayInputStream(newBytes))
        } catch (_: Exception) {
            null
        } finally {
            flattened?.let { if (!it.isRecycled) it.recycle() }
            scaled?.let { if (!it.isRecycled) it.recycle() }
            bitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun compressExtremeViaRenderer(
        inputFile: File,
        mode: PdfCompressMode,
        onProgress: (percent: Int, label: String) -> Unit,
        isCancelled: () -> Boolean
    ): Pair<ByteArray, Int> {
        val dpi = mode.rasterizeDpi ?: 100
        val out = ByteArrayOutputStream()
        var pageCount = 0

        val pfd = ParcelFileDescriptor.open(inputFile, ParcelFileDescriptor.MODE_READ_ONLY)
            ?: throw IOException("Could not open PDF for rendering.")

        pfd.use { descriptor ->
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (_: Exception) {
                throw IOException("This PDF is encrypted or corrupted and cannot be rendered.")
            }
            renderer.use { pdfRenderer ->
                pageCount = pdfRenderer.pageCount
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                    for (i in 0 until pageCount) {
                        if (isCancelled()) throw CancellationException("Cancelled")
                        onProgress((i * 92) / max(pageCount, 1), "Rendering page ${i + 1}/$pageCount…")

                        val srcPage = pdfRenderer.openPage(i)
                        var bitmap: Bitmap? = null
                        try {
                            val ptW = srcPage.width.toFloat()
                            val ptH = srcPage.height.toFloat()
                            val scale = dpi / 72f
                            val pxW = (ptW * scale).roundToInt().coerceIn(200, 1400)
                            val pxH = (ptH * scale).roundToInt().coerceIn(200, 1900)

                            bitmap = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(Color.WHITE)
                            srcPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val baos = ByteArrayOutputStream()
                            bitmap.compress(Bitmap.CompressFormat.JPEG, mode.jpegQuality, baos)
                            val pdImage = JPEGFactory.createFromStream(outDoc, ByteArrayInputStream(baos.toByteArray()))

                            val outPage = PDPage(PDRectangle(ptW, ptH))
                            outDoc.addPage(outPage)
                            PDPageContentStream(outDoc, outPage).use { cs ->
                                cs.drawImage(pdImage, 0f, 0f, ptW, ptH)
                            }
                        } finally {
                            srcPage.close()
                            bitmap?.let { if (!it.isRecycled) it.recycle() }
                        }
                    }

                    onProgress(96, "Writing PDF…")
                    outDoc.save(out)
                }
            }
        }

        return out.toByteArray() to pageCount
    }

    private fun readPageCount(inputFile: File): Int {
        return try {
            PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly()).use { it.numberOfPages }
        } catch (_: Exception) {
            0
        }
    }
}
