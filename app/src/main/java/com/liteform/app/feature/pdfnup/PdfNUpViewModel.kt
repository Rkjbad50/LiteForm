package com.liteform.app.feature.pdfnup

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liteform.app.core.files.FileInfo
import com.liteform.app.core.files.FileSaver
import com.liteform.app.core.files.readFileInfo
import com.liteform.app.core.work.ProgressState
import com.liteform.app.core.work.ToolResult
import com.liteform.app.core.work.ToolRunner
import com.liteform.app.engine.pdf.NUpOrientation
import com.liteform.app.engine.pdf.NUpPageOrder
import com.liteform.app.engine.pdf.NUpSheetSize
import com.liteform.app.engine.pdf.PdfNUp
import com.liteform.app.engine.pdf.PdfNUpOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class PdfNUpUiState(
    val file: FileInfo? = null,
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
    val drawPageNumbers: Boolean = false,
    val previewBitmap: Bitmap? = null,
    val isPreviewLoading: Boolean = false,
    val inlineError: String? = null,
    val result: ToolResult? = null,
    val saveStatus: String? = null
)

class PdfNUpViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = PdfNUp()
    private val runner = ToolRunner(application.applicationContext)
    val progressState: StateFlow<ProgressState> = runner.state

    private val _uiState = MutableStateFlow(PdfNUpUiState())
    val uiState: StateFlow<PdfNUpUiState> = _uiState.asStateFlow()

    private var previewJob: Job? = null

    fun setFile(uri: Uri) {
        val info = readFileInfo(getApplication<Application>().contentResolver, uri)
        _uiState.update { it.copy(file = info, inlineError = null, result = null, saveStatus = null) }
        schedulePreview()
    }

    fun clearFile() {
        previewJob?.cancel()
        _uiState.update {
            it.copy(file = null, previewBitmap = null, isPreviewLoading = false, inlineError = null, result = null)
        }
    }

    fun setGrid(rows: Int, cols: Int) {
        _uiState.update { it.copy(rows = rows.coerceIn(1, 5), cols = cols.coerceIn(1, 5), inlineError = null) }
        schedulePreview()
    }

    fun stepRows(delta: Int) {
        _uiState.update { it.copy(rows = (it.rows + delta).coerceIn(1, 5)) }
        schedulePreview()
    }

    fun stepCols(delta: Int) {
        _uiState.update { it.copy(cols = (it.cols + delta).coerceIn(1, 5)) }
        schedulePreview()
    }

    fun setSheetSize(size: NUpSheetSize) {
        _uiState.update { it.copy(sheetSize = size) }
        schedulePreview()
    }

    fun setOrientation(orientation: NUpOrientation) {
        _uiState.update { it.copy(orientation = orientation) }
        schedulePreview()
    }

    fun setMarginMm(mm: Float) {
        _uiState.update { it.copy(marginMm = mm.coerceIn(0f, 24f)) }
        schedulePreview()
    }

    fun setGapMm(mm: Float) {
        _uiState.update { it.copy(gapMm = mm.coerceIn(0f, 16f)) }
        schedulePreview()
    }

    fun setDrawBorder(draw: Boolean) {
        _uiState.update { it.copy(drawBorder = draw) }
        schedulePreview()
    }

    fun setPageOrder(order: NUpPageOrder) {
        _uiState.update { it.copy(pageOrder = order) }
        schedulePreview()
    }

    fun setPageRange(text: String) {
        _uiState.update { it.copy(pageRangeText = text, inlineError = null) }
        schedulePreview()
    }

    fun setDuplexFriendly(enabled: Boolean) {
        _uiState.update { it.copy(duplexFriendly = enabled) }
    }

    fun setInvertColors(enabled: Boolean) {
        _uiState.update { it.copy(invertColors = enabled) }
        schedulePreview()
    }

    fun setDrawPageNumbers(enabled: Boolean) {
        _uiState.update { it.copy(drawPageNumbers = enabled) }
        schedulePreview()
    }

    private fun currentOptions(s: PdfNUpUiState): PdfNUpOptions = PdfNUpOptions(
        rows = s.rows,
        cols = s.cols,
        sheetSize = s.sheetSize,
        orientation = s.orientation,
        marginMm = s.marginMm,
        gapMm = s.gapMm,
        drawBorder = s.drawBorder,
        pageOrder = s.pageOrder,
        pageRangeText = s.pageRangeText,
        duplexFriendly = s.duplexFriendly,
        invertColors = s.invertColors,
        drawPageNumbers = s.drawPageNumbers
    )

    private fun schedulePreview() {
        val state = _uiState.value
        val file = state.file ?: return
        previewJob?.cancel()
        previewJob = viewModelScope.launch(Dispatchers.IO) {
            delay(120)
            _uiState.update { it.copy(isPreviewLoading = true) }
            try {
                val appContext = getApplication<Application>().applicationContext
                val res = engine.generate(
                    context = appContext,
                    inputUri = file.uri,
                    options = currentOptions(_uiState.value),
                    maxSheets = 1
                )
                val bmp = engine.renderFirstPageBitmap(appContext, res.bytes)
                _uiState.update { it.copy(previewBitmap = bmp, isPreviewLoading = false, inlineError = null) }
            } catch (_: CancellationException) {
                // ignore
            } catch (e: Exception) {
                _uiState.update { it.copy(isPreviewLoading = false, inlineError = e.message) }
            }
        }
    }

    fun generatePdf(printAfter: Boolean = false) {
        val current = _uiState.value
        val file = current.file
        if (file == null) {
            _uiState.update { it.copy(inlineError = "Please select a PDF first.") }
            return
        }

        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        val opts = currentOptions(current)
        _uiState.update { it.copy(inlineError = null, result = null, saveStatus = null) }

        runner.runTool(viewModelScope) {
            val res = engine.generate(
                context = appContext,
                inputUri = file.uri,
                options = opts,
                onProgress = { pct, label -> reportProgress(pct, label) }
            )

            val base = file.displayName.substringBeforeLast('.').ifBlank { "document" }
            val outName = "${base}_${opts.rows}x${opts.cols}.pdf"
            val savedUri = FileSaver.saveToDownloads(
                context = appContext,
                bytes = res.bytes,
                fileName = outName,
                mimeType = "application/pdf",
                onPartialUriCreated = { partial -> trackPartialOutput(partial) }
            )
            val savedInfo = readFileInfo(resolver, savedUri)
            val msg = "${res.includedPageCount} pages on ${res.sheetCount} ${if (res.sheetCount == 1) "sheet" else "sheets"} (${opts.rows}×${opts.cols})"

            val toolResult = ToolResult(
                outputUri = savedUri,
                originalSizeBytes = res.originalSizeBytes,
                newSizeBytes = savedInfo.sizeBytes.takeIf { it > 0L } ?: res.bytes.size.toLong(),
                message = msg,
                mimeType = "application/pdf",
                displayName = savedInfo.displayName
            )
            _uiState.update { it.copy(result = toolResult) }
            toolResult
        }
    }

    fun printPdf(context: Context, uri: Uri, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    val temp = File.createTempFile("print_", ".pdf", context.cacheDir)
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(temp).use { out -> input.copyTo(out) }
                        }
                        FileInputStream(temp).use { input ->
                            FileOutputStream(destination.fileDescriptor).use { out ->
                                input.copyTo(out)
                            }
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } finally {
                        temp.delete()
                    }
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    fun saveAgain(result: ToolResult) {
        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val stream = resolver.openInputStream(result.outputUri) ?: return@launch
                stream.use { input ->
                    FileSaver.saveToDownloads(
                        context = appContext,
                        inputStream = input,
                        fileName = result.displayName,
                        mimeType = result.mimeType
                    )
                }
                _uiState.update { it.copy(saveStatus = "Saved another copy of ${result.displayName}.") }
            } catch (_: CancellationException) {
                // ignore
            } catch (_: Exception) {
                _uiState.update { it.copy(saveStatus = "Could not save another copy.") }
            }
        }
    }

    fun cancelRun() {
        runner.cancel(resetToIdle = false)
    }

    override fun onCleared() {
        previewJob?.cancel()
        runner.cancel(resetToIdle = false)
        super.onCleared()
    }
}
