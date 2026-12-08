package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.backup.BackupAccessMode
import com.example.backup.BackupAppEntry
import com.example.backup.BackupScheduleMode
import com.example.backup.CloudBackupCategory
import com.example.backup.CloudBackupCategoryGroup
import com.example.backup.CloudBackupManifest
import com.example.backup.CloudBackupProgressState
import com.example.backup.ExtrasBackupSummary
import com.example.backup.PersonalBackupSummary
import com.example.backup.RestoreReportSummary
import com.example.backup.TelegramChunkPreset
import com.example.backup.TelegramLinkStartResponse
import com.example.backup.TelegramRemoteBackupSummary
import com.example.data.local.AppSettings
import com.example.data.local.CloudBackupRunEntity
import com.example.data.local.CloudRestoreRunEntity
import com.example.data.local.SafFolderEntity
import com.example.ui.components.SectionHeading
import com.example.ui.components.TactileActionButton
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileHeaderBar
import com.example.ui.components.TactilePillChip
import com.example.ui.components.TactileStampPill
import com.example.ui.theme.MintSuccess
import com.example.util.Formatters

private enum class BackupCenterTab(val title: String) {
    CLOUD_BACKUP("Telegram Cloud"),
    CLOUD_RESTORE("Restore & History"),
    LOCAL_APPS("Local Apps"),
    LOCAL_DEVICE("Local Device")
}

