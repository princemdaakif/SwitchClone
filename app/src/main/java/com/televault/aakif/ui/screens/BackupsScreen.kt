package com.televault.aakif.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.BackupAppEntry
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupCategoryGroup
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.ExtrasBackupSummary
import com.televault.aakif.backup.PersonalBackupSummary
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.TelegramChunkPreset
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.local.SafFolderEntity
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.SectionHeading
import com.televault.aakif.ui.components.TactileActionButton
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.components.TactilePillChip
import com.televault.aakif.ui.components.TactileStampPill
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters

@Composable
fun BackupsScreen(
    settings: AppSettings,
    shizukuStatus: ShizukuEngineStatus,
    apps: List<BackupAppEntry>,
    searchQuery: String,
    includeSystemApps: Boolean,
    selectedPackages: Set<String>,
    personalSummary: PersonalBackupSummary,
    extrasSummary: ExtrasBackupSummary,
    localStorageBytes: Long,
    isScanning: Boolean,
    isBusy: Boolean,
    busyMessage: String?,
    selectedCloudCategories: Set<CloudBackupCategory>,
    safFolders: List<SafFolderEntity>,
    pickedFilesCount: Int,
    cloudProgress: CloudBackupProgressState,
    onRefresh: () -> Unit,
    onRecheckEngine: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleSystemApps: () -> Unit,
    onToggleSelectApp: (String) -> Unit,
    onClearAppSelection: () -> Unit,
    onBackupSingleApp: (BackupAppEntry, Boolean) -> Unit,
    onBackupSelectedApps: (Boolean) -> Unit,
    onRestoreSingleApp: (String) -> Unit,
    onDeleteAppBackup: (String) -> Unit,
    onBackupPersonal: (String) -> Unit,
    onRestorePersonal: (String) -> Unit,
    onBackupAllPersonal: () -> Unit,
    onBackupWallpaper: () -> Unit,
    onRestoreWallpaper: () -> Unit,
    onBackupWifi: () -> Unit,
    onToggleCloudCategory: (CloudBackupCategory) -> Unit,
    onSelectAllCloudCategories: () -> Unit,
    onSelectEssentialCloudCategories: () -> Unit,
    onAddSafFolder: (Uri) -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onSetPickedCloudFiles: (List<Uri>) -> Unit,
    onUpdateChunkPreset: (TelegramChunkPreset) -> Unit,
    onUpdateWifiOnly: (Boolean) -> Unit,
    onUpdateIncremental: (Boolean) -> Unit,
    onConnectTelegramClick: () -> Unit,
    onRequestCloudBackupClick: () -> Unit,
    onOpenSettingsRestoreChecklist: () -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit,
    onRetryFailedTransfer: () -> Unit = {},
    onDismissFailedTransfer: () -> Unit = {}
) {
    val tokens = LocalAppDesignTokens.current
    val accessMode = shizukuStatus.activeMode
    var activeSubTab by remember { mutableIntStateOf(0) } // 0 = Cloud Snapshot, 1 = Local Apps, 2 = Device Data
    var includeDataInBackup by remember { mutableStateOf(true) }

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) onAddSafFolder(uri) }

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) onSetPickedCloudFiles(uris) }

    LaunchedEffect(Unit) {
        if (apps.isEmpty()) onRefresh()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .statusBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.horizontalPadding, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Backups",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${accessMode.badge} • Local cache ${Formatters.formatBytes(localStorageBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("backups_refresh_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh backups")
                    }
                }
            }

            // Segmented section pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.horizontalPadding, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TactilePillChip(
                    text = "Cloud Snapshot",
                    selected = activeSubTab == 0,
                    onClick = { activeSubTab = 0 },
                    modifier = Modifier.testTag("backups_tab_cloud")
                )
                TactilePillChip(
                    text = "Local Apps",
                    selected = activeSubTab == 1,
                    onClick = { activeSubTab = 1 },
                    modifier = Modifier.testTag("backups_tab_apps")
                )
                TactilePillChip(
                    text = "Device Data",
                    selected = activeSubTab == 2,
                    onClick = { activeSubTab = 2 },
                    modifier = Modifier.testTag("backups_tab_device")
                )
            }

            AnimatedVisibility(visible = isBusy && !busyMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.horizontalPadding, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = busyMessage.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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

            Spacer(Modifier.height(6.dp))

            when (activeSubTab) {
                0 -> CloudSnapshotTabContent(
                    settings = settings,
                    shizukuStatus = shizukuStatus,
                    selectedCategories = selectedCloudCategories,
                    safFolders = safFolders,
                    pickedFilesCount = pickedFilesCount,
                    onRecheckEngine = onRecheckEngine,
                    onToggleCategory = onToggleCloudCategory,
                    onSelectAll = onSelectAllCloudCategories,
                    onSelectEssentials = onSelectEssentialCloudCategories,
                    onAddSafFolder = { safFolderLauncher.launch(null) },
                    onRemoveSafFolder = onRemoveSafFolder,
                    onPickFiles = { pickFilesLauncher.launch(arrayOf("*/*")) },
                    onUpdateChunkPreset = onUpdateChunkPreset,
                    onUpdateWifiOnly = onUpdateWifiOnly,
                    onUpdateIncremental = onUpdateIncremental,
                    onConnectTelegram = onConnectTelegramClick,
                    onStartCloudBackup = onRequestCloudBackupClick,
                    onOpenSettingsRestoreChecklist = onOpenSettingsRestoreChecklist
                )

                1 -> Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        LocalAppsBackupTabContent(
                            apps = apps,
                            searchQuery = searchQuery,
                            includeSystemApps = includeSystemApps,
                            includeDataInBackup = includeDataInBackup,
                            selectedPackages = selectedPackages,
                            onSearchChange = onSearchChange,
                            onToggleSystemApps = onToggleSystemApps,
                            onToggleIncludeData = { includeDataInBackup = it },
                            onToggleSelectApp = onToggleSelectApp,
                            onBackupSingle = { app -> onBackupSingleApp(app, includeDataInBackup) },
                            onRestoreSingle = onRestoreSingleApp,
                            onDeleteSingle = onDeleteAppBackup,
                            isScanning = isScanning
                        )
                    }
                    AnimatedVisibility(visible = selectedPackages.isNotEmpty()) {
                        Surface(
                            tonalElevation = 4.dp,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${selectedPackages.size} selected",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = onClearAppSelection) { Text("Clear") }
                                    Button(onClick = { onBackupSelectedApps(includeDataInBackup) }) {
                                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Back Up")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> LocalPersonalAndExtrasTabContent(
                    accessMode = accessMode,
                    personalSummary = personalSummary,
                    extrasSummary = extrasSummary,
                    onBackupAllPersonal = onBackupAllPersonal,
                    onBackupPersonal = onBackupPersonal,
                    onRestorePersonal = onRestorePersonal,
                    onBackupWallpaper = onBackupWallpaper,
                    onRestoreWallpaper = onRestoreWallpaper,
                    onBackupWifi = onBackupWifi
                )
            }
        }
    }
}

