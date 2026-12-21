package com.liteform.app.feature.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liteform.app.AppRoutes
import com.liteform.app.AppTokens
import com.liteform.app.appLineColor
import com.liteform.app.appOkColor
import com.liteform.app.appOkSoftColor
import com.liteform.app.appSurface2Color
import com.liteform.app.appText3Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

data class ToolItem(
    val route: String,
    val title: String,
    val description: String,
    val icon: ImageVector
)

data class ToolGroup(
    val heading: String,
    val tools: List<ToolItem>
)

// Exam Presets intentionally disabled for this release.
private val homeToolGroups: List<ToolGroup> = listOf(
    ToolGroup(
        heading = "Image",
        tools = listOf(
            ToolItem(
                route = AppRoutes.IMAGE_COMPRESS,
                title = "Image Compress",
                description = "Shrink a photo to a size in KB",
                icon = Icons.Rounded.Compress
            ),
            ToolItem(
                route = AppRoutes.IMAGE_CONVERT,
                title = "Image Convert",
                description = "JPEG, PNG, WebP, exact pixels",
                icon = Icons.Rounded.Transform
            )
        )
    ),
    ToolGroup(
        heading = "PDF",
        tools = listOf(
            ToolItem(
                route = AppRoutes.IMAGE_TO_PDF,
                title = "Images to PDF",
                description = "Fit A4 and stay under a size limit",
                icon = Icons.Rounded.AddPhotoAlternate
            ),
            ToolItem(
                route = AppRoutes.PDF_COMPRESS,
                title = "PDF Compress",
                description = "Smaller file, text stays sharp",
                icon = Icons.Rounded.PictureAsPdf
            ),
            ToolItem(
                route = AppRoutes.PDF_UNLOCK,
                title = "PDF Unlock",
                description = "Remove or add a password",
                icon = Icons.Rounded.LockOpen
            ),
            ToolItem(
                route = AppRoutes.PDF_NUP,
                title = "PDF N-up",
                description = "2, 4, 6, 9 or more pages per sheet",
                icon = Icons.Rounded.GridView
            )
        )
    ),
    ToolGroup(
        heading = "Text",
        tools = listOf(
            ToolItem(
                route = AppRoutes.TEXT_TOOLS,
                title = "Text Tools",
                description = "Paste text or read it from a PDF",
                icon = Icons.Rounded.DataObject
            )
        )
    )
)

