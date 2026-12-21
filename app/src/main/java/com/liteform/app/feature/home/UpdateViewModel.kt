package com.liteform.app.feature.home

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liteform.app.core.update.UpdateChecker
import com.liteform.app.core.update.UpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class UpdatePhase {
    IDLE, CHECKING, AVAILABLE, DOWNLOADING, DOWNLOADED
}

data class UpdateUiState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    /** Latest known update — retained after dismissing so the Home "Update" pill can reopen it. */
    val info: UpdateInfo? = null,
    val percent: Int = 0,
    /** One-shot message for a Toast (manual check results / errors). Consumed via [consumeMessage]. */
    val message: String? = null,
    val downloadedFile: File? = null
)

/**
 * In-app updater driven by the latest GitHub Release of Rkjbad50/LiteForm.
 * Only ever contacts GitHub; user files are never uploaded.
 */
class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext

    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var runningJob: Job? = null

    val currentVersion: String = UpdateChecker.currentVersionName(appContext)

    /** [manual] checks surface "up to date"/error feedback; silent checks fail quietly. */
    fun checkForUpdate(manual: Boolean) {
        if (_uiState.value.phase == UpdatePhase.CHECKING ||
            _uiState.value.phase == UpdatePhase.DOWNLOADING
        ) return
        runningJob?.cancel()
        _uiState.update { it.copy(phase = UpdatePhase.CHECKING, percent = 0) }
        runningJob = viewModelScope.launch {
            try {
                val info = UpdateChecker.fetchLatestUpdate(currentVersion)
                if (info != null) {
                    _uiState.update { it.copy(phase = UpdatePhase.AVAILABLE, info = info) }
                } else {
                    _uiState.update { it.copy(phase = UpdatePhase.IDLE, info = null) }
                    if (manual) {
                        _uiState.update {
                            it.copy(message = "You're on the latest version ($currentVersion)")
                        }
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(phase = UpdatePhase.IDLE) }
            } catch (_: Exception) {
                _uiState.update { it.copy(phase = UpdatePhase.IDLE) }
                if (manual) {
                    _uiState.update { it.copy(message = "Couldn't check for updates. Check your connection and try again.") }
                }
            }
        }
    }

    fun downloadUpdate() {
        val info = _uiState.value.info ?: return
        if (_uiState.value.phase == UpdatePhase.DOWNLOADING) return
        runningJob?.cancel()
        _uiState.update { it.copy(phase = UpdatePhase.DOWNLOADING, percent = 0) }
        runningJob = viewModelScope.launch {
            try {
                val file = UpdateChecker.downloadApk(appContext, info) { percent ->
                    _uiState.update { state ->
                        if (state.phase == UpdatePhase.DOWNLOADING && percent != state.percent) {
                            state.copy(percent = percent)
                        } else state
                    }
                }
                _uiState.update {
                    it.copy(phase = UpdatePhase.DOWNLOADED, percent = 100, downloadedFile = file)
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(phase = UpdatePhase.AVAILABLE, percent = 0) }
            } catch (_: Exception) {
                _uiState.update { it.copy(phase = UpdatePhase.AVAILABLE, percent = 0) }
                _uiState.update { it.copy(message = "Download failed. Please try again.") }
            }
        }
    }

    fun cancelRunning() {
        runningJob?.cancel()
        runningJob = null
        _uiState.update { state ->
            when (state.phase) {
                UpdatePhase.DOWNLOADING -> state.copy(phase = UpdatePhase.AVAILABLE, percent = 0)
                UpdatePhase.CHECKING -> state.copy(phase = UpdatePhase.IDLE)
                else -> state
            }
        }
    }

    /** Dismisses the dialog but keeps [UpdateUiState.info] so the Home pill can reopen it. */
    fun dismissDialog() {
        if (_uiState.value.phase == UpdatePhase.DOWNLOADING) return
        _uiState.update { it.copy(phase = UpdatePhase.IDLE) }
    }

    fun showAvailableDialog() {
        if (_uiState.value.info != null && _uiState.value.phase == UpdatePhase.IDLE) {
            _uiState.update { it.copy(phase = UpdatePhase.AVAILABLE) }
        }
    }

    /** Starts installation, or sends the user to Settings first if installs aren't allowed yet. */
    fun installDownloaded(file: File) {
        if (!UpdateChecker.canRequestInstalls(appContext)) {
            UpdateChecker.openInstallPermissionSettings(appContext)
            _uiState.update {
                it.copy(message = "Allow LiteForm to install apps, then return here and tap Install again.")
            }
            return
        }
        val opened = UpdateChecker.openInstaller(appContext, file)
        if (opened) {
            dismissDialog()
        } else {
            _uiState.update { it.copy(message = "Couldn't open the installer. Please try again.") }
        }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }

    override fun onCleared() {
        runningJob?.cancel()
        super.onCleared()
    }
}
