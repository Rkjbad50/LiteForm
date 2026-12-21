package com.liteform.app.feature.pdfnup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liteform.app.AppTokens
import com.liteform.app.appLineColor
import com.liteform.app.appOkColor
import com.liteform.app.appOkSoftColor
import com.liteform.app.appSurface2Color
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
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.core.work.ProgressState
import com.liteform.app.engine.pdf.NUpOrientation
import com.liteform.app.engine.pdf.NUpPageOrder
import com.liteform.app.engine.pdf.NUpSheetSize
import kotlin.math.max
import kotlin.math.roundToInt

private val nupPresets = listOf(
    1 to 2, 2 to 1, 2 to 2, 2 to 3, 3 to 2, 3 to 3, 3 to 4, 4 to 4
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfNUpScreen(
    onBack: () -> Unit,
    vm: PdfNUpViewModel = viewModel()
) {
    val context = LocalContext.current
    val ui by vm.uiState.collectAsState()
    val progress by vm.progressState.collectAsState()
    val isRunning = progress is ProgressState.Running
    var showResultView by rememberSaveable { mutableStateOf(false) }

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
        PdfNUpResultView(
            ui = ui,
            onClose = {
                showResultView = false
                onBack()
            },
            onOpen = { openOutputFile(context, res.outputUri, res.mimeType) },
            onShare = { shareOutputFile(context, res.outputUri, res.mimeType) },
            onPrint = { vm.printPdf(context, res.outputUri, res.displayName) },
            onSaveAgain = { vm.saveAgain(res) }
        )
        return
    }

    val perSheet = ui.rows * ui.cols
    val fontScale = (100f / max(ui.rows, ui.cols)).roundToInt()

    Box(modifier = Modifier.fillMaxSize()) {
        ToolScaffold(
            title = "Print layout",
            onBack = onBack,
            showDivider = false,
            bottomBar = {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = appLineColor())
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Button(
                                onClick = { vm.generatePdf() },
                                enabled = ui.file != null && !isRunning,
                                shape = AppTokens.ButtonShape,
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Text("Save PDF", style = MaterialTheme.typography.labelLarge)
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
                        emptySubtitle = "Fit several pages on one sheet to save paper.",
                        emptyButtonLabel = "Choose PDF",
                        emptyIcon = Icons.Rounded.GridView,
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
                                    modifier = Modifier.size(22.dp)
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

                // Live first-sheet preview
                SectionLabel(
                    text = "Preview",
                    trailing = "First sheet • About $fontScale% size"
                )
                val isLandscape = ui.orientation == NUpOrientation.LANDSCAPE ||
                    (ui.orientation == NUpOrientation.AUTO && ui.cols > ui.rows)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp),
                    shape = AppTokens.CardShape,
                    color = appSurface2Color()
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = ui.previewBitmap
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier.aspectRatio(if (isLandscape) 1.414f else 0.707f)
                        ) {
                            when {
                                ui.isPreviewLoading -> {
                                    Box(contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                                    }
                                }
                                bmp != null -> {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "First sheet preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                else -> {
                                    // Crisp schematic grid preview when no PDF loaded yet
                                    SchematicGridPreview(
                                        rows = ui.rows,
                                        cols = ui.cols,
                                        gapMm = ui.gapMm,
                                        drawBorder = ui.drawBorder,
                                        order = ui.pageOrder
                                    )
                                }
                            }
                        }
                    }
                }

                if (perSheet >= 9) {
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
                                text = "At $perSheet pages per sheet, text prints at about $fontScale% and may be too small to read.",
                                style = MaterialTheme.typography.bodySmall,
                                color = appWarnColor()
                            )
                        }
                    }
                }

                SectionLabel(text = "Pages per sheet", trailing = "$perSheet in 1")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    nupPresets.forEach { (r, c) ->
                        val selected = ui.rows == r && ui.cols == c
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setGrid(r, c) },
                            enabled = !isRunning,
                            shape = RoundedCornerShape(12.dp),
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
                                    text = "$r × $c",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StepperCard(
                        label = "Rows",
                        value = ui.rows,
                        enabled = !isRunning,
                        onMinus = { vm.stepRows(-1) },
                        onPlus = { vm.stepRows(1) },
                        modifier = Modifier.weight(1f)
                    )
                    StepperCard(
                        label = "Columns",
                        value = ui.cols,
                        enabled = !isRunning,
                        onMinus = { vm.stepCols(-1) },
                        onPlus = { vm.stepCols(1) },
                        modifier = Modifier.weight(1f)
                    )
                }

                SectionLabel("Sheet")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NUpSheetSize.entries.forEach { size ->
                        val selected = ui.sheetSize == size
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setSheetSize(size) },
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
                            label = { Text(size.label, style = MaterialTheme.typography.titleSmall) }
                        )
                    }
                }

                SegmentedRow(
                    options = NUpOrientation.entries.map { it.label },
                    selectedIndex = NUpOrientation.entries.indexOf(ui.orientation),
                    enabled = !isRunning,
                    onSelect = { vm.setOrientation(NUpOrientation.entries[it]) }
                )

                SectionLabel("Gap between pages", trailing = "${ui.gapMm.roundToInt()} mm")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AppTokens.CardShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, appLineColor())
                ) {
                    Slider(
                        value = ui.gapMm,
                        onValueChange = vm::setGapMm,
                        valueRange = 0f..16f,
                        enabled = !isRunning,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                SectionLabel("Page order")
                SegmentedRow(
                    options = NUpPageOrder.entries.map { it.label },
                    selectedIndex = NUpPageOrder.entries.indexOf(ui.pageOrder),
                    enabled = !isRunning,
                    onSelect = { vm.setPageOrder(NUpPageOrder.entries[it]) }
                )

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
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Border around each page",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = ui.drawBorder,
                                onCheckedChange = vm::setDrawBorder,
                                enabled = !isRunning
                            )
                        }
                        HorizontalDivider(color = appLineColor())
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Duplex-friendly",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Mirrors columns on back sheets (e.g. 6, 5) for 2-sided print. Turn OFF for natural 5, 6 order.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = appText3Color()
                                )
                            }
                            Switch(
                                checked = ui.duplexFriendly,
                                onCheckedChange = vm::setDuplexFriendly,
                                enabled = !isRunning
                            )
                        }
                        HorizontalDivider(color = appLineColor())
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Invert colors (negative)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Turns dark slides white to save printer ink",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = appText3Color()
                                )
                            }
                            Switch(
                                checked = ui.invertColors,
                                onCheckedChange = vm::setInvertColors,
                                enabled = !isRunning
                            )
                        }
                        HorizontalDivider(color = appLineColor())
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Page numbers",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Stamp page number in corner of each cell",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = appText3Color()
                                )
                            }
                            Switch(
                                checked = ui.drawPageNumbers,
                                onCheckedChange = vm::setDrawPageNumbers,
                                enabled = !isRunning
                            )
                        }
                    }
                }

                SectionLabel("Page range", trailing = "Optional")
                OutlinedTextField(
                    value = ui.pageRangeText,
                    onValueChange = vm::setPageRange,
                    label = { Text("All pages, or e.g. 1-10, 15") },
                    singleLine = true,
                    enabled = !isRunning,
                    shape = AppTokens.FieldShape,
                    modifier = Modifier.fillMaxWidth()
                )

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

        val running = progress as? ProgressState.Running
        ProgressSheetOverlay(
            visible = running != null,
            title = "Arranging pages",
            percent = running?.percent ?: 0,
            label = running?.label ?: "",
            onCancel = vm::cancelRun
        )
    }
}

