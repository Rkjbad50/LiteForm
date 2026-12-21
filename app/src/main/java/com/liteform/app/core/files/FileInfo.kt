package com.liteform.app.core.files

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns

data class FileInfo(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String
)

fun readFileInfo(contentResolver: ContentResolver, uri: Uri): FileInfo {
    var displayName: String? = null
    var sizeBytes = -1L

    try {
        contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    displayName = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    sizeBytes = cursor.getLong(sizeIndex)
                }
            }
        }
    } catch (_: Exception) {
        // Fallback below if provider does not support querying columns.
    }

    if (sizeBytes < 0L) {
        sizeBytes = try {
            contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    val safeSize = if (sizeBytes < 0L) 0L else sizeBytes
    val safeName = displayName?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "file"

    val rawMimeType = try {
        contentResolver.getType(uri)
    } catch (_: Exception) {
        null
    }
    val mimeType = if (!rawMimeType.isNullOrBlank() && rawMimeType != "application/octet-stream") {
        rawMimeType
    } else {
        inferMimeTypeFromName(safeName)
    }

    return FileInfo(
        uri = uri,
        displayName = safeName,
        sizeBytes = safeSize,
        mimeType = mimeType
    )
}

private fun inferMimeTypeFromName(name: String): String {
    return when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "json" -> "application/json"
        else -> "application/octet-stream"
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1.0) return "$bytes B"
    val mb = kb / 1024.0
    if (mb < 1.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
    return String.format(java.util.Locale.US, "%.2f MB", mb)
}