@Composable
private fun CloudSnapshotTabContent(
    settings: AppSettings,
    shizukuStatus: ShizukuEngineStatus,
    selectedCategories: Set<CloudBackupCategory>,
    safFolders: List<SafFolderEntity>,
    pickedFilesCount: Int,
    onRecheckEngine: () -> Unit,
    onToggleCategory: (CloudBackupCategory) -> Unit,
    onSelectAll: () -> Unit,
    onSelectEssentials: () -> Unit,
    onAddSafFolder: () -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onPickFiles: () -> Unit,
    onUpdateChunkPreset: (TelegramChunkPreset) -> Unit,
    onUpdateWifiOnly: (Boolean) -> Unit,
    onUpdateIncremental: (Boolean) -> Unit,
    onConnectTelegram: () -> Unit,
    onStartCloudBackup: () -> Unit,
    onOpenSettingsRestoreChecklist: () -> Unit
) {
    val tokens = LocalAppDesignTokens.current
    val expandedGroups = remember {
        mutableStateMapOf(
            CloudBackupCategoryGroup.SYSTEM_DEVICE to true,
            CloudBackupCategoryGroup.COMMUNICATION to true,
            CloudBackupCategoryGroup.MEDIA to false,
            CloudBackupCategoryGroup.FILES to false,
            CloudBackupCategoryGroup.APPLICATIONS to false
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = tokens.horizontalPadding, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Telegram connection + Engine status
        item {
            TactileCard(
                containerColor = if (settings.telegramLinked) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (settings.telegramLinked) MintSuccess.copy(alpha = 0.14f)
                                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (settings.telegramLinked) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = if (settings.telegramLinked) MintSuccess else MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (settings.telegramLinked) "Saved Messages Connected" else "Connect Telegram Account",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (settings.telegramLinked) {
                                    settings.telegramChatLabel.ifBlank { "Personal Saved Messages" }
                                } else {
                                    "Sign in with phone + OTP to enable unlimited AES-256-GCM cloud backups"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!settings.telegramLinked) {
                            Button(
                                onClick = onConnectTelegram,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.height(48.dp)
                            ) { Text("Sign In") }
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (shizukuStatus.activeMode == BackupAccessMode.STANDARD_NON_ROOT) AmberBadge else MintSuccess,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = shizukuStatus.activeMode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = shizukuStatus.summaryLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(onClick = onRecheckEngine) { Text("Recheck") }
                    }
                }
            }
        }

        // Presets + Primary Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TactilePillChip(
                    text = "Full Backup",
                    selected = selectedCategories.size == CloudBackupCategory.entries.size,
                    onClick = onSelectAll,
                    modifier = Modifier.testTag("preset_full_backup_chip")
                )
                TactilePillChip(
                    text = "Essentials",
                    selected = false,
                    onClick = onSelectEssentials,
                    modifier = Modifier.testTag("preset_essentials_chip")
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${selectedCategories.size} selected",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Expandable category cards
        items(CloudBackupCategoryGroup.entries, key = { it.name }) { group ->
            val groupItems = CloudBackupCategory.entries.filter { it.group == group }
            val enabledCount = groupItems.count { it in selectedCategories }
            val expanded = expandedGroups[group] ?: false

            TactileCard {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { expandedGroups[group] = !expanded }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(group.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$enabledCount / ${groupItems.size} categories enabled",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (enabledCount > 0) {
                            TactileStampPill(text = "$enabledCount on")
                            Spacer(Modifier.width(6.dp))
                        }
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand"
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            groupItems.forEach { cat ->
                                val checked = cat in selectedCategories
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleCategory(cat) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { onToggleCategory(cat) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = cat.note,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SAF Folders & Custom Files
        item {
            TactileCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeading("Custom Files & SAF Folders")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPickFiles,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (pickedFilesCount > 0) "Files ($pickedFilesCount)" else "Pick Files")
                        }
                        OutlinedButton(
                            onClick = onAddSafFolder,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Folder")
                        }
                    }
                    safFolders.forEach { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = folder.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = { onRemoveSafFolder(folder.treeUri) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove folder", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Chunk Size & Sync Options
        item {
            TactileCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeading("Chunk Split & Sync Options")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TelegramChunkPreset.entries) { preset ->
                            TactilePillChip(
                                text = preset.label.substringBefore(" "),
                                selected = settings.telegramChunkPreset == preset,
                                onClick = { onUpdateChunkPreset(preset) }
                            )
                        }
                    }
                    Text(
                        text = "${settings.telegramChunkPreset.label} • ${settings.telegramChunkPreset.note}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Incremental & Deduplicated", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Skip unchanged files by SHA-256 hash", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(checked = settings.cloudIncrementalEnabled, onCheckedChange = onUpdateIncremental)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Wi-Fi Only Upload", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Pause cloud uploads on mobile data", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(checked = settings.cloudWifiOnly, onCheckedChange = onUpdateWifiOnly)
                    }
                }
            }
        }

        // Primary CTAs
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TactileActionButton(
                    text = if (settings.telegramLinked) "Back Up to Telegram (${selectedCategories.size})" else "Sign In to Back Up",
                    icon = if (settings.telegramLinked) Icons.Rounded.CloudUpload else Icons.Rounded.CheckCircle,
                    onClick = if (settings.telegramLinked) onStartCloudBackup else onConnectTelegram,
                    enabled = !settings.telegramLinked || selectedCategories.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backups_primary_upload_button")
                )
                OutlinedButton(
                    onClick = onOpenSettingsRestoreChecklist,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("backups_settings_checklist_button")
                ) {
                    Icon(Icons.Rounded.SettingsBackupRestore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("System Settings Restore Checklist")
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
