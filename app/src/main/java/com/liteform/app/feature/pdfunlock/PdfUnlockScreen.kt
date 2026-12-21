package com.liteform.app.feature.pdfunlock

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.liteform.app.engine.pdf.PdfSecurityAction

@Composable
fun PdfUnlockScreen(
    onBack: () -> Unit,
    vm: PdfUnlockViewModel = viewModel()
) {
    val context = LocalContext.current
    val ui by vm.uiState.collectAsState()
    val progress by vm.progressState.collectAsState()
    val isRunning = progress is ProgressState.Running

    var showPassword by remember { mutableStateOf(false) }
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
        PdfUnlockResultView(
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

    Box(modifier = Modifier.fillMaxSize()) {
        ToolScaffold(
            title = "Unlock and protect",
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
                                onClick = vm::runAction,
                                enabled = ui.file != null && !isRunning,
                                shape = AppTokens.ButtonShape,
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Text(
                                    text = if (ui.action == PdfSecurityAction.UNLOCK) "Unlock PDF" else "Protect PDF",
                                    style = MaterialTheme.typography.labelLarge
                                )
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
                val selectedFile = ui.file
                if (selectedFile == null) {
                    FilePickerCard(
                        title = "PDF",
                        files = emptyList(),
                        emptyTitle = "Add a PDF",
                        emptySubtitle = "You need the password to unlock a file. Passwords are never saved.",
                        emptyButtonLabel = "Choose PDF",
                        emptyIcon = Icons.Rounded.Lock,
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
                                    imageVector = Icons.Rounded.Lock,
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

                Text(
                    text = "Action",
                    style = MaterialTheme.typography.titleSmall,
                    color = appText2Color(),
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AppTokens.FieldShape)
                        .background(appSurface2Color())
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    PdfSecurityAction.entries.forEach { action ->
                        val active = ui.action == action
                        Surface(
                            onClick = { if (!isRunning) vm.setAction(action) },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(11.dp),
                            color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (active) 1.dp else 0.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.onSurface else appText2Color()
                                )
                            }
                        }
                    }
                }

                val errorText = ui.inlineError ?: (progress as? ProgressState.Failed)?.message

                OutlinedTextField(
                    value = ui.password,
                    onValueChange = vm::setPassword,
                    label = {
                        Text(
                            if (ui.action == PdfSecurityAction.UNLOCK) "PDF password" else "New password"
                        )
                    },
                    placeholder = { Text("Enter the password") },
                    singleLine = true,
                    isError = !errorText.isNullOrBlank(),
                    enabled = !isRunning,
                    shape = AppTokens.FieldShape,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Passwords stay on your phone and are never saved anywhere.",
                    style = MaterialTheme.typography.bodySmall,
                    color = appText3Color(),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                if (ui.action == PdfSecurityAction.PROTECT) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppTokens.FieldShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = "Anyone opening the new PDF will need this password. We cannot recover it for you.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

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
            }
        }

        val running = progress as? ProgressState.Running
        ProgressSheetOverlay(
            visible = running != null,
            title = if (ui.action == PdfSecurityAction.UNLOCK) "Unlocking PDF" else "Protecting PDF",
            percent = running?.percent ?: 0,
            label = running?.label ?: "",
            onCancel = vm::cancelRun
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfUnlockResultView(
    ui: PdfUnlockUiState,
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
                    text = if (ui.action == PdfSecurityAction.UNLOCK) "Password removed" else "PDF protected",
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