@Composable
fun HomeScreen(
    onToolClick: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showAbout by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val updateViewModel: UpdateViewModel = viewModel()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()

    // Silent update check on launch; only an available update interrupts the user.
    LaunchedEffect(Unit) {
        updateViewModel.checkForUpdate(manual = false)
    }
    LaunchedEffect(updateState.message) {
        val msg = updateState.message
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            updateViewModel.consumeMessage()
        }
    }
    val listState = rememberLazyListState()
    val showTopDivider by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }

    val normalizedQuery = query.trim().lowercase()
    val filteredGroups = remember(normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            homeToolGroups
        } else {
            homeToolGroups.mapNotNull { group ->
                val matches = group.tools.filter { tool ->
                    tool.title.lowercase().contains(normalizedQuery) ||
                        tool.description.lowercase().contains(normalizedQuery) ||
                        group.heading.lowercase().contains(normalizedQuery)
                }
                if (matches.isEmpty()) null else group.copy(tools = matches)
            }
        }
    }

    Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                FixedHomeBar(
                    onAboutClick = { showAbout = true },
                    showUpdate = updateState.info != null && updateState.phase == UpdatePhase.IDLE,
                    onUpdateClick = { updateViewModel.showAvailableDialog() }
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = if (showTopDivider) appLineColor() else Color.Transparent
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "search") {
                SearchBar(
                    query = query,
                    onQueryChange = { query = it }
                )
            }

            if (normalizedQuery.isEmpty()) {
                item(key = "bento_header") {
                    Text(
                        text = "Start here",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 8.dp, start = 2.dp)
                    )
                }

                item(key = "bento_grid") {
                    QuickActionsBento(onToolClick = onToolClick)
                }
            }

            if (filteredGroups.isEmpty()) {
                item(key = "empty_search") {
                    EmptySearchState()
                }
            } else {
                filteredGroups.forEach { group ->
                    item(key = "group_${group.heading}") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = group.heading,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = AppTokens.CardShape,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, appLineColor())
                            ) {
                                Column {
                                    group.tools.forEachIndexed { index, tool ->
                                        if (index > 0) {
                                            HorizontalDivider(color = appLineColor())
                                        }
                                        ToolListRow(
                                            tool = tool,
                                            onClick = { onToolClick(tool.route) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("LiteForm") },
            text = {
                Text(
                    "Version 1.0.2\n\nAll file processing is done on your device and your files are never uploaded. LiteForm only connects to GitHub to check for and download updates."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAbout = false
                        updateViewModel.checkForUpdate(manual = true)
                    },
                    shape = AppTokens.ButtonShape
                ) {
                    Text("Check for updates")
                }
            },
            dismissButton = {
                Button(
                    onClick = { showAbout = false },
                    shape = AppTokens.ButtonShape
                ) {
                    Text("Close")
                }
            }
        )
    }

    when (updateState.phase) {
        UpdatePhase.CHECKING -> CheckingUpdateDialog(onCancel = { updateViewModel.cancelRunning() })
        UpdatePhase.AVAILABLE -> updateState.info?.let { info ->
            UpdateAvailableDialog(
                info = info,
                currentVersion = updateViewModel.currentVersion,
                onLater = { updateViewModel.dismissDialog() },
                onDownload = { updateViewModel.downloadUpdate() }
            )
        }
        UpdatePhase.DOWNLOADING -> UpdateDownloadingDialog(
            percent = updateState.percent,
            onCancel = { updateViewModel.cancelRunning() }
        )
        UpdatePhase.DOWNLOADED -> {
            val file = updateState.downloadedFile
            val info = updateState.info
            if (file != null && info != null) {
                UpdateReadyDialog(
                    info = info,
                    onLater = { updateViewModel.dismissDialog() },
                    onInstall = { updateViewModel.installDownloaded(file) }
                )
            }
        }
        UpdatePhase.IDLE -> Unit
    }
}

@Composable
private fun FixedHomeBar(
    onAboutClick: () -> Unit,
    showUpdate: Boolean = false,
    onUpdateClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "LiteForm",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = appOkSoftColor()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = appOkColor(),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "On-device",
                        style = MaterialTheme.typography.labelMedium,
                        color = appOkColor()
                    )
                }
            }
            if (showUpdate) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.clickable { onUpdateClick() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Update available",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Update",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            IconButton(onClick = onAboutClick) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "About LiteForm",
                    tint = appText3Color(),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(16.dp),
        color = appSurface2Color()
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = appText3Color(),
                modifier = Modifier.size(20.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search tools",
                        style = MaterialTheme.typography.bodyLarge,
                        color = appText3Color()
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = appText3Color(),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionsBento(onToolClick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(196.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            onClick = { onToolClick(AppRoutes.IMAGE_COMPRESS) },
            modifier = Modifier
                .weight(1.22f)
                .fillMaxHeight(),
            shape = AppTokens.CardShape,
            color = MaterialTheme.colorScheme.primary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = AppTokens.TileShape,
                    color = Color.White.copy(alpha = 0.2f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Compress,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Compress\nimage",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Exact KB limit for forms.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SmallQuickCard(
                title = "Images to PDF",
                icon = Icons.Rounded.AddPhotoAlternate,
                onClick = { onToolClick(AppRoutes.IMAGE_TO_PDF) },
                modifier = Modifier.weight(1f)
            )
            SmallQuickCard(
                title = "Compress PDF",
                icon = Icons.Rounded.PictureAsPdf,
                onClick = { onToolClick(AppRoutes.PDF_COMPRESS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SmallQuickCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = AppTokens.CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, appLineColor())
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = AppTokens.TileShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolListRow(
    tool: ToolItem,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = AppTokens.TileShape,
            color = appSurface2Color(),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tool.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = tool.description,
                style = MaterialTheme.typography.bodySmall,
                color = appText3Color(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = appText3Color(),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun EmptySearchState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = appSurface2Color(),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.SearchOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Text(
            text = "No tool matches that",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Try \"compress\", \"PDF\" or \"print\".",
            style = MaterialTheme.typography.bodyMedium,
            color = appText3Color()
        )
    }
}
