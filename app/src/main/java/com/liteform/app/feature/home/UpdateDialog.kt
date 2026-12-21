package com.liteform.app.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liteform.app.AppTokens
import com.liteform.app.core.files.formatFileSize
import com.liteform.app.core.update.UpdateInfo

@Composable
fun CheckingUpdateDialog(onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = { /* use Cancel */ },
        title = { Text("Checking for updates") },
        text = {
            Column {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Contacting GitHub for the latest LiteForm release…",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

@Composable
fun UpdateAvailableDialog(
    info: UpdateInfo,
    currentVersion: String,
    onLater: () -> Unit,
    onDownload: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("LiteForm ${info.latestVersion} is available") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "You're on version $currentVersion.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (info.asset.sizeBytes > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Download size: ${formatFileSize(info.asset.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val notes = cleanReleaseNotes(info.notes)
                if (notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(text = notes, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDownload, shape = AppTokens.ButtonShape) {
                Text("Download & install")
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("Later") }
        }
    )
}

@Composable
fun UpdateDownloadingDialog(percent: Int, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = { /* use Cancel */ },
        title = { Text("Downloading update…") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
                Text(
                    text = if (percent > 0) "$percent%" else "Please wait…",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

@Composable
fun UpdateReadyDialog(
    info: UpdateInfo,
    onLater: () -> Unit,
    onInstall: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("LiteForm ${info.latestVersion} downloaded") },
        text = {
            Text(
                text = "The update is ready to install. Your files and settings remain unchanged; the app will restart after updating.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(onClick = onInstall, shape = AppTokens.ButtonShape) {
                Text("Install now")
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("Later") }
        }
    )
}

/** Trims release notes for display: drops heading markers and caps length. */
private fun cleanReleaseNotes(notes: String): String {
    val cleaned = notes.lineSequence()
        .map { line -> line.trim().removePrefix("#").trim() }
        .filter { it.isNotBlank() }
        .joinToString("\n")
    return if (cleaned.length > 600) cleaned.take(600).trimEnd() + "…" else cleaned
}
