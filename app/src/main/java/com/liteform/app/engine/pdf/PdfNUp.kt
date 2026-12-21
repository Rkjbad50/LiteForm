package com.liteform.app.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.util.Matrix
import java.io.ByteArrayInputStream
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class NUpSheetSize(val label: String, val rect: PDRectangle) {
    A4("A4", PDRectangle.A4),
    LETTER("Letter", PDRectangle.LETTER)
}

enum class NUpOrientation(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

enum class NUpPageOrder(val label: String) {
    LEFT_TO_RIGHT("Across, then down"),
    TOP_TO_BOTTOM("Down, then across")
}

data class PdfNUpOptions(
    val rows: Int = 2,
    val cols: Int = 2,
    val sheetSize: NUpSheetSize = NUpSheetSize.A4,
    val orientation: NUpOrientation = NUpOrientation.AUTO,
    val marginMm: Float = 8f,
    val gapMm: Float = 6f,
    val drawBorder: Boolean = true,
    val pageOrder: NUpPageOrder = NUpPageOrder.LEFT_TO_RIGHT,
    val pageRangeText: String = "",
    val duplexFriendly: Boolean = false,
    val invertColors: Boolean = false,
    val drawPageNumbers: Boolean = false
)

data class PdfNUpResult(
    val bytes: ByteArray,
    val originalSizeBytes: Long,
    val sourcePageCount: Int,
    val includedPageCount: Int,
    val sheetCount: Int
)

class PdfNUp {

    /**
     * Parses a user page range string like "1-10, 15" into 0-based page indices.
     * Blank or "all" returns all pages [0 until totalPages].
     */
    fun parsePageRange(rangeText: String, totalPages: Int): List<Int> {
        if (totalPages <= 0) return emptyList()
        val trimmed = rangeText.trim()
        if (trimmed.isEmpty() || trimmed.equals("all", ignoreCase = true) || trimmed.equals("all pages", ignoreCase = true)) {
            return (0 until totalPages).toList()
        }

        val result = linkedSetOf<Int>()
        val parts = trimmed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if (part.contains('-')) {
                val bounds = part.split('-').map { it.trim() }
                if (bounds.size == 2) {
                    val start = bounds[0].toIntOrNull()?.coerceIn(1, totalPages)
                    val end = bounds[1].toIntOrNull()?.coerceIn(1, totalPages)
                    if (start != null && end != null) {
                        if (start <= end) {
                            for (p in start..end) result.add(p - 1)
                        } else {
                            for (p in start downTo end) result.add(p - 1)
                        }
                    }
                }
            } else {
                val page = part.toIntOrNull()
                if (page != null && page in 1..totalPages) {
                    result.add(page - 1)
                }
            }
        }
        return result.toList()
    }

    fun generate(
        context: Context,
        inputUri: Uri,
        options: PdfNUpOptions,
        maxSheets: Int? = null,
        onProgress: (percent: Int, label: String) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): PdfNUpResult {
        PdfBoxInit.ensureInitialized(context)

        val rows = options.rows.coerceIn(1, 5)
        val cols = options.cols.coerceIn(1, 5)
        val perSheet = rows * cols

        val tempInput = File.createTempFile("nup_in_", ".pdf", context.cacheDir)
        try {
            val stream = context.contentResolver.openInputStream(inputUri)
                ?: throw IOException("Could not open the selected PDF.")
            stream.use { input ->
                FileOutputStream(tempInput).use { out ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
            }
            val originalSize = tempInput.length()
            if (originalSize <= 0L) throw IOException("The selected PDF is empty.")

            return if (options.invertColors) {
                generateInverted(
                    tempInput = tempInput,
                    originalSize = originalSize,
                    options = options,
                    rows = rows,
                    cols = cols,
                    maxSheets = maxSheets,
                    onProgress = onProgress,
                    isCancelled = isCancelled
                )
            } else {
                generateVector(
                    tempInput = tempInput,
                    originalSize = originalSize,
                    options = options,
                    rows = rows,
                    cols = cols,
                    maxSheets = maxSheets,
                    onProgress = onProgress,
                    isCancelled = isCancelled
                )
            }
        } finally {
            tempInput.delete()
        }
    }

    private fun generateInverted(
        tempInput: File,
        originalSize: Long,
        options: PdfNUpOptions,
        rows: Int,
        cols: Int,
        maxSheets: Int?,
        onProgress: (percent: Int, label: String) -> Unit,
        isCancelled: () -> Boolean
    ): PdfNUpResult {
        val perSheet = rows * cols
        val out = ByteArrayOutputStream()
        var totalSourcePages = 0
        var includedCount = 0
        var sheetsBuilt = 0

        val negativePaint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        val pfd = ParcelFileDescriptor.open(tempInput, ParcelFileDescriptor.MODE_READ_ONLY)
            ?: throw IOException("Could not open PDF for rendering.")

        pfd.use { descriptor ->
            val renderer = try {
                PdfRenderer(descriptor)
            } catch (_: Exception) {
                throw IOException("This PDF is password protected or corrupted.")
            }
            renderer.use { pdfRenderer ->
                totalSourcePages = pdfRenderer.pageCount
                val indices = parsePageRange(options.pageRangeText, totalSourcePages)
                if (indices.isEmpty()) {
                    throw IOException("No valid pages matched that range (PDF has $totalSourcePages pages).")
                }
                includedCount = indices.size
                val totalSheets = ceil(indices.size.toDouble() / perSheet.toDouble()).toInt()
                val sheetsToBuild = if (maxSheets != null) min(totalSheets, maxSheets) else totalSheets

                val sheetRect = resolveSheetRect(options, rows, cols)
                val marginPt = mmToPoints(options.marginMm.coerceIn(0f, 30f))
                val gapPt = mmToPoints(options.gapMm.coerceIn(0f, 20f))

                val availW = (sheetRect.width - marginPt * 2f - gapPt * (cols - 1)).coerceAtLeast(10f)
                val availH = (sheetRect.height - marginPt * 2f - gapPt * (rows - 1)).coerceAtLeast(10f)
                val cellW = availW / cols.toFloat()
                val cellH = availH / rows.toFloat()

                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                    for (sheetIdx in 0 until sheetsToBuild) {
                        if (isCancelled()) throw CancellationException("Cancelled")
                        onProgress((sheetIdx * 92) / max(sheetsToBuild, 1), "Inverting sheet ${sheetIdx + 1}/$sheetsToBuild…")

                        val outPage = PDPage(sheetRect)
                        outDoc.addPage(outPage)
                        val isBackSheet = options.duplexFriendly && (sheetIdx % 2 == 1)

                        PDPageContentStream(outDoc, outPage).use { cs ->
                            for (slot in 0 until perSheet) {
                                val srcIdxPos = sheetIdx * perSheet + slot
                                if (srcIdxPos >= indices.size) break
                                if (isCancelled()) throw CancellationException("Cancelled")

                                val srcPageIndex = indices[srcIdxPos]
                                val srcPage = pdfRenderer.openPage(srcPageIndex)
                                var rendered: Bitmap? = null
                                var inverted: Bitmap? = null
                                try {
                                    val srcW = srcPage.width.toFloat().coerceAtLeast(1f)
                                    val srcH = srcPage.height.toFloat().coerceAtLeast(1f)
                                    val renderScale = (1100f / max(srcW, srcH)).coerceIn(0.6f, 2.0f)
                                    val pxW = (srcW * renderScale).toInt().coerceIn(120, 1400)
                                    val pxH = (srcH * renderScale).toInt().coerceIn(120, 1600)

                                    rendered = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                                    Canvas(rendered).drawColor(Color.WHITE)
                                    srcPage.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                    inverted = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                                    Canvas(inverted).drawBitmap(rendered, 0f, 0f, negativePaint)

                                    val baos = ByteArrayOutputStream()
                                    inverted.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                                    val pdImg = JPEGFactory.createFromStream(outDoc, ByteArrayInputStream(baos.toByteArray()))

                                    val (rawRow, rawCol) = when (options.pageOrder) {
                                        NUpPageOrder.LEFT_TO_RIGHT -> (slot / cols) to (slot % cols)
                                        NUpPageOrder.TOP_TO_BOTTOM -> (slot % rows) to (slot / rows)
                                    }
                                    val col = if (isBackSheet) (cols - 1 - rawCol) else rawCol
                                    val cellX = marginPt + col * (cellW + gapPt)
                                    val cellY = sheetRect.height - marginPt - (rawRow + 1) * cellH - rawRow * gapPt

                                    if (options.drawBorder) {
                                        cs.saveGraphicsState()
                                        cs.setStrokingColor(0.67f, 0.70f, 0.75f)
                                        cs.setLineWidth(0.6f)
                                        cs.addRect(cellX, cellY, cellW, cellH)
                                        cs.stroke()
                                        cs.restoreGraphicsState()
                                    }

                                    val innerPad = if (options.drawBorder) 2f else 0f
                                    val fitW = (cellW - innerPad * 2f).coerceAtLeast(1f)
                                    val fitH = (cellH - innerPad * 2f).coerceAtLeast(1f)
                                    val fitScale = min(fitW / srcW, fitH / srcH)
                                    val drawnW = srcW * fitScale
                                    val drawnH = srcH * fitScale
                                    val drawX = cellX + (cellW - drawnW) / 2f
                                    val drawY = cellY + (cellH - drawnH) / 2f

                                    cs.drawImage(pdImg, drawX, drawY, drawnW, drawnH)
                                    if (options.drawPageNumbers) {
                                        drawCellPageNumber(cs, (srcPageIndex + 1).toString(), cellX, cellY, cellW, cellH)
                                    }
                                } finally {
                                    srcPage.close()
                                    inverted?.let { if (!it.isRecycled) it.recycle() }
                                    rendered?.let { if (!it.isRecycled) it.recycle() }
                                }
                            }
                        }
                        sheetsBuilt++
                    }

                    onProgress(96, "Writing PDF…")
                    outDoc.save(out)
                }
            }
        }

        return PdfNUpResult(
            bytes = out.toByteArray(),
            originalSizeBytes = originalSize,
            sourcePageCount = totalSourcePages,
            includedPageCount = includedCount,
            sheetCount = sheetsBuilt
        )
    }

    private fun generateVector(
        tempInput: File,
        originalSize: Long,
        options: PdfNUpOptions,
        rows: Int,
        cols: Int,
        maxSheets: Int?,
        onProgress: (percent: Int, label: String) -> Unit,
        isCancelled: () -> Boolean
    ): PdfNUpResult {
        val perSheet = rows * cols
        val out = ByteArrayOutputStream()
        var totalSourcePages = 0
        var includedCount = 0
        var sheetsBuilt = 0

        try {
                PDDocument.load(tempInput, MemoryUsageSetting.setupTempFileOnly()).use { srcDoc ->
                    if (srcDoc.isEncrypted) {
                        throw IOException("This PDF is password protected. Unlock it first.")
                    }
                    totalSourcePages = srcDoc.numberOfPages
                    val indices = parsePageRange(options.pageRangeText, totalSourcePages)
                    if (indices.isEmpty()) {
                        throw IOException("No valid pages matched that range (PDF has $totalSourcePages pages).")
                    }
                    includedCount = indices.size
                    val totalSheets = ceil(indices.size.toDouble() / perSheet.toDouble()).toInt()
                    val sheetsToBuild = if (maxSheets != null) min(totalSheets, maxSheets) else totalSheets

                    val sheetRect = resolveSheetRect(options, rows, cols)
                    val marginPt = mmToPoints(options.marginMm.coerceIn(0f, 30f))
                    val gapPt = mmToPoints(options.gapMm.coerceIn(0f, 20f))

                    val availW = (sheetRect.width - marginPt * 2f - gapPt * (cols - 1)).coerceAtLeast(10f)
                    val availH = (sheetRect.height - marginPt * 2f - gapPt * (rows - 1)).coerceAtLeast(10f)
                    val cellW = availW / cols.toFloat()
                    val cellH = availH / rows.toFloat()

                    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                        val layerUtility = LayerUtility(outDoc)

                        for (sheetIdx in 0 until sheetsToBuild) {
                            if (isCancelled()) throw CancellationException("Cancelled")
                            onProgress((sheetIdx * 92) / max(sheetsToBuild, 1), "Sheet ${sheetIdx + 1}/$sheetsToBuild…")

                            val outPage = PDPage(sheetRect)
                            outDoc.addPage(outPage)
                            val isBackSheet = options.duplexFriendly && (sheetIdx % 2 == 1)

                            PDPageContentStream(outDoc, outPage).use { cs ->
                                for (slot in 0 until perSheet) {
                                    val srcIdxPos = sheetIdx * perSheet + slot
                                    if (srcIdxPos >= indices.size) break

                                    val srcPageIndex = indices[srcIdxPos]
                                    val srcPage = srcDoc.getPage(srcPageIndex)

                                    val (rawRow, rawCol) = when (options.pageOrder) {
                                        NUpPageOrder.LEFT_TO_RIGHT -> (slot / cols) to (slot % cols)
                                        NUpPageOrder.TOP_TO_BOTTOM -> (slot % rows) to (slot / rows)
                                    }
                                    val col = if (isBackSheet) (cols - 1 - rawCol) else rawCol

                                    val cellX = marginPt + col * (cellW + gapPt)
                                    // PDF coordinate origin is bottom-left.
                                    val cellY = sheetRect.height - marginPt - (rawRow + 1) * cellH - rawRow * gapPt

                                    if (options.drawBorder) {
                                        cs.saveGraphicsState()
                                        cs.setStrokingColor(0.67f, 0.70f, 0.75f)
                                        cs.setLineWidth(0.6f)
                                        cs.addRect(cellX, cellY, cellW, cellH)
                                        cs.stroke()
                                        cs.restoreGraphicsState()
                                    }

                                    val form = layerUtility.importPageAsForm(srcDoc, srcPage)
                                    val formBox = form.bBox ?: srcPage.cropBox ?: srcPage.mediaBox
                                    val srcW = formBox.width.coerceAtLeast(1f)
                                    val srcH = formBox.height.coerceAtLeast(1f)

                                    val innerPad = if (options.drawBorder) 2f else 0f
                                    val fitW = (cellW - innerPad * 2f).coerceAtLeast(1f)
                                    val fitH = (cellH - innerPad * 2f).coerceAtLeast(1f)
                                    val scale = min(fitW / srcW, fitH / srcH)
                                    val drawnW = srcW * scale
                                    val drawnH = srcH * scale
                                    val offsetX = cellX + (cellW - drawnW) / 2f - formBox.lowerLeftX * scale
                                    val offsetY = cellY + (cellH - drawnH) / 2f - formBox.lowerLeftY * scale

                                    cs.saveGraphicsState()
                                    cs.addRect(cellX, cellY, cellW, cellH)
                                    cs.clip()
                                    val matrix = Matrix.getTranslateInstance(offsetX, offsetY)
                                    matrix.scale(scale, scale)
                                    cs.transform(matrix)
                                    cs.drawForm(form)
                                    cs.restoreGraphicsState()

                                    if (options.drawPageNumbers) {
                                        drawCellPageNumber(cs, (srcPageIndex + 1).toString(), cellX, cellY, cellW, cellH)
                                    }
                                }
                            }
                            sheetsBuilt++
                        }

                        onProgress(96, "Writing PDF…")
                        outDoc.save(out)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                throw e
            } catch (_: Exception) {
                throw IOException("Could not create N-up layout. This PDF may be corrupted or unsupported.")
            }

        return PdfNUpResult(
            bytes = out.toByteArray(),
            originalSizeBytes = originalSize,
            sourcePageCount = totalSourcePages,
            includedPageCount = includedCount,
            sheetCount = sheetsBuilt
        )
    }

    fun renderFirstPageBitmap(context: Context, pdfBytes: ByteArray): Bitmap? {
        val temp = File.createTempFile("nup_prev_", ".pdf", context.cacheDir)
        return try {
            FileOutputStream(temp).use { it.write(pdfBytes) }
            val pfd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY) ?: return null
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    val page = renderer.openPage(0)
                    page.use {
                        val scale = 720f / max(it.width, it.height).coerceAtLeast(1)
                        val w = (it.width * scale).toInt().coerceAtLeast(120)
                        val h = (it.height * scale).toInt().coerceAtLeast(120)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        it.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            temp.delete()
        }
    }

    private fun resolveSheetRect(options: PdfNUpOptions, rows: Int, cols: Int): PDRectangle {
        val base = options.sheetSize.rect
        val landscape = when (options.orientation) {
            NUpOrientation.AUTO -> cols > rows
            NUpOrientation.PORTRAIT -> false
            NUpOrientation.LANDSCAPE -> true
        }
        return if (landscape) {
            PDRectangle(base.height, base.width)
        } else {
            PDRectangle(base.width, base.height)
        }
    }

    private fun drawCellPageNumber(
        cs: PDPageContentStream,
        label: String,
        cellX: Float,
        cellY: Float,
        cellW: Float,
        cellH: Float
    ) {
        val fontSize = (min(cellW, cellH) * 0.075f).coerceIn(9f, 14f)
        val badgeH = fontSize + 6f
        val textW = try {
            PDType1Font.HELVETICA_BOLD.getStringWidth(label) / 1000f * fontSize
        } catch (_: Exception) {
            label.length * fontSize * 0.6f
        }
        val badgeW = (textW + 10f).coerceAtLeast(badgeH)
        val x = cellX + cellW - badgeW - 6f
        val y = cellY + 6f

        cs.saveGraphicsState()
        cs.setNonStrokingColor(1f, 1f, 1f)
        cs.addRect(x, y, badgeW, badgeH)
        cs.fill()
        cs.setStrokingColor(0.60f, 0.65f, 0.72f)
        cs.setLineWidth(0.7f)
        cs.addRect(x, y, badgeW, badgeH)
        cs.stroke()
        cs.beginText()
        cs.setFont(PDType1Font.HELVETICA_BOLD, fontSize)
        cs.setNonStrokingColor(0.08f, 0.11f, 0.16f)
        val textX = x + (badgeW - textW) / 2f
        cs.newLineAtOffset(textX, y + 3.5f)
        cs.showText(label)
        cs.endText()
        cs.restoreGraphicsState()
    }

    private fun mmToPoints(mm: Float): Float = mm * 72f / 25.4f
}
