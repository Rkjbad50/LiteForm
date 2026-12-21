package com.liteform.app.feature.pdfunlock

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
import com.liteform.app.engine.pdf.PdfSecurityAction
import com.liteform.app.engine.pdf.PdfUnlocker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PdfUnlockUiState(
    val file: FileInfo? = null,
    val action: PdfSecurityAction = PdfSecurityAction.UNLOCK,
    val password: String = "",
    val inlineError: String? = null,
    val result: ToolResult? = null,
    val saveStatus: String? = null
)

class PdfUnlockViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = PdfUnlocker()
    private val runner = ToolRunner(application.applicationContext)
    val progressState: StateFlow<ProgressState> = runner.state

    private val _uiState = MutableStateFlow(PdfUnlockUiState())
    val uiState: StateFlow<PdfUnlockUiState> = _uiState.asStateFlow()

    fun setFile(uri: Uri) {
        val info = readFileInfo(getApplication<Application>().contentResolver, uri)
        _uiState.update { it.copy(file = info, inlineError = null, result = null, saveStatus = null) }
    }

    fun clearFile() {
        _uiState.update { it.copy(file = null, password = "", inlineError = null, result = null, saveStatus = null) }
    }

    fun setAction(action: PdfSecurityAction) {
        _uiState.update { it.copy(action = action, inlineError = null) }
    }

    fun setPassword(password: String) {
        _uiState.update { it.copy(password = password, inlineError = null) }
    }

    fun runAction() {
        val current = _uiState.value
        val file = current.file
        if (file == null) {
            _uiState.update { it.copy(inlineError = "Please select a PDF first.") }
            return
        }
        if (current.password.isEmpty()) {
            val msg = if (current.action == PdfSecurityAction.UNLOCK) {
                "Enter the password to unlock this PDF."
            } else {
                "Enter a password to protect this PDF."
            }
            _uiState.update { it.copy(inlineError = msg) }
            return
        }

        val appContext = getApplication<Application>().applicationContext
        val resolver = appContext.contentResolver
        val pwdSnapshot = current.password
        val action = current.action

        _uiState.update { it.copy(inlineError = null, result = null, saveStatus = null) }

        runner.runTool(viewModelScope) {
            reportProgress(25, if (action == PdfSecurityAction.UNLOCK) "Unlocking PDF…" else "Protecting PDF…")
            val res = if (action == PdfSecurityAction.UNLOCK) {
                engine.unlock(appContext, file.uri, pwdSnapshot)
            } else {
                engine.protect(appContext, file.uri, pwdSnapshot)
            }

            reportProgress(80, "Saving PDF…")
            val base = file.displayName.substringBeforeLast('.').ifBlank { "document" }
            val suffix = if (action == PdfSecurityAction.UNLOCK) "unlocked" else "protected"
            val savedUri = FileSaver.saveToDownloads(
                context = appContext,
                bytes = res.bytes,
                fileName = "${base}_$suffix.pdf",
                mimeType = "application/pdf",
                onPartialUriCreated = { partial -> trackPartialOutput(partial) }
            )
            val savedInfo = readFileInfo(resolver, savedUri)
            val toolResult = ToolResult(
                outputUri = savedUri,
                originalSizeBytes = res.originalSizeBytes,
                newSizeBytes = savedInfo.sizeBytes.takeIf { it > 0L } ?: res.bytes.size.toLong(),
                message = "${res.pageCount} ${if (res.pageCount == 1) "page" else "pages"} • ${res.encryptionNote}",
                mimeType = "application/pdf",
                displayName = savedInfo.displayName
            )
            // Clear password from memory immediately after success.
            _uiState.update { it.copy(password = "", result = toolResult) }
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
        _uiState.update { it.copy(password = "") }
        runner.cancel(resetToIdle = false)
        super.onCleared()
    }
}
