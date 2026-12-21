package com.liteform.app.feature.imagecompress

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
import com.liteform.app.engine.image.CompressFormat
import com.liteform.app.engine.image.ImageCompressor
import com.liteform.app.engine.image.resolveActualFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

enum class CompressMode(val label: String) {
    TARGET_SIZE("Target size"),
    QUALITY("Quality")
}

data class ImageCompressUiState(
    val files: List<FileInfo> = emptyList(),
    val mode: CompressMode = CompressMode.TARGET_SIZE,
    val format: CompressFormat = CompressFormat.SAME,
    val targetMaxKbText: String = "50",
    val targetMinKbText: String = "",
    val quality: Int = 80,
    val maxWidthText: String = "",
    val maxHeightText: String = "",
    val keepExif: Boolean = false,
    val inlineError: String? = null,
    val results: List<ToolResult> = emptyList(),
    val saveAllStatus: String? = null
)

class ImageCompressViewModel(application: Application) : AndroidViewModel(application) {

    private val compressor = ImageCompressor()
    private val runner = ToolRunner(application.applicationContext)
    val progressState: StateFlow<ProgressState> = runner.state

    private val _uiState = MutableStateFlow(ImageCompressUiState())
    val uiState: StateFlow<ImageCompressUiState> = _uiState.asStateFlow()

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

    fun setMode(mode: CompressMode) {
        _uiState.update { it.copy(mode = mode, inlineError = null) }
    }

    fun setFormat(format: CompressFormat) {
        _uiState.update { it.copy(format = format) }
    }

    fun setTargetMaxKb(text: String) {
        _uiState.update { it.copy(targetMaxKbText = text.filter { ch -> ch.isDigit() }, inlineError = null) }
    }

    fun setTargetMinKb(text: String) {
        _uiState.update { it.copy(targetMinKbText = text.filter { ch -> ch.isDigit() }, inlineError = null) }
    }

    fun setQuality(quality: Int) {
        _uiState.update { it.copy(quality = quality.coerceIn(30, 100)) }
    }

    fun setMaxWidth(text: String) {
        _uiState.update { it.copy(maxWidthText = text.filter { ch -> ch.isDigit() }) }
    }

    fun setMaxHeight(text: String) {
        _uiState.update { it.copy(maxHeightText = text.filter { ch -> ch.isDigit() }) }
    }

    fun setKeepExif(keep: Boolean) {
        _uiState.update { it.copy(keepExif = keep) }
    }

    fun compressAll() {
        val current = _uiState.value
        if (current.files.isEmpty()) {
            _uiState.update { it.copy(inlineError = "Please select at least one image first.") }
            return
        }

        val maxKb: Int?
        val minKb: Int?
        if (current.mode == CompressMode.TARGET_SIZE) {
            maxKb = current.targetMaxKbText.toIntOrNull()
            if (maxKb == null || maxKb <= 0) {
                _uiState.update { it.copy(inlineError = "Enter a valid target max KB (greater than 0).") }
                return
            }
            minKb = current.targetMinKbText.takeIf { it.isNotBlank() }?.toIntOrNull()
            if (minKb != null && minKb > maxKb) {
                _uiState.update { it.copy(inlineError = "Minimum KB cannot be greater than maximum KB.") }
                return
            }
        } else {
            maxKb = null
            minKb = null
        }

        val maxW = current.maxWidthText.takeIf { it.isNotBlank() }?.toIntOrNull()?.takeIf { it > 0 }
        val maxH = current.maxHeightText.takeIf { it.isNotBlank() }?.toIntOrNull()?.takeIf { it > 0 }
        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        val filesSnapshot = current.files

        _uiState.update { it.copy(inlineError = null, results = emptyList(), saveAllStatus = null) }

        runner.runTool(viewModelScope) {
            val completed = mutableListOf<ToolResult>()
            val total = filesSnapshot.size

            filesSnapshot.forEachIndexed { index, file ->
                coroutineContext.ensureActive()
                val basePercent = (index * 100) / total
                reportProgress(basePercent, "Compressing ${index + 1}/$total: ${file.displayName}")

                val actualFormat = resolveActualFormat(current.format, file.mimeType, file.displayName)
                val compressed = compressor.compress(
                    contentResolver = resolver,
                    input = file.uri,
                    targetMaxKb = maxKb,
                    targetMinKb = minKb,
                    fixedQuality = current.quality,
                    format = actualFormat,
                    maxWidthPx = maxW,
                    maxHeightPx = maxH,
                    keepExif = current.keepExif && actualFormat == CompressFormat.JPEG,
                    cacheDir = appContext.cacheDir,
                    isCancelled = { false }
                )

                coroutineContext.ensureActive()
                val outName = buildOutputName(file.displayName, actualFormat.extension)
                val savedUri = FileSaver.saveToDownloads(
                    context = appContext,
                    bytes = compressed.bytes,
                    fileName = outName,
                    mimeType = actualFormat.mimeType,
                    onPartialUriCreated = { partialUri -> trackPartialOutput(partialUri) }
                )
                val savedInfo = readFileInfo(resolver, savedUri)
                val details = buildString {
                    append("${compressed.width}×${compressed.height} px • ${actualFormat.label}")
                    if (actualFormat != CompressFormat.PNG) {
                        append(" • Q${compressed.qualityUsed}")
                    }
                    if (!compressed.note.isNullOrBlank()) {
                        append(" • ${compressed.note}")
                    }
                }
                completed.add(
                    ToolResult(
                        outputUri = savedUri,
                        originalSizeBytes = file.sizeBytes,
                        newSizeBytes = savedInfo.sizeBytes.takeIf { it > 0L } ?: compressed.bytes.size.toLong(),
                        message = details,
                        mimeType = actualFormat.mimeType,
                        displayName = savedInfo.displayName
                    )
                )
                reportProgress(((index + 1) * 100) / total, "Saved ${index + 1}/$total")
            }

            _uiState.update { it.copy(results = completed) }
            if (completed.size == 1) {
                completed.first()
            } else {
                val origTotal = completed.sumOf { it.originalSizeBytes }
                val newTotal = completed.sumOf { it.newSizeBytes }
                ToolResult(
                    outputUri = completed.last().outputUri,
                    originalSizeBytes = origTotal,
                    newSizeBytes = newTotal,
                    message = "Compressed and saved ${completed.size} images to Downloads.",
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
                _uiState.update { it.copy(saveAllStatus = "Saved another copy of ${result.displayName} to Downloads.") }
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
            var savedCount = 0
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
                    savedCount++
                } catch (_: Exception) {
                    // Continue saving remaining files.
                }
            }
            _uiState.update {
                it.copy(saveAllStatus = "Saved $savedCount/${items.size} extra copies to Downloads.")
            }
        }
    }

    fun cancelRun() {
        runner.cancel(resetToIdle = false)
    }

    private fun buildOutputName(originalName: String, extension: String): String {
        val base = originalName.substringBeforeLast('.').ifBlank { "image" }
        return "${base}_compressed.$extension"
    }

    override fun onCleared() {
        runner.cancel(resetToIdle = false)
        super.onCleared()
    }
}
