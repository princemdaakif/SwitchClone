package com.televault.aakif.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.BackupScheduleMode
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.TelegramChunkPreset
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.model.AppLanguage
import com.televault.aakif.data.model.CacheLimitPreset
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.data.model.ThemeAccentPreset
import com.televault.aakif.data.model.ThemeMode
import com.televault.aakif.permissions.PermissionManager
import com.televault.aakif.ui.components.SectionHeading
import com.televault.aakif.ui.components.TactileActionButton
import com.televault.aakif.ui.components.TactileCard
import com.televault.aakif.ui.components.TactileHeaderBar
import com.televault.aakif.ui.components.TactilePillChip
import com.televault.aakif.ui.components.TactileStatusTag
import com.televault.aakif.ui.theme.BrandBlue
import com.televault.aakif.ui.theme.BrandSky
import com.televault.aakif.ui.components.StorageBreakdown
import com.televault.aakif.ui.components.StorageBreakdownChart
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.BuildConfig
import com.televault.aakif.util.AppUpdateInfo
import com.televault.aakif.util.Formatters
import kotlin.math.roundToInt

private const val DEVELOPER_INSTAGRAM_URL = "https://www.instagram.com/princemdaakif/"

@Composable
fun SettingsScreen(
    settings: AppSettings,
    saveLocationPath: String,
    shizukuStatus: ShizukuEngineStatus,
    localBackupBytes: Long,
    cacheBytes: Long,
    cloudRunsCount: Int,
    onBack: (() -> Unit)? = null,
    onRefreshStorage: () -> Unit,
    onRecheckEngine: () -> Unit,
    onUpdateDeviceName: (String) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdateAccentPreset: (ThemeAccentPreset) -> Unit,
    onUpdateCustomAccentArgb: (Long) -> Unit,
    onUpdateDynamicColor: (Boolean) -> Unit,
    onUpdateFontScale: (Float) -> Unit,
    onUpdateCompactUi: (Boolean) -> Unit,
    onUpdateAnimationsEnabled: (Boolean) -> Unit,
    onUpdateAppLanguage: (AppLanguage) -> Unit,
    onUpdateNotificationsEnabled: (Boolean) -> Unit,
    onUpdateSoundHapticsEnabled: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onOpenBackupCenter: () -> Unit,
    onConnectTelegram: () -> Unit,
    onSignOutTelegram: () -> Unit,
    onUpdateCloudSchedule: (BackupScheduleMode) -> Unit,
    onUpdateChunkPreset: (TelegramChunkPreset) -> Unit,
    onUpdateCloudWifiOnly: (Boolean) -> Unit,
    onUpdateCloudIncremental: (Boolean) -> Unit,
    onUpdateBackupNotifications: (Boolean) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onSaveAppLockPin: (String) -> Unit,
    onUpdateBiometricPreferred: (Boolean) -> Unit,
    onUpdateHideSensitivePreviews: (Boolean) -> Unit,
    onUpdateAutoVerifySha256: (Boolean) -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onResetPreferences: () -> Unit,
    thumbnailCacheBytes: Long = 0L,
    streamCacheBytes: Long = 0L,
    onUpdateCacheLimitPreset: (CacheLimitPreset) -> Unit = {},
    onUpdateParallelDownloadStreams: (Int) -> Unit = {},
    onUpdatePhotoBackupSchedule: (PhotoBackupSchedule) -> Unit = {},
    onUpdatePhotoBackupWifiOnly: (Boolean) -> Unit = {},
    onUpdateSmooth120Hz: (Boolean) -> Unit = {},
    onUpdateSilentAppRestore: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    isCheckingUpdate: Boolean = false,
    appUpdateInfo: AppUpdateInfo? = null,
    onDismissUpdateInfo: () -> Unit = {},
    onSaveVaultRecoveryKey: (secret: String, recoveryType: String) -> Unit = { _, _ -> },
    onExportMasterIndex: (secret: String) -> Unit = {},
    onRestoreMasterIndex: (secret: String) -> Unit = {},
    storageBreakdown: StorageBreakdown = StorageBreakdown(backupsBytes = localBackupBytes),
    onOpenAutoBackupSchedule: () -> Unit = {}
) {
    val backupAccessMode = shizukuStatus.activeMode
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tokens = LocalAppDesignTokens.current

    var searchQuery by remember { mutableStateOf("") }
    var draftName by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    var batteryUnrestricted by remember { mutableStateOf(PermissionManager.isBatteryOptimizationIgnored(context)) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showCustomAccentDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showRecoveryKeyDialog by remember { mutableStateOf(false) }
    var recoveryDraft by remember { mutableStateOf("") }
    var diagnosticsExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { onRefreshStorage() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryUnrestricted = PermissionManager.isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openDeveloperInstagram: () -> Unit = {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(DEVELOPER_INSTAGRAM_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val openAppSystemDetails: () -> Unit = {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    if (showPinDialog) {
        SetAppLockPinDialog(
            hasExistingPin = settings.hasPinConfigured,
            onSavePin = { pin ->
                onSaveAppLockPin(pin)
                showPinDialog = false
            },
            onDismiss = { showPinDialog = false }
        )
    }
    if (showCustomAccentDialog) {
        CustomAccentColorDialog(
            currentArgb = settings.customAccentArgb,
            onSelectColor = { argb ->
                onUpdateCustomAccentArgb(argb)
                showCustomAccentDialog = false
            },
            onDismiss = { showCustomAccentDialog = false }
        )
    }
    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentLanguage = settings.appLanguage,
            onSelectLanguage = onUpdateAppLanguage,
            onDismiss = { showLanguageDialog = false }
        )
    }
    if (showResetDialog) {
        ConfirmResetPreferencesDialog(
            onConfirm = {
                showResetDialog = false
                onResetPreferences()
            },
            onDismiss = { showResetDialog = false }
        )
    }
    if (showRecoveryKeyDialog) {
        AlertDialog(
            onDismissRequest = { showRecoveryKeyDialog = false },
            icon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Vault Recovery Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter a Vault Password (6+ chars) or a 12-word phrase to protect and recover your encrypted master folder index.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = recoveryDraft,
                        onValueChange = { recoveryDraft = it },
                        label = { Text("Password or 12-word phrase") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            enabled = recoveryDraft.trim().length >= 6,
                            onClick = {
                                onExportMasterIndex(recoveryDraft.trim())
                                showRecoveryKeyDialog = false
                            }
                        ) { Text("Export Index") }
                        TextButton(
                            enabled = recoveryDraft.trim().length >= 6,
                            onClick = {
                                onRestoreMasterIndex(recoveryDraft.trim())
                                showRecoveryKeyDialog = false
                            }
                        ) { Text("Recover Index") }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = recoveryDraft.trim().length >= 6,
                    onClick = {
                        val cleaned = recoveryDraft.trim()
                        val type = if (cleaned.split(Regex("\\s+")).size >= 12) "PHRASE_12" else "PASSWORD"
                        onSaveVaultRecoveryKey(cleaned, type)
                        recoveryDraft = ""
                        showRecoveryKeyDialog = false
                    }
                ) { Text("Save Key") }
            },
            dismissButton = {
                TextButton(onClick = { showRecoveryKeyDialog = false }) { Text("Cancel") }
            }
        )
    }
    if (appUpdateInfo != null) {
        AlertDialog(
            onDismissRequest = onDismissUpdateInfo,
            icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = {
                Text(
                    if (appUpdateInfo.hasUpdate) "Update Available (v${appUpdateInfo.latestVersion})"
                    else "TeleVault is Up to Date"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (appUpdateInfo.hasUpdate) {
                            "Installed: v${appUpdateInfo.currentVersion} → Latest: v${appUpdateInfo.latestVersion}"
                        } else {
                            "You are running the latest version (v${appUpdateInfo.currentVersion})."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (appUpdateInfo.hasUpdate && appUpdateInfo.changelog.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = appUpdateInfo.changelog.take(600),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (appUpdateInfo.hasUpdate) {
                    TextButton(
                        onClick = {
                            onDismissUpdateInfo()
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(appUpdateInfo.downloadUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        }
                    ) {
                        Text("Download APK")
                    }
                } else {
                    TextButton(onClick = onDismissUpdateInfo) { Text("OK") }
                }
            },
            dismissButton = if (appUpdateInfo.hasUpdate) {
                { TextButton(onClick = onDismissUpdateInfo) { Text("Later") } }
            } else null
        )
    }

    val q = searchQuery.trim().lowercase()
    fun matches(vararg keywords: String): Boolean = q.isEmpty() || keywords.any { it.lowercase().contains(q) }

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
            TactileHeaderBar(
                title = "Settings",
                subtitle = "Appearance, Cloud Vault, Security & Engine",
                leadingIcon = onBack?.let { Icons.AutoMirrored.Rounded.ArrowBack } ?: Icons.Rounded.Security,
                onLeadingClick = { onBack?.invoke() ?: onOpenPermissionsSetup() },
                brandIcon = if (onBack == null) Icons.Rounded.Palette else null
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search settings, theme, PIN, cloud...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.horizontalPadding, vertical = 4.dp)
                    .testTag("settings_search_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = tokens.horizontalPadding, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing)
            ) {
                // 1. Appearance & Personalization
                if (matches("theme", "appearance", "dark", "light", "amoled", "accent", "color", "dynamic", "font", "compact", "animation")) {
                    item {
                        TactileCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeading("Appearance & Personalization")

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(ThemeMode.entries) { mode ->
                                        TactilePillChip(
                                            text = mode.label.substringBefore(" "),
                                            selected = settings.themeMode == mode,
                                            onClick = { onUpdateThemeMode(mode) },
                                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                        )
                                    }
                                }

                                Text("Accent Theme Color", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(ThemeAccentPreset.entries.filterNot { it == ThemeAccentPreset.CUSTOM }) { preset ->
                                        val selected = settings.accentPreset == preset && !settings.dynamicColorEnabled
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(Color(preset.colorArgb))
                                                .border(
                                                    width = if (selected) 3.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    onUpdateDynamicColor(false)
                                                    onUpdateAccentPreset(preset)
                                                }
                                                .testTag("accent_preset_${preset.name.lowercase()}")
                                        )
                                    }
                                    item {
                                        TactilePillChip(
                                            text = "Custom",
                                            selected = settings.accentPreset == ThemeAccentPreset.CUSTOM && !settings.dynamicColorEnabled,
                                            leadingIcon = Icons.Rounded.ColorLens,
                                            onClick = {
                                                onUpdateDynamicColor(false)
                                                showCustomAccentDialog = true
                                            }
                                        )
                                    }
                                }

                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    SettingsToggleRow(
                                        icon = Icons.Rounded.AutoAwesome,
                                        title = "Material You Dynamic Color",
                                        subtitle = "Adapt app palette to your wallpaper colors",
                                        checked = settings.dynamicColorEnabled,
                                        onCheckedChange = onUpdateDynamicColor
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Font Size: ${(settings.fontScale * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                                Slider(
                                    value = settings.fontScale,
                                    onValueChange = onUpdateFontScale,
                                    valueRange = 0.85f..1.25f,
                                    steps = 3
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TactilePillChip(
                                        text = "Rounded UI",
                                        selected = !settings.compactUi,
                                        onClick = { onUpdateCompactUi(false) }
                                    )
                                    TactilePillChip(
                                        text = "Compact UI",
                                        selected = settings.compactUi,
                                        onClick = { onUpdateCompactUi(true) }
                                    )
                                }

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Animation,
                                    title = "Smooth UI Animations",
                                    subtitle = "Disable for minimal motion or instant transitions",
                                    checked = settings.animationsEnabled,
                                    onCheckedChange = onUpdateAnimationsEnabled
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Speed,
                                    title = "Smooth 120Hz Refresh Rate",
                                    subtitle = "Request your display's highest refresh rate for fluid scrolling",
                                    checked = settings.smooth120HzEnabled,
                                    onCheckedChange = onUpdateSmooth120Hz,
                                    modifier = Modifier.testTag("settings_smooth_120hz_switch")
                                )
                            }
                        }
                    }
                }

                // 2. App Settings
                if (matches("language", "device", "download", "notification", "sound", "vibration", "cache", "storage", "background", "auto-start", "version")) {
                    item {
                        TactileCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeading("App Settings", "v${BuildConfig.VERSION_NAME}")

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = draftName,
                                        onValueChange = { draftName = it },
                                        label = { Text("Device Name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_device_name_input")
                                    )
                                    TactileActionButton(
                                        text = "Save",
                                        onClick = { onUpdateDeviceName(draftName) },
                                        modifier = Modifier.width(88.dp)
                                    )
                                }

                                SettingsActionRow(
                                    icon = Icons.Rounded.Language,
                                    title = "App Language",
                                    subtitle = "Applied to interface and dates",
                                    trailingBadge = settings.appLanguage.label,
                                    onClick = { showLanguageDialog = true }
                                )

                                SettingsActionRow(
                                    icon = Icons.Rounded.Folder,
                                    title = "Default Download Location",
                                    subtitle = saveLocationPath,
                                    onClick = { }
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.NotificationsActive,
                                    title = "Backup & Restore Notifications",
                                    subtitle = "Live progress updates for Telegram cloud jobs",
                                    checked = settings.notificationsEnabled,
                                    onCheckedChange = onUpdateNotificationsEnabled
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Vibration,
                                    title = "Sound & Tactile Feedback",
                                    subtitle = "Haptic confirmation on backups & actions",
                                    checked = settings.soundHapticsEnabled,
                                    onCheckedChange = onUpdateSoundHapticsEnabled
                                )

                                SettingsActionRow(
                                    icon = Icons.Rounded.PhoneAndroid,
                                    title = "Auto-Start & Background Activity",
                                    subtitle = "Open Android app settings to allow background execution",
                                    onClick = openAppSystemDetails
                                )

                                HorizontalDivider()

                                StorageBreakdownChart(
                                    breakdown = storageBreakdown,
                                    animationsEnabled = settings.animationsEnabled
                                )

                                HorizontalDivider()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Cache & Storage Manager", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            "Thumbs: ${Formatters.formatBytes(thumbnailCacheBytes)} • Stream: ${Formatters.formatBytes(streamCacheBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            "Total cache: ${Formatters.formatBytes(cacheBytes)} • Local backups: ${Formatters.formatBytes(localBackupBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(onClick = onClearCache) {
                                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Clear")
                                    }
                                }
                                Text(
                                    text = "Cache Limit: ${settings.cacheLimitPreset.label} (never deletes cloud files)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(CacheLimitPreset.entries) { preset ->
                                        TactilePillChip(
                                            text = preset.label,
                                            selected = settings.cacheLimitPreset == preset,
                                            onClick = { onUpdateCacheLimitPreset(preset) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Telegram Cloud Backup & Shizuku Engine
                if (matches("backup", "telegram", "cloud", "restore", "schedule", "wifi", "incremental", "chunk", "shizuku", "adb", "root")) {
                    item {
                        TactileCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeading("Telegram Cloud & Encryption")

                                SettingsActionRow(
                                    icon = if (settings.telegramLinked) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                    iconTint = if (settings.telegramLinked) MintSuccess else MaterialTheme.colorScheme.primary,
                                    title = if (settings.telegramLinked) "Saved Messages (${settings.telegramChatLabel})" else "Sign In to Telegram Cloud",
                                    subtitle = if (settings.telegramLinked) {
                                        "Encrypted multi-part cloud storage active (AES-256-GCM)"
                                    } else {
                                        "Connect directly with phone + OTP (no API keys required)"
                                    },
                                    trailingBadge = if (settings.telegramLinked) "Manage" else "Sign In",
                                    onClick = if (settings.telegramLinked) onOpenBackupCenter else onConnectTelegram,
                                    modifier = Modifier.testTag("settings_open_backup_center")
                                )

                                if (settings.telegramLinked) {
                                    OutlinedButton(
                                        onClick = onSignOutTelegram,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Sign Out of Telegram Account")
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
                                            Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = if (backupAccessMode == BackupAccessMode.STANDARD_NON_ROOT) MaterialTheme.colorScheme.primary else MintSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text("Shizuku / ADB Engine", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(shizukuStatus.summaryLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    TextButton(onClick = onRecheckEngine) { Text("Recheck") }
                                }

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Shield,
                                    title = "Silent App Restore",
                                    subtitle = "Install backed-up APKs quietly when Shizuku or ADB is active",
                                    checked = settings.silentAppRestoreEnabled,
                                    onCheckedChange = onUpdateSilentAppRestore,
                                    modifier = Modifier.testTag("settings_silent_restore_switch")
                                )

                                HorizontalDivider()

                                Text(
                                    text = "Chunk Split Size: ${settings.telegramChunkPreset.label}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(TelegramChunkPreset.entries) { preset ->
                                        TactilePillChip(
                                            text = preset.label.substringBefore(" "),
                                            selected = settings.telegramChunkPreset == preset,
                                            onClick = { onUpdateChunkPreset(preset) }
                                        )
                                    }
                                }

                                val scheduleSummary = if (settings.cloudScheduleMode == BackupScheduleMode.OFF) {
                                    "Manual Only • Tap to set daily time"
                                } else {
                                    "${settings.cloudScheduleMode.label} around ${formatScheduleTime(settings.cloudScheduleHour, settings.cloudScheduleMinute)}"
                                }
                                SettingsActionRow(
                                    icon = Icons.Rounded.Schedule,
                                    title = "Auto-Backup Schedule",
                                    subtitle = scheduleSummary,
                                    trailingBadge = if (settings.cloudScheduleMode == BackupScheduleMode.OFF) "Set" else "Edit",
                                    onClick = onOpenAutoBackupSchedule,
                                    modifier = Modifier.testTag("settings_open_auto_backup_schedule")
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Wifi,
                                    title = "Wi-Fi Only Cloud Backups",
                                    subtitle = "Prevent mobile data usage during scheduled syncs",
                                    checked = settings.cloudWifiOnly,
                                    onCheckedChange = onUpdateCloudWifiOnly
                                )
                                SettingsToggleRow(
                                    icon = Icons.Rounded.Sync,
                                    title = "Incremental & Deduplicated Upload",
                                    subtitle = "Skip unchanged files already uploaded to Telegram",
                                    checked = settings.cloudIncrementalEnabled,
                                    onCheckedChange = onUpdateCloudIncremental
                                )
                                SettingsToggleRow(
                                    icon = Icons.Rounded.Backup,
                                    title = "Backup Status Alerts",
                                    subtitle = "Notify when scheduled backups succeed or fail",
                                    checked = settings.backupNotificationsEnabled,
                                    onCheckedChange = onUpdateBackupNotifications
                                )

                                HorizontalDivider()

                                Text(
                                    text = "Daily Photo Auto-Backup: ${settings.photoBackupSchedule.label}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(PhotoBackupSchedule.entries) { mode ->
                                        TactilePillChip(
                                            text = mode.label,
                                            selected = settings.photoBackupSchedule == mode,
                                            onClick = { onUpdatePhotoBackupSchedule(mode) }
                                        )
                                    }
                                }
                                SettingsToggleRow(
                                    icon = Icons.Rounded.Wifi,
                                    title = "Photos Auto-Backup Wi-Fi Only",
                                    subtitle = "Upload new camera photos & videos only on Wi-Fi",
                                    checked = settings.photoBackupWifiOnly,
                                    onCheckedChange = onUpdatePhotoBackupWifiOnly
                                )
                                Text(
                                    text = "Parallel Download & Auto-Merge Streams: ${settings.parallelDownloadStreams}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(listOf(2, 3, 4)) { count ->
                                        TactilePillChip(
                                            text = "$count streams",
                                            selected = settings.parallelDownloadStreams == count,
                                            onClick = { onUpdateParallelDownloadStreams(count) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Privacy & Security
                if (matches("privacy", "security", "pin", "lock", "biometric", "fingerprint", "sensitive", "permission", "history")) {
                    item {
                        TactileCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SectionHeading("Privacy & Security")

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Lock,
                                    title = "App Lock Protection",
                                    subtitle = if (settings.hasPinConfigured) "PIN configured • Protects app launch" else "Tap Set PIN below to protect launch",
                                    checked = settings.appLockEnabled,
                                    onCheckedChange = { wantEnable ->
                                        if (wantEnable && !settings.hasPinConfigured) {
                                            showPinDialog = true
                                        } else {
                                            onToggleAppLock(wantEnable)
                                        }
                                    },
                                    modifier = Modifier.testTag("settings_app_lock_switch")
                                )

                                SettingsActionRow(
                                    icon = Icons.Rounded.Security,
                                    title = if (settings.hasPinConfigured) "Change App Lock PIN" else "Set App Lock PIN",
                                    subtitle = "Encrypted salted SHA-256 PIN lock",
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier.testTag("settings_set_pin_row")
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Fingerprint,
                                    title = "Biometric Unlock",
                                    subtitle = "Always protects Secure Locked Folder; optional for App Lock",
                                    checked = settings.appLockBiometricPreferred,
                                    onCheckedChange = onUpdateBiometricPreferred
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = "Hide Sensitive Previews",
                                    subtitle = "Mask backup paths and device identifiers on summaries",
                                    checked = settings.hideSensitivePreviews,
                                    onCheckedChange = onUpdateHideSensitivePreviews
                                )

                                SettingsActionRow(
                                    icon = Icons.Rounded.Key,
                                    title = "Vault Recovery Key",
                                    subtitle = if (settings.vaultRecoveryConfigured) {
                                        val modeLabel = if (settings.vaultRecoveryType == "PHRASE_12") "12-word phrase" else "Vault password"
                                        "$modeLabel active • Manage or recover master index"
                                    } else {
                                        "Set a password or 12-word phrase to recover your vault on a new device"
                                    },
                                    trailingBadge = if (settings.vaultRecoveryConfigured) "Active" else "Set Up",
                                    onClick = { showRecoveryKeyDialog = true },
                                    modifier = Modifier.testTag("settings_vault_recovery_row")
                                )

                                SettingsActionRow(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "Manage System Permissions",
                                    subtitle = "All Files, Media, Contacts, SMS, Call Logs & Write Settings",
                                    onClick = onOpenPermissionsSetup,
                                    modifier = Modifier.testTag("settings_open_permissions")
                                )
                            }
                        }
                    }
                }

                // 5. Advanced Settings
                if (matches("advanced", "sha", "checksum", "battery", "debug", "diagnostic", "reset", "engine")) {
                    item {
                        TactileCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeading("Advanced Settings")

                                SettingsToggleRow(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "Auto-Verify SHA-256 Checksum",
                                    subtitle = "Validate integrity on every encrypted cloud part & merge",
                                    checked = settings.autoVerifySha256,
                                    onCheckedChange = onUpdateAutoVerifySha256
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Screen-Off Battery Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    }
                                    TactileStatusTag(
                                        isGranted = batteryUnrestricted,
                                        grantedLabel = "Unrestricted",
                                        pendingLabel = "Standard"
                                    )
                                }
                                if (!batteryUnrestricted) {
                                    TactileActionButton(
                                        text = "Allow Unrestricted Battery",
                                        onClick = {
                                            runCatching { context.startActivity(PermissionManager.buildBatteryOptimizationIntent(context)) }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { diagnosticsExpanded = !diagnosticsExpanded }
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Engine & Diagnostics", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    }
                                    Icon(
                                        if (diagnosticsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = "Toggle diagnostics"
                                    )
                                }

                                AnimatedVisibility(visible = diagnosticsExpanded) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("Android SDK ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE}) • ${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"}", style = MaterialTheme.typography.labelSmall)
                                            Text("Backup Engine Mode: ${backupAccessMode.label}", style = MaterialTheme.typography.labelSmall)
                                            Text("Chunk Split Preset: ${settings.telegramChunkPreset.label}", style = MaterialTheme.typography.labelSmall)
                                            Text("Recorded Cloud Runs in Room DB: $cloudRunsCount", style = MaterialTheme.typography.labelSmall)
                                            Text("Cloud Engine: WorkManager + WakeLock + Exponential Backoff", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showResetDialog = true },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_reset_preferences")
                                ) {
                                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Reset All Preferences")
                                }
                            }
                        }
                    }
                }

                // 6. About TeleVault & Developer Attribution Card
                if (matches("developer", "aakif", "instagram", "princemdaakif", "about", "televault")) {
                    item {
                        TactileCard(
                            onClick = openDeveloperInstagram,
                            modifier = Modifier.testTag("settings_developer_instagram")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeading("About TeleVault", "v${BuildConfig.VERSION_NAME}")
                                Text(
                                    text = "TeleVault | Developed by AAKIF",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Cloud backup, photo gallery, and file manager powered by your personal Telegram Saved Messages.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = onCheckForUpdates,
                                    enabled = !isCheckingUpdate,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_check_updates_button")
                                ) {
                                    if (isCheckingUpdate) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Checking for updates...")
                                    } else {
                                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Check for Updates")
                                    }
                                }
                                HorizontalDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(Brush.linearGradient(listOf(BrandBlue, BrandSky))),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = "Developer",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "Developed by: AAKIF",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "@princemdaakif • Tap to open Instagram",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF))
                                                )
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "Instagram",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = "Open Instagram",
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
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
    }
}
