package com.liteform.app.feature.texttools

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liteform.app.core.files.FileSaver
import com.liteform.app.core.files.readFileInfo
import com.liteform.app.engine.text.JsonOutputMode
import com.liteform.app.engine.text.PdfTextExtractor
import com.liteform.app.engine.text.TextToJson
import com.liteform.app.engine.text.TextToMarkdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class TextSourceMode(val label: String) {
    PASTE("Paste"),
    TXT_FILE("Text file"),
    PDF("From PDF")
}

enum class TextOutputFormat(val label: String, val extension: String, val mimeType: String) {
    MARKDOWN("Markdown", "md", "text/markdown"),
    JSON("JSON", "json", "application/json")
}

data class TextToolsUiState(
    val sourceMode: TextSourceMode = TextSourceMode.PASTE,
    val outputFormat: TextOutputFormat = TextOutputFormat.MARKDOWN,
    val inputText: String = "",
    val autoDetectMarkdown: Boolean = true,
    val jsonMode: JsonOutputMode = JsonOutputMode.LINES,
    val pdfPageRange: String = "",
    val sourceLabel: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val statusMessage: String? = null,
    val outputText: String = ""
)

class TextToolsViewModel(application: Application) : AndroidViewModel(application) {

    private val mdConverter = TextToMarkdown()
    private val jsonConverter = TextToJson()
    private val pdfExtractor = PdfTextExtractor()

    private val _uiState = MutableStateFlow(TextToolsUiState())
    val uiState: StateFlow<TextToolsUiState> = _uiState.asStateFlow()

    fun setSourceMode(mode: TextSourceMode) {
        _uiState.update { it.copy(sourceMode = mode, errorMessage = null, infoMessage = null, statusMessage = null) }
    }

    fun setOutputFormat(format: TextOutputFormat) {
        _uiState.update { s ->
            recompute(s.copy(outputFormat = format, statusMessage = null))
        }
    }

    fun setInputText(text: String) {
        _uiState.update { s ->
            recompute(s.copy(inputText = text, errorMessage = null, infoMessage = null, statusMessage = null))
        }
    }

    fun setAutoDetectMarkdown(enabled: Boolean) {
        _uiState.update { s ->
            recompute(s.copy(autoDetectMarkdown = enabled, statusMessage = null))
        }
    }

    fun setJsonMode(mode: JsonOutputMode) {
        _uiState.update { s ->
            recompute(s.copy(jsonMode = mode, statusMessage = null))
        }
    }

    fun setPdfPageRange(range: String) {
        _uiState.update { it.copy(pdfPageRange = range, errorMessage = null) }
    }

    fun loadTextFile(uri: Uri) {
        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null, statusMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val info = readFileInfo(resolver, uri)
                val text = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: throw IllegalStateException("Could not open the selected text file.")
                _uiState.update { s ->
                    recompute(
                        s.copy(
                            inputText = text,
                            sourceLabel = info.displayName,
                            isLoading = false,
                            errorMessage = null
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "Could not read this file.")
                }
            }
        }
    }

    fun loadPdfFile(uri: Uri) {
        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        val range = _uiState.value.pdfPageRange
        _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null, statusMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val info = readFileInfo(resolver, uri)
                val extracted = pdfExtractor.extract(appContext, uri, range)
                if (extracted.looksScanned) {
                    _uiState.update { s ->
                        recompute(
                            s.copy(
                                inputText = "",
                                sourceLabel = info.displayName,
                                isLoading = false,
                                infoMessage = "This PDF looks scanned (no selectable text found). OCR is planned for a later update."
                            )
                        )
                    }
                } else {
                    _uiState.update { s ->
                        recompute(
                            s.copy(
                                inputText = extracted.text,
                                sourceLabel = "${info.displayName} (${extracted.totalPages} pages)",
                                isLoading = false,
                                errorMessage = null,
                                infoMessage = null
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "Could not extract text from PDF.")
                }
            }
        }
    }

    fun copyOutput(context: Context) {
        val out = _uiState.value.outputText
        if (out.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Nothing to copy yet. Add some text first.") }
            return
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("LiteForm", out))
        _uiState.update { it.copy(statusMessage = "Copied to clipboard.", errorMessage = null) }
    }

    fun saveOutput() {
        val current = _uiState.value
        if (current.outputText.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Nothing to save yet. Add some text first.") }
            return
        }
        if (current.outputFormat == TextOutputFormat.JSON) {
            try {
                JSONObject(current.outputText)
            } catch (_: Exception) {
                _uiState.update { it.copy(errorMessage = "Generated JSON could not be validated.") }
                return
            }
        }

        val appContext = getApplication<Application>().applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val baseName = current.sourceLabel
                    ?.substringBeforeLast('.')
                    ?.substringBefore(" (")
                    ?.ifBlank { "notes" }
                    ?: "notes"
                val fileName = "$baseName.${current.outputFormat.extension}"
                val uri = FileSaver.saveToDownloads(
                    context = appContext,
                    bytes = current.outputText.toByteArray(Charsets.UTF_8),
                    fileName = fileName,
                    mimeType = current.outputFormat.mimeType
                )
                val saved = readFileInfo(appContext.contentResolver, uri)
                _uiState.update {
                    it.copy(
                        statusMessage = "Saved ${saved.displayName} in ${FileSaver.OUTPUT_FOLDER_DISPLAY}.",
                        errorMessage = null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "Could not save output file.")
                }
            }
        }
    }

    private fun recompute(state: TextToolsUiState): TextToolsUiState {
        val output = when (state.outputFormat) {
            TextOutputFormat.MARKDOWN -> mdConverter.convert(state.inputText, state.autoDetectMarkdown)
            TextOutputFormat.JSON -> {
                if (state.inputText.isBlank()) ""
                else jsonConverter.convert(state.inputText, state.jsonMode)
            }
        }
        return state.copy(outputText = output)
    }
}
