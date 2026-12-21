package com.liteform.app.engine.text

import android.content.Context
import android.net.Uri
import com.liteform.app.engine.pdf.PdfBoxInit
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class PdfExtractResult(
    val text: String,
    val totalPages: Int,
    val looksScanned: Boolean
)

class PdfTextExtractor {

    fun extract(
        context: Context,
        inputUri: Uri,
        pageRangeText: String = ""
    ): PdfExtractResult {
        PdfBoxInit.ensureInitialized(context)

        val temp = File.createTempFile("txt_pdf_", ".pdf", context.cacheDir)
        try {
            val stream = context.contentResolver.openInputStream(inputUri)
                ?: throw IOException("Could not open the selected PDF.")
            stream.use { input ->
                FileOutputStream(temp).use { out ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                }
            }

            PDDocument.load(temp, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                if (doc.isEncrypted) {
                    throw IOException("This PDF is password protected. Unlock it first.")
                }
                val total = doc.numberOfPages
                val (start, end) = parseRange(pageRangeText, total)
                val stripper = PDFTextStripper().apply {
                    startPage = start
                    endPage = end
                    sortByPosition = true
                }
                val extracted = stripper.getText(doc).orEmpty().trim()
                return PdfExtractResult(
                    text = extracted,
                    totalPages = total,
                    looksScanned = extracted.isBlank()
                )
            }
        } finally {
            temp.delete()
        }
    }

    private fun parseRange(text: String, totalPages: Int): Pair<Int, Int> {
        if (totalPages <= 0) return 1 to 1
        val cleaned = text.trim()
        if (cleaned.isEmpty() || cleaned.equals("all", ignoreCase = true)) {
            return 1 to totalPages
        }
        val firstPart = cleaned.split(',').firstOrNull()?.trim().orEmpty()
        return if (firstPart.contains('-')) {
            val bounds = firstPart.split('-').map { it.trim().toIntOrNull() }
            val s = (bounds.getOrNull(0) ?: 1).coerceIn(1, totalPages)
            val e = (bounds.getOrNull(1) ?: totalPages).coerceIn(s, totalPages)
            s to e
        } else {
            val single = (firstPart.toIntOrNull() ?: 1).coerceIn(1, totalPages)
            single to single
        }
    }
}