@Composable
private fun SchematicGridPreview(
    rows: Int,
    cols: Int,
    gapMm: Float,
    drawBorder: Boolean,
    order: NUpPageOrder
) {
    val gapDp = (gapMm * 0.7f).dp
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(gapDp)
    ) {
        for (r in 0 until rows) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gapDp)
            ) {
                for (c in 0 until cols) {
                    val pageNum = when (order) {
                        NUpPageOrder.LEFT_TO_RIGHT -> r * cols + c + 1
                        NUpPageOrder.TOP_TO_BOTTOM -> c * rows + r + 1
                    }
                    Surface(
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        color = Color(0xFFF6F7F9),
                        border = if (drawBorder) BorderStroke(0.8.dp, Color(0xFFB8C0CC)) else null
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$pageNum",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF667385)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperCard(
    label: String,
    value: Int,
    enabled: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.height(56.dp),
        shape = AppTokens.FieldShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, appLineColor())
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = appText3Color())
                Text("$value", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Surface(
                onClick = { if (enabled) onMinus() },
                shape = RoundedCornerShape(10.dp),
                color = appSurface2Color(),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(18.dp))
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                onClick = { if (enabled) onPlus() },
                shape = RoundedCornerShape(10.dp),
                color = appSurface2Color(),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = "Increase $label", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfNUpResultView(
    ui: PdfNUpUiState,
    onClose: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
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
                    text = "Print layout ready",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Saved in ${FileSaver.OUTPUT_FOLDER_DISPLAY}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = appText2Color(),
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(
                onClick = onPrint,
                shape = AppTokens.ButtonShape,
                border = BorderStroke(1.5.dp, appLineColor()),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Print now", style = MaterialTheme.typography.labelLarge)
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
                onOpen = onOpen,
                onShare = onShare,
                onSaveAgain = onSaveAgain
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String, trailing: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, start = 4.dp, end = 4.dp, bottom = 2.dp),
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
            val active = idx == selectedIndex
            Surface(
                onClick = { if (enabled) onSelect(idx) },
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
