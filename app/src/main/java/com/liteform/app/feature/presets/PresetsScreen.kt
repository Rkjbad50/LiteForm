package com.liteform.app.feature.presets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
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
import com.liteform.app.core.files.formatFileSize
import com.liteform.app.core.files.imagePickerRequest
import com.liteform.app.core.files.openOutputFile
import com.liteform.app.core.files.pdfMimeTypes
import com.liteform.app.core.files.rememberSingleImagePicker
import com.liteform.app.core.files.rememberSinglePdfPicker
import com.liteform.app.core.files.shareOutputFile
import com.liteform.app.core.ui.FilePickerCard
import com.liteform.app.core.ui.FileThumbnail
import com.liteform.app.core.ui.ProgressSheetOverlay
import com.liteform.app.core.ui.ResultCard
import com.liteform.app.core.ui.SizeRuler
import com.liteform.app.core.ui.ToolScaffold
import com.liteform.app.core.work.ProgressState
import com.liteform.app.presets.ExamPreset
import com.liteform.app.presets.ExamPresetItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetsScreen(
    onBack: () -> Unit,
    vm: PresetsViewModel = viewModel()
) {
    val context = LocalContext.current
    val ui by vm.uiState.collectAsState()
    val progress by vm.progressState.collectAsState()
    val isRunning = progress is ProgressState.Running

    var editingPreset by remember { mutableStateOf<ExamPreset?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = ui.selectedExam != null || ui.selectedItem != null) {
        vm.navigateUp()
    }

    val pickImage = rememberSingleImagePicker { uri ->
        if (uri != null) vm.setPickedFile(uri)
    }
    val pickPdf = rememberSinglePdfPicker { uri ->
        if (uri != null) vm.setPickedFile(uri)
    }

    val handleBack: () -> Unit = {
        if (!vm.navigateUp()) onBack()
    }

    val screenTitle = when {
        ui.selectedItem != null && ui.selectedExam != null -> "${ui.selectedExam!!.name.substringBefore(" (")} ${ui.selectedItem!!.label}"
        ui.selectedExam != null -> ui.selectedExam!!.name
        else -> "Exam presets"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ToolScaffold(
            title = screenTitle,
            onBack = handleBack,
            showDivider = false,
            bottomBar = {
                val item = ui.selectedItem
                if (item != null && ui.result == null) {
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.navigationBarsPadding()) {
                            HorizontalDivider(color = appLineColor())
                            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Button(
                                    onClick = vm::processPreset,
                                    enabled = ui.pickedFile != null && !isRunning,
                                    shape = AppTokens.ButtonShape,
                                    modifier = Modifier.fillMaxWidth().height(52.dp)
                                ) {
                                    Text("Match exam rules", style = MaterialTheme.typography.labelLarge)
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
                when {
                    // STEP 1: Exam list
                    ui.selectedExam == null -> {
                        WarningBanner(
                            text = "Sample values only. Always verify on the official notification before uploading."
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Your exams", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                            TextButton(
                                onClick = {
                                    editingPreset = null
                                    showEditorSheet = true
                                }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("New preset")
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppTokens.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, appLineColor())
                        ) {
                            Column {
                                ui.exams.forEachIndexed { idx, exam ->
                                    if (idx > 0) HorizontalDivider(color = appLineColor())
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { vm.selectExam(exam) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = AppTokens.TileShape,
                                            color = appSurface2Color(),
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exam.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                            Text(
                                                text = exam.items.joinToString(", ") { it.label },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = appText3Color(),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (exam.isUserCreated) {
                                            IconButton(
                                                onClick = {
                                                    editingPreset = exam
                                                    showEditorSheet = true
                                                },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit preset", tint = appText3Color(), modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = { vm.deleteCustomPreset(exam.id) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete preset", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                            }
                                        } else {
                                            Surface(shape = RoundedCornerShape(8.dp), color = appWarnSoftColor()) {
                                                Text(
                                                    text = "Sample",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = appWarnColor(),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = appText3Color())
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // STEP 2: Items inside an exam
                    ui.selectedItem == null -> {
                        val exam = ui.selectedExam!!
                        if (!exam.isUserCreated) {
                            WarningBanner("Sample values. Confirm them in the current official notification.")
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppTokens.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, appLineColor())
                        ) {
                            Column {
                                exam.items.forEachIndexed { idx, item ->
                                    if (idx > 0) HorizontalDivider(color = appLineColor())
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { vm.selectItem(item) }
                                            .padding(horizontal = 14.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Surface(
                                            shape = AppTokens.TileShape,
                                            color = appSurface2Color(),
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                val icon = when {
                                                    item.type.equals("pdf", true) -> Icons.Rounded.PictureAsPdf
                                                    item.label.contains("sign", true) -> Icons.Rounded.Draw
                                                    item.label.contains("photo", true) -> Icons.Rounded.AccountBox
                                                    else -> Icons.Rounded.Description
                                                }
                                                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(item.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                val sizeSpec = if (item.minKb != null) "${item.minKb} to ${item.maxKb} KB" else "Up to ${item.maxKb} KB"
                                                SpecPill(sizeSpec)
                                                if (item.widthPx != null && item.heightPx != null) {
                                                    SpecPill("${item.widthPx} × ${item.heightPx} px")
                                                }
                                                item.allowedFormats.forEach { SpecPill(it) }
                                            }
                                        }
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = appText3Color())
                                    }
                                }
                            }
                        }
                    }

                    // STEP 3: Run preset
                    else -> {
                        val item = ui.selectedItem!!
                        val isPdf = item.type.equals("pdf", ignoreCase = true)

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = AppTokens.CardShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, appLineColor())
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Target", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                val summary = buildString {
                                    if (item.minKb != null) append("${item.minKb} to ${item.maxKb} KB")
                                    else append("Up to ${item.maxKb} KB")
                                    if (item.widthPx != null && item.heightPx != null) {
                                        append(" • ${item.widthPx} × ${item.heightPx} px")
                                    }
                                    append(" • ${item.allowedFormats.joinToString("/")}")
                                }
                                Text(summary, style = MaterialTheme.typography.bodySmall, color = appText3Color())
                                SizeRuler(
                                    minKb = item.minKb ?: 0,
                                    maxKb = item.maxKb,
                                    actualKb = ui.result?.let { it.newSizeBytes / 1000.0 }
                                )
                            }
                        }

                        val picked = ui.pickedFile
                        if (picked == null) {
                            FilePickerCard(
                                title = if (isPdf) "PDF" else "Photo",
                                files = emptyList(),
                                emptyTitle = if (isPdf) "Add your PDF" else "Add your ${item.label.lowercase()}",
                                emptySubtitle = "We automatically resize and compress it to match the preset.",
                                emptyButtonLabel = if (isPdf) "Choose PDF" else "Choose photo",
                                emptyIcon = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.AddPhotoAlternate,
                                onAddClick = {
                                    if (isPdf) pickPdf.launch(pdfMimeTypes)
                                    else pickImage.launch(imagePickerRequest())
                                },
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
                                    FileThumbnail(uri = picked.uri, mimeType = picked.mimeType, size = 48.dp, cornerRadius = 10.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(picked.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(formatFileSize(picked.sizeBytes), style = MaterialTheme.typography.bodySmall, color = appText3Color())
                                    }
                                    IconButton(onClick = vm::clearPickedFile, enabled = !isRunning) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove", tint = appText3Color())
                                    }
                                }
                            }
                        }

                        if (ui.checks.isNotEmpty()) {
                            val allPass = ui.checks.all { it.passed }
                            Surface(
                                shape = AppTokens.FieldShape,
                                color = if (allPass) appOkSoftColor() else appWarnSoftColor(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (allPass) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = if (allPass) appOkColor() else appWarnColor(),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (allPass) "Ready to upload. All checks passed." else "Saved — review checks below.",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (allPass) appOkColor() else appWarnColor()
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppTokens.CardShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, appLineColor())
                            ) {
                                Column {
                                    ui.checks.forEachIndexed { idx, check ->
                                        if (idx > 0) HorizontalDivider(color = appLineColor())
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (check.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                                contentDescription = null,
                                                tint = if (check.passed) appOkColor() else MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(22.dp)
                                            )
                                            Column {
                                                Text(check.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                                Text(check.detail, style = MaterialTheme.typography.bodySmall, color = appText3Color())
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val res = ui.result
                        if (res != null) {
                            ResultCard(
                                result = res,
                                onOpen = { openOutputFile(context, res.outputUri, res.mimeType) },
                                onShare = { shareOutputFile(context, res.outputUri, res.mimeType) },
                                onSaveAgain = { vm.saveAgain(res) }
                            )
                        }

                        val errorText = ui.inlineError ?: (progress as? ProgressState.Failed)?.message
                        if (!errorText.isNullOrBlank()) {
                            Surface(shape = AppTokens.FieldShape, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                Text(errorText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (showEditorSheet) {
            CustomPresetEditorSheet(
                existing = editingPreset,
                onDismiss = { showEditorSheet = false },
                onSave = { id, examName, itemLabel, isPdf, minKb, maxKb, w, h, fmt ->
                    vm.saveCustomPreset(id, examName, itemLabel, isPdf, minKb, maxKb, w, h, fmt)
                    showEditorSheet = false
                }
            )
        }

        val running = progress as? ProgressState.Running
        ProgressSheetOverlay(
            visible = running != null,
            title = "Matching rules",
            percent = running?.percent ?: 0,
            label = running?.label ?: "",
            onCancel = vm::cancelRun
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomPresetEditorSheet(
    existing: ExamPreset?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        examName: String,
        itemLabel: String,
        isPdf: Boolean,
        minKb: Int?,
        maxKb: Int,
        widthPx: Int?,
        heightPx: Int?,
        format: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val firstItem = existing?.items?.firstOrNull()

    var examName by remember { mutableStateOf(existing?.name ?: "") }
    var itemLabel by remember { mutableStateOf(firstItem?.label ?: "Photo") }
    var isPdf by remember { mutableStateOf(firstItem?.type?.equals("pdf", true) == true) }
    var minKbText by remember { mutableStateOf(firstItem?.minKb?.toString() ?: "") }
    var maxKbText by remember { mutableStateOf(firstItem?.maxKb?.toString() ?: "50") }
    var widthText by remember { mutableStateOf(firstItem?.widthPx?.toString() ?: "") }
    var heightText by remember { mutableStateOf(firstItem?.heightPx?.toString() ?: "") }
    var format by remember { mutableStateOf(firstItem?.allowedFormats?.firstOrNull() ?: "JPEG") }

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
                text = if (existing == null) "New custom preset" else "Edit preset",
                style = MaterialTheme.typography.titleLarge,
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
                OutlinedTextField(
                    value = examName,
                    onValueChange = { examName = it },
                    label = { Text("Exam name") },
                    singleLine = true,
                    shape = AppTokens.FieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = itemLabel,
                    onValueChange = { itemLabel = it },
                    label = { Text("Item label (Photo, Signature…)") },
                    singleLine = true,
                    shape = AppTokens.FieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isPdf,
                        onClick = { isPdf = false; format = "JPEG" },
                        shape = CircleShape,
                        label = { Text("Image") }
                    )
                    FilterChip(
                        selected = isPdf,
                        onClick = { isPdf = true; format = "PDF" },
                        shape = CircleShape,
                        label = { Text("PDF") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = minKbText,
                        onValueChange = { minKbText = it.filter(Char::isDigit) },
                        label = { Text("Min KB (opt)") },
                        singleLine = true,
                        shape = AppTokens.FieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxKbText,
                        onValueChange = { maxKbText = it.filter(Char::isDigit) },
                        label = { Text("Max KB") },
                        singleLine = true,
                        shape = AppTokens.FieldShape,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!isPdf) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = widthText,
                            onValueChange = { widthText = it.filter(Char::isDigit) },
                            label = { Text("Width px (opt)") },
                            singleLine = true,
                            shape = AppTokens.FieldShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { heightText = it.filter(Char::isDigit) },
                            label = { Text("Height px (opt)") },
                            singleLine = true,
                            shape = AppTokens.FieldShape,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("JPEG", "PNG", "WEBP").forEach { fmt ->
                            FilterChip(
                                selected = format.equals(fmt, true),
                                onClick = { format = fmt },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                label = { Text(fmt) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = appLineColor())
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Button(
                    onClick = {
                        onSave(
                            existing?.id,
                            examName,
                            itemLabel,
                            isPdf,
                            minKbText.toIntOrNull(),
                            maxKbText.toIntOrNull() ?: 50,
                            widthText.toIntOrNull(),
                            heightText.toIntOrNull(),
                            format
                        )
                    },
                    shape = AppTokens.ButtonShape,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save preset")
                }
            }
        }
    }
}

@Composable
private fun WarningBanner(text: String) {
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
                modifier = Modifier.size(19.dp)
            )
            Text(text = text, style = MaterialTheme.typography.bodySmall, color = appWarnColor())
        }
    }
}

@Composable
private fun SpecPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(appSurface2Color())
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = appText2Color()
        )
    }
}
