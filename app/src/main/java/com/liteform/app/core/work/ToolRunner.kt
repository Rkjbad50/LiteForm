package com.liteform.app.core.work

import android.content.Context
import android.net.Uri
import com.liteform.app.core.files.FileSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import java.io.IOException

interface ToolRunContext {
    fun reportProgress(percent: Int, label: String)
    fun trackPartialOutput(uri: Uri)
}

class ToolRunner(private val appContext: Context) {

    private val _state = MutableStateFlow<ProgressState>(ProgressState.Idle)
    val state: StateFlow<ProgressState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private val partialOutputs = mutableListOf<Uri>()

    fun runTool(
        scope: CoroutineScope,
        block: suspend ToolRunContext.() -> ToolResult
    ) {
        cancel(resetToIdle = false)
        partialOutputs.clear()
        _state.value = ProgressState.Running(percent = 0, label = "Starting…")

        val runContext = object : ToolRunContext {
            override fun reportProgress(percent: Int, label: String) {
                val clamped = percent.coerceIn(0, 100)
                _state.value = ProgressState.Running(percent = clamped, label = label)
            }

            override fun trackPartialOutput(uri: Uri) {
                synchronized(partialOutputs) {
                    partialOutputs.add(uri)
                }
            }
        }

        activeJob = scope.launch(Dispatchers.IO) {
            try {
                val result = runContext.block()
                synchronized(partialOutputs) {
                    partialOutputs.clear()
                }
                _state.value = ProgressState.Done(result)
            } catch (_: CancellationException) {
                cleanupPartialOutputs()
                _state.value = ProgressState.Failed("Cancelled.")
            } catch (_: OutOfMemoryError) {
                cleanupPartialOutputs()
                _state.value = ProgressState.Failed(
                    "Not enough memory to process this file. Try a smaller file."
                )
            } catch (_: FileNotFoundException) {
                cleanupPartialOutputs()
                _state.value = ProgressState.Failed(
                    "Could not open the selected file. It may have been moved or deleted."
                )
            } catch (e: IOException) {
                cleanupPartialOutputs()
                _state.value = ProgressState.Failed(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "Could not read or save the file. It may be corrupted."
                )
            } catch (e: Exception) {
                cleanupPartialOutputs()
                _state.value = ProgressState.Failed(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "Something went wrong while processing the file."
                )
            } finally {
                activeJob = null
            }
        }
    }

    fun cancel(resetToIdle: Boolean = false) {
        val job = activeJob
        activeJob = null
        job?.cancel()
        cleanupPartialOutputs()
        if (resetToIdle) {
            _state.value = ProgressState.Idle
        }
    }

    fun reset() {
        cancel(resetToIdle = true)
    }

    private fun cleanupPartialOutputs() {
        val toDelete = synchronized(partialOutputs) {
            val copy = partialOutputs.toList()
            partialOutputs.clear()
            copy
        }
        toDelete.forEach { uri ->
            FileSaver.deleteOutput(appContext, uri)
        }
    }
}
