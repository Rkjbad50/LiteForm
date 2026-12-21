package com.liteform.app.feature.presets

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import com.liteform.app.engine.image.ImageResizer
import com.liteform.app.engine.image.ResizeMode
import com.liteform.app.engine.image.ResizeSpec
import com.liteform.app.engine.pdf.PdfCompressMode
import com.liteform.app.engine.pdf.PdfCompressor
import com.liteform.app.presets.ExamPreset
import com.liteform.app.presets.ExamPresetItem
import com.liteform.app.presets.PresetRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.UUID

data class PresetCheckItem(
    val title: String,
    val detail: String,
    val passed: Boolean
)

data class PresetsUiState(
    val exams: List<ExamPreset> = emptyList(),
    val selectedExam: ExamPreset? = null,
    val selectedItem: ExamPresetItem? = null,
    val pickedFile: FileInfo? = null,
    val checks: List<PresetCheckItem> = emptyList(),
    val result: ToolResult? = null,
    val inlineError: String? = null,
    val saveStatus: String? = null
)

class PresetsViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = PresetRepository(application.applicationContext)
    private val imageCompressor = ImageCompressor()
    private val imageResizer = ImageResizer()
    private val pdfCompressor = PdfCompressor()
    private val runner = ToolRunner(application.applicationContext)
    val progressState: StateFlow<ProgressState> = runner.state

    private val _uiState = MutableStateFlow(PresetsUiState(exams = repo.loadAll()))
    val uiState: StateFlow<PresetsUiState> = _uiState.asStateFlow()

    fun refreshExams() {
        val loaded = repo.loadAll()
        _uiState.update { it.copy(exams = loaded) }
    }

    fun selectExam(exam: ExamPreset) {
        _uiState.update {
            it.copy(
                selectedExam = exam,
                selectedItem = null,
                pickedFile = null,
                checks = emptyList(),
                result = null,
                inlineError = null,
                saveStatus = null
            )
        }
    }

    fun selectItem(item: ExamPresetItem) {
        _uiState.update {
            it.copy(
                selectedItem = item,
                pickedFile = null,
                checks = emptyList(),
                result = null,
                inlineError = null,
                saveStatus = null
            )
        }
    }

    fun navigateUp(): Boolean {
        val s = _uiState.value
        return when {
            s.selectedItem != null -> {
                _uiState.update {
                    it.copy(selectedItem = null, pickedFile = null, checks = emptyList(), result = null, inlineError = null)
                }
                true
            }
            s.selectedExam != null -> {
                _uiState.update { it.copy(selectedExam = null, inlineError = null) }
                true
            }
            else -> false
        }
    }

    fun setPickedFile(uri: Uri) {
        val info = readFileInfo(getApplication<Application>().contentResolver, uri)
        _uiState.update { it.copy(pickedFile = info, checks = emptyList(), result = null, inlineError = null, saveStatus = null) }
    }

    fun clearPickedFile() {
        _uiState.update { it.copy(pickedFile = null, checks = emptyList(), result = null, inlineError = null) }
    }

    fun saveCustomPreset(
        existingId: String?,
        examName: String,
        itemLabel: String,
        isPdf: Boolean,
        minKb: Int?,
        maxKb: Int,
        widthPx: Int?,
        heightPx: Int?,
        format: String
    ) {
        val id = existingId ?: "user_${UUID.randomUUID().toString().take(8)}"
        val item = ExamPresetItem(
            id = "${id}_item",
            label = itemLabel.ifBlank { if (isPdf) "Document PDF" else "Photo" },
            type = if (isPdf) "pdf" else "image",
            maxKb = maxKb.coerceAtLeast(1),
            minKb = minKb?.takeIf { it > 0 && it < maxKb },
            widthPx = if (isPdf) null else widthPx?.takeIf { it > 0 },
            heightPx = if (isPdf) null else heightPx?.takeIf { it > 0 },
            allowedFormats = listOf(if (isPdf) "PDF" else format.ifBlank { "JPEG" }),
            notes = "Custom preset"
        )
        val preset = ExamPreset(
            id = id,
            name = examName.trim().ifBlank { "My Exam" },
            notes = "Saved on this device",
            items = listOf(item),
            isUserCreated = true
        )
        repo.saveUserPreset(preset)
        refreshExams()
    }

    fun deleteCustomPreset(id: String) {
        repo.deleteUserPreset(id)
        refreshExams()
    }

    fun processPreset() {
        val current = _uiState.value
        val item = current.selectedItem ?: return
        val file = current.pickedFile
        if (file == null) {
            _uiState.update { it.copy(inlineError = "Please select a file first.") }
            return
        }

        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        _uiState.update { it.copy(inlineError = null, checks = emptyList(), result = null, saveStatus = null) }

        runner.runTool(viewModelScope) {
            if (item.type.equals("pdf", ignoreCase = true)) {
                reportProgress(25, "Fitting PDF to ${item.maxKb} KB…")
                val pdfRes = pdfCompressor.compress(
                    context = appContext,
                    inputUri = file.uri,
                    mode = PdfCompressMode.RECOMMENDED,
                    targetMaxKb = item.maxKb,
                    onProgress = { pct, label -> reportProgress(pct, label) }
                )
                val base = file.displayName.substringBeforeLast('.').ifBlank { "document" }
                val savedUri = FileSaver.saveToDownloads(
                    context = appContext,
                    bytes = pdfRes.bytes,
                    fileName = "${base}_${item.label.replace(" ", "_").lowercase()}.pdf",
                    mimeType = "application/pdf",
                    onPartialUriCreated = { partial -> trackPartialOutput(partial) }
                )
                val outSizeBytes = pdfRes.bytes.size.toLong()
                val outKb = outSizeBytes / 1000.0
                val sizeOk = outKb <= item.maxKb && (item.minKb == null || outKb >= item.minKb)
                val checks = listOf(
                    PresetCheckItem(
                        title = "File size",
                        detail = if (item.minKb != null) {
                            "${"%.1f".format(outKb)} KB (allowed ${item.minKb}–${item.maxKb} KB)"
                        } else {
                            "${"%.1f".format(outKb)} KB (max ${item.maxKb} KB)"
                        },
                        passed = sizeOk
                    ),
                    PresetCheckItem(
                        title = "Format",
                        detail = "PDF",
                        passed = true
                    )
                )
                val toolRes = ToolResult(
                    outputUri = savedUri,
                    originalSizeBytes = file.sizeBytes,
                    newSizeBytes = outSizeBytes,
                    message = if (sizeOk) "Ready to upload" else "Best effort saved (${pdfRes.note ?: ""})",
                    mimeType = "application/pdf",
                    displayName = readFileInfo(resolver, savedUri).displayName
                )
                _uiState.update { it.copy(checks = checks, result = toolRes) }
                toolRes
            } else {
                reportProgress(20, "Resizing & compressing image…")
                val targetFormat = when (item.allowedFormats.firstOrNull()?.uppercase()) {
                    "WEBP" -> CompressFormat.WEBP
                    "PNG" -> CompressFormat.PNG
                    else -> CompressFormat.JPEG
                }

                // If exact dimensions are set, resize first to exact W×H and save temporary JPEG/PNG for compressor.
                val compressed = imageCompressor.compress(
                    contentResolver = resolver,
                    input = file.uri,
                    targetMaxKb = item.maxKb,
                    targetMinKb = item.minKb,
                    format = targetFormat,
                    maxWidthPx = item.widthPx,
                    maxHeightPx = item.heightPx,
                    keepExif = false
                )

                var finalBytes = compressed.bytes
                var finalW = compressed.width
                var finalH = compressed.height

                // Ensure exact WxH if both specified and aspect differed slightly.
                if (item.widthPx != null && item.heightPx != null &&
                    (compressed.width != item.widthPx || compressed.height != item.heightPx)
                ) {
                    val bmp = BitmapFactory.decodeByteArray(compressed.bytes, 0, compressed.bytes.size)
                    if (bmp != null) {
                        val exact = imageResizer.resize(
                            bmp,
                            ResizeSpec(
                                mode = ResizeMode.EXACT_PX,
                                widthPx = item.widthPx,
                                heightPx = item.heightPx,
                                keepAspectRatio = false
                            )
                        )
                        try {
                            val baos = ByteArrayOutputStream()
                            val fmt = if (targetFormat == CompressFormat.PNG) {
                                Bitmap.CompressFormat.PNG
                            } else if (targetFormat == CompressFormat.WEBP) {
                                @Suppress("DEPRECATION")
                                Bitmap.CompressFormat.WEBP
                            } else {
                                Bitmap.CompressFormat.JPEG
                            }
                            exact.compress(fmt, compressed.qualityUsed.coerceIn(30, 95), baos)
                            val candidate = baos.toByteArray()
                            if (candidate.size <= item.maxKb * 1000) {
                                finalBytes = candidate
                                finalW = exact.width
                                finalH = exact.height
                            }
                        } finally {
                            if (exact !== bmp) exact.recycle()
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                }

                val base = file.displayName.substringBeforeLast('.').ifBlank { "photo" }
                val savedUri = FileSaver.saveToDownloads(
                    context = appContext,
                    bytes = finalBytes,
                    fileName = "${base}_${item.label.replace(" ", "_").lowercase()}.${targetFormat.extension}",
                    mimeType = targetFormat.mimeType,
                    onPartialUriCreated = { partial -> trackPartialOutput(partial) }
                )
                val outSizeBytes = finalBytes.size.toLong()
                val outKb = outSizeBytes / 1000.0
                val sizeOk = outKb <= item.maxKb && (item.minKb == null || outKb >= item.minKb)
                val dimOk = (item.widthPx == null || finalW == item.widthPx) &&
                    (item.heightPx == null || finalH == item.heightPx)

                val checks = buildList {
                    add(
                        PresetCheckItem(
                            title = "File size",
                            detail = if (item.minKb != null) {
                                "${"%.1f".format(outKb)} KB (allowed ${item.minKb}–${item.maxKb} KB)"
                            } else {
                                "${"%.1f".format(outKb)} KB (max ${item.maxKb} KB)"
                            },
                            passed = sizeOk
                        )
                    )
                    if (item.widthPx != null || item.heightPx != null) {
                        add(
                            PresetCheckItem(
                                title = "Dimensions",
                                detail = "${finalW} × ${finalH} px" + if (item.widthPx != null && item.heightPx != null) {
                                    " (target ${item.widthPx} × ${item.heightPx})"
                                } else "",
                                passed = dimOk
                            )
                        )
                    }
                    add(
                        PresetCheckItem(
                            title = "Format",
                            detail = targetFormat.label,
                            passed = true
                        )
                    )
                }

                val toolRes = ToolResult(
                    outputUri = savedUri,
                    originalSizeBytes = file.sizeBytes,
                    newSizeBytes = outSizeBytes,
                    message = if (checks.all { it.passed }) "Ready to upload. All checks passed." else "Saved. Check highlighted rules below.",
                    mimeType = targetFormat.mimeType,
                    displayName = readFileInfo(resolver, savedUri).displayName
                )
                _uiState.update { it.copy(checks = checks, result = toolRes) }
                toolRes
            }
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
