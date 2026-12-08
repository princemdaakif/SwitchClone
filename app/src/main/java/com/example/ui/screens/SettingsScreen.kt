package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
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
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ButtonDefaults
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
import com.example.backup.BackupAccessMode
import com.example.backup.BackupScheduleMode
import com.example.data.local.AppSettings
import com.example.data.model.AppLanguage
import com.example.data.model.ThemeAccentPreset
import com.example.data.model.ThemeMode
import com.example.permissions.PermissionManager
import com.example.transfer.TcpTransferEngine
import com.example.ui.components.SectionHeading
import com.example.ui.components.TactileActionButton
import com.example.ui.components.TactileCard
import com.example.ui.components.TactileHeaderBar
import com.example.ui.components.TactilePillChip
import com.example.ui.components.TactileStatusTag
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandSky
import com.example.ui.theme.LocalAppDesignTokens
import com.example.ui.theme.MintSuccess
import com.example.util.Formatters
import kotlin.math.roundToInt

private const val DEVELOPER_INSTAGRAM_URL = "https://www.instagram.com/princemdaakif/"

@Composable
fun SettingsScreen(
    settings: AppSettings,
    saveLocationPath: String,
    backupAccessMode: BackupAccessMode,
    localBackupBytes: Long,
    cacheBytes: Long,
    cloudRunsCount: Int,
    onBack: (() -> Unit)? = null,
    onRefreshStorage: () -> Unit,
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
    onUpdateCloudSchedule: (BackupScheduleMode) -> Unit,
    onUpdateCloudWifiOnly: (Boolean) -> Unit,
    onUpdateCloudIncremental: (Boolean) -> Unit,
    onUpdateBackupNotifications: (Boolean) -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onSaveAppLockPin: (String) -> Unit,
    onUpdateBiometricPreferred: (Boolean) -> Unit,
    onUpdateHideSensitivePreviews: (Boolean) -> Unit,
    onUpdateParallelThreads: (Int) -> Unit,
    onUpdateAutoVerifySha256: (Boolean) -> Unit,
    onOpenPermissionsSetup: () -> Unit,
    onClearHistory: () -> Unit,
    onResetPreferences: () -> Unit
) {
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
                subtitle = "Appearance, Cloud Backup, Security & Engine",
                leadingIcon = onBack?.let { Icons.AutoMirrored.Rounded.ArrowBack } ?: Icons.Rounded.Security,
                onLeadingClick = { onBack?.invoke() ?: onOpenPermissionsSetup() },
                brandIcon = if (onBack == null) Icons.Rounded.Palette else null,
                trailingIcon = Icons.Rounded.Security,
                onTrailingClick = onOpenPermissionsSetup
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
                                SectionHeading("App Settings", "v2.0")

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
                                    title = "Transfer Notifications",
                                    subtitle = "Progress updates for transfers & cloud jobs",
                                    checked = settings.notificationsEnabled,
                                    onCheckedChange = onUpdateNotificationsEnabled
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.Vibration,
                                    title = "Sound & Tactile Feedback",
                                    subtitle = "Haptic confirmation on transfers & actions",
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

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Cache & Local Backups", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text(
                                            "Cache: ${Formatters.formatBytes(cacheBytes)} • Backups: ${Formatters.formatBytes(localBackupBytes)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(onClick = onClearCache) {
                                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Clear Cache")
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Backup & Restore
                if (matches("backup", "telegram", "cloud", "restore", "schedule", "wifi", "incremental")) {
                    item {
                        TactileCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeading("Backup & Restore")

                                SettingsActionRow(
                                    icon = if (settings.telegramLinked) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                    iconTint = if (settings.telegramLinked) MintSuccess else MaterialTheme.colorScheme.primary,
                                    title = if (settings.telegramLinked) "Telegram Linked (${settings.telegramChatLabel})" else "Link Telegram Cloud Backup",
                                    subtitle = "Encrypted multi-part cloud backups, smart restore & local Root/Non-Root backups",
                                    trailingBadge = if (settings.telegramLinked) "Connected" else "Setup",
                                    onClick = onOpenBackupCenter,
                                    modifier = Modifier.testTag("settings_open_backup_center")
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Auto Cloud Schedule: ${settings.cloudScheduleMode.label}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(BackupScheduleMode.entries) { mode ->
                                        TactilePillChip(
                                            text = mode.label,
                                            selected = settings.cloudScheduleMode == mode,
                                            onClick = { onUpdateCloudSchedule(mode) }
                                        )
                                    }
                                }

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
                                    subtitle = "Allow fingerprint or face unlock alongside PIN",
                                    checked = settings.appLockBiometricPreferred,
                                    onCheckedChange = onUpdateBiometricPreferred
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = "Hide Sensitive Previews",
                                    subtitle = "Mask backup paths and peer identifiers on summaries",
                                    checked = settings.hideSensitivePreviews,
                                    onCheckedChange = onUpdateHideSensitivePreviews
                                )

                                SettingsActionRow(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "Manage System Permissions",
                                    subtitle = "Nearby Wi-Fi, All Files, Contacts, SMS, Write Settings",
                                    onClick = onOpenPermissionsSetup,
                                    modifier = Modifier.testTag("settings_open_permissions")
                                )

                                SettingsActionRow(
                                    icon = Icons.Rounded.DeleteSweep,
                                    title = "Clear Transfer History",
                                    subtitle = "Remove all logged send and receive records",
                                    iconTint = MaterialTheme.colorScheme.error,
                                    onClick = onClearHistory
                                )
                            }
                        }
                    }
                }

                // 5. Advanced Settings
                if (matches("advanced", "stream", "parallel", "sha", "checksum", "battery", "port", "network", "debug", "diagnostic", "reset")) {
                    item {
                        TactileCard {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeading("Advanced Settings")

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Parallel TCP Streams: ${settings.parallelThreads}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                                Slider(
                                    value = settings.parallelThreads.toFloat(),
                                    onValueChange = { onUpdateParallelThreads(it.roundToInt()) },
                                    valueRange = 1f..6f,
                                    steps = 4
                                )

                                SettingsToggleRow(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "Auto-Verify SHA-256 Checksum",
                                    subtitle = "Validate integrity on every transfer & cloud part",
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
                                        Text("Network & Diagnostics", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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
                                            Text("Direct TCP Port: ${TcpTransferEngine.DEFAULT_PORT} • Chunk Split: 16 MB", style = MaterialTheme.typography.labelSmall)
                                            Text("Recorded Cloud Runs in Room DB: $cloudRunsCount", style = MaterialTheme.typography.labelSmall)
                                            Text("Transfer Engine: Foreground Service + Wi-Fi & WakeLock", style = MaterialTheme.typography.labelSmall)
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

                // 6. About SwitchClone & Developer Attribution Card
                if (matches("developer", "aakif", "instagram", "princemdaakif", "about", "switchclone")) {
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
                                SectionHeading("About SwitchClone", "Open-Source Android App")
                                Text(
                                    text = "SwitchClone | Developed by AAKIF",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "High-speed Wi-Fi Direct file transfer, Complete Phone Clone, Root/Non-Root local backups, and encrypted multi-part Telegram Cloud Backup & Restore.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                                                text = "Developer by : AAKIF",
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
