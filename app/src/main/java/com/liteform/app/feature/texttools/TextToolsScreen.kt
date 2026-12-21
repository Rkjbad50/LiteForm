package com.liteform.app.feature.texttools

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liteform.app.AppTokens
import com.liteform.app.appLineColor
import com.liteform.app.appOkColor
import com.liteform.app.appOkSoftColor
import com.liteform.app.appSurface2Color
import com.liteform.app.appText2Color
import com.liteform.app.appText3Color
import com.liteform.app.core.files.pdfMimeTypes
import com.liteform.app.core.files.rememberSinglePdfPicker
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.engine.text.JsonOutputMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextToolsScreen(
    onBack: () -> Unit,
    vm: TextToolsViewModel = viewModel()
) {
    val context = LocalContext.current
    val ui by vm.uiState.collectAsState()

    val pickTxt = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.loadTextFile(uri)
    }

    val pickPdf = rememberSinglePdfPicker { uri ->
        if (uri != null) vm.loadPdfFile(uri)
    }

    val wordCount = if (ui.outputText.isBlank()) 0 else ui.outputText.trim().split(Regex("\\s+")).size

    ToolScaffold(
        title = "Text to Markdown or JSON",
        onBack = onBack,
        showDivider = false,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = appLineColor())
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = { vm.copyOutput(context) },
                            enabled = ui.outputText.isNotBlank(),
                            shape = AppTokens.ButtonShape,
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = vm::saveOutput,
                            enabled = ui.outputText.isNotBlank(),
                            shape = AppTokens.ButtonShape,
                            modifier = Modifier.weight(1f).height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save .${ui.outputFormat.extension}", style = MaterialTheme.typography.labelLarge)
                        }
                        Surface(
                            shape = AppTokens.ButtonShape,
                            color = appSurface2Color(),
                            modifier = Modifier.size(50.dp)
                        ) {
                            IconButton(
                                enabled = ui.outputText.isNotBlank(),
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, ui.outputText)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share text"))
                                }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Source selector
            SegmentedRow(
                options = TextSourceMode.entries.map { it.label },
                selectedIndex = TextSourceMode.entries.indexOf(ui.sourceMode),
                onSelect = { vm.setSourceMode(TextSourceMode.entries[it]) }
            )

            when (ui.sourceMode) {
                TextSourceMode.PASTE -> {
                    OutlinedTextField(
                        value = ui.inputText,
                        onValueChange = vm::setInputText,
                        label = { Text("Your text") },
                        placeholder = { Text("Paste notes here…") },
                        shape = AppTokens.FieldShape,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 220.dp)
                    )
                }

                TextSourceMode.TXT_FILE -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppTokens.CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, appLineColor())
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                text = ui.sourceLabel ?: "Open a .txt file",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = { pickTxt.launch(arrayOf("text/plain", "text/*")) },
                                shape = AppTokens.ButtonShape
                            ) {
                                Text("Choose .txt file")
                            }
                        }
                    }
                }

                TextSourceMode.PDF -> {
                    OutlinedTextField(
                        value = ui.pdfPageRange,
                        onValueChange = vm::setPdfPageRange,
                        label = { Text("Page range (optional, e.g. 1-5)") },
                        singleLine = true,
                        shape = AppTokens.FieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppTokens.CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, appLineColor())
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                text = ui.sourceLabel ?: "Read text from a PDF",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Scanned PDFs without selectable text need OCR (coming later).",
                                style = MaterialTheme.typography.bodySmall,
                                color = appText3Color()
                            )
                            Button(
                                onClick = { pickPdf.launch(pdfMimeTypes) },
                                shape = AppTokens.ButtonShape
                            ) {
                                Text("Choose PDF")
                            }
                        }
                    }
                }
            }

            if (ui.isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Extracting text…", style = MaterialTheme.typography.bodySmall, color = appText2Color())
                }
            }

            // Output format selector
            Text(
                text = "Convert to",
                style = MaterialTheme.typography.titleSmall,
                color = appText2Color(),
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
            SegmentedRow(
                options = TextOutputFormat.entries.map { it.label },
                selectedIndex = TextOutputFormat.entries.indexOf(ui.outputFormat),
                onSelect = { vm.setOutputFormat(TextOutputFormat.entries[it]) }
            )

            if (ui.outputFormat == TextOutputFormat.MARKDOWN) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppTokens.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, appLineColor())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-detect headings & lists", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text("Joins wrapped lines into paragraphs", style = MaterialTheme.typography.bodySmall, color = appText3Color())
                        }
                        Switch(checked = ui.autoDetectMarkdown, onCheckedChange = vm::setAutoDetectMarkdown)
                    }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JsonOutputMode.entries.forEach { mode ->
                        val selected = ui.jsonMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setJsonMode(mode) },
                            shape = CircleShape,
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = appLineColor(),
                                selectedBorderColor = MaterialTheme.colorScheme.primary,
                                borderWidth = 1.5.dp,
                                selectedBorderWidth = 1.5.dp
                            ),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            label = { Text(mode.label, style = MaterialTheme.typography.titleSmall) }
                        )
                    }
                }
            }

            // Messages
            if (!ui.infoMessage.isNullOrBlank()) {
                Surface(shape = AppTokens.FieldShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        Text(ui.infoMessage!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (!ui.errorMessage.isNullOrBlank()) {
                Surface(shape = AppTokens.FieldShape, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(19.dp))
                        Text(ui.errorMessage!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
            if (!ui.statusMessage.isNullOrBlank()) {
                Surface(shape = AppTokens.FieldShape, color = appOkSoftColor(), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = ui.statusMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = appOkColor(),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Result preview box
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Result", style = MaterialTheme.typography.titleSmall, color = appText2Color())
                if (wordCount > 0) {
                    Text("$wordCount words", style = MaterialTheme.typography.bodySmall, color = appText3Color())
                }
            }
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 280.dp),
                shape = AppTokens.FieldShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, appLineColor())
            ) {
                val preview = ui.outputText.ifBlank { "Your converted result appears here." }
                Text(
                    text = preview,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = if (ui.outputText.isBlank()) appText3Color() else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppTokens.FieldShape)
            .background(appSurface2Color())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val active = idx == selectedIndex
            Surface(
                onClick = { onSelect(idx) },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(11.dp),
                color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                shadowElevation = if (active) 1.dp else 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) MaterialTheme.colorScheme.onSurface else appText2Color()
                    )
                }
            }
        }
    }
}
