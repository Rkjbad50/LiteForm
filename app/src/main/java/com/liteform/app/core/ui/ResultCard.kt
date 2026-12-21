package com.liteform.app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liteform.app.AppTokens
import com.liteform.app.appLineColor
import com.liteform.app.appOkColor
import com.liteform.app.appOkSoftColor
import com.liteform.app.appSurface2Color
import com.liteform.app.appText3Color
import com.liteform.app.core.files.FileSaver
import com.liteform.app.core.files.formatFileSize
import com.liteform.app.core.work.ToolResult

@Composable
fun ResultCard(
    result: ToolResult,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSaveAgain: () -> Unit,
    modifier: Modifier = Modifier,
    rulerMinKb: Int? = null,
    rulerMaxKb: Int? = null
) {
    val okBg = appOkSoftColor()
    val okFg = appOkColor()

    val savedBytes = result.originalSizeBytes - result.newSizeBytes
    val savedPercentText = if (result.originalSizeBytes > 0L) {
        val pct = (savedBytes * 100.0) / result.originalSizeBytes.toDouble()
        if (pct >= 0) {
            String.format(java.util.Locale.US, "%.0f%% smaller", pct)
        } else {
            String.format(java.util.Locale.US, "+%.0f%% larger", -pct)
        }
    } else {
        "Saved"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppTokens.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, appLineColor())
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileThumbnail(
                    uri = result.outputUri,
                    mimeType = result.mimeType,
                    size = 52.dp,
                    cornerRadius = 12.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = okFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = result.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = result.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = appText3Color(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Before -> After comparison strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Text(
                            text = "Before",
                            style = MaterialTheme.typography.bodySmall,
                            color = appText3Color()
                        )
                        Text(
                            text = formatFileSize(result.originalSizeBytes),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = appText3Color(),
                        modifier = Modifier
                            .padding(top = 14.dp)
                            .size(18.dp)
                    )
                    Column {
                        Text(
                            text = "After",
                            style = MaterialTheme.typography.bodySmall,
                            color = appText3Color()
                        )
                        Text(
                            text = formatFileSize(result.newSizeBytes),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = okBg
                ) {
                    Text(
                        text = savedPercentText,
                        style = MaterialTheme.typography.labelMedium,
                        color = okFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Signature Size Ruler when target KB was used!
            if (rulerMaxKb != null && rulerMaxKb > 0) {
                Spacer(modifier = Modifier.height(12.dp))
                SizeRuler(
                    minKb = rulerMinKb ?: 0,
                    maxKb = rulerMaxKb,
                    actualKb = result.newSizeBytes / 1000.0
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = appText3Color(),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = FileSaver.OUTPUT_FOLDER_DISPLAY,
                    style = MaterialTheme.typography.bodySmall,
                    color = appText3Color()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onOpen,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = AppTokens.ButtonShape
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Open", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onShare,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = AppTokens.ButtonShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Share", style = MaterialTheme.typography.labelLarge)
                }
                Surface(
                    shape = AppTokens.ButtonShape,
                    color = appSurface2Color(),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(onClick = onSaveAgain) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Save another copy",
                            tint = appText3Color(),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}
