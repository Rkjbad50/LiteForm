package com.liteform.app.core.work

import android.net.Uri

data class ToolResult(
    val outputUri: Uri,
    val originalSizeBytes: Long,
    val newSizeBytes: Long,
    val message: String,
    val mimeType: String = "application/octet-stream",
    val displayName: String = "output"
)
