package com.televault.aakif.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.televault.aakif.backup.AppDataBackupTarget
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.InstalledAppCandidate
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.WhatsAppInstallationInfo
import com.televault.aakif.data.model.WhatsAppBackupSchedule
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.GoogleSearchAvatarTopBar
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters

/**
 * Clean Backup tab featuring:
 * - Device Backup overview + 4 quick toggles
 * - App Data Backup section:
 *   - Google Drive-style WhatsApp & WhatsApp Business Backup & Restore card
 *   - Third-Party Apps & Custom Folders with "+ Add App or Folder" + Normal/Shizuku badges
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceBackupSimpleScreen(
    deviceName: String,
    telegramLinked: Boolean,
    accountLabel: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onAvatarClick: () -> Unit,
    onMenuClick: () -> Unit = {},
    deviceModels: List<String> = emptyList(),
    selectedDeviceModel: String = deviceName,
    onSelectDeviceModel: (String) -> Unit = {},
    shizukuStatus: ShizukuEngineStatus,
    lastBackupTimestampMillis: Long,
    selectedCategories: Set<CloudBackupCategory>,
    cloudProgress: CloudBackupProgressState,
    onToggleGroup: (List<CloudBackupCategory>, Boolean) -> Unit,
    onBackUpNowClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onConnectTelegramClick: () -> Unit,
    onTogglePauseCloud: () -> Unit,
    onCancelCloud: () -> Unit,
    // WhatsApp & 3P App Data Backup
    whatsappInstallations: List<WhatsAppInstallationInfo> = emptyList(),
    whatsappSchedule: WhatsAppBackupSchedule = WhatsAppBackupSchedule.MANUAL_ONLY,
    whatsappIncludeVideos: Boolean = false,
    whatsappWifiOnly: Boolean = true,
    whatsappLastBackupMillis: Long = 0L,
    whatsappLastBackupBytes: Long = 0L,
    appDataTargets: List<AppDataBackupTarget> = emptyList(),
    installedAppCandidates: List<InstalledAppCandidate> = emptyList(),
    onRefreshAppDataBackups: () -> Unit = {},
    onUpdateWhatsAppSchedule: (WhatsAppBackupSchedule) -> Unit = {},
    onUpdateWhatsAppIncludeVideos: (Boolean) -> Unit = {},
    onUpdateWhatsAppWifiOnly: (Boolean) -> Unit = {},
    onBackupWhatsAppNow: (WhatsAppInstallationInfo) -> Unit = {},
    onRestoreWhatsAppToPhone: (WhatsAppInstallationInfo) -> Unit = {},
    onAddThirdPartyAppTarget: (InstalledAppCandidate, Boolean) -> Unit = { _, _ -> },
    onAddCustomFolderTarget: (Uri) -> Unit = {},
    onBackupAppDataTarget: (AppDataBackupTarget) -> Unit = {},
    onRemoveAppDataTarget: (String) -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onRefreshAppDataBackups()
    }

    var showAddAppOrFolderSheet by remember { mutableStateOf(false) }
    var appPickerSearch by remember { mutableStateOf("") }
    var selectedWaIndex by remember { mutableStateOf(0) }

    val customFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onAddCustomFolderTarget(uri)
            showAddAppOrFolderSheet = false
        }
    }

    val mediaCats = listOf(
        CloudBackupCategory.PHOTOS,
        CloudBackupCategory.VIDEOS
    )
    val appCats = listOf(CloudBackupCategory.APPS_LIST, CloudBackupCategory.APPS_APK)
    val systemCats = listOf(
        CloudBackupCategory.SYSTEM_SETTINGS,
        CloudBackupCategory.DISPLAY_SETTINGS,
        CloudBackupCategory.SOUND_SETTINGS,
        CloudBackupCategory.ACCESSIBILITY,
        CloudBackupCategory.WALLPAPER,
        CloudBackupCategory.LANGUAGE_REGION
    )
    val commCats = listOf(
        CloudBackupCategory.CONTACTS,
        CloudBackupCategory.SMS,
        CloudBackupCategory.CALL_LOGS
    )

    val mediaEnabled = mediaCats.any { it in selectedCategories }
    val appsEnabled = appCats.any { it in selectedCategories }
    val systemEnabled = systemCats.any { it in selectedCategories }
    val commEnabled = commCats.any { it in selectedCategories }
    val fullRestoreReady = shizukuStatus.activeMode != BackupAccessMode.STANDARD_NON_ROOT

    val installedWaList = remember(whatsappInstallations) {
        whatsappInstallations.filter { it.isInstalled }.ifEmpty { whatsappInstallations.take(1) }
    }
    val activeWa = installedWaList.getOrNull(selectedWaIndex.coerceIn(0, (installedWaList.size - 1).coerceAtLeast(0)))

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            GoogleSearchAvatarTopBar(
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                telegramLinked = telegramLinked,
                accountLabel = accountLabel,
                onAvatarClick = onAvatarClick,
                onMenuClick = onMenuClick
            )

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (deviceModels.isNotEmpty()) {
                    item(key = "backup_device_chips") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            deviceModels.forEach { model ->
                                FilterChip(
                                    selected = selectedDeviceModel == model,
                                    onClick = { onSelectDeviceModel(model) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.PhoneAndroid,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(model, maxLines = 1) }
                                )
                            }
                        }
                    }
                }

                // Single Clean Device Card (Google One Style)
                item(key = "backup_hero") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (lastBackupTimestampMillis > 0L) MintSuccess.copy(alpha = 0.16f)
                                            else MaterialTheme.colorScheme.primaryContainer
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhoneAndroid,
                                        contentDescription = null,
                                        tint = if (lastBackupTimestampMillis > 0L) MintSuccess else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedDeviceModel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (lastBackupTimestampMillis > 0L) {
                                            "All backed up • ${Formatters.formatTimestamp(lastBackupTimestampMillis)}"
                                        } else {
                                            "Encrypted & Private"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (fullRestoreReady) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MintSuccess.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Full restore ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MintSuccess,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = if (telegramLinked) onBackUpNowClick else onConnectTelegramClick,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("backup_tab_now_button")
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (telegramLinked) "Back Up Now" else "Sign In", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onRestoreClick,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("backup_tab_restore_button")
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Restore", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                if (cloudProgress.isRunning) {
                    item(key = "backup_progress") {
                        CloudLiveProgressBanner(
                            state = cloudProgress,
                            onTogglePause = onTogglePauseCloud,
                            onCancel = onCancelCloud
                        )
                    }
                }

                // -------------------------------------------------------------
                // App Data Backup Section (WhatsApp Drive-style + 3P Apps/Folders)
                // -------------------------------------------------------------
                item(key = "app_data_backup_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "App Data Backup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showAddAppOrFolderSheet = true },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_app_or_folder_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add App or Folder", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Google Drive-style WhatsApp & WhatsApp Business Backup Card
                if (activeWa != null) {
                    item(key = "whatsapp_backup_card") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whatsapp_backup_card")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(MintSuccess.copy(alpha = 0.16f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Chat,
                                            contentDescription = activeWa.displayName,
                                            tint = MintSuccess,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${activeWa.displayName} Backup",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val estSize = activeWa.estimatedBackupBytes(whatsappIncludeVideos)
                                        Text(
                                            text = buildString {
                                                if (whatsappLastBackupMillis > 0L) {
                                                    append("Last: ${Formatters.formatTimestamp(whatsappLastBackupMillis)}")
                                                    if (whatsappLastBackupBytes > 0L) {
                                                        append(" • ${Formatters.formatBytes(whatsappLastBackupBytes)}")
                                                    }
                                                } else if (activeWa.hasReadableData) {
                                                    append("${activeWa.fileCount} files • Est. ${Formatters.formatBytes(estSize)}")
                                                } else {
                                                    append("Chat databases, backups & media")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Switch between WhatsApp & WhatsApp Business if both detected
                                if (installedWaList.size > 1) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        installedWaList.forEachIndexed { idx, wa ->
                                            FilterChip(
                                                selected = selectedWaIndex == idx,
                                                onClick = { selectedWaIndex = idx },
                                                label = { Text(wa.displayName, maxLines = 1) }
                                            )
                                        }
                                    }
                                }

                                // Schedule selector: Daily / Weekly / Manual Only
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Back up to TeleVault",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        WhatsAppBackupSchedule.entries.forEach { sched ->
                                            FilterChip(
                                                selected = whatsappSchedule == sched,
                                                onClick = { onUpdateWhatsAppSchedule(sched) },
                                                label = { Text(sched.label, maxLines = 1) }
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Include Videos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (activeWa.videoBytes > 0L) "Adds ${Formatters.formatBytes(activeWa.videoBytes)} from WhatsApp Video"
                                            else "Back up sent & received videos",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = whatsappIncludeVideos,
                                        onCheckedChange = onUpdateWhatsAppIncludeVideos,
                                        modifier = Modifier.testTag("whatsapp_include_videos_switch")
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Back up over Wi-Fi Only", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = "Pause automatically on cellular data",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = whatsappWifiOnly,
                                        onCheckedChange = onUpdateWhatsAppWifiOnly,
                                        modifier = Modifier.testTag("whatsapp_wifi_only_switch")
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Button(
                                        onClick = {
                                            if (telegramLinked) onBackupWhatsAppNow(activeWa)
                                            else onConnectTelegramClick()
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("whatsapp_backup_now_button")
                                    ) {
                                        Text("Back Up Now", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (telegramLinked) onRestoreWhatsAppToPhone(activeWa)
                                            else onConnectTelegramClick()
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("whatsapp_restore_button")
                                    ) {
                                        Text("Restore to Phone", fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Third-Party Apps & Custom Folders added by user
                if (appDataTargets.isNotEmpty()) {
                    items(appDataTargets, key = { "appdata_${it.id}" }) { target ->
                        val blockedByShizuku = target.requiresShizuku && !fullRestoreReady
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                ) {
                                    Icon(
                                        imageVector = if (target.treeUri.isNotBlank()) Icons.Rounded.Folder else Icons.Rounded.Apps,
                                        contentDescription = target.label,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = target.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (blockedByShizuku) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = AmberBadge.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "Requires Shizuku",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = AmberBadge,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            if (target.lastBackupMillis > 0L) {
                                                append("Last: ${Formatters.formatTimestamp(target.lastBackupMillis)}")
                                                if (target.lastBackupBytes > 0L) append(" • ${Formatters.formatBytes(target.lastBackupBytes)}")
                                            } else if (target.requiresShizuku) {
                                                append("Android/data/${target.packageName}")
                                            } else if (target.packageName.isNotBlank()) {
                                                append("Normal Mode • Android/media")
                                            } else {
                                                append("Custom folder • Normal Mode")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (telegramLinked) onBackupAppDataTarget(target)
                                        else onConnectTelegramClick()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = "Back up ${target.label}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { onRemoveAppDataTarget(target.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove ${target.label}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 4 Clean Google One Switches
                item(key = "backup_toggles_card") {
                    Text(
                        text = "What to back up",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            BackupToggleItem(
                                icon = Icons.Rounded.CloudDone,
                                title = "Photos & Videos",
                                subtitle = "Camera roll & videos in original quality",
                                checked = mediaEnabled,
                                onCheckedChange = { onToggleGroup(mediaCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            BackupToggleItem(
                                icon = Icons.Rounded.Apps,
                                title = "Apps",
                                subtitle = "Installed apps ready to reinstall",
                                checked = appsEnabled,
                                onCheckedChange = { onToggleGroup(appCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            BackupToggleItem(
                                icon = Icons.Rounded.Settings,
                                title = "System Settings",
                                subtitle = "Display, sound & wallpaper preferences",
                                checked = systemEnabled,
                                onCheckedChange = { onToggleGroup(systemCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            BackupToggleItem(
                                icon = Icons.Rounded.Contacts,
                                title = "Contacts & Logs",
                                subtitle = "Contacts, messages & call history",
                                checked = commEnabled,
                                onCheckedChange = { onToggleGroup(commCats, it) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddAppOrFolderSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddAppOrFolderSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "Add App or Custom Folder",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { customFolderPicker.launch(null) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Pick Custom Phone Folder", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Normal Mode • Encrypted & incremental cloud sync", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                OutlinedTextField(
                    value = appPickerSearch,
                    onValueChange = { appPickerSearch = it },
                    placeholder = { Text("Search installed apps...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                val filteredCandidates = remember(installedAppCandidates, appPickerSearch) {
                    val q = appPickerSearch.trim().lowercase()
                    val list = if (q.isEmpty()) installedAppCandidates else {
                        installedAppCandidates.filter {
                            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                        }
                    }
                    list.take(40)
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                ) {
                    items(filteredCandidates, key = { it.packageName }) { app ->
                        val useData = !app.hasMediaFolder && (app.hasDataFolder || !fullRestoreReady)
                        val needsShizukuBadge = useData && !fullRestoreReady
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onAddThirdPartyAppTarget(app, useData)
                                    showAddAppOrFolderSheet = false
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = if (app.hasMediaFolder) "Normal Mode (Android/media)"
                                        else if (needsShizukuBadge) "Requires Shizuku (Android/data)"
                                        else "Shizuku Ready (Android/data)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (needsShizukuBadge) AmberBadge else MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun BackupToggleItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
