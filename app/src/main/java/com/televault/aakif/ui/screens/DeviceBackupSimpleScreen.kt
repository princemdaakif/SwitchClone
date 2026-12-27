package com.televault.aakif.ui.screens

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.televault.aakif.backup.AppDataBackupTarget
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.PerAppBackupConfig
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.UnifiedAppBackupCandidate
import com.televault.aakif.data.model.WhatsAppBackupSchedule
import com.televault.aakif.ui.components.CloudLiveProgressBanner
import com.televault.aakif.ui.components.GoogleSearchAvatarTopBar
import com.televault.aakif.ui.components.VaultSectionTitle
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.ui.theme.AmberBadge
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object AppIconBitmapCache {
    private val cache = LruCache<String, ImageBitmap>(120)

    fun get(pkg: String): ImageBitmap? = cache.get(pkg)
    fun put(pkg: String, bmp: ImageBitmap) {
        cache.put(pkg, bmp)
    }

    fun drawableToBitmap(drawable: Drawable, sizePx: Int = 96): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }
}

@Composable
private fun CachedAppIcon(
    packageName: String,
    contentDescription: String,
    size: Dp = 40.dp
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(
        initialValue = AppIconBitmapCache.get(packageName),
        key1 = packageName
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val drawable = context.packageManager.getApplicationIcon(packageName)
                    val img = AppIconBitmapCache.drawableToBitmap(drawable).asImageBitmap()
                    AppIconBitmapCache.put(packageName, img)
                    img
                }.getOrNull()
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Apps,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}

