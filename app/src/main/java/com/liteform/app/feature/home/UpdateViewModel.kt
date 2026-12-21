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

enum class UpdatePhase {
    IDLE, CHECKING, AVAILABLE
}

data class UpdateUiState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    /** Latest known update — retained after dismissing so the Home "Update" pill can reopen it. */
    val info: UpdateInfo? = null,
    /** One-shot message for a Toast (manual check results / errors). Consumed via [consumeMessage]. */
    val message: String? = null
)

/**
 * Update notifier driven by the latest GitHub Release of Rkjbad50/LiteForm.
 * It only *checks* for a newer version and opens the release page in the
 * browser — it never downloads an APK and never installs anything itself.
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
        if (_uiState.value.phase == UpdatePhase.CHECKING) return
        runningJob?.cancel()
        _uiState.update { it.copy(phase = UpdatePhase.CHECKING) }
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

    fun cancelChecking() {
        runningJob?.cancel()
        runningJob = null
        _uiState.update { it.copy(phase = UpdatePhase.IDLE) }
    }

    /** Dismisses the dialog but keeps [UpdateUiState.info] so the Home pill can reopen it. */
    fun dismissDialog() {
        _uiState.update { it.copy(phase = UpdatePhase.IDLE) }
    }

    fun showAvailableDialog() {
        if (_uiState.value.info != null && _uiState.value.phase == UpdatePhase.IDLE) {
            _uiState.update { it.copy(phase = UpdatePhase.AVAILABLE) }
        }
    }

    /** Opens the GitHub release page in the user's browser to download the update manually. */
    fun openReleasePage() {
        val info = _uiState.value.info ?: return
        val opened = UpdateChecker.openReleasePage(appContext, info.htmlUrl)
        if (!opened) {
            _uiState.update { it.copy(message = "Couldn't open the release page. Please try again.") }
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
