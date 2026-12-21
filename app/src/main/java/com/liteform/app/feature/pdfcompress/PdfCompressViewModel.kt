package com.liteform.app.feature.pdfcompress

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liteform.app.core.files.FileInfo
import com.liteform.app.core.files.FileSaver
import com.liteform.app.core.files.readFileInfo
import com.liteform.app.core.work.ProgressState
import com.liteform.app.core.work.ToolResult
import com.liteform.app.core.work.ToolRunner
import com.liteform.app.engine.pdf.PdfCompressMode
import com.liteform.app.engine.pdf.PdfCompressor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PdfCompressUiState(
    val file: FileInfo? = null,
    val mode: PdfCompressMode = PdfCompressMode.RECOMMENDED,
    val targetEnabled: Boolean = false,
    val targetMaxKbText: String = "500",
    val inlineError: String? = null,
    val result: ToolResult? = null,
    val alreadyOptimized: Boolean = false,
    val saveStatus: String? = null
)

class PdfCompressViewModel(application: Application) : AndroidViewModel(application) {

    private val compressor = PdfCompressor()
    private val runner = ToolRunner(application.applicationContext)
    val progressState: StateFlow<ProgressState> = runner.state

    private val _uiState = MutableStateFlow(PdfCompressUiState())
    val uiState: StateFlow<PdfCompressUiState> = _uiState.asStateFlow()

    fun setFile(uri: Uri) {
        val info = readFileInfo(getApplication<Application>().contentResolver, uri)
        _uiState.update { it.copy(file = info, inlineError = null, result = null, saveStatus = null) }
    }

    fun clearFile() {
        _uiState.update { it.copy(file = null, inlineError = null, result = null, saveStatus = null) }
    }

    fun setMode(mode: PdfCompressMode) {
        _uiState.update { it.copy(mode = mode, inlineError = null) }
    }

    fun setTargetEnabled(enabled: Boolean) {
        _uiState.update { it.copy(targetEnabled = enabled, inlineError = null) }
    }

    fun setTargetMaxKb(text: String) {
        _uiState.update { it.copy(targetMaxKbText = text.filter { ch -> ch.isDigit() }, inlineError = null) }
    }

    fun compressPdf() {
        val current = _uiState.value
        val file = current.file
        if (file == null) {
            _uiState.update { it.copy(inlineError = "Please select a PDF first.") }
            return
        }

        val maxKb: Int? = if (current.targetEnabled) {
            val parsed = current.targetMaxKbText.toIntOrNull()
            if (parsed == null || parsed <= 0) {
                _uiState.update { it.copy(inlineError = "Enter a valid maximum size in KB.") }
                return
            }
            parsed
        } else {
            null
        }

        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        _uiState.update { it.copy(inlineError = null, result = null, alreadyOptimized = false, saveStatus = null) }

        runner.runTool(viewModelScope) {
            val res = compressor.compress(
                context = appContext,
                inputUri = file.uri,
                mode = current.mode,
                targetMaxKb = maxKb,
                onProgress = { pct, label -> reportProgress(pct, label) }
            )

            val base = file.displayName.substringBeforeLast('.').ifBlank { "document" }
            val outName = "${base}_compressed.pdf"
            val savedUri = FileSaver.saveToDownloads(
                context = appContext,
                bytes = res.bytes,
                fileName = outName,
                mimeType = "application/pdf",
                onPartialUriCreated = { partial -> trackPartialOutput(partial) }
            )
            val savedInfo = readFileInfo(resolver, savedUri)
            val detail = buildString {
                if (res.pageCount > 0) append("${res.pageCount} ${if (res.pageCount == 1) "page" else "pages"} • ")
                append(res.note ?: "${res.modeUsed.label} mode")
            }

            val toolResult = ToolResult(
                outputUri = savedUri,
                originalSizeBytes = res.originalSizeBytes,
                newSizeBytes = savedInfo.sizeBytes.takeIf { it > 0L } ?: res.bytes.size.toLong(),
                message = detail,
                mimeType = "application/pdf",
                displayName = savedInfo.displayName
            )
            _uiState.update { it.copy(result = toolResult, alreadyOptimized = res.alreadyOptimized) }
            toolResult
        }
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
        runner.cancel(resetToIdle = false)
        super.onCleared()
    }
}
