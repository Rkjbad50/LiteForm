package com.liteform.app.feature.imageconvert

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
import com.liteform.app.engine.image.ImageConverter
import com.liteform.app.engine.image.OutputImageFormat
import com.liteform.app.engine.image.ResizeMode
import com.liteform.app.engine.image.ResizeSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

data class ImageConvertUiState(
    val files: List<FileInfo> = emptyList(),
    val supportedFormats: List<OutputImageFormat> = emptyList(),
    val format: OutputImageFormat = OutputImageFormat.JPEG,
    val quality: Int = 85,
    val resizeMode: ResizeMode = ResizeMode.NONE,
    val widthText: String = "1200",
    val heightText: String = "1600",
    val keepAspectRatio: Boolean = true,
    val percent: Int = 50,
    val dpiText: String = "",
    val inlineError: String? = null,
    val results: List<ToolResult> = emptyList(),
    val saveAllStatus: String? = null
)

class ImageConvertViewModel(application: Application) : AndroidViewModel(application) {

    private val converter = ImageConverter()
    private val runner = ToolRunner(application.applicationContext)
    val progressState: StateFlow<ProgressState> = runner.state

    private val _uiState = MutableStateFlow(
        ImageConvertUiState(supportedFormats = converter.supportedFormats())
    )
    val uiState: StateFlow<ImageConvertUiState> = _uiState.asStateFlow()

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val resolver = getApplication<Application>().contentResolver
        val added = uris.map { readFileInfo(resolver, it) }
        _uiState.update { it.copy(files = it.files + added, inlineError = null, saveAllStatus = null) }
    }

    fun clearFiles() {
        _uiState.update { it.copy(files = emptyList(), inlineError = null, saveAllStatus = null) }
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

    fun setFormat(format: OutputImageFormat) {
        _uiState.update { it.copy(format = format, inlineError = null) }
    }

    fun setQuality(quality: Int) {
        _uiState.update { it.copy(quality = quality.coerceIn(30, 100)) }
    }

    fun setResizeMode(mode: ResizeMode) {
        _uiState.update { it.copy(resizeMode = mode, inlineError = null) }
    }

    fun setWidth(text: String) {
        _uiState.update { it.copy(widthText = text.filter { ch -> ch.isDigit() }, inlineError = null) }
    }

    fun setHeight(text: String) {
        _uiState.update { it.copy(heightText = text.filter { ch -> ch.isDigit() }, inlineError = null) }
    }

    fun setKeepAspectRatio(keep: Boolean) {
        _uiState.update { it.copy(keepAspectRatio = keep) }
    }

    fun setPercent(percent: Int) {
        _uiState.update { it.copy(percent = percent.coerceIn(10, 100)) }
    }

    fun setDpi(text: String) {
        _uiState.update { it.copy(dpiText = text.filter { ch -> ch.isDigit() }) }
    }

    fun convertAll() {
        val current = _uiState.value
        if (current.files.isEmpty()) {
            _uiState.update { it.copy(inlineError = "Please select at least one image first.") }
            return
        }

        val w = current.widthText.toIntOrNull()?.takeIf { it > 0 }
        val h = current.heightText.toIntOrNull()?.takeIf { it > 0 }
        if ((current.resizeMode == ResizeMode.EXACT_PX || current.resizeMode == ResizeMode.FIT_BOX) && w == null && h == null) {
            _uiState.update { it.copy(inlineError = "Enter a valid width or height in pixels.") }
            return
        }

        val dpi = if (current.format == OutputImageFormat.JPEG) {
            current.dpiText.takeIf { it.isNotBlank() }?.toIntOrNull()?.takeIf { it in 72..1200 }
        } else {
            null
        }

        val spec = ResizeSpec(
            mode = current.resizeMode,
            widthPx = w,
            heightPx = h,
            keepAspectRatio = current.keepAspectRatio,
            percent = current.percent
        )

        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        val snapshot = current.files
        _uiState.update { it.copy(inlineError = null, results = emptyList(), saveAllStatus = null) }

        runner.runTool(viewModelScope) {
            val completed = mutableListOf<ToolResult>()
            val total = snapshot.size

            snapshot.forEachIndexed { index, file ->
                coroutineContext.ensureActive()
                reportProgress((index * 100) / total, "Converting ${index + 1}/$total: ${file.displayName}")

                val converted = converter.convert(
                    contentResolver = resolver,
                    input = file.uri,
                    format = current.format,
                    quality = current.quality,
                    resizeSpec = spec,
                    jpegDpi = dpi
                )

                coroutineContext.ensureActive()
                // Keep original name, change extension, never overwrite.
                val base = file.displayName.substringBeforeLast('.').ifBlank { "image" }
                val outputName = "$base.${current.format.extension}"
                val savedUri = FileSaver.saveToDownloads(
                    context = appContext,
                    bytes = converted.bytes,
                    fileName = outputName,
                    mimeType = current.format.mimeType,
                    onPartialUriCreated = { partial -> trackPartialOutput(partial) }
                )
                val savedInfo = readFileInfo(resolver, savedUri)
                val details = buildString {
                    append("${converted.width}×${converted.height} px • ${current.format.label}")
                    if (dpi != null) append(" • $dpi DPI")
                }
                completed.add(
                    ToolResult(
                        outputUri = savedUri,
                        originalSizeBytes = file.sizeBytes,
                        newSizeBytes = savedInfo.sizeBytes.takeIf { it > 0L } ?: converted.bytes.size.toLong(),
                        message = details,
                        mimeType = current.format.mimeType,
                        displayName = savedInfo.displayName
                    )
                )
                reportProgress(((index + 1) * 100) / total, "Saved ${index + 1}/$total")
            }

            _uiState.update { it.copy(results = completed) }
            if (completed.size == 1) {
                completed.first()
            } else {
                ToolResult(
                    outputUri = completed.last().outputUri,
                    originalSizeBytes = completed.sumOf { it.originalSizeBytes },
                    newSizeBytes = completed.sumOf { it.newSizeBytes },
                    message = "Converted ${completed.size} images to ${current.format.label}.",
                    mimeType = current.format.mimeType,
                    displayName = "${completed.size} images"
                )
            }
        }
    }

    fun saveAgainSingle(result: ToolResult) {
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
                _uiState.update { it.copy(saveAllStatus = "Saved another copy of ${result.displayName}.") }
            } catch (_: CancellationException) {
                // ignore
            } catch (_: Exception) {
                _uiState.update { it.copy(saveAllStatus = "Could not save another copy.") }
            }
        }
    }

    fun saveAllCopies() {
        val items = _uiState.value.results
        if (items.isEmpty()) return
        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        viewModelScope.launch(Dispatchers.IO) {
            var count = 0
            for (item in items) {
                try {
                    val stream = resolver.openInputStream(item.outputUri) ?: continue
                    stream.use { input ->
                        FileSaver.saveToDownloads(
                            context = appContext,
                            inputStream = input,
                            fileName = item.displayName,
                            mimeType = item.mimeType
                        )
                    }
                    count++
                } catch (_: Exception) {
                    // keep going
                }
            }
            _uiState.update { it.copy(saveAllStatus = "Saved $count/${items.size} extra copies.") }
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
