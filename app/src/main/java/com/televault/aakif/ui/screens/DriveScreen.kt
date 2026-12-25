package com.televault.aakif.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.SavedMessagesLibraryCategory
import com.televault.aakif.backup.TelegramRemoteBackupSummary
import com.televault.aakif.data.model.DriveSortOrder
import com.televault.aakif.data.model.DriveViewMode
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.DriveEmptyState
import com.televault.aakif.ui.components.ShimmerPlaceholderCard
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.components.TactilePillChip
import com.televault.aakif.ui.components.TactileStampPill
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DriveScreen(
    telegramLinked: Boolean,
    remoteBackups: List<TelegramRemoteBackupSummary>,
    isLoadingDrive: Boolean,
    searchQuery: String,
    categoryFilter: SavedMessagesLibraryCategory,
    viewMode: DriveViewMode,
    sortOrder: DriveSortOrder,
    selectedBackupIds: Set<String>,
    cloudProgress: CloudBackupProgressState,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (SavedMessagesLibraryCategory) -> Unit,
    onToggleViewMode: () -> Unit,
    onSelectSortOrder: (DriveSortOrder) -> Unit,
    onToggleSelectBackup: (String) -> Unit,
    onClearSelection: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRefresh: () -> Unit,
    onConnectTelegramClick: () -> Unit,
    onRestoreAllClick: (TelegramRemoteBackupSummary) -> Unit,
    onSelectiveRestoreClick: (TelegramRemoteBackupSummary) -> Unit,
    onInspectPartsClick: (TelegramRemoteBackupSummary) -> Unit,
    onDeleteSingleClick: (TelegramRemoteBackupSummary) -> Unit,
    onUploadSingleFile: (Uri) -> Unit,
    onAddSafFolder: (Uri) -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit,
    onRetryFailedTransfer: () -> Unit = {},
    onDismissFailedTransfer: () -> Unit = {}
) {
    val tokens = LocalAppDesignTokens.current
    var showSortMenu by remember { mutableStateOf(false) }
    var activeDetailBackup by remember { mutableStateOf<TelegramRemoteBackupSummary?>(null) }
    var showUploadSheet by remember { mutableStateOf(false) }

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            showUploadSheet = false
            onUploadSingleFile(uri)
        }
    }
    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            showUploadSheet = false
            onAddSafFolder(uri)
        }
    }

    LaunchedEffect(telegramLinked) {
        if (telegramLinked && remoteBackups.isEmpty() && !isLoadingDrive) {
            onRefresh()
        }
    }

    val filteredBackups = remember(remoteBackups, searchQuery, categoryFilter, sortOrder) {
        val byCat = if (categoryFilter == SavedMessagesLibraryCategory.TELEVAULT_BACKUPS) {
            remoteBackups
        } else {
            remoteBackups.filter { b ->
                b.libraryCategoryId.equals(categoryFilter.id, ignoreCase = true) ||
                    b.libraryCategories.any { it.equals(categoryFilter.id, ignoreCase = true) }
            }
        }
        val q = searchQuery.trim().lowercase()
        val byQuery = if (q.isEmpty()) byCat else byCat.filter { b ->
            b.backupId.lowercase().contains(q) ||
                b.originalFileName.lowercase().contains(q) ||
                b.deviceName.lowercase().contains(q) ||
                b.backupMode.lowercase().contains(q) ||
                b.libraryCategoryId.lowercase().contains(q)
        }
        when (sortOrder) {
            DriveSortOrder.DATE_DESC -> byQuery.sortedByDescending { it.createdAtMillis }
            DriveSortOrder.DATE_ASC -> byQuery.sortedBy { it.createdAtMillis }
            DriveSortOrder.SIZE_DESC -> byQuery.sortedByDescending { it.totalEncryptedBytes }
            DriveSortOrder.NAME_ASC -> byQuery.sortedBy {
                (it.originalFileName.ifBlank { it.backupId }).lowercase()
            }
        }
    }

    val multiSelectActive = selectedBackupIds.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .statusBarsPadding()
        ) {
            // Contextual top bar OR Search bar
            if (multiSelectActive) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onClearSelection) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                            }
                            Text(
                                text = "${selectedBackupIds.size} selected",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onDeleteSelected,
                                modifier = Modifier.testTag("drive_delete_selected_button")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete selected backups",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.horizontalPadding, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search Saved Messages...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drive_search_input")
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("drive_refresh_button")
                    ) {
                        if (isLoadingDrive) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Drive")
                        }
                    }
                }
            }

            // Virtual category filter chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = tokens.horizontalPadding, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SavedMessagesLibraryCategory.entries, key = { it.id }) { cat ->
                    val count = if (cat == SavedMessagesLibraryCategory.TELEVAULT_BACKUPS) {
                        remoteBackups.size
                    } else {
                        remoteBackups.count {
                            it.libraryCategoryId.equals(cat.id, ignoreCase = true) ||
                                it.libraryCategories.any { c -> c.equals(cat.id, ignoreCase = true) }
                        }
                    }
                    val label = if (count > 0) "${cat.shortTitle} ($count)" else cat.shortTitle
                    TactilePillChip(
                        text = label,
                        selected = categoryFilter == cat,
                        onClick = { onSelectCategory(cat) },
                        modifier = Modifier.testTag("drive_filter_${cat.id.lowercase()}")
                    )
                }
            }

            // Virtual folder disclosure pill
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.horizontalPadding, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Categories are organized using searchable captions & manifests inside Telegram Saved Messages.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (cloudProgress.isRunning || cloudProgress.stage == CloudTransferStage.FAILED) {
                CloudLiveProgressBanner(
                    state = cloudProgress,
                    onTogglePause = onTogglePauseCloud,
                    onCancel = onCancelCloud,
                    onRetry = onRetryFailedTransfer,
                    onDismiss = onDismissFailedTransfer,
                    modifier = Modifier.padding(horizontal = tokens.horizontalPadding, vertical = 6.dp)
                )
            }

            // Sort + View Mode toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.horizontalPadding, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${filteredBackups.size} backup(s) • ${Formatters.formatBytes(filteredBackups.sumOf { it.totalEncryptedBytes })}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            modifier = Modifier.testTag("drive_sort_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort backups")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            DriveSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        onSelectSortOrder(order)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onToggleViewMode,
                        modifier = Modifier.testTag("drive_view_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (viewMode == DriveViewMode.LIST) {
                                Icons.Rounded.GridView
                            } else {
                                Icons.AutoMirrored.Rounded.ViewList
                            },
                            contentDescription = "Toggle list or grid view"
                        )
                    }
                }
            }

            // Content area
            Box(modifier = Modifier.weight(1f)) {
                when {
                    !telegramLinked -> {
                        DriveEmptyState(
                            title = "Connect Telegram Saved Messages",
                            subtitle = "Sign in directly with your phone number and OTP to browse, upload, and restore your encrypted cloud vault.",
                            icon = Icons.Rounded.CloudOff,
                            actionLabel = "Sign In to Telegram",
                            onActionClick = onConnectTelegramClick
                        )
                    }

                    isLoadingDrive && remoteBackups.isEmpty() -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = tokens.horizontalPadding, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(5) { ShimmerPlaceholderCard(heightDp = 90) }
                        }
                    }

                    filteredBackups.isEmpty() -> {
                        DriveEmptyState(
                            title = if (searchQuery.isNotBlank()) "No matching backups" else "Your Cloud Vault is empty",
                            subtitle = if (searchQuery.isNotBlank()) {
                                "Try a different BACKUP_ID, filename, or category filter."
                            } else {
                                "Tap + below to upload any file (auto-split & AES-256-GCM encrypted) directly to Saved Messages."
                            },
                            icon = Icons.Rounded.CloudDone,
                            actionLabel = if (searchQuery.isNotBlank()) "Clear Search" else "Upload File",
                            onActionClick = {
                                if (searchQuery.isNotBlank()) onSearchChange("") else showUploadSheet = true
                            }
                        )
                    }

                    viewMode == DriveViewMode.LIST -> {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = tokens.horizontalPadding,
                                end = tokens.horizontalPadding,
                                top = 4.dp,
                                bottom = 92.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredBackups, key = { it.backupId }) { backup ->
                                val selected = backup.backupId in selectedBackupIds
                                DriveBackupListCard(
                                    backup = backup,
                                    selected = selected,
                                    multiSelectActive = multiSelectActive,
                                    onClick = {
                                        if (multiSelectActive) onToggleSelectBackup(backup.backupId)
                                        else activeDetailBackup = backup
                                    },
                                    onLongClick = { onToggleSelectBackup(backup.backupId) }
                                )
                            }
                        }
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 156.dp),
                            contentPadding = PaddingValues(
                                start = tokens.horizontalPadding,
                                end = tokens.horizontalPadding,
                                top = 4.dp,
                                bottom = 92.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredBackups, key = { it.backupId }) { backup ->
                                val selected = backup.backupId in selectedBackupIds
                                DriveBackupGridCard(
                                    backup = backup,
                                    selected = selected,
                                    multiSelectActive = multiSelectActive,
                                    onClick = {
                                        if (multiSelectActive) onToggleSelectBackup(backup.backupId)
                                        else activeDetailBackup = backup
                                    },
                                    onLongClick = { onToggleSelectBackup(backup.backupId) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Google Drive-style '+' Floating Action Button
        if (telegramLinked) {
            FloatingActionButton(
                onClick = { showUploadSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 18.dp)
                    .testTag("drive_upload_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Upload to Telegram Drive")
            }
        }
    }

    // Upload options sheet
    if (showUploadSheet) {
        ModalBottomSheet(
            onDismissRequest = { showUploadSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Upload to Saved Messages",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Files are AES-256-GCM encrypted locally, split into SHA-256 verified parts, and uploaded to your personal Telegram Saved Messages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                TactileCard(onClick = { singleFileLauncher.launch(arrayOf("*/*")) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Upload File (Auto-Split)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Encrypt & upload any large video, archive, PDF, or APK", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                TactileCard(onClick = { safFolderLauncher.launch(null) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Link SAF Folder for Backups", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Include any local folder in your TeleVault snapshots", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Metadata / Preview Bottom Sheet
    val detail = activeDetailBackup
    if (detail != null) {
        val libCat = remember(detail.libraryCategoryId) {
            SavedMessagesLibraryCategory.fromId(detail.libraryCategoryId)
        }
        ModalBottomSheet(
            onDismissRequest = { activeDetailBackup = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIcon(libCat),
                            contentDescription = libCat.shortTitle,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = detail.originalFileName.ifBlank { detail.backupId },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = libCat.displayTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                HorizontalDivider()

                MetadataLine("BACKUP_ID", detail.backupId)
                MetadataLine("DEVICE_ID", detail.deviceId.ifBlank { detail.deviceName })
                MetadataLine("BACKUP_DATE", detail.backupDateUtc.ifBlank { Formatters.formatTimestamp(detail.createdAtMillis) })
                MetadataLine("FILE_SIZE", Formatters.formatBytes(detail.totalEncryptedBytes))
                MetadataLine("TOTAL_PARTS", "${detail.parts.size} encrypted part(s)")
                MetadataLine("TYPE", detail.backupMode)
                if (detail.plainArchiveSha256.isNotBlank()) {
                    MetadataLine("SHA256_CHECKSUM", "${detail.plainArchiveSha256.take(18)}...${detail.plainArchiveSha256.takeLast(8)}")
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            activeDetailBackup = null
                            onRestoreAllClick(detail)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore All")
                    }
                    OutlinedButton(
                        onClick = {
                            activeDetailBackup = null
                            onSelectiveRestoreClick(detail)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Selective")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            activeDetailBackup = null
                            onInspectPartsClick(detail)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Inspect Parts")
                    }
                    OutlinedButton(
                        onClick = {
                            activeDetailBackup = null
                            onDeleteSingleClick(detail)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DriveBackupListCard(
    backup: TelegramRemoteBackupSummary,
    selected: Boolean,
    multiSelectActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val libCat = remember(backup.libraryCategoryId) {
        SavedMessagesLibraryCategory.fromId(backup.libraryCategoryId)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surface,
        tonalElevation = if (selected) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (multiSelectActive) {
                Checkbox(checked = selected, onCheckedChange = { onClick() })
                Spacer(Modifier.width(4.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(libCat),
                        contentDescription = libCat.shortTitle,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = backup.originalFileName.ifBlank { backup.backupId },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${libCat.shortTitle} • ${backup.parts.size} part(s) • ${Formatters.formatBytes(backup.totalEncryptedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = backup.backupDateUtc.ifBlank { Formatters.formatTimestamp(backup.createdAtMillis) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = "SHA-256 Verified",
                tint = MintSuccess,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DriveBackupGridCard(
    backup: TelegramRemoteBackupSummary,
    selected: Boolean,
    multiSelectActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val libCat = remember(backup.libraryCategoryId) {
        SavedMessagesLibraryCategory.fromId(backup.libraryCategoryId)
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.surface,
        tonalElevation = if (selected) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(libCat),
                        contentDescription = libCat.shortTitle,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (multiSelectActive) {
                    Checkbox(checked = selected, onCheckedChange = { onClick() })
                } else {
                    TactileStampPill(text = "${backup.parts.size}p")
                }
            }
            Text(
                text = backup.originalFileName.ifBlank { backup.backupId },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = Formatters.formatBytes(backup.totalEncryptedBytes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = backup.backupDateUtc.ifBlank { Formatters.formatTimestamp(backup.createdAtMillis) },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun categoryIcon(cat: SavedMessagesLibraryCategory): ImageVector = when (cat) {
    SavedMessagesLibraryCategory.TELEVAULT_BACKUPS -> Icons.Rounded.CloudDone
    SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP -> Icons.Rounded.FolderZip
    SavedMessagesLibraryCategory.PHOTOS -> Icons.Rounded.Image
    SavedMessagesLibraryCategory.VIDEOS -> Icons.Rounded.Movie
    SavedMessagesLibraryCategory.MUSIC_AUDIO -> Icons.Rounded.LibraryMusic
    SavedMessagesLibraryCategory.DOCUMENTS -> Icons.Rounded.Description
    SavedMessagesLibraryCategory.CONTACTS -> Icons.Rounded.Contacts
    SavedMessagesLibraryCategory.SMS_CALL_LOGS -> Icons.Rounded.Sms
    SavedMessagesLibraryCategory.APK_APPLICATIONS -> Icons.Rounded.Apps
    SavedMessagesLibraryCategory.SYSTEM_SETTINGS -> Icons.Rounded.Settings
}
