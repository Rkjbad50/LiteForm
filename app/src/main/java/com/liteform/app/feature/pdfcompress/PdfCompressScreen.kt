package com.liteform.app.feature.pdfcompress

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liteform.app.AppTokens
import com.liteform.app.appLineColor
import com.liteform.app.appOkColor
import com.liteform.app.appOkSoftColor
import com.liteform.app.appText2Color
import com.liteform.app.appText3Color
import com.liteform.app.appWarnColor
import com.liteform.app.appWarnSoftColor
import com.liteform.app.core.files.FileSaver
import com.liteform.app.core.files.formatFileSize
import com.liteform.app.core.files.openOutputFile
import com.liteform.app.core.files.pdfMimeTypes
import com.liteform.app.core.files.rememberSinglePdfPicker
import com.liteform.app.core.files.shareOutputFile
import com.liteform.app.core.ui.FilePickerCard
import com.liteform.app.core.ui.ProgressSheetOverlay
import com.liteform.app.core.ui.ResultCard
import com.liteform.app.core.ui.SizeRuler
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.core.work.ProgressState
import com.liteform.app.engine.pdf.PdfCompressMode

private val targetPresets = listOf("200" to "200 KB", "500" to "500 KB", "1000" to "1 MB", "2000" to "2 MB")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfCompressScreen(
    onBack: () -> Unit,
    vm: PdfCompressViewModel = viewModel()
) {
    val context = LocalContext.current
    val ui by vm.uiState.collectAsState()
    val progress by vm.progressState.collectAsState()
    val isRunning = progress is ProgressState.Running

    var showResultView by rememberSaveable { mutableStateOf(false) }
    var showExtremeConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(progress) {
        if (progress is ProgressState.Done && ui.result != null) {
            showResultView = true
        }
    }

    val pickPdf = rememberSinglePdfPicker { uri ->
        if (uri != null) vm.setFile(uri)
    }

    val res = ui.result
    if (showResultView && res != null) {
        BackHandler { showResultView = false }
        PdfCompressResultView(
            ui = ui,
            onClose = {
                showResultView = false
                onBack()
            },
            onOpen = { openOutputFile(context, res.outputUri, res.mimeType) },
            onShare = { shareOutputFile(context, res.outputUri, res.mimeType) },
            onSaveAgain = { vm.saveAgain(res) }
        )
        return
    }

    val maxKbInt = ui.targetMaxKbText.toIntOrNull()?.coerceAtLeast(1) ?: 500

    Box(modifier = Modifier.fillMaxSize()) {
        ToolScaffold(
            title = "Compress PDF",
            onBack = onBack,
            showDivider = false,
            bottomBar = {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = appLineColor())
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val meta = if (ui.file == null) {
                                "Add a PDF to continue"
                            } else if (ui.targetEnabled) {
                                "Target max $maxKbInt KB • ${FileSaver.OUTPUT_FOLDER_DISPLAY}"
                            } else {
                                "${ui.mode.label} • ${FileSaver.OUTPUT_FOLDER_DISPLAY}"
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = appText2Color(),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    if (!ui.targetEnabled && ui.mode == PdfCompressMode.EXTREME) {
                                        showExtremeConfirm = true
                                    } else {
                                        vm.compressPdf()
                                    }
                                },
                                enabled = ui.file != null && !isRunning,
                                shape = AppTokens.ButtonShape,
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Text("Compress PDF", style = MaterialTheme.typography.labelLarge)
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val selectedFile = ui.file
                if (selectedFile == null) {
                    FilePickerCard(
                        title = "PDF",
                        files = emptyList(),
                        emptyTitle = "Add a PDF",
                        emptySubtitle = "Works with scanned notes and text PDFs.",
                        emptyButtonLabel = "Choose PDF",
                        emptyIcon = Icons.Rounded.PictureAsPdf,
                        onAddClick = { pickPdf.launch(pdfMimeTypes) },
                        onRemove = {},
                        onMoveUp = {},
                        onMoveDown = {}
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, appLineColor())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AppTokens.PdfTileBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PictureAsPdf,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedFile.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatFileSize(selectedFile.sizeBytes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = appText3Color()
                                )
                            }
                            IconButton(onClick = vm::clearFile, enabled = !isRunning) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove PDF",
                                    tint = appText3Color()
                                )
                            }
                        }
                    }
                }

                // Target size toggle
                Text(
                    text = "Size limit",
                    style = MaterialTheme.typography.titleSmall,
                    color = appText2Color(),
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppTokens.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, appLineColor())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reach a target size",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tries Recommended → Strong → Extreme",
                                style = MaterialTheme.typography.bodySmall,
                                color = appText3Color()
                            )
                        }
                        Switch(
                            checked = ui.targetEnabled,
                            onCheckedChange = vm::setTargetEnabled,
                            enabled = !isRunning
                        )
                    }
                }

                AnimatedVisibility(visible = ui.targetEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppTokens.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, appLineColor())
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                                SizeRuler(minKb = 0, maxKb = maxKbInt)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            targetPresets.forEach { (kb, label) ->
                                val selected = ui.targetMaxKbText == kb
                                FilterChip(
                                    selected = selected,
                                    onClick = { vm.setTargetMaxKb(kb) },
                                    enabled = !isRunning,
                                    shape = CircleShape,
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = !isRunning,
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
                                    label = { Text(label, style = MaterialTheme.typography.titleSmall) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = ui.targetMaxKbText,
                            onValueChange = vm::setTargetMaxKb,
                            label = { Text("Maximum size") },
                            suffix = { Text("KB", color = appText3Color()) },
                            singleLine = true,
                            enabled = !isRunning,
                            shape = AppTokens.FieldShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Manual compression level radio cards
                AnimatedVisibility(visible = !ui.targetEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Compression",
                            style = MaterialTheme.typography.titleSmall,
                            color = appText2Color(),
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                        PdfCompressMode.entries.forEach { mode ->
                            val selected = ui.mode == mode
                            Surface(
                                onClick = { if (!isRunning) vm.setMode(mode) },
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = 1.5.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else appLineColor()
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                            )
                                            .then(
                                                if (!selected) {
                                                    Modifier.padding(0.dp)
                                                } else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.onPrimary)
                                            )
                                        } else {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color.Transparent,
                                                border = BorderStroke(2.dp, appText3Color()),
                                                modifier = Modifier.size(20.dp)
                                            ) {}
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (mode == PdfCompressMode.RECOMMENDED) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surface
                                                ) {
                                                    Text(
                                                        text = "Best balance",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = mode.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = appText2Color()
                                        )
                                    }
                                }
                            }
                        }

                        if (ui.mode == PdfCompressMode.EXTREME) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppTokens.FieldShape,
                                color = appWarnSoftColor()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = appWarnColor(),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Extreme converts every page into an image. Text will no longer be selectable or searchable.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = appWarnColor()
                                    )
                                }
                            }
                        }
                    }
                }

                val errorText = ui.inlineError ?: (progress as? ProgressState.Failed)?.message
                if (!errorText.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppTokens.FieldShape,
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (showExtremeConfirm) {
            AlertDialog(
                onDismissRequest = { showExtremeConfirm = false },
                title = { Text("Use Extreme compression?") },
                text = {
                    Text("Every page will be rendered as an image at 100 DPI. Text inside the PDF will no longer be selectable or searchable.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showExtremeConfirm = false
                            vm.compressPdf()
                        },
                        shape = AppTokens.ButtonShape
                    ) {
                        Text("Continue")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showExtremeConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        val running = progress as? ProgressState.Running
        ProgressSheetOverlay(
            visible = running != null,
            title = "Compressing PDF",
            percent = running?.percent ?: 0,
            label = running?.label ?: "",
            onCancel = vm::cancelRun
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfCompressResultView(
    ui: PdfCompressUiState,
    onClose: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSaveAgain: () -> Unit
) {
    val result = ui.result ?: return
    var popTrigger by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { popTrigger = true }
    val scale by animateFloatAsState(
        targetValue = if (popTrigger) 1f else 0.45f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "checkPop"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = appLineColor())
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Button(
                            onClick = onClose,
                            shape = AppTokens.ButtonShape,
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text("Done", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = appOkSoftColor(),
                    modifier = Modifier.size(72.dp).scale(scale)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = appOkColor(),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                Text(
                    text = if (ui.alreadyOptimized) "Already optimized" else "PDF compressed",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = result.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = appText2Color(),
                    textAlign = TextAlign.Center
                )
            }

            if (!ui.saveStatus.isNullOrBlank()) {
                Text(
                    text = ui.saveStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            ResultCard(
                result = result,
                rulerMinKb = if (ui.targetEnabled) 0 else null,
                rulerMaxKb = if (ui.targetEnabled) ui.targetMaxKbText.toIntOrNull() else null,
                onOpen = onOpen,
                onShare = onShare,
                onSaveAgain = onSaveAgain
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
