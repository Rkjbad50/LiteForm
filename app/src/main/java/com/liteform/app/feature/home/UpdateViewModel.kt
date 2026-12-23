package com.liteform.app.feature.home

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.liteform.app.core.update.UpdateCheckCache
import com.liteform.app.core.update.UpdateChecker
import com.liteform.app.core.update.UpdateInfo
import com.liteform.app.core.update.isUpdateCheckDue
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
    /**
     * Latest known update. Set in the background by silent checks; retained
     * after dismissing a dialog so the passive Home "Update" pill can reopen it.
     * A non-null info with phase IDLE never shows a dialog by itself.
     */
    val info: UpdateInfo? = null,
    /** One-shot message for a Toast (manual check results / errors). Consumed via [consumeMessage]. */
    val message: String? = null
)

/**
 * Update notifier driven by the latest GitHub Release of Rkjbad50/LiteForm.
 *
 * Two deliberately different paths:
 *  - **Silent (background)** check ([checkForUpdate] with manual = false): runs at
 *    most once per 24 hours (persisted in [UpdateCheckCache]), only ever loads or
 *    refreshes the cached result, and never shows a dialog — it surfaces purely
 *    as the passive "Update" pill on Home. Called on Home entry, but the
 *    24h throttle plus the per-session guard make re-entering Home (e.g. coming
 *    back from a tool) a no-network, no-popup no-op.
 *  - **Manual** check (About -> "Check for updates"): bypasses the throttle,
 *    shows progress, and an available update opens the dialog — because the
 *    user explicitly asked for it.
 *
 * It only ever contacts GitHub; user files are never uploaded. It never
 * downloads or installs anything itself.
 */
class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val cache = UpdateCheckCache(appContext)

    private val _uiState = MutableStateFlow(UpdateUiState(info = cache.loadInfo()))
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var runningJob: Job? = null

    /** True once a silent check has been attempted in this process session. */
    private var silentCheckAttemptedThisSession = false

    val currentVersion: String = UpdateChecker.currentVersionName(appContext)

    fun checkForUpdate(manual: Boolean) {
        if (manual) checkManually() else checkSilently()
    }

    /** Background check: throttled to once per 24h, never shows UI (no dialog/progress). */
    private fun checkSilently() {
        if (silentCheckAttemptedThisSession) {
            // Re-entering Home in the same session: just reflect the cached
            // result in the pill state — no network, no popup.
            _uiState.update { it.copy(info = it.info ?: cache.loadInfo(), phase = UpdatePhase.IDLE) }
            return
        }
        silentCheckAttemptedThisSession = true

        if (!isUpdateCheckDue(cache.lastCheckAtMillis, System.currentTimeMillis())) {
            _uiState.update { it.copy(info = cache.loadInfo(), phase = UpdatePhase.IDLE) }
            return
        }
        if (runningJob?.isActive == true) return
        runningJob = viewModelScope.launch {
            try {
                val info = UpdateChecker.fetchLatestUpdate(currentVersion)
                cache.saveChecked(info, System.currentTimeMillis())
                // Background result only: stay IDLE so no dialog appears.
                // The Home pill picks `info` up passively.
                _uiState.update { it.copy(phase = UpdatePhase.IDLE, info = info) }
            } catch (e: CancellationException) {
                // Leave last-check untouched so a later cold start may retry.
            } catch (_: Exception) {
                // Silent failure: no UI, no timestamp update (retry next cold start).
                _uiState.update { it.copy(phase = UpdatePhase.IDLE, info = cache.loadInfo()) }
            }
        }
    }

    /** User-initiated check: bypasses the 24h throttle and may show the dialog. */
    private fun checkManually() {
        if (_uiState.value.phase == UpdatePhase.CHECKING) return
        runningJob?.cancel()
        _uiState.update { it.copy(phase = UpdatePhase.CHECKING) }
        runningJob = viewModelScope.launch {
            try {
                val info = UpdateChecker.fetchLatestUpdate(currentVersion)
                cache.saveChecked(info, System.currentTimeMillis())
                silentCheckAttemptedThisSession = true
                if (info != null) {
                    _uiState.update { it.copy(phase = UpdatePhase.AVAILABLE, info = info) }
                } else {
                    _uiState.update { it.copy(phase = UpdatePhase.IDLE, info = null) }
                    _uiState.update {
                        it.copy(message = "You're on the latest version ($currentVersion)")
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(phase = UpdatePhase.IDLE) }
            } catch (_: Exception) {
                _uiState.update { it.copy(phase = UpdatePhase.IDLE) }
                _uiState.update { it.copy(message = "Couldn't check for updates. Check your connection and try again.") }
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