@Composable
fun BackupScreen(
    settings: AppSettings,
    accessMode: BackupAccessMode,
    apps: List<BackupAppEntry>,
    searchQuery: String,
    includeSystemApps: Boolean,
    selectedPackages: Set<String>,
    personalSummary: PersonalBackupSummary,
    extrasSummary: ExtrasBackupSummary,
    backupDirectoryPath: String,
    localStorageBytes: Long,
    isBusy: Boolean,
    busyMessage: String?,
    selectedCloudCategories: Set<CloudBackupCategory>,
    safFolders: List<SafFolderEntity>,
    pickedFilesCount: Int,
    cloudProgress: CloudBackupProgressState,
    telegramLinkSession: TelegramLinkStartResponse?,
    remoteBackups: List<TelegramRemoteBackupSummary>,
    cloudBackupRuns: List<CloudBackupRunEntity>,
    cloudRestoreRuns: List<CloudRestoreRunEntity>,
    unlockedManifest: CloudBackupManifest?,
    lastRestoreReport: RestoreReportSummary?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRecheckRoot: () -> Unit,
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
    onSendBackupsToPhone: () -> Unit,
    onStartTelegramLinking: (String) -> Unit,
    onCancelTelegramLinking: () -> Unit,
    onUnlinkTelegram: () -> Unit,
    onToggleCloudCategory: (CloudBackupCategory) -> Unit,
    onSelectAllCloudCategories: () -> Unit,
    onSelectEssentialCloudCategories: () -> Unit,
    onAddSafFolder: (Uri) -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onSetPickedCloudFiles: (List<Uri>) -> Unit,
    onStartCloudBackup: (password: String, incremental: Boolean, storeForSchedule: Boolean, rawFileUri: Uri?) -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit,
    onRefreshRemoteBackups: () -> Unit,
    onUnlockRemoteBackup: (TelegramRemoteBackupSummary, String, Boolean) -> Unit,
    onDismissUnlockedManifest: () -> Unit,
    onStartCloudRestore: (CloudBackupManifest, String, Set<CloudBackupCategory>, Set<String>?) -> Unit,
    onClearRestoreReport: () -> Unit,
    onInstallApk: (String) -> Unit,
    onDeleteCloudBackup: (TelegramRemoteBackupSummary) -> Unit,
    onUpdateSchedule: (BackupScheduleMode) -> Unit,
    onUpdateChunkPreset: (TelegramChunkPreset) -> Unit,
    onUpdateWifiOnly: (Boolean) -> Unit,
    onUpdateIncremental: (Boolean) -> Unit
) {
    var activeTab by remember { mutableStateOf(BackupCenterTab.CLOUD_BACKUP) }
    var includeDataInLocal by remember { mutableStateOf(true) }
    var showTelegramConnectDialog by remember { mutableStateOf(false) }
    var showBackupPasswordPrompt by remember { mutableStateOf(false) }
    var pendingRawLargeFileUri by remember { mutableStateOf<Uri?>(null) }
    var pendingDecryptSummary by remember { mutableStateOf<Pair<TelegramRemoteBackupSummary, Boolean>?>(null) }
    var inspectingBackupSummary by remember { mutableStateOf<TelegramRemoteBackupSummary?>(null) }
    var lastEnteredRestorePassword by remember { mutableStateOf("") }

    val safFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) onAddSafFolder(uri) }

    val pickFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) onSetPickedCloudFiles(uris) }

    val splitLargeFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRawLargeFileUri = uri
            showBackupPasswordPrompt = true
        }
    }

    LaunchedEffect(Unit) {
        onRefresh()
        if (settings.telegramLinked) onRefreshRemoteBackups()
    }

    if (showTelegramConnectDialog) {
        TelegramConnectDialog(
            initialBackendUrl = settings.telegramBackendUrl,
            activeLinkSession = telegramLinkSession,
            onStartLinking = onStartTelegramLinking,
            onCancelLinking = onCancelTelegramLinking,
            onDismiss = { showTelegramConnectDialog = false }
        )
    }

    if (showBackupPasswordPrompt) {
        val isRawFile = pendingRawLargeFileUri != null
        BackupPasswordPromptDialog(
            title = if (isRawFile) "Split, Encrypt & Upload Large File" else "Encrypt & Upload to Telegram",
            subtitle = "Files exceeding the chunk limit are automatically split into numbered parts (.part001, .part002...) and encrypted with AES-256-GCM.",
            showScheduleStoreOption = !isRawFile,
            confirmLabel = if (isRawFile) "Split & Upload" else "Encrypt & Upload",
            onConfirm = { pw, storeForSchedule ->
                val targetUri = pendingRawLargeFileUri
                pendingRawLargeFileUri = null
                showBackupPasswordPrompt = false
                onStartCloudBackup(pw, settings.cloudIncrementalEnabled, storeForSchedule, targetUri)
            },
            onDismiss = {
                pendingRawLargeFileUri = null
                showBackupPasswordPrompt = false
            }
        )
    }

    pendingDecryptSummary?.let { (remote, restoreAllImmediately) ->
        BackupPasswordPromptDialog(
            title = if (restoreAllImmediately) "One-Tap Complete Restore" else "Decrypt Cloud Manifest",
            subtitle = "Enter the encryption password for ${remote.backupId} (${remote.originalFileName.ifBlank { remote.deviceName }} • ${remote.parts.size} parts).",
            showScheduleStoreOption = false,
            confirmLabel = if (restoreAllImmediately) "Download, Merge & Restore" else "Unlock Backup",
            onConfirm = { pw, _ ->
                lastEnteredRestorePassword = pw
                pendingDecryptSummary = null
                onUnlockRemoteBackup(remote, pw, restoreAllImmediately)
            },
            onDismiss = { pendingDecryptSummary = null }
        )
    }

    inspectingBackupSummary?.let { remote ->
        BackupPartsInspectorDialog(
            backupId = remote.backupId,
            originalFileName = remote.originalFileName,
            backupMode = remote.backupMode,
            totalBytes = remote.totalEncryptedBytes,
            plainSha256 = remote.plainArchiveSha256,
            parts = remote.parts,
            onOneTapRestore = {
                inspectingBackupSummary = null
                pendingDecryptSummary = remote to true
            },
            onDismiss = { inspectingBackupSummary = null }
        )
    }

    unlockedManifest?.let { manifest ->
        SmartRestorePickerDialog(
            manifest = manifest,
            onRestore = { cats, files ->
                onStartCloudRestore(manifest, lastEnteredRestorePassword, cats, files)
            },
            onDismiss = onDismissUnlockedManifest
        )
    }

    lastRestoreReport?.let { report ->
        RestoreReportDialog(
            report = report,
            onInstallApk = onInstallApk,
            onDismiss = onClearRestoreReport
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (activeTab == BackupCenterTab.LOCAL_APPS && selectedPackages.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${selectedPackages.size} app(s) selected", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                if (accessMode == BackupAccessMode.ROOT) "APK + Root private data" else "APK + shared Android/data",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onClearAppSelection) { Text("Clear") }
                            TactileActionButton(
                                text = "Backup (${selectedPackages.size})",
                                onClick = { onBackupSelectedApps(includeDataInLocal) }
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
                .statusBarsPadding()
        ) {
            TactileHeaderBar(
                title = "SwitchClone Backup & Cloud",
                subtitle = accessMode.label,
                leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                onLeadingClick = onBack,
                trailingIcon = Icons.Rounded.Refresh,
                onTrailingClick = {
                    onRefresh()
                    if (settings.telegramLinked) onRefreshRemoteBackups()
                }
            )

            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primary)
                if (!busyMessage.isNullOrBlank()) {
                    Text(
                        text = busyMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }

            if (cloudProgress.isRunning) {
                CloudProgressCard(
                    state = cloudProgress,
                    onTogglePause = onTogglePauseCloud,
                    onCancel = onCancelCloud,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(BackupCenterTab.entries) { tab ->
                    TactilePillChip(
                        text = tab.title,
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        modifier = Modifier.testTag("backup_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (activeTab) {
                BackupCenterTab.CLOUD_BACKUP -> {
                    TelegramCloudBackupTab(
                        settings = settings,
                        selectedCategories = selectedCloudCategories,
                        safFolders = safFolders,
                        pickedFilesCount = pickedFilesCount,
                        isRunning = cloudProgress.isRunning,
                        onConnectTelegram = { showTelegramConnectDialog = true },
                        onUnlinkTelegram = onUnlinkTelegram,
                        onToggleCategory = onToggleCloudCategory,
                        onSelectAll = onSelectAllCloudCategories,
                        onSelectEssential = onSelectEssentialCloudCategories,
                        onPickSafFolder = { safFolderLauncher.launch(null) },
                        onRemoveSafFolder = onRemoveSafFolder,
                        onPickCustomFiles = { pickFilesLauncher.launch(arrayOf("*/*")) },
                        onPickLargeSingleFile = {
                            if (settings.telegramLinked) splitLargeFileLauncher.launch(arrayOf("*/*"))
                            else showTelegramConnectDialog = true
                        },
                        onUpdateSchedule = onUpdateSchedule,
                        onUpdateChunkPreset = onUpdateChunkPreset,
                        onUpdateWifiOnly = onUpdateWifiOnly,
                        onUpdateIncremental = onUpdateIncremental,
                        onStartUpload = {
                            pendingRawLargeFileUri = null
                            showBackupPasswordPrompt = true
                        }
                    )
                }

                BackupCenterTab.CLOUD_RESTORE -> {
                    TelegramCloudRestoreAndHistoryTab(
                        settings = settings,
                        localStorageBytes = localStorageBytes,
                        remoteBackups = remoteBackups,
                        backupRuns = cloudBackupRuns,
                        restoreRuns = cloudRestoreRuns,
                        onConnectTelegram = { showTelegramConnectDialog = true },
                        onRefreshRemote = onRefreshRemoteBackups,
                        onInspectParts = { inspectingBackupSummary = it },
                        onOneTapCompleteRestore = { pendingDecryptSummary = it to true },
                        onSelectiveRestore = { pendingDecryptSummary = it to false },
                        onDeleteCloudBackup = onDeleteCloudBackup
                    )
                }

                BackupCenterTab.LOCAL_APPS -> {
                    LocalAppsBackupTabContent(
                        apps = apps,
                        searchQuery = searchQuery,
                        includeSystemApps = includeSystemApps,
                        includeDataInBackup = includeDataInLocal,
                        selectedPackages = selectedPackages,
                        onSearchChange = onSearchChange,
                        onToggleSystemApps = onToggleSystemApps,
                        onToggleIncludeData = { includeDataInLocal = it },
                        onToggleSelectApp = onToggleSelectApp,
                        onBackupSingle = { onBackupSingleApp(it, includeDataInLocal) },
                        onRestoreSingle = onRestoreSingleApp,
                        onDeleteSingle = onDeleteAppBackup
                    )
                }

                BackupCenterTab.LOCAL_DEVICE -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TactileCard(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TactileStampPill(
                                            text = accessMode.badge,
                                            backgroundColor = if (accessMode == BackupAccessMode.ROOT) MintSuccess.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = if (accessMode == BackupAccessMode.ROOT) MintSuccess
                                            else MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (accessMode == BackupAccessMode.ROOT) "Root granted" else "Non-Root ready",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = backupDirectoryPath,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = onRecheckRoot) { Text("Test Root") }
                            }
                        }

                        LocalPersonalAndExtrasTabContent(
                            accessMode = accessMode,
                            personalSummary = personalSummary,
                            extrasSummary = extrasSummary,
                            onBackupAllPersonal = onBackupAllPersonal,
                            onBackupPersonal = onBackupPersonal,
                            onRestorePersonal = onRestorePersonal,
                            onBackupWallpaper = onBackupWallpaper,
                            onRestoreWallpaper = onRestoreWallpaper,
                            onBackupWifi = onBackupWifi,
                            onSendBackups = onSendBackupsToPhone
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelegramCloudBackupTab(
    settings: AppSettings,
    selectedCategories: Set<CloudBackupCategory>,
    safFolders: List<SafFolderEntity>,
    pickedFilesCount: Int,
    isRunning: Boolean,
    onConnectTelegram: () -> Unit,
    onUnlinkTelegram: () -> Unit,
    onToggleCategory: (CloudBackupCategory) -> Unit,
    onSelectAll: () -> Unit,
    onSelectEssential: () -> Unit,
    onPickSafFolder: () -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onPickCustomFiles: () -> Unit,
    onPickLargeSingleFile: () -> Unit,
    onUpdateSchedule: (BackupScheduleMode) -> Unit,
    onUpdateChunkPreset: (TelegramChunkPreset) -> Unit,
    onUpdateWifiOnly: (Boolean) -> Unit,
    onUpdateIncremental: (Boolean) -> Unit,
    onStartUpload: () -> Unit
) {
    var expandedGroup by remember { mutableStateOf<CloudBackupCategoryGroup?>(CloudBackupCategoryGroup.SYSTEM_DEVICE) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Telegram Link Card
        item {
            TactileCard(
                containerColor = if (settings.telegramLinked) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(if (settings.telegramLinked) MintSuccess.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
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
                            text = if (settings.telegramLinked) "Linked: ${settings.telegramChatLabel}"
                            else "Connect Telegram Bot",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (settings.telegramLinked)
                                "Bot @${settings.telegramBotUsername} • Auto-split & AES-256 encrypted"
                            else "Link a private Telegram bot chat for split cloud backup storage",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (settings.telegramLinked) {
                        IconButton(onClick = onUnlinkTelegram) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect Telegram")
                        }
                    } else {
                        TactileActionButton(
                            text = "Connect",
                            onClick = onConnectTelegram,
                            modifier = Modifier.testTag("connect_telegram_button")
                        )
                    }
                }
            }
        }

        // Large Single File Auto-Split Card
        item {
            TactileCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeading("Large File Auto-Splitting & Merge", settings.telegramChunkPreset.label)
                    Text(
                        "Pick any large video, ZIP, RAR, APK, or document. SwitchClone automatically splits it into numbered parts (.part001, .part002...) within Telegram's API limit, uploads all parts with SHA-256 verification, and auto-merges them back into the original file on restore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(TelegramChunkPreset.entries) { preset ->
                            TactilePillChip(
                                text = preset.label,
                                selected = settings.telegramChunkPreset == preset,
                                onClick = { onUpdateChunkPreset(preset) }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onPickLargeSingleFile,
                        enabled = !isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("split_upload_large_file_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Split & Upload Single Large File (Video / ZIP / APK)")
                    }
                }
            }
        }

        // Smart Options & Schedule Card
        item {
            TactileCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeading("Smart Backup Options", "${selectedCategories.size} selected")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Incremental Backup", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Skip unchanged files & deduplicate SHA-256 hashes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.cloudIncrementalEnabled, onCheckedChange = onUpdateIncremental)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi Only Upload", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Pause or defer cloud uploads when on cellular", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.cloudWifiOnly, onCheckedChange = onUpdateWifiOnly)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Schedule: ${settings.cloudScheduleMode.label}", style = MaterialTheme.typography.labelLarge)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BackupScheduleMode.entries) { mode ->
                            TactilePillChip(
                                text = mode.label,
                                selected = settings.cloudScheduleMode == mode,
                                onClick = { onUpdateSchedule(mode) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onSelectAll, modifier = Modifier.weight(1f)) { Text("Full Backup") }
                OutlinedButton(onClick = onSelectEssential, modifier = Modifier.weight(1f)) { Text("Essentials") }
            }
        }

        // 5 Grouped Android Backup Categories
        items(CloudBackupCategoryGroup.entries, key = { it.name }) { group ->
            val groupCats = remember(group) { CloudBackupCategory.entries.filter { it.group == group } }
            val selectedCount = groupCats.count { it in selectedCategories }
            val isExpanded = expandedGroup == group

            TactileCard(onClick = { expandedGroup = if (isExpanded) null else group }) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(group.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "$selectedCount / ${groupCats.size} categories enabled",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Expand group"
                        )
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            groupCats.forEach { cat ->
                                val checked = cat in selectedCategories
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { onToggleCategory(cat) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cat.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(cat.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            if (group == CloudBackupCategoryGroup.FILES) {
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = onPickSafFolder, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add SAF Folder")
                                    }
                                    OutlinedButton(onClick = onPickCustomFiles, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pick Files ($pickedFilesCount)")
                                    }
                                }
                                safFolders.forEach { folder ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Folder: ${folder.displayName}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { onRemoveSafFolder(folder.treeUri) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove folder", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary Cloud Backup CTA
        item {
            TactileActionButton(
                text = if (settings.telegramLinked) "Start Encrypted Multi-Part Telegram Backup" else "Link Telegram to Backup",
                icon = Icons.Rounded.CloudUpload,
                enabled = !isRunning && (!settings.telegramLinked || selectedCategories.isNotEmpty()),
                onClick = {
                    if (settings.telegramLinked) onStartUpload() else onConnectTelegram()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("start_cloud_backup_button")
            )
        }
    }
}

@Composable
private fun TelegramCloudRestoreAndHistoryTab(
    settings: AppSettings,
    localStorageBytes: Long,
    remoteBackups: List<TelegramRemoteBackupSummary>,
    backupRuns: List<CloudBackupRunEntity>,
    restoreRuns: List<CloudRestoreRunEntity>,
    onConnectTelegram: () -> Unit,
    onRefreshRemote: () -> Unit,
    onInspectParts: (TelegramRemoteBackupSummary) -> Unit,
    onOneTapCompleteRestore: (TelegramRemoteBackupSummary) -> Unit,
    onSelectiveRestore: (TelegramRemoteBackupSummary) -> Unit,
    onDeleteCloudBackup: (TelegramRemoteBackupSummary) -> Unit
) {
    val totalCloudBytes = remember(remoteBackups, backupRuns) {
        remoteBackups.sumOf { it.totalEncryptedBytes }.takeIf { it > 0 }
            ?: backupRuns.filter { it.status == "COMPLETED" }.sumOf { it.encryptedSizeBytes }
    }
    val totalDedupSaved = remember(backupRuns) {
        backupRuns.sumOf { it.deduplicatedCount }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TactileCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SectionHeading("Storage & Deduplication", "AES-256 Verified")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Local Backups", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatBytes(localStorageBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Telegram Cloud", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatBytes(totalCloudBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MintSuccess)
                        }
                    }
                    if (totalDedupSaved > 0) {
                        Text(
                            "$totalDedupSaved duplicate file(s) skipped across archives via SHA-256 deduplication",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Telegram Cloud Backups (${remoteBackups.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (settings.telegramLinked) {
                    TextButton(onClick = onRefreshRemote) { Text("Sync List") }
                } else {
                    TextButton(onClick = onConnectTelegram) { Text("Connect") }
                }
            }
        }

        if (remoteBackups.isEmpty()) {
            item {
                TactileCard {
                    Text(
                        text = if (settings.telegramLinked) "No cloud snapshots found yet. Create an encrypted backup or tap Sync List."
                        else "Connect your Telegram account to list and restore cloud backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(remoteBackups, key = { it.backupId }) { remote ->
                val allPartsReady = remote.parts.isNotEmpty() && remote.parts.all { it.telegramFileId.isNotBlank() }
                val fileNameDisplay = remote.originalFileName.ifBlank { "${remote.backupId}.zip" }
                TactileCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fileNameDisplay, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "BACKUP_ID: ${remote.backupId} • ${remote.deviceName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeleteCloudBackup(remote) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete cloud backup")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${remote.backupMode} • ${Formatters.formatBytes(remote.totalEncryptedBytes)} • ${remote.parts.size} Part(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                Formatters.formatTimestamp(remote.createdAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TactileStampPill(
                                text = "UPLOADED",
                                backgroundColor = MintSuccess.copy(alpha = 0.15f),
                                contentColor = MintSuccess
                            )
                            TactileStampPill(
                                text = remote.verificationStatus.ifBlank { "VERIFIED" },
                                backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            TactileStampPill(
                                text = if (allPartsReady) "Restore Ready (${remote.parts.size}/${remote.parts.size})" else "Incomplete Parts"
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onInspectParts(remote) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.ViewList, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Parts (${remote.parts.size})")
                            }
                            OutlinedButton(
                                onClick = { onSelectiveRestore(remote) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Selective")
                            }
                        }

                        TactileActionButton(
                            text = "One-Tap Merge & Restore Complete Backup",
                            icon = Icons.Rounded.CloudDownload,
                            enabled = allPartsReady,
                            onClick = { onOneTapCompleteRestore(remote) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (backupRuns.isNotEmpty() || restoreRuns.isNotEmpty()) {
            item {
                SectionHeading("Backup History & Verification Logs")
            }
            items(backupRuns.take(15), key = { "run_${it.backupId}" }) { run ->
                TactileCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MintSuccess, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    run.originalFileName.ifBlank { "${run.backupId}.zip" },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(run.status, style = MaterialTheme.typography.labelSmall, color = MintSuccess, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "ID: ${run.backupId} • ${run.backupMode} • ${run.uploadedPartsCount}/${run.totalPartsCount} part(s) • ${Formatters.formatBytes(run.encryptedSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Verification: ${run.verificationStatus} • ${Formatters.formatTimestamp(run.createdAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            items(restoreRuns.take(10), key = { "restore_${it.id}" }) { r ->
                TactileCard {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Restore (${r.backupId}) • ${Formatters.formatTimestamp(r.restoredAtMillis)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(r.summaryText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudProgressCard(
    state: CloudBackupProgressState,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.progressFraction.coerceIn(0f, 1f),
        label = "cloudProgress"
    )
    val percent = (animatedProgress * 100).toInt()

    TactileCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.originalFileName.ifBlank { state.operationLabel },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Status: ${state.stage.label} • ${state.operationLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (state.speedBytesPerSec > 0L) {
                    TactileStampPill(text = Formatters.formatSpeed(state.speedBytesPerSec))
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (state.totalParts > 0)
                        "Part ${state.currentPart} of ${state.totalParts} (Done: ${state.completedParts} • Left: ${state.remainingParts})"
                    else state.phaseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Progress: $percent%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (state.totalBytes > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Transferred: ${Formatters.formatBytes(state.processedBytes)} / ${Formatters.formatBytes(state.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Remaining: ${Formatters.formatBytes(state.remainingBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.mergeProgress > 0f || state.extractProgress > 0f || state.checksumStatus.isNotBlank()) {
                Text(
                    text = buildString {
                        if (state.checksumStatus.isNotBlank()) append("Checksum: ${state.checksumStatus} ")
                        if (state.mergeProgress > 0f) append("• Merge: ${(state.mergeProgress * 100).toInt()}% ")
                        if (state.extractProgress > 0f) append("• Extract: ${(state.extractProgress * 100).toInt()}%")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MintSuccess
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.etaSeconds > 0L) "ETA: ${Formatters.formatEta(state.etaSeconds)} • ${state.phaseLabel}" else state.phaseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onTogglePause) {
                        Icon(if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, contentDescription = "Pause or Resume")
                    }
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                    }
                }
            }
        }
    }
}
