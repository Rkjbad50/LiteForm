package com.liteform.app.feature.imagetopdf

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
import com.liteform.app.core.files.createCameraCaptureUri
import com.liteform.app.core.files.imagePickerRequest
import com.liteform.app.core.files.openOutputFile
import com.liteform.app.core.files.rememberMultipleImagePicker
import com.liteform.app.core.files.shareOutputFile
import com.liteform.app.core.ui.FileThumbnail
import com.liteform.app.core.ui.PagePreviewImage
import com.liteform.app.core.ui.ProgressSheetOverlay
import com.liteform.app.core.ui.ResultCard
import com.liteform.app.core.ui.SizeRuler
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.core.work.ProgressState
import com.liteform.app.engine.pdf.PdfFitMode
import com.liteform.app.engine.pdf.PdfImageQuality
import com.liteform.app.engine.pdf.PdfMargin
import com.liteform.app.engine.pdf.PdfOrientation
import com.liteform.app.engine.pdf.PdfPageSize
import kotlinx.coroutines.launch

private val pdfLimitPresets = listOf(
    "100" to "100 KB",
    "200" to "200 KB",
    "500" to "500 KB",
    "1000" to "1 MB"
)

@Composable
fun ImagesToPdfScreen(
    onBack: () -> Unit,
    vm: ImagesToPdfViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui by vm.uiState.collectAsState()
    val progress by vm.progressState.collectAsState()
    val isRunning = progress is ProgressState.Running

    var showResultView by rememberSaveable { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showCamera by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(progress) {
        if (progress is ProgressState.Done && ui.result != null) {
            showResultView = true
        }
    }

    val pickImages = rememberMultipleImagePicker { uris ->
        vm.addFiles(uris)
    }

    if (showCamera) {
        InAppCameraScreen(
            onDone = { uris ->
                vm.addFiles(uris)
                showCamera = false
            },
            onClose = { showCamera = false }
        )
        return
    }

    val launchCamera: () -> Unit = { showCamera = true }

    val res = ui.result
    if (showResultView && res != null) {
        BackHandler { showResultView = false }
        PdfResultView(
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

    val maxKbInt = ui.targetMaxKbText.toIntOrNull()?.coerceAtLeast(1) ?: 200
    val optionsSummary = buildString {
        append(ui.pageSize.label)
        append(" • ")
        append(ui.quality.label)
        if (ui.limitEnabled) append(" • Max $maxKbInt KB")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ToolScaffold(
            title = "Images to PDF",
            onBack = onBack,
            showDivider = true,
            bottomBar = {
                if (ui.files.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.navigationBarsPadding()) {
                            HorizontalDivider(color = appLineColor())
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = { showOptionsSheet = true },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, appLineColor()),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = "PDF options",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = optionsSummary,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = appText3Color()
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = appText3Color()
                                        )
                                    }
                                }

                                Button(
                                    onClick = vm::createPdf,
                                    enabled = !isRunning,
                                    shape = AppTokens.ButtonShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                ) {
                                    val label = if (ui.files.size == 1) {
                                        "Create PDF"
                                    } else {
                                        "Create PDF (${ui.files.size} pages)"
                                    }
                                    Text(label, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (ui.files.isEmpty()) {
                // Studio Empty State: Camera Scan + Gallery Pick
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Scan or add pages",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Capture documents with your camera or pick photos from gallery to build a clean PDF.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = appText2Color(),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    Button(
                        onClick = launchCamera,
                        shape = AppTokens.ButtonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan with camera", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { pickImages.launch(imagePickerRequest()) },
                        shape = AppTokens.ButtonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Choose from gallery", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                val pagerState = rememberPagerState(pageCount = { ui.files.size })

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    // Studio Matte Preview Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(appSurface2Color().copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 20.dp),
                            pageSpacing = 18.dp,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIndex ->
                            val file = ui.files[pageIndex]
                            val pageRot = (ui.rotations[file.uri] ?: 0).toFloat()
                            val animatedRot by animateFloatAsState(
                                targetValue = pageRot,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "pageRot"
                            )
                            val isSideways = ((ui.rotations[file.uri] ?: 0) % 180) != 0
                            val pageAspect = when {
                                ui.orientation == PdfOrientation.LANDSCAPE -> 1.414f
                                ui.orientation == PdfOrientation.PORTRAIT -> 0.707f
                                isSideways -> 1.414f
                                else -> 0.707f
                            }
                            val pad = when {
                                ui.pageSize == PdfPageSize.FIT_TO_IMAGE -> 0.dp
                                ui.margin == PdfMargin.NONE -> 0.dp
                                ui.margin == PdfMargin.SMALL -> 10.dp
                                else -> 20.dp
                            }

                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White,
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(0.5.dp, Color.Black.copy(alpha = 0.08f)),
                                    modifier = Modifier.aspectRatio(pageAspect)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(pad),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PagePreviewImage(
                                            uri = file.uri,
                                            contentScale = if (ui.fitMode == PdfFitMode.FILL) {
                                                ContentScale.Crop
                                            } else {
                                                ContentScale.Fit
                                            },
                                            modifier = Modifier.graphicsLayer {
                                                rotationZ = animatedRot
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Crisp floating toolbar directly below preview canvas
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            HorizontalDivider(color = appLineColor())
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val currentIdx = pagerState.currentPage.coerceIn(0, ui.files.lastIndex)
                                val currentRot = ui.files.getOrNull(currentIdx)?.let { ui.rotations[it.uri] ?: 0 } ?: 0

                                Text(
                                    text = "Page ${currentIdx + 1} / ${ui.files.size}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = { vm.rotatePage(currentIdx) },
                                        shape = CircleShape,
                                        color = appSurface2Color()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                                                contentDescription = "Rotate page",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (currentRot == 0) "Rotate" else "$currentRot°",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }

                                    Surface(
                                        onClick = { vm.removeFile(currentIdx) },
                                        shape = CircleShape,
                                        color = appSurface2Color()
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Remove page",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Compact thumbnail strip with Camera + Gallery quick add
                            LazyRow(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                itemsIndexed(
                                    items = ui.files,
                                    key = { index, item -> "${item.uri}_$index" }
                                ) { index, file ->
                                    val isSelected = pagerState.currentPage == index
                                    val rot = (ui.rotations[file.uri] ?: 0).toFloat()
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(
                                                        width = 2.5.dp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        shape = RoundedCornerShape(10.dp)
                                                    )
                                                } else {
                                                    Modifier.border(
                                                        width = 1.dp,
                                                        color = appLineColor(),
                                                        shape = RoundedCornerShape(10.dp)
                                                    )
                                                }
                                            )
                                            .clickable {
                                                scope.launch { pagerState.animateScrollToPage(index) }
                                            }
                                    ) {
                                        FileThumbnail(
                                            uri = file.uri,
                                            mimeType = file.mimeType,
                                            size = 56.dp,
                                            cornerRadius = 10.dp,
                                            modifier = Modifier.graphicsLayer { rotationZ = rot }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(3.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.72f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                // Quick Camera tile
                                item(key = "add_camera") {
                                    Surface(
                                        onClick = launchCamera,
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CameraAlt,
                                                contentDescription = "Scan with camera",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = "Scan",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }

                                // Quick Gallery tile
                                item(key = "add_gallery") {
                                    Surface(
                                        onClick = { pickImages.launch(imagePickerRequest()) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = appSurface2Color(),
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                                contentDescription = "Add photos",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = "Add",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val errorText = ui.inlineError ?: (progress as? ProgressState.Failed)?.message
                    if (!errorText.isNullOrBlank()) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            ErrorBanner(message = errorText)
                        }
                    }
                }
            }
        }

        if (showOptionsSheet) {
            PdfOptionsSheet(
                ui = ui,
                vm = vm,
                isRunning = isRunning,
                onDismiss = { showOptionsSheet = false }
            )
        }

        val running = progress as? ProgressState.Running
        ProgressSheetOverlay(
            visible = running != null,
            title = "Creating PDF",
            percent = running?.percent ?: 0,
            label = running?.label ?: "",
            onCancel = vm::cancelRun
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PdfOptionsSheet(
    ui: ImagesToPdfUiState,
    vm: ImagesToPdfViewModel,
    isRunning: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxKbInt = ui.targetMaxKbText.toIntOrNull()?.coerceAtLeast(1) ?: 200

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = AppTokens.SheetShape,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Text(
                text = "PDF options",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = appLineColor())

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SheetLabel("Page size")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfPageSize.entries.forEach { size ->
                        val selected = ui.pageSize == size
                        FilterChip(
                            selected = selected,
                            onClick = { vm.setPageSize(size) },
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

                if (ui.pageSize != PdfPageSize.FIT_TO_IMAGE) {
                    SheetLabel("Orientation")
                    SegmentedRow(
                        options = PdfOrientation.entries.map { it.label },
                        selectedIndex = PdfOrientation.entries.indexOf(ui.orientation),
                        enabled = !isRunning,
                        onSelect = { vm.setOrientation(PdfOrientation.entries[it]) }
                    )

                    SheetLabel("Margin")
                    SegmentedRow(
                        options = PdfMargin.entries.map { it.label },
                        selectedIndex = PdfMargin.entries.indexOf(ui.margin),
                        enabled = !isRunning,
                        onSelect = { vm.setMargin(PdfMargin.entries[it]) }
                    )
                }

                SheetLabel("Fit mode")
                SegmentedRow(
                    options = PdfFitMode.entries.map { it.label },
                    selectedIndex = PdfFitMode.entries.indexOf(ui.fitMode),
                    enabled = !isRunning,
                    onSelect = { vm.setFitMode(PdfFitMode.entries[it]) }
                )

                SheetLabel("Image quality")
                SegmentedRow(
                    options = PdfImageQuality.entries.map { it.label },
                    selectedIndex = PdfImageQuality.entries.indexOf(ui.quality),
                    enabled = !isRunning,
                    onSelect = { vm.setQuality(PdfImageQuality.entries[it]) }
                )

                HorizontalDivider(color = appLineColor(), modifier = Modifier.padding(top = 4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Set a size limit",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Lowers image quality only as needed",
                            style = MaterialTheme.typography.bodySmall,
                            color = appText3Color()
                        )
                    }
                    Switch(
                        checked = ui.limitEnabled,
                        onCheckedChange = vm::setLimitEnabled,
                        enabled = !isRunning
                    )
                }

                AnimatedVisibility(visible = ui.limitEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SizeRuler(minKb = 0, maxKb = maxKbInt)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            pdfLimitPresets.forEach { (kb, label) ->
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
                            label = { Text("Maximum PDF size") },
                            suffix = { Text("KB", color = appText3Color()) },
                            singleLine = true,
                            enabled = !isRunning,
                            shape = AppTokens.FieldShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            HorizontalDivider(color = appLineColor())
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = onDismiss,
                    shape = AppTokens.ButtonShape,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Apply", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfResultView(
    ui: ImagesToPdfUiState,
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
                    text = "PDF created",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Saved in ${FileSaver.OUTPUT_FOLDER_DISPLAY}.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = appText2Color()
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
                rulerMinKb = if (ui.limitEnabled) 0 else null,
                rulerMaxKb = if (ui.limitEnabled) ui.targetMaxKbText.toIntOrNull() else null,
                onOpen = onOpen,
                onShare = onShare,
                onSaveAgain = onSaveAgain
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = appText2Color(),
        modifier = Modifier.padding(top = 4.dp)
    )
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

@Composable
private fun ErrorBanner(message: String) {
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
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
