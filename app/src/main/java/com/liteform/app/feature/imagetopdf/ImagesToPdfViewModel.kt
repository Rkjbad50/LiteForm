package com.liteform.app.feature.imagetopdf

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
import com.liteform.app.engine.pdf.ImagesToPdf
import com.liteform.app.engine.pdf.ImagesToPdfOptions
import com.liteform.app.engine.pdf.PdfFitMode
import com.liteform.app.engine.pdf.PdfImageQuality
import com.liteform.app.engine.pdf.PdfMargin
import com.liteform.app.engine.pdf.PdfOrientation
import com.liteform.app.engine.pdf.PdfPageSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImagesToPdfUiState(
    val files: List<FileInfo> = emptyList(),
    val rotations: Map<Uri, Int> = emptyMap(),
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val orientation: PdfOrientation = PdfOrientation.AUTO,
    val margin: PdfMargin = PdfMargin.SMALL,
    val fitMode: PdfFitMode = PdfFitMode.FIT_INSIDE,
    val quality: PdfImageQuality = PdfImageQuality.HIGH,
    val limitEnabled: Boolean = false,
    val targetMaxKbText: String = "200",
    val inlineError: String? = null,
    val result: ToolResult? = null,
    val saveStatus: String? = null
)

class ImagesToPdfViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = ImagesToPdf()
    private val runner = ToolRunner(application.applicationContext)
    val progressState: StateFlow<ProgressState> = runner.state

    private val _uiState = MutableStateFlow(ImagesToPdfUiState())
    val uiState: StateFlow<ImagesToPdfUiState> = _uiState.asStateFlow()

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val resolver = getApplication<Application>().contentResolver
        val added = uris.map { readFileInfo(resolver, it) }
        _uiState.update { it.copy(files = it.files + added, inlineError = null, saveStatus = null) }
    }

    fun clearFiles() {
        _uiState.update { it.copy(files = emptyList(), rotations = emptyMap(), inlineError = null, saveStatus = null) }
    }

    fun rotatePage(index: Int) {
        _uiState.update { state ->
            val file = state.files.getOrNull(index) ?: return@update state
            val next = ((state.rotations[file.uri] ?: 0) + 90) % 360
            state.copy(rotations = state.rotations + (file.uri to next))
        }
    }

    fun removeFile(index: Int) {
        _uiState.update { state ->
            if (index !in state.files.indices) return@update state
            state.copy(files = state.files.toMutableList().apply { removeAt(index) })
        }
    }

    fun moveUp(index: Int) {
        _uiState.update { state ->
            if (index <= 0 || index >= state.files.size) return@update state
            state.copy(
                files = state.files.toMutableList().apply {
                    val item = removeAt(index)
                    add(index - 1, item)
                }
            )
        }
    }

    fun moveDown(index: Int) {
        _uiState.update { state ->
            if (index < 0 || index >= state.files.lastIndex) return@update state
            state.copy(
                files = state.files.toMutableList().apply {
                    val item = removeAt(index)
                    add(index + 1, item)
                }
            )
        }
    }

    fun setPageSize(size: PdfPageSize) {
        _uiState.update { it.copy(pageSize = size) }
    }

    fun setOrientation(orientation: PdfOrientation) {
        _uiState.update { it.copy(orientation = orientation) }
    }

    fun setMargin(margin: PdfMargin) {
        _uiState.update { it.copy(margin = margin) }
    }

    fun setFitMode(fitMode: PdfFitMode) {
        _uiState.update { it.copy(fitMode = fitMode) }
    }

    fun setQuality(quality: PdfImageQuality) {
        _uiState.update { it.copy(quality = quality) }
    }

    fun setLimitEnabled(enabled: Boolean) {
        _uiState.update { it.copy(limitEnabled = enabled, inlineError = null) }
    }

    fun setTargetMaxKb(text: String) {
        _uiState.update { it.copy(targetMaxKbText = text.filter { ch -> ch.isDigit() }, inlineError = null) }
    }

    fun createPdf() {
        val current = _uiState.value
        if (current.files.isEmpty()) {
            _uiState.update { it.copy(inlineError = "Please select at least one image first.") }
            return
        }

        val maxKb: Int? = if (current.limitEnabled) {
            val parsed = current.targetMaxKbText.toIntOrNull()
            if (parsed == null || parsed <= 0) {
                _uiState.update { it.copy(inlineError = "Enter a valid PDF max size in KB.") }
                return
            }
            parsed
        } else {
            null
        }

        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        val filesSnapshot = current.files
        val originalTotal = filesSnapshot.sumOf { it.sizeBytes }

        _uiState.update { it.copy(inlineError = null, result = null, saveStatus = null) }

        val options = ImagesToPdfOptions(
            pageSize = current.pageSize,
            orientation = current.orientation,
            margin = current.margin,
            fitMode = current.fitMode,
            quality = current.quality,
            targetMaxKb = maxKb
        )

        runner.runTool(viewModelScope) {
            val rotationList = filesSnapshot.map { current.rotations[it.uri] ?: 0 }
            val pdfResult = engine.createPdf(
                context = appContext,
                imageUris = filesSnapshot.map { it.uri },
                options = options,
                pageRotationsDegrees = rotationList,
                onProgress = { pct, label -> reportProgress(pct, label) }
            )

            val firstBase = filesSnapshot.first().displayName.substringBeforeLast('.').ifBlank { "pages" }
            val fileName = if (filesSnapshot.size == 1) "$firstBase.pdf" else "${firstBase}_${filesSnapshot.size}pages.pdf"
            val savedUri = FileSaver.saveToDownloads(
                context = appContext,
                bytes = pdfResult.bytes,
                fileName = fileName,
                mimeType = "application/pdf",
                onPartialUriCreated = { partial -> trackPartialOutput(partial) }
            )
            val savedInfo = readFileInfo(resolver, savedUri)
            val msg = buildString {
                append("${pdfResult.pageCount} ${if (pdfResult.pageCount == 1) "page" else "pages"} • ${current.pageSize.label}")
                if (!pdfResult.note.isNullOrBlank()) {
                    append(" • ${pdfResult.note}")
                }
            }
            val toolResult = ToolResult(
                outputUri = savedUri,
                originalSizeBytes = originalTotal,
                newSizeBytes = savedInfo.sizeBytes.takeIf { it > 0L } ?: pdfResult.bytes.size.toLong(),
                message = msg,
                mimeType = "application/pdf",
                displayName = savedInfo.displayName
            )
            _uiState.update { it.copy(result = toolResult) }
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
