package com.liteform.app.feature.imagecompress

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liteform.app.AppTokens
import com.liteform.app.appLineColor
import com.liteform.app.appOkColor
import com.liteform.app.appOkSoftColor
import com.liteform.app.appSurface2Color
import com.liteform.app.appText2Color
import com.liteform.app.appText3Color
import com.liteform.app.core.files.FileSaver
import com.liteform.app.core.files.imagePickerRequest
import com.liteform.app.core.files.openOutputFile
import com.liteform.app.core.files.rememberMultipleImagePicker
import com.liteform.app.core.files.shareOutputFile
import com.liteform.app.core.ui.FilePickerCard
import com.liteform.app.core.ui.ProgressSheetOverlay
import com.liteform.app.core.ui.ResultCard
import com.liteform.app.core.ui.SizeRuler
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.core.work.ProgressState
import com.liteform.app.engine.image.CompressFormat

private data class KbPreset(val label: String, val min: String, val max: String)

private val kbPresets = listOf(
    KbPreset("20 to 50 KB", "20", "50"),
    KbPreset("10 to 20 KB", "10", "20"),
    KbPreset("Up to 100 KB", "", "100"),
    KbPreset("Up to 200 KB", "", "200")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageCompressScreen(
    onBack: () -> Unit,
    vm: ImageCompressViewModel = viewModel()
) {
    val context = LocalContext.current
    val ui by vm.uiState.collectAsState()
    val progress by vm.progressState.collectAsState()
    val isRunning = progress is ProgressState.Running

    var showResultView by rememberSaveable { mutableStateOf(false) }
    var limitDimensions by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(progress) {
        if (progress is ProgressState.Done && ui.results.isNotEmpty()) {
            showResultView = true
        }
    }

    val pickImages = rememberMultipleImagePicker { uris ->
        vm.addFiles(uris)
    }

    // Dedicated full-screen Result view once compression finishes
    if (showResultView && ui.results.isNotEmpty()) {
        BackHandler { showResultView = false }
        ImageCompressResultView(
            ui = ui,
            onClose = {
                showResultView = false
                onBack()
            },
            onOpen = { item -> openOutputFile(context, item.outputUri, item.mimeType) },
            onShare = { item -> shareOutputFile(context, item.outputUri, item.mimeType) },
            onSaveAgain = vm::saveAgainSingle,
            onSaveAll = vm::saveAllCopies
        )
        return
    }

    val minKbInt = ui.targetMinKbText.toIntOrNull() ?: 0
    val maxKbInt = ui.targetMaxKbText.toIntOrNull() ?: 50
    val rangeSummary = if (minKbInt > 0) "$minKbInt to $maxKbInt KB" else "Up to $maxKbInt KB"
    val canRun = ui.files.isNotEmpty() && !isRunning

    Box(modifier = Modifier.fillMaxSize()) {
        ToolScaffold(
            title = "Compress image",
            onBack = onBack,
            showDivider = false,
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = appLineColor())
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val metaText = if (ui.files.isEmpty()) {
                                "Add images to continue"
                            } else if (ui.mode == CompressMode.TARGET_SIZE) {
                                "${ui.files.size} ${if (ui.files.size == 1) "file" else "files"} • $rangeSummary • ${FileSaver.OUTPUT_FOLDER_DISPLAY}"
                            } else {
                                "${ui.files.size} ${if (ui.files.size == 1) "file" else "files"} • Quality ${ui.quality}% • ${FileSaver.OUTPUT_FOLDER_DISPLAY}"
                            }
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.bodySmall,
                                color = appText2Color(),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = vm::compressAll,
                                enabled = canRun,
                                shape = AppTokens.ButtonShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                val ctaText = when {
                                    ui.files.isEmpty() -> "Compress"
                                    ui.files.size == 1 -> "Compress 1 image"
                                    else -> "Compress ${ui.files.size} images"
                                }
                                Text(text = ctaText, style = MaterialTheme.typography.labelLarge)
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilePickerCard(
                    files = ui.files,
                    emptyTitle = "Add images",
                    emptySubtitle = "JPEG, PNG or WebP. Pick as many as you need.",
                    emptyButtonLabel = "Choose images",
                    emptyIcon = Icons.Rounded.AddPhotoAlternate,
                    addButtonLabel = "Add more",
                    onAddClick = { pickImages.launch(imagePickerRequest()) },
                    onClearAll = if (!isRunning) vm::clearFiles else null,
                    onRemove = vm::removeFile,
                    onMoveUp = vm::moveUp,
                    onMoveDown = vm::moveDown
                )

                // Method segmented switch
                SectionLabel(text = "Method")
                SegmentedRow(
                    options = CompressMode.entries.map { it.label },
                    selectedIndex = CompressMode.entries.indexOf(ui.mode),
                    enabled = !isRunning,
                    onSelect = { idx -> vm.setMode(CompressMode.entries[idx]) }
                )

                if (ui.mode == CompressMode.TARGET_SIZE) {
                    SectionLabel(text = "Allowed size", trailing = rangeSummary)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppTokens.CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, appLineColor())
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            SizeRuler(
                                minKb = minKbInt,
                                maxKb = maxKbInt.coerceAtLeast(1)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        kbPresets.forEach { preset ->
                            val selected = ui.targetMinKbText == preset.min && ui.targetMaxKbText == preset.max
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    vm.setTargetMinKb(preset.min)
                                    vm.setTargetMaxKb(preset.max)
                                },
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
                                label = {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = ui.targetMinKbText,
                            onValueChange = vm::setTargetMinKb,
                            label = { Text("Minimum") },
                            suffix = { Text("KB", color = appText3Color()) },
                            singleLine = true,
                            enabled = !isRunning,
                            shape = AppTokens.FieldShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = ui.targetMaxKbText,
                            onValueChange = vm::setTargetMaxKb,
                            label = { Text("Maximum") },
                            suffix = { Text("KB", color = appText3Color()) },
                            singleLine = true,
                            enabled = !isRunning,
                            shape = AppTokens.FieldShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    SectionLabel(text = "Quality", trailing = "${ui.quality}")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppTokens.CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, appLineColor())
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Smaller file",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${ui.quality}%",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = ui.quality.toFloat(),
                                onValueChange = { vm.setQuality(it.toInt()) },
                                valueRange = 30f..100f,
                                enabled = !isRunning
                            )
                            Text(
                                text = "Higher quality keeps more detail and makes the file bigger.",
                                style = MaterialTheme.typography.bodySmall,
                                color = appText3Color()
                            )
                        }
                    }
                }

                // Output section
                SectionLabel(text = "Output")
                SegmentedRow(
                    options = CompressFormat.entries.map { it.label },
                    selectedIndex = CompressFormat.entries.indexOf(ui.format),
                    enabled = !isRunning,
                    onSelect = { idx -> vm.setFormat(CompressFormat.entries[idx]) }
                )

                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppTokens.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, appLineColor())
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Limit width and height",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Shrinks large photos first",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = appText3Color()
                                )
                            }
                            Switch(
                                checked = limitDimensions,
                                onCheckedChange = {
                                    limitDimensions = it
                                    if (!it) {
                                        vm.setMaxWidth("")
                                        vm.setMaxHeight("")
                                    }
                                },
                                enabled = !isRunning
                            )
                        }

                        AnimatedVisibility(visible = limitDimensions) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                OutlinedTextField(
                                    value = ui.maxWidthText,
                                    onValueChange = vm::setMaxWidth,
                                    label = { Text("Width") },
                                    suffix = { Text("px", color = appText3Color()) },
                                    singleLine = true,
                                    enabled = !isRunning,
                                    shape = AppTokens.FieldShape,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = ui.maxHeightText,
                                    onValueChange = vm::setMaxHeight,
                                    label = { Text("Height") },
                                    suffix = { Text("px", color = appText3Color()) },
                                    singleLine = true,
                                    enabled = !isRunning,
                                    shape = AppTokens.FieldShape,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (ui.format == CompressFormat.JPEG || ui.format == CompressFormat.SAME) {
                            HorizontalDivider(color = appLineColor())
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Keep photo details (EXIF)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Date, camera and lens info",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = appText3Color()
                                    )
                                }
                                Switch(
                                    checked = ui.keepExif,
                                    onCheckedChange = vm::setKeepExif,
                                    enabled = !isRunning
                                )
                            }
                        }
                    }
                }

                // Inline or failure banner
                val errorText = ui.inlineError ?: (progress as? ProgressState.Failed)?.message
                if (!errorText.isNullOrBlank()) {
                    ErrorBanner(message = errorText)
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Sleek slide-up Progress Sheet while compressing
        val running = progress as? ProgressState.Running
        ProgressSheetOverlay(
            visible = running != null,
            title = "Compressing",
            percent = running?.percent ?: 0,
            label = running?.label ?: "",
            onCancel = vm::cancelRun
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageCompressResultView(
    ui: ImageCompressUiState,
    onClose: () -> Unit,
    onOpen: (com.liteform.app.core.work.ToolResult) -> Unit,
    onShare: (com.liteform.app.core.work.ToolResult) -> Unit,
    onSaveAgain: (com.liteform.app.core.work.ToolResult) -> Unit,
    onSaveAll: () -> Unit
) {
    var popTrigger by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { popTrigger = true }
    val scale by animateFloatAsState(
        targetValue = if (popTrigger) 1f else 0.45f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "checkPop"
    )

    val rulerMin = if (ui.mode == CompressMode.TARGET_SIZE) ui.targetMinKbText.toIntOrNull() ?: 0 else null
    val rulerMax = if (ui.mode == CompressMode.TARGET_SIZE) ui.targetMaxKbText.toIntOrNull() else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = appLineColor())
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = onClose,
                            shape = AppTokens.ButtonShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text(text = "Done", style = MaterialTheme.typography.labelLarge)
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
            // Animated hero check
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = appOkSoftColor(),
                    modifier = Modifier
                        .size(72.dp)
                        .scale(scale)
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
                    text = if (ui.results.size == 1) {
                        "Compressed 1 image"
                    } else {
                        "Compressed ${ui.results.size} images"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (ui.mode == CompressMode.TARGET_SIZE) {
                        "Saved in ${FileSaver.OUTPUT_FOLDER_DISPLAY}."
                    } else if (ui.format == CompressFormat.SAME) {
                        "Saved in original format at ${ui.quality}% quality."
                    } else if (ui.format == CompressFormat.PNG) {
                        "Saved as lossless PNG."
                    } else {
                        "Saved as ${ui.format.label} at ${ui.quality}% quality."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = appText2Color(),
                    textAlign = TextAlign.Center
                )
            }

            if (ui.results.size > 1) {
                OutlinedButton(
                    onClick = onSaveAll,
                    shape = AppTokens.ButtonShape,
                    border = BorderStroke(1.5.dp, appLineColor()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(text = "Save extra copy of all ${ui.results.size}")
                }
            }

            if (!ui.saveAllStatus.isNullOrBlank()) {
                Text(
                    text = ui.saveAllStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            ui.results.forEach { item ->
                ResultCard(
                    result = item,
                    rulerMinKb = rulerMin,
                    rulerMaxKb = rulerMax,
                    onOpen = { onOpen(item) },
                    onShare = { onShare(item) },
                    onSaveAgain = { onSaveAgain(item) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String, trailing: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, start = 4.dp, end = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = appText2Color()
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = appText3Color()
            )
        }
    }
}

@Composable
private fun SegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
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
            val selected = idx == selectedIndex
            Surface(
                onClick = { if (enabled) onSelect(idx) },
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp),
                shape = RoundedCornerShape(11.dp),
                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                shadowElevation = if (selected) 1.dp else 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else appText2Color()
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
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
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