/**
 * Clean, uncluttered Backup Hub:
 *   1. Compact Device Snapshot Card
 *   2. Unified Apps & WhatsApp Backup Card (Manage Apps + Back Up Now)
 *   3. Custom Folders (when added)
 *   4. Clean 4-item Backup Category Toggles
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
    onRetryFailedTransfer: () -> Unit = {},
    onDismissFailedTransfer: () -> Unit = {},
    unifiedApps: List<UnifiedAppBackupCandidate> = emptyList(),
    perAppConfigs: Map<String, PerAppBackupConfig> = emptyMap(),
    appDataTargets: List<AppDataBackupTarget> = emptyList(),
    onRefreshAppDataBackups: () -> Unit = {},
    onToggleUnifiedAppEnabled: (UnifiedAppBackupCandidate) -> Unit = {},
    onSetAllUnifiedAppsEnabled: (Boolean) -> Unit = {},
    onUpdatePerAppConfig: (UnifiedAppBackupCandidate, WhatsAppBackupSchedule, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _, _ -> },
    onBackupSelectedAppsNow: () -> Unit = {},
    onBackupSingleUnifiedApp: (UnifiedAppBackupCandidate) -> Unit = {},
    onRestoreSingleUnifiedApp: (UnifiedAppBackupCandidate) -> Unit = {},
    onAddCustomFolderTarget: (Uri) -> Unit = {},
    onBackupAppDataTarget: (AppDataBackupTarget) -> Unit = {},
    onRemoveAppDataTarget: (String) -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onRefreshAppDataBackups()
    }

    var showManageAppsSheet by remember { mutableStateOf(false) }
    var appPickerSearch by remember { mutableStateOf("") }
    var configuringApp by remember { mutableStateOf<UnifiedAppBackupCandidate?>(null) }

    val customFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onAddCustomFolderTarget(uri)
        }
    }

    val mediaCats = listOf(CloudBackupCategory.PHOTOS, CloudBackupCategory.VIDEOS)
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

    val selectedAppsList = remember(unifiedApps, perAppConfigs) {
        unifiedApps.filter { perAppConfigs[it.packageName]?.enabled == true }
    }
    val selectedEstimatedBytes = remember(selectedAppsList, perAppConfigs, fullRestoreReady) {
        selectedAppsList.sumOf { app ->
            val cfg = perAppConfigs[app.packageName]
            app.estimatedTotalBytes(
                includeMedia = cfg?.includeVideosMedia ?: true,
                includeData = fullRestoreReady && (cfg?.includeAppDataWhenShizuku ?: true)
            )
        }
    }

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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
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

                // 1. Compact Device Snapshot Card
                item(key = "backup_hero") {
                    val tokens = LocalAppDesignTokens.current
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VaultTintedIconBox(
                                    icon = Icons.Rounded.PhoneAndroid,
                                    containerColor = if (lastBackupTimestampMillis > 0L) MintSuccess.copy(alpha = 0.14f) else tokens.iconBoxBg,
                                    tint = if (lastBackupTimestampMillis > 0L) MintSuccess else MaterialTheme.colorScheme.primary,
                                    boxSize = 46.dp,
                                    cornerRadius = 14.dp,
                                    iconSize = 24.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedDeviceModel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (lastBackupTimestampMillis > 0L) {
                                            "Last backed up • ${Formatters.formatTimestamp(lastBackupTimestampMillis)}"
                                        } else {
                                            "Encrypted on phone, stored in Telegram"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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

                if (cloudProgress.isRunning || cloudProgress.stage == CloudTransferStage.FAILED) {
                    item(key = "backup_progress") {
                        CloudLiveProgressBanner(
                            state = cloudProgress,
                            onTogglePause = onTogglePauseCloud,
                            onCancel = onCancelCloud,
                            onRetry = onRetryFailedTransfer,
                            onDismiss = onDismissFailedTransfer
                        )
                    }
                }

                // 2. Unified Apps & WhatsApp Backup Card (clean & compact!)
                item(key = "unified_apps_backup_card") {
                    val tokens = LocalAppDesignTokens.current
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unified_apps_backup_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VaultTintedIconBox(
                                    icon = Icons.Rounded.Apps,
                                    boxSize = 44.dp,
                                    cornerRadius = 12.dp,
                                    iconSize = 22.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Apps & WhatsApp Backup",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val countText = if (selectedAppsList.isEmpty()) {
                                        "${unifiedApps.size} installed apps ready"
                                    } else {
                                        "${selectedAppsList.size} selected • ~${Formatters.formatBytes(selectedEstimatedBytes)}"
                                    }
                                    Text(
                                        text = countText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (selectedAppsList.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    selectedAppsList.take(8).forEach { app ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { configuringApp = app }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp)
                                            ) {
                                                CachedAppIcon(packageName = app.packageName, contentDescription = app.appName, size = 24.dp)
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = app.appName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.widthIn(max = 110.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { showManageAppsSheet = true },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("manage_apps_button")
                                ) {
                                    Text("Manage Apps", fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        if (!telegramLinked) onConnectTelegramClick()
                                        else if (selectedAppsList.isEmpty()) showManageAppsSheet = true
                                        else onBackupSelectedAppsNow()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("backup_selected_apps_button")
                                ) {
                                    Text("Back Up Now", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Custom Folders added by user (shown cleanly only when present)
                val customFolderTargets = appDataTargets.filter { it.treeUri.isNotBlank() || it.packageName.isBlank() }
                if (customFolderTargets.isNotEmpty()) {
                    items(customFolderTargets, key = { "folder_${it.id}" }) { target ->
                        val tokens = LocalAppDesignTokens.current
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                            tonalElevation = 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                VaultTintedIconBox(icon = Icons.Rounded.Folder, contentDescription = target.label)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(target.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = if (target.lastBackupMillis > 0L) {
                                            "Last: ${Formatters.formatTimestamp(target.lastBackupMillis)}"
                                        } else "Custom folder",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { if (telegramLinked) onBackupAppDataTarget(target) else onConnectTelegramClick() },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = "Back up ${target.label}", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = { onRemoveAppDataTarget(target.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${target.label}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // 3. Clean Category Toggles
                item(key = "backup_toggles_card") {
                    val tokens = LocalAppDesignTokens.current
                    VaultSectionTitle(title = "What to back up")
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = if (tokens.isAmoled) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
                        tonalElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            BackupToggleItem(
                                icon = Icons.Rounded.CloudDone,
                                title = "Photos & Videos",
                                subtitle = "Camera roll & videos in original quality",
                                checked = mediaEnabled,
                                onCheckedChange = { onToggleGroup(mediaCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(start = 54.dp))
                            BackupToggleItem(
                                icon = Icons.Rounded.Apps,
                                title = "Apps",
                                subtitle = "Installed apps ready to reinstall",
                                checked = appsEnabled,
                                onCheckedChange = { onToggleGroup(appCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(start = 54.dp))
                            BackupToggleItem(
                                icon = Icons.Rounded.Settings,
                                title = "System Settings",
                                subtitle = "Display, sound & wallpaper preferences",
                                checked = systemEnabled,
                                onCheckedChange = { onToggleGroup(systemCats, it) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(start = 54.dp))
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

    // -------------------------------------------------------------------------
    // Full-Height Searchable All-Apps Selector Sheet (120Hz LazyColumn)
    // -------------------------------------------------------------------------
    if (showManageAppsSheet) {
        val allSelected = unifiedApps.isNotEmpty() && selectedAppsList.size == unifiedApps.size
        ModalBottomSheet(
            onDismissRequest = { showManageAppsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Installed Apps (${unifiedApps.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { customFolderPicker.launch(null) },
                            modifier = Modifier.testTag("manage_apps_custom_folder_button")
                        ) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Folder")
                        }
                        TextButton(
                            onClick = { onSetAllUnifiedAppsEnabled(!allSelected) },
                            modifier = Modifier.testTag("manage_apps_select_all_button")
                        ) {
                            Text(if (allSelected) "Deselect All" else "Select All", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                OutlinedTextField(
                    value = appPickerSearch,
                    onValueChange = { appPickerSearch = it },
                    placeholder = { Text("Search WhatsApp, Telegram, games...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_apps_search_input")
                )

                var debouncedAppPickerSearch by remember { mutableStateOf("") }
                LaunchedEffect(appPickerSearch) {
                    if (appPickerSearch.isBlank()) {
                        debouncedAppPickerSearch = ""
                    } else {
                        kotlinx.coroutines.delay(250)
                        debouncedAppPickerSearch = appPickerSearch
                    }
                }

                val filteredApps = remember(unifiedApps, debouncedAppPickerSearch) {
                    val q = debouncedAppPickerSearch.trim().lowercase()
                    if (q.isEmpty()) unifiedApps
                    else unifiedApps.filter {
                        it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val cfg = perAppConfigs[app.packageName]
                        val enabled = cfg?.enabled == true
                        val estBytes = app.estimatedTotalBytes(
                            includeMedia = cfg?.includeVideosMedia ?: true,
                            includeData = fullRestoreReady && (cfg?.includeAppDataWhenShizuku ?: true)
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { configuringApp = app }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                CachedAppIcon(
                                    packageName = app.packageName,
                                    contentDescription = app.appName,
                                    size = 42.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (app.hasDataFolder && !fullRestoreReady) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = AmberBadge.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = "Shizuku",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = AmberBadge,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(Formatters.formatBytes(estBytes))
                                            if (cfg != null && cfg.lastBackupMillis > 0L) {
                                                append(" • Synced")
                                            } else if (app.isWhatsApp || app.hasMediaFolder) {
                                                append(" • APK + Media")
                                            } else {
                                                append(" • APK")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { configuringApp = app },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Configure ${app.appName}")
                                }
                                Switch(
                                    checked = enabled,
                                    onCheckedChange = { onToggleUnifiedAppEnabled(app) },
                                    modifier = Modifier.testTag("app_toggle_${app.packageName}")
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        showManageAppsSheet = false
                        if (!telegramLinked) onConnectTelegramClick()
                        else onBackupSelectedAppsNow()
                    },
                    enabled = selectedAppsList.isNotEmpty(),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sheet_backup_selected_apps_button")
                ) {
                    Text(
                        text = if (selectedAppsList.isEmpty()) "Select apps to back up"
                        else "Back Up ${selectedAppsList.size} Selected App(s)",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Google Drive Style Per-App Options Sheet (WhatsApp & Every App)
    // -------------------------------------------------------------------------
    val appTarget = configuringApp
    if (appTarget != null) {
        val currentCfg = perAppConfigs[appTarget.packageName] ?: PerAppBackupConfig(
            packageName = appTarget.packageName,
            label = appTarget.appName
        )
        var schedule by remember(appTarget.packageName) { mutableStateOf(currentCfg.schedule) }
        var includeVideos by remember(appTarget.packageName) { mutableStateOf(currentCfg.includeVideosMedia) }
        var wifiOnly by remember(appTarget.packageName) { mutableStateOf(currentCfg.wifiOnly) }
        var includeDataShizuku by remember(appTarget.packageName) { mutableStateOf(currentCfg.includeAppDataWhenShizuku) }

        ModalBottomSheet(
            onDismissRequest = { configuringApp = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CachedAppIcon(packageName = appTarget.packageName, contentDescription = appTarget.appName, size = 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(appTarget.appName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (currentCfg.lastBackupMillis > 0L) {
                                "Last backed up ${Formatters.formatTimestamp(currentCfg.lastBackupMillis)}"
                            } else {
                                "APK: ${Formatters.formatBytes(appTarget.apkSizeBytes)}" +
                                    if (appTarget.mediaBytes > 0L) " • Media: ${Formatters.formatBytes(appTarget.mediaBytes)}" else ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text("Backup Schedule", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                ) {
                    WhatsAppBackupSchedule.entries.forEach { opt ->
                        FilterChip(
                            selected = schedule == opt,
                            onClick = {
                                schedule = opt
                                onUpdatePerAppConfig(appTarget, opt, includeVideos, wifiOnly, includeDataShizuku)
                            },
                            label = { Text(opt.label, maxLines = 1) }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Include Videos / Media", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                        Text("Back up chats/files plus media folders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = includeVideos,
                        onCheckedChange = {
                            includeVideos = it
                            onUpdatePerAppConfig(appTarget, schedule, it, wifiOnly, includeDataShizuku)
                        }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wi-Fi Only", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                        Text("Pause on metered cellular connections", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = {
                            wifiOnly = it
                            onUpdatePerAppConfig(appTarget, schedule, includeVideos, it, includeDataShizuku)
                        }
                    )
                }

                if (appTarget.hasDataFolder) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Include Android/data", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                if (!fullRestoreReady) {
                                    Surface(shape = RoundedCornerShape(999.dp), color = AmberBadge.copy(alpha = 0.14f)) {
                                        Text(
                                            text = "Shizuku",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberBadge,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = if (fullRestoreReady) "Backs up private app data & restores silently" else "Optional: active when Shizuku is running",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = includeDataShizuku,
                            onCheckedChange = {
                                includeDataShizuku = it
                                onUpdatePerAppConfig(appTarget, schedule, includeVideos, wifiOnly, it)
                            }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val target = appTarget
                            configuringApp = null
                            if (telegramLinked) onBackupSingleUnifiedApp(target) else onConnectTelegramClick()
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Back Up Now", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val target = appTarget
                            configuringApp = null
                            if (telegramLinked) onRestoreSingleUnifiedApp(target) else onConnectTelegramClick()
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Restore to Phone", fontWeight = FontWeight.SemiBold, maxLines = 1)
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
            .heightIn(min = 58.dp)
            .padding(vertical = 8.dp)
    ) {
        VaultTintedIconBox(
            icon = icon,
            contentDescription = title,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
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
