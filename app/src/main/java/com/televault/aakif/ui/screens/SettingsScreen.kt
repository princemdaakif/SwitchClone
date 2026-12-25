package com.televault.aakif.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.televault.aakif.BuildConfig
import com.televault.aakif.backup.BackupScheduleMode
import com.televault.aakif.backup.DiagnosticLogBuffer
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.TelegramChunkPreset
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.model.AppLanguage
import com.televault.aakif.backup.CacheCategory
import com.televault.aakif.data.model.CacheLimitPreset
import com.televault.aakif.data.model.NetworkPerformanceMode
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.data.model.ThemeAccentPreset
import com.televault.aakif.data.model.ThemeMode
import com.televault.aakif.permissions.PermissionManager
import com.televault.aakif.ui.components.StorageBreakdown
import com.televault.aakif.ui.components.StorageBreakdownChart
import com.televault.aakif.ui.theme.BrandBlue
import com.televault.aakif.ui.theme.BrandSky
import com.televault.aakif.ui.theme.MintSuccess
import com.televault.aakif.util.AppUpdateInfo
import com.televault.aakif.util.Formatters
import kotlin.math.roundToInt

private const val DEVELOPER_INSTAGRAM_URL = "https://www.instagram.com/princemdaakif/"

private enum class ActiveSettingsSheet {
    THEME_MODE,
    ACCENT_COLOR,
    DISPLAY_DENSITY,
    LANGUAGE,
    DEVICE_NAME,
    CACHE_LIMIT,
    CACHE_CLEANER,
    NETWORK_MODE,
    CHUNK_SIZE,
    PARALLEL_STREAMS,
    PHOTO_SCHEDULE,
    RECOVERY_KEY,
    DIAGNOSTICS
}

