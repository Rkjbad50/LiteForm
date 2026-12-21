package com.liteform.app.core.work

sealed interface ProgressState {
    data object Idle : ProgressState
    data class Running(val percent: Int, val label: String) : ProgressState
    data class Done(val result: ToolResult) : ProgressState
    data class Failed(val message: String) : ProgressState
}
