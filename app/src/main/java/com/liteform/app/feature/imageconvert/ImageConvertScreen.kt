package com.liteform.app.feature.imageconvert

import androidx.activity.compose.BackHandler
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
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.core.work.ProgressState
import com.liteform.app.core.work.ToolResult
import com.liteform.app.engine.image.OutputImageFormat
import com.liteform.app.engine.image.ResizeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageConvertScreen(
    onBack: () -> Unit,
    vm: ImageConvertViewModel = viewModel()
) {
    val context = LocalContext.current
    val ui by vm.uiState.collectAsState()
    val progress by vm.progressState.collectAsState()
    val isRunning = progress is ProgressState.Running
    var showResultView by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(progress) {
        if (progress is ProgressState.Done && ui.results.isNotEmpty()) {
            showResultView = true
        }
    }

    val pickImages = rememberMultipleImagePicker { uris ->
        vm.addFiles(uris)
    }

    if (showResultView && ui.results.isNotEmpty()) {
        BackHandler { showResultView = false }
        ConvertResultView(
            ui = ui,
            onClose = {
                showResultView = false
                onBack()
            },
            onOpen = { openOutputFile(context, it.outputUri, it.mimeType) },
            onShare = { shareOutputFile(context, it.outputUri, it.mimeType) },
            onSaveAgain = vm::saveAgainSingle,
            onSaveAll = vm::saveAllCopies
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ToolScaffold(
            title = "Convert and resize",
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
                            val meta = if (ui.files.isEmpty()) {
                                "Add images to continue"
                            } else {
                                "${ui.files.size} ${if (ui.files.size == 1) "file" else "files"} • To ${ui.format.label} • ${FileSaver.OUTPUT_FOLDER_DISPLAY}"
                            }
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = appText2Color(),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = vm::convertAll,
                                enabled = ui.files.isNotEmpty() && !isRunning,
                                shape = AppTokens.ButtonShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                val label = when {
                                    ui.files.isEmpty() -> "Convert"
                                    ui.files.size == 1 -> "Convert 1 image"
                                    else -> "Convert ${ui.files.size} images"
                                }
                                Text(text = label, style = MaterialTheme.typography.labelLarge)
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
                    title = "Images",
                    files = ui.files,
                    emptyTitle = "Add images",
                    emptySubtitle = "Convert many at once. Original names are kept.",
                    emptyButtonLabel = "Choose images",
                    emptyIcon = Icons.Rounded.AddPhotoAlternate,
                    addButtonLabel = "Add",
                    onAddClick = { pickImages.launch(imagePickerRequest()) },
                    onClearAll = if (!isRunning) vm::clearFiles else null,
                    onRemove = vm::removeFile,
                    onMoveUp = vm::moveUp,
                    onMoveDown = vm::moveDown
                )

                SectionLabel(text = "Convert to")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ui.supportedFormats.forEach { fmt ->
                        val selected = ui.format == fmt
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setFormat(fmt) },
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
                            label = { Text(fmt.label, style = MaterialTheme.typography.titleSmall) }
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = {},
                        enabled = false,
                        shape = CircleShape,
                        label = { Text("BMP, GIF (later)", style = MaterialTheme.typography.titleSmall) }
                    )
                }

                if (ui.format.supportsQuality) {
                    SectionLabel(text = "Quality", trailing = "${ui.quality}")
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppTokens.CardShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, appLineColor())
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Slider(
                                value = ui.quality.toFloat(),
                                onValueChange = { vm.setQuality(it.toInt()) },
                                valueRange = 30f..100f,
                                enabled = !isRunning
                            )
                        }
                    }
                }

                SectionLabel(text = "Resize")
                SegmentedResizeRow(
                    selected = ui.resizeMode,
                    enabled = !isRunning,
                    onSelect = vm::setResizeMode
                )

                when (ui.resizeMode) {
                    ResizeMode.NONE -> Unit
                    ResizeMode.EXACT_PX, ResizeMode.FIT_BOX -> {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = ui.widthText,
                                onValueChange = vm::setWidth,
                                label = { Text(if (ui.resizeMode == ResizeMode.FIT_BOX) "Max width" else "Width") },
                                suffix = { Text("px", color = appText3Color()) },
                                singleLine = true,
                                enabled = !isRunning,
                                shape = AppTokens.FieldShape,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = ui.heightText,
                                onValueChange = vm::setHeight,
                                label = { Text(if (ui.resizeMode == ResizeMode.FIT_BOX) "Max height" else "Height") },
                                suffix = { Text("px", color = appText3Color()) },
                                singleLine = true,
                                enabled = !isRunning,
                                shape = AppTokens.FieldShape,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (ui.resizeMode == ResizeMode.EXACT_PX) {
                            Spacer(modifier = Modifier.height(4.dp))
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
                                    Text(
                                        text = "Keep proportions",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Switch(
                                        checked = ui.keepAspectRatio,
                                        onCheckedChange = vm::setKeepAspectRatio,
                                        enabled = !isRunning
                                    )
                                }
                            }
                        }
                    }
                    ResizeMode.PERCENT -> {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppTokens.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, appLineColor())
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Scale",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${ui.percent}%",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = ui.percent.toFloat(),
                                    onValueChange = { vm.setPercent(it.toInt()) },
                                    valueRange = 10f..100f,
                                    enabled = !isRunning
                                )
                            }
                        }
                    }
                }

                if (ui.format == OutputImageFormat.JPEG) {
                    SectionLabel(text = "JPEG DPI metadata", trailing = "Optional")
                    OutlinedTextField(
                        value = ui.dpiText,
                        onValueChange = vm::setDpi,
                        label = { Text("DPI (e.g. 200 or 300)") },
                        singleLine = true,
                        enabled = !isRunning,
                        shape = AppTokens.FieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val errorText = ui.inlineError ?: (progress as? ProgressState.Failed)?.message
                if (!errorText.isNullOrBlank()) {
                    ErrorBanner(message = errorText)
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        val running = progress as? ProgressState.Running
        ProgressSheetOverlay(
            visible = running != null,
            title = "Converting",
            percent = running?.percent ?: 0,
            label = running?.label ?: "",
            onCancel = vm::cancelRun
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConvertResultView(
    ui: ImageConvertUiState,
    onClose: () -> Unit,
    onOpen: (ToolResult) -> Unit,
    onShare: (ToolResult) -> Unit,
    onSaveAgain: (ToolResult) -> Unit,
    onSaveAll: () -> Unit
) {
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
                    text = "Converted ${ui.results.size} ${if (ui.results.size == 1) "image" else "images"}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Saved as ${ui.format.label} in ${FileSaver.OUTPUT_FOLDER_DISPLAY}.",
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
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save extra copy of all ${ui.results.size}")
                }
            }

            if (!ui.saveAllStatus.isNullOrBlank()) {
                Text(
                    text = ui.saveAllStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            ui.results.forEach { item ->
                ResultCard(
                    result = item,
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
        Text(text = text, style = MaterialTheme.typography.titleSmall, color = appText2Color())
        if (!trailing.isNullOrBlank()) {
            Text(text = trailing, style = MaterialTheme.typography.bodySmall, color = appText3Color())
        }
    }
}

@Composable
private fun SegmentedResizeRow(
    selected: ResizeMode,
    enabled: Boolean,
    onSelect: (ResizeMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppTokens.FieldShape)
            .background(appSurface2Color())
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ResizeMode.entries.forEach { mode ->
            val active = selected == mode
            Surface(
                onClick = { if (enabled) onSelect(mode) },
                modifier = Modifier.weight(1f).height(38.dp),
                shape = RoundedCornerShape(11.dp),
                color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                shadowElevation = if (active) 1.dp else 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) MaterialTheme.colorScheme.onSurface else appText2Color()
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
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