@OptIn(ExperimentalMaterial3Api::class)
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
    workCacheBytes: Long = 0L,
    updatesCacheBytes: Long = 0L,
    onClearCacheCategory: (CacheCategory) -> Unit = { if (it == CacheCategory.ALL) onClearCache() },
    onUpdateCacheLimitPreset: (CacheLimitPreset) -> Unit = {},
    onUpdateParallelDownloadStreams: (Int) -> Unit = {},
    onUpdatePhotoBackupSchedule: (PhotoBackupSchedule) -> Unit = {},
    onUpdatePhotoBackupWifiOnly: (Boolean) -> Unit = {},
    onUpdateSmooth120Hz: (Boolean) -> Unit = {},
    onUpdateSilentAppRestore: (Boolean) -> Unit = {},
    onUpdateNetworkMode: (NetworkPerformanceMode) -> Unit = {},
    onUpdateLowDataMode: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onInstallLocalApkUri: (Uri) -> Unit = {},
    isCheckingUpdate: Boolean = false,
    appUpdateInfo: AppUpdateInfo? = null,
    onDismissUpdateInfo: () -> Unit = {},
    onSaveVaultRecoveryKey: (secret: String, recoveryType: String) -> Unit = { _, _ -> },
    onExportMasterIndex: (secret: String) -> Unit = {},
    onRestoreMasterIndex: (secret: String) -> Unit = {},
    storageBreakdown: StorageBreakdown = StorageBreakdown(backupsBytes = localBackupBytes),
    onOpenAutoBackupSchedule: () -> Unit = {}
) {
    val context = LocalContext.current
    val pickUpdateApkLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInstallLocalApkUri(uri)
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val backupAccessMode = shizukuStatus.activeMode

    var searchQuery by remember { mutableStateOf("") }
    var unmaskPhone by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf<ActiveSettingsSheet?>(null) }
    var batteryUnrestricted by remember { mutableStateOf(PermissionManager.isBatteryOptimizationIgnored(context)) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showCustomAccentDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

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

    // Legacy Dialogs preserved cleanly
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
    if (showResetDialog) {
        ConfirmResetPreferencesDialog(
            onConfirm = {
                showResetDialog = false
                onResetPreferences()
            },
            onDismiss = { showResetDialog = false }
        )
    }
    // Root InAppUpdatePopupDialog in MainActivity handles update display & silent in-place installation.

    // M3 Bottom-Sheet Pickers (instant opening)
    when (activeSheet) {
        ActiveSettingsSheet.THEME_MODE -> {
            M3OptionPickerBottomSheet(
                title = "Theme Mode",
                subtitle = "Choose light, dark, or pure AMOLED black surfaces",
                options = ThemeMode.entries,
                selectedOption = settings.themeMode,
                optionLabel = { it.label },
                onSelect = onUpdateThemeMode,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.ACCENT_COLOR -> {
            M3AccentPickerBottomSheet(
                currentPreset = settings.accentPreset,
                dynamicColorEnabled = settings.dynamicColorEnabled,
                onSelectPreset = {
                    onUpdateDynamicColor(false)
                    onUpdateAccentPreset(it)
                },
                onOpenCustomPicker = {
                    onUpdateDynamicColor(false)
                    showCustomAccentDialog = true
                },
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.DISPLAY_DENSITY -> {
            M3DisplayDensityBottomSheet(
                fontScale = settings.fontScale,
                compactUi = settings.compactUi,
                onUpdateFontScale = onUpdateFontScale,
                onUpdateCompactUi = onUpdateCompactUi,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.LANGUAGE -> {
            M3OptionPickerBottomSheet(
                title = "App Language",
                subtitle = "Applied across interface labels and dates",
                options = AppLanguage.entries,
                selectedOption = settings.appLanguage,
                optionLabel = { it.label },
                onSelect = onUpdateAppLanguage,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.DEVICE_NAME -> {
            M3DeviceNameBottomSheet(
                currentName = settings.deviceName,
                onSave = onUpdateDeviceName,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.CACHE_LIMIT -> {
            M3OptionPickerBottomSheet(
                title = "Local Cache Limit",
                subtitle = "Controls local thumbnail and streaming cache. Never deletes cloud files.",
                options = CacheLimitPreset.entries,
                selectedOption = settings.cacheLimitPreset,
                optionLabel = { it.label },
                onSelect = onUpdateCacheLimitPreset,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.NETWORK_MODE -> {
            M3OptionPickerBottomSheet(
                title = "Network Performance Mode",
                subtitle = "Automatically adapts chunk size and streams for slow internet or weak Wi-Fi",
                options = NetworkPerformanceMode.entries,
                selectedOption = settings.networkMode,
                optionLabel = { it.label },
                optionSubtitle = { it.subtitle },
                onSelect = onUpdateNetworkMode,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.CHUNK_SIZE -> {
            M3OptionPickerBottomSheet(
                title = "Upload Chunk Split Size",
                subtitle = "Smaller 4–8 MB chunks are far more reliable on slow Wi-Fi or mobile data",
                options = TelegramChunkPreset.entries,
                selectedOption = settings.telegramChunkPreset,
                optionLabel = { it.label },
                onSelect = onUpdateChunkPreset,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.PARALLEL_STREAMS -> {
            M3OptionPickerBottomSheet(
                title = "Parallel Download Streams",
                subtitle = "Use 1 stream on weak Wi-Fi/cellular or 3–4 streams on fast broadband",
                options = listOf(1, 2, 3, 4),
                selectedOption = settings.parallelDownloadStreams,
                optionLabel = { if (it == 1) "1 stream (Low-speed reliable)" else "$it streams" },
                onSelect = onUpdateParallelDownloadStreams,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.PHOTO_SCHEDULE -> {
            M3OptionPickerBottomSheet(
                title = "Daily Photo Auto-Backup",
                subtitle = "Background WorkManager sync for Camera, Screenshots, and WhatsApp media",
                options = PhotoBackupSchedule.entries,
                selectedOption = settings.photoBackupSchedule,
                optionLabel = { it.label },
                onSelect = onUpdatePhotoBackupSchedule,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.RECOVERY_KEY -> {
            M3VaultRecoveryBottomSheet(
                vaultRecoveryConfigured = settings.vaultRecoveryConfigured,
                vaultRecoveryType = settings.vaultRecoveryType,
                onSaveKey = onSaveVaultRecoveryKey,
                onExportIndex = onExportMasterIndex,
                onRestoreIndex = onRestoreMasterIndex,
                onDismiss = { activeSheet = null }
            )
        }
        ActiveSettingsSheet.DIAGNOSTICS -> {
            val clipboard = LocalClipboardManager.current
            var logRefreshTick by remember { mutableStateOf(0) }
            val logEntries = remember(logRefreshTick) { DiagnosticLogBuffer.snapshot() }
            val exportedLogText = remember(logEntries, cloudRunsCount, backupAccessMode) {
                buildString {
                    appendLine("TeleVault v${BuildConfig.VERSION_NAME} | SDK ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                    appendLine("Engine: ${backupAccessMode.label} | Net: ${settings.networkMode.label} | Chunk: ${settings.telegramChunkPreset.label}")
                    appendLine("Recorded Runs: $cloudRunsCount")
                    appendLine("---")
                    append(DiagnosticLogBuffer.exportText())
                }
            }
            ModalBottomSheet(
                onDismissRequest = { activeSheet = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                ) {
                    Text("Engine & Diagnostics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text("App: TeleVault v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
                            Text("Android SDK ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE}) • ${Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"}", style = MaterialTheme.typography.bodySmall)
                            Text("Backup Engine: ${backupAccessMode.label}", style = MaterialTheme.typography.bodySmall)
                            Text("Network Mode: ${settings.networkMode.label} (Low Data: ${settings.lowDataMode})", style = MaterialTheme.typography.bodySmall)
                            Text("Chunk Preset: ${settings.telegramChunkPreset.label} • Runs: $cloudRunsCount", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(
                        text = "Privacy-Safe Event Log (${logEntries.size} entries — zero tokens/paths)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 220.dp)
                    ) {
                        val scrollState = rememberScrollState()
                        Text(
                            text = if (logEntries.isEmpty()) "No warnings or diagnostic events recorded yet." else DiagnosticLogBuffer.exportText(),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(scrollState)
                                .testTag("diagnostics_log_text")
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(exportedLogText)) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("diagnostics_copy_button")
                        ) { Text("Copy") }
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "TeleVault Diagnostics Log")
                                    putExtra(Intent.EXTRA_TEXT, exportedLogText)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Export Diagnostics Log"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("diagnostics_share_button")
                        ) { Text("Share") }
                        TextButton(
                            onClick = {
                                DiagnosticLogBuffer.clear()
                                logRefreshTick++
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("diagnostics_clear_button")
                        ) { Text("Clear") }
                    }
                    Button(
                        onClick = { activeSheet = null },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text("Close") }
                }
            }
        }
        ActiveSettingsSheet.CACHE_CLEANER -> {
            val totalKnown = (thumbnailCacheBytes + streamCacheBytes + workCacheBytes + updatesCacheBytes)
                .coerceAtLeast(cacheBytes)
            ModalBottomSheet(
                onDismissRequest = { activeSheet = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                        .testTag("cache_cleaner_sheet")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cache Cleaner",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Clear local copies by category. Your Telegram cloud files stay untouched.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column {
                                Text(
                                    text = "Total Local Cache",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = Formatters.formatBytes(totalKnown),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    data class CacheRowSpec(
                        val category: CacheCategory,
                        val title: String,
                        val subtitle: String,
                        val bytes: Long,
                        val tag: String
                    )
                    val rows = listOf(
                        CacheRowSpec(
                            CacheCategory.THUMBNAILS,
                            "Thumbnails & Grid Previews",
                            "Low-res gallery & cloud card images",
                            thumbnailCacheBytes,
                            "clear_cache_thumbnails"
                        ),
                        CacheRowSpec(
                            CacheCategory.STREAM_PREVIEWS,
                            "Streamed HD Previews",
                            "Cached Ultra HD photos & video chunks",
                            streamCacheBytes,
                            "clear_cache_streams"
                        ),
                        CacheRowSpec(
                            CacheCategory.WORK_FILES,
                            "Upload & Restore Temp",
                            "Staging files from finished or paused transfers",
                            workCacheBytes,
                            "clear_cache_work"
                        ),
                        CacheRowSpec(
                            CacheCategory.UPDATES_TEMP,
                            "Downloaded Update APKs",
                            "Old installer packages saved in cache",
                            updatesCacheBytes,
                            "clear_cache_updates"
                        )
                    )

                    rows.forEach { row ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(row.bytes)} • ${row.subtitle}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = { onClearCacheCategory(row.category) },
                                    enabled = row.bytes > 0L,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag(row.tag)
                                ) {
                                    Text(
                                        text = if (row.bytes > 0L) "Clear" else "Clean",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { activeSheet = null },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) { Text("Done") }
                        Button(
                            onClick = {
                                onClearCacheCategory(CacheCategory.ALL)
                            },
                            enabled = totalKnown > 0L,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("clear_cache_all_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Clear All", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        null -> Unit
    }

    var debouncedSearchQuery by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedSearchQuery = ""
        } else {
            kotlinx.coroutines.delay(250)
            debouncedSearchQuery = searchQuery
        }
    }
    val q = debouncedSearchQuery.trim().lowercase()
    fun matches(vararg keywords: String): Boolean = q.isEmpty() || keywords.any { it.lowercase().contains(q) }

    val displayName = settings.telegramChatLabel.ifBlank {
        if (settings.telegramLinked) "Saved Messages" else "Telegram Not Connected"
    }
    val initials = remember(displayName, settings.telegramLinked) {
        if (!settings.telegramLinked) "TV"
        else displayName.split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "TG" }
    }
    val phoneDisplay = remember(settings.telegramPhoneMasked, unmaskPhone, settings.telegramLinked) {
        when {
            !settings.telegramLinked -> "Connect your Telegram Saved Messages vault"
            settings.telegramPhoneMasked.isBlank() -> "Telegram account connected"
            unmaskPhone -> settings.telegramPhoneMasked
            else -> settings.telegramPhoneMasked.replace(Regex("\\d(?=\\d{2})"), "•")
        }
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
            // Material 3 Large Clean Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = { onBack?.invoke() ?: onOpenPermissionsSetup() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (onBack != null) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Security,
                        contentDescription = if (onBack != null) "Back" else "Permissions"
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }

            // Rounded Pill Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search settings") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("settings_search_input")
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // TOP ACCOUNT PROFILE CARD
                if (matches("account", "telegram", "profile", "switch", "sign out", "cloud", "private")) {
                    item(key = "account_profile_card") {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 1.dp,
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
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(BrandBlue, BrandSky)))
                                    ) {
                                        Text(
                                            text = initials,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = phoneDisplay,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (settings.telegramLinked && settings.telegramPhoneMasked.isNotBlank()) {
                                                IconButton(
                                                    onClick = { unmaskPhone = !unmaskPhone },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (unmaskPhone) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                        contentDescription = if (unmaskPhone) "Hide phone number" else "Show phone number",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MintSuccess.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "Unlimited Cloud • 100% Private",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MintSuccess,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    if (settings.telegramLinked) {
                                        OutlinedButton(
                                            onClick = onConnectTelegram,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_switch_account")
                                        ) {
                                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Switch Account", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = onSignOutTelegram,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_sign_out")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Sign Out", maxLines = 1)
                                        }
                                    } else {
                                        Button(
                                            onClick = onConnectTelegram,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_sign_in_telegram")
                                        ) {
                                            Text("Sign In with Telegram", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 1. BACKUP & SYNC
                if (matches("backup", "sync", "schedule", "apps", "whatsapp", "photo", "wifi", "incremental", "alert", "notification")) {
                    item(key = "group_backup_sync") {
                        Column {
                            M3SettingsGroupHeader("Backup & Sync")
                            M3SettingsGroupCard {
                                val scheduleSummary = if (settings.cloudScheduleMode == BackupScheduleMode.OFF) {
                                    "Manual only • Tap to customize daily time"
                                } else {
                                    "${settings.cloudScheduleMode.label} around ${formatScheduleTime(settings.cloudScheduleHour, settings.cloudScheduleMinute)}"
                                }
                                M3SettingsRow(
                                    icon = Icons.Rounded.Schedule,
                                    title = "Auto-Backup Schedule",
                                    subtitle = scheduleSummary,
                                    trailingText = if (settings.cloudScheduleMode == BackupScheduleMode.OFF) "Off" else "Active",
                                    onClick = onOpenAutoBackupSchedule,
                                    modifier = Modifier.testTag("settings_open_auto_backup_schedule")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.Apps,
                                    title = "Selected Apps & Folders",
                                    subtitle = "Manage WhatsApp, installed apps & custom folders",
                                    onClick = onOpenBackupCenter,
                                    modifier = Modifier.testTag("settings_open_backup_center")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.PhotoLibrary,
                                    title = "Daily Photo Auto-Backup",
                                    subtitle = "Background sync for Camera & Screenshots",
                                    trailingText = settings.photoBackupSchedule.label,
                                    onClick = { activeSheet = ActiveSettingsSheet.PHOTO_SCHEDULE }
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.Wifi,
                                    title = "Wi-Fi Only Cloud Backups",
                                    subtitle = "Pause large scheduled uploads on cellular data",
                                    checked = settings.cloudWifiOnly,
                                    onCheckedChange = onUpdateCloudWifiOnly
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.Sync,
                                    title = "Incremental & Deduplicated Upload",
                                    subtitle = "Skip unchanged files already stored in Telegram",
                                    checked = settings.cloudIncrementalEnabled,
                                    onCheckedChange = onUpdateCloudIncremental
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.NotificationsActive,
                                    title = "Backup Status Alerts",
                                    subtitle = "Notify when background backups finish or need attention",
                                    checked = settings.backupNotificationsEnabled,
                                    onCheckedChange = onUpdateBackupNotifications
                                )
                            }
                        }
                    }
                }

                // 2. SECURITY & PRIVACY
                if (matches("security", "privacy", "vault", "recovery", "key", "password", "pin", "lock", "biometric", "fingerprint", "preview")) {
                    item(key = "group_security_privacy") {
                        Column {
                            M3SettingsGroupHeader("Security & Privacy")
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MintSuccess.copy(alpha = 0.10f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MintSuccess, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("100% Your Telegram Account", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MintSuccess)
                                        Text(
                                            text = "Files are AES-256-GCM encrypted on-device before reaching Saved Messages. Zero third-party servers.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            M3SettingsGroupCard {
                                M3SettingsRow(
                                    icon = Icons.Rounded.Key,
                                    title = "Vault Recovery Key",
                                    subtitle = if (settings.vaultRecoveryConfigured) {
                                        val modeLabel = if (settings.vaultRecoveryType == "PHRASE_12") "12-word phrase" else "Vault password"
                                        "$modeLabel saved securely for this account"
                                    } else {
                                        "Set a Vault Password or 12-word phrase"
                                    },
                                    trailingText = if (settings.vaultRecoveryConfigured) "Active" else "Set Up",
                                    onClick = { activeSheet = ActiveSettingsSheet.RECOVERY_KEY },
                                    modifier = Modifier.testTag("settings_vault_recovery_row")
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.Lock,
                                    title = "App Lock Protection",
                                    subtitle = if (settings.hasPinConfigured) "Require PIN when opening TeleVault (off by default)" else "Tap to configure launch PIN",
                                    checked = settings.appLockEnabled,
                                    onCheckedChange = { wantEnable ->
                                        if (wantEnable && !settings.hasPinConfigured) showPinDialog = true
                                        else onToggleAppLock(wantEnable)
                                    },
                                    modifier = Modifier.testTag("settings_app_lock_switch")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.Security,
                                    title = if (settings.hasPinConfigured) "Change App Lock PIN" else "Set App Lock PIN",
                                    subtitle = "PBKDF2-HMAC-SHA256 PIN lock (120k)",
                                    onClick = { showPinDialog = true },
                                    modifier = Modifier.testTag("settings_set_pin_row")
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.Fingerprint,
                                    title = "Biometric Unlock",
                                    subtitle = "Always protects Secure Locked Folder",
                                    checked = settings.appLockBiometricPreferred,
                                    onCheckedChange = onUpdateBiometricPreferred
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = "Hide Sensitive Previews",
                                    subtitle = "Mask backup paths and identifiers on summaries",
                                    checked = settings.hideSensitivePreviews,
                                    onCheckedChange = onUpdateHideSensitivePreviews
                                )
                            }
                        }
                    }
                }

                // 3. APPEARANCE & DISPLAY
                if (matches("appearance", "display", "theme", "dark", "light", "amoled", "accent", "color", "dynamic", "font", "120hz", "animation", "language")) {
                    item(key = "group_appearance") {
                        Column {
                            M3SettingsGroupHeader("Appearance & Display")
                            M3SettingsGroupCard {
                                M3SettingsRow(
                                    icon = Icons.Rounded.Palette,
                                    title = "Theme Mode",
                                    subtitle = "System, Light, Dark, or AMOLED Black",
                                    trailingText = settings.themeMode.label.substringBefore(" "),
                                    onClick = { activeSheet = ActiveSettingsSheet.THEME_MODE },
                                    modifier = Modifier.testTag("settings_theme_mode_row")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.ColorLens,
                                    title = "Accent Color",
                                    subtitle = if (settings.dynamicColorEnabled) "Following Wallpaper (Material You)" else settings.accentPreset.label,
                                    trailingText = if (settings.dynamicColorEnabled) "Dynamic" else settings.accentPreset.label.substringBefore(" "),
                                    onClick = { activeSheet = ActiveSettingsSheet.ACCENT_COLOR }
                                )
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    M3SettingsDivider()
                                    M3SettingsSwitchRow(
                                        icon = Icons.Rounded.AutoAwesome,
                                        title = "Material You Dynamic Color",
                                        subtitle = "Adapt app colors to your Android wallpaper",
                                        checked = settings.dynamicColorEnabled,
                                        onCheckedChange = onUpdateDynamicColor
                                    )
                                }
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.FormatSize,
                                    title = "Text Size & Density",
                                    subtitle = "${(settings.fontScale * 100).roundToInt()}% scale • ${if (settings.compactUi) "Compact" else "Airy"}",
                                    onClick = { activeSheet = ActiveSettingsSheet.DISPLAY_DENSITY }
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.Speed,
                                    title = "Smooth 120Hz Refresh Rate",
                                    subtitle = "Request your screen's peak refresh rate for fluid scrolling",
                                    checked = settings.smooth120HzEnabled,
                                    onCheckedChange = onUpdateSmooth120Hz,
                                    modifier = Modifier.testTag("settings_smooth_120hz_switch")
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.Animation,
                                    title = "Smooth UI Animations",
                                    subtitle = "Disable for minimal motion",
                                    checked = settings.animationsEnabled,
                                    onCheckedChange = onUpdateAnimationsEnabled
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.Language,
                                    title = "App Language",
                                    subtitle = "Interface & date formatting",
                                    trailingText = settings.appLanguage.label.substringBefore(" "),
                                    onClick = { activeSheet = ActiveSettingsSheet.LANGUAGE }
                                )
                            }
                        }
                    }
                }

                // 4. DEVICE & SHIZUKU
                if (matches("device", "shizuku", "adb", "restore", "permission", "battery", "download", "location", "name")) {
                    item(key = "group_device_shizuku") {
                        Column {
                            M3SettingsGroupHeader("Device & Shizuku")
                            M3SettingsGroupCard {
                                val shizukuActive = shizukuStatus.shellPermissionGranted || shizukuStatus.rootAvailable
                                M3SettingsRow(
                                    icon = Icons.Rounded.Shield,
                                    iconTint = if (shizukuActive) MintSuccess else MaterialTheme.colorScheme.primary,
                                    title = "Shizuku / ADB Engine",
                                    subtitle = "${shizukuStatus.summaryLabel} • Tap to recheck",
                                    trailingText = if (shizukuActive) "Active" else "Recheck",
                                    onClick = onRecheckEngine
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.SystemUpdate,
                                    title = "Silent App Restore",
                                    subtitle = "Install backed-up APKs quietly when Shizuku or ADB is active",
                                    checked = settings.silentAppRestoreEnabled,
                                    onCheckedChange = onUpdateSilentAppRestore,
                                    modifier = Modifier.testTag("settings_silent_restore_switch")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "System Permissions",
                                    subtitle = "Storage, Media, Battery & Contacts setup",
                                    onClick = onOpenPermissionsSetup,
                                    modifier = Modifier.testTag("settings_open_permissions")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.PhoneAndroid,
                                    title = "Device Name",
                                    subtitle = settings.deviceName,
                                    onClick = { activeSheet = ActiveSettingsSheet.DEVICE_NAME }
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.Download,
                                    title = "Download Location",
                                    subtitle = saveLocationPath,
                                    onClick = openAppSystemDetails,
                                    showChevron = false
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.BatteryChargingFull,
                                    iconTint = if (batteryUnrestricted) MintSuccess else MaterialTheme.colorScheme.primary,
                                    title = "Screen-Off Battery Mode",
                                    subtitle = if (batteryUnrestricted) "Unrestricted background sync active" else "Tap to allow unrestricted background backups",
                                    trailingText = if (batteryUnrestricted) "Unrestricted" else "Optimize",
                                    onClick = {
                                        runCatching { context.startActivity(PermissionManager.buildBatteryOptimizationIntent(context)) }
                                    }
                                )
                            }
                        }
                    }
                }

                // 5. STORAGE & PERFORMANCE
                if (matches("storage", "performance", "cache", "network", "speed", "low data", "chunk", "stream", "sha256", "checksum", "clear")) {
                    item(key = "group_storage_performance") {
                        Column {
                            M3SettingsGroupHeader("Storage & Performance")
                            M3SettingsGroupCard {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    StorageBreakdownChart(
                                        breakdown = storageBreakdown,
                                        animationsEnabled = settings.animationsEnabled
                                    )
                                }
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.Storage,
                                    title = "Cache Limit",
                                    subtitle = "Thumbs: ${Formatters.formatBytes(thumbnailCacheBytes)} • Stream: ${Formatters.formatBytes(streamCacheBytes)}",
                                    trailingText = settings.cacheLimitPreset.label,
                                    onClick = { activeSheet = ActiveSettingsSheet.CACHE_LIMIT }
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.CleaningServices,
                                    title = "Cache Cleaner",
                                    subtitle = "${Formatters.formatBytes(cacheBytes)} cached across thumbnails, previews & temp",
                                    trailingText = "Manage",
                                    onClick = {
                                        onRefreshStorage()
                                        activeSheet = ActiveSettingsSheet.CACHE_CLEANER
                                    },
                                    modifier = Modifier.testTag("settings_cache_cleaner_row")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.NetworkCheck,
                                    title = "Network Performance Mode",
                                    subtitle = settings.networkMode.subtitle,
                                    trailingText = if (settings.networkMode == NetworkPerformanceMode.LOW_SPEED_FRIENDLY) "Low-Speed" else "Auto",
                                    onClick = { activeSheet = ActiveSettingsSheet.NETWORK_MODE },
                                    modifier = Modifier.testTag("settings_network_mode_row")
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.DataSaverOn,
                                    title = "Low Data / Tiny Chunks",
                                    subtitle = "Force 2–4 MB chunks and 1 steady stream for slow Wi-Fi or mobile data",
                                    checked = settings.lowDataMode,
                                    onCheckedChange = onUpdateLowDataMode,
                                    modifier = Modifier.testTag("settings_low_data_switch")
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.CloudQueue,
                                    title = "Upload Chunk Split Size",
                                    subtitle = "Manual ceiling when Auto mode allows large chunks",
                                    trailingText = settings.telegramChunkPreset.label.substringBefore(" "),
                                    onClick = { activeSheet = ActiveSettingsSheet.CHUNK_SIZE }
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.Speed,
                                    title = "Parallel Download Streams",
                                    subtitle = "Concurrent connections during restore & video prefetch",
                                    trailingText = "${settings.parallelDownloadStreams}x",
                                    onClick = { activeSheet = ActiveSettingsSheet.PARALLEL_STREAMS }
                                )
                                M3SettingsDivider()
                                M3SettingsSwitchRow(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "Auto-Verify SHA-256 Checksum",
                                    subtitle = "Verify cryptographic integrity on every restored part",
                                    checked = settings.autoVerifySha256,
                                    onCheckedChange = onUpdateAutoVerifySha256
                                )
                            }
                        }
                    }
                }

                // 6. ABOUT TELEVAULT
                if (matches("about", "televault", "version", "update", "aakif", "developer", "instagram", "diagnostic", "reset")) {
                    item(key = "group_about") {
                        Column(modifier = Modifier.navigationBarsPadding()) {
                            M3SettingsGroupHeader("About TeleVault")
                            M3SettingsGroupCard {
                                M3SettingsRow(
                                    icon = Icons.Rounded.Info,
                                    title = "TeleVault v${BuildConfig.VERSION_NAME}",
                                    subtitle = "Encrypted personal cloud powered by Telegram Saved Messages",
                                    onClick = { activeSheet = ActiveSettingsSheet.DIAGNOSTICS },
                                    showChevron = false
                                )
                                M3SettingsDivider()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !isCheckingUpdate, onClick = onCheckForUpdates)
                                        .heightIn(min = 56.dp)
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .testTag("settings_check_updates_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    ) {
                                        if (isCheckingUpdate) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Check for Updates", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = if (isCheckingUpdate) "Checking latest release..." else "Auto-checks on launch & installs in-place",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.Download,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    title = "Install Update APK (In-Place)",
                                    subtitle = "Pick a newer TeleVault APK to update without uninstalling",
                                    onClick = { pickUpdateApkLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                                    showChevron = true,
                                    modifier = Modifier.testTag("settings_install_local_apk_button")
                                )
                                M3SettingsDivider()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = openDeveloperInstagram)
                                        .heightIn(min = 56.dp)
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .testTag("settings_developer_instagram")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(BrandBlue, BrandSky)))
                                    ) {
                                        Icon(Icons.Rounded.Person, contentDescription = "Developer", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Developed by: AAKIF", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                                        Text("@princemdaakif", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Brush.linearGradient(listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF))))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("Instagram", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open Instagram", tint = Color.White, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.BugReport,
                                    title = "Engine & Diagnostics",
                                    subtitle = "SDK ${Build.VERSION.SDK_INT} • ${backupAccessMode.label} • $cloudRunsCount run(s)",
                                    onClick = { activeSheet = ActiveSettingsSheet.DIAGNOSTICS }
                                )
                                M3SettingsDivider()
                                M3SettingsRow(
                                    icon = Icons.Rounded.RestartAlt,
                                    iconTint = MaterialTheme.colorScheme.error,
                                    title = "Reset All Preferences",
                                    subtitle = "Restore default settings (cloud files stay safe)",
                                    onClick = { showResetDialog = true },
                                    modifier = Modifier.testTag("settings_reset_preferences")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
