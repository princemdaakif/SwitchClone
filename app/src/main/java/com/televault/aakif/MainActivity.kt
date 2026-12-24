package com.televault.aakif

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupManifest
import com.televault.aakif.backup.TelegramRemoteBackupSummary
import com.televault.aakif.data.model.ThemeMode
import com.televault.aakif.ui.MainViewModel
import com.televault.aakif.ui.screens.AppLockScreen
import com.televault.aakif.ui.screens.BackupPartsInspectorDialog
import com.televault.aakif.ui.screens.BackupPasswordPromptDialog
import com.televault.aakif.ui.screens.BackupsScreen
import com.televault.aakif.ui.screens.DriveScreen
import com.televault.aakif.ui.screens.HomeScreen
import com.televault.aakif.ui.screens.PermissionsOnboardingScreen
import com.televault.aakif.ui.screens.RestoreReportDialog
import com.televault.aakif.ui.screens.SettingsScreen
import com.televault.aakif.ui.screens.SmartRestorePickerDialog
import com.televault.aakif.ui.screens.SystemSettingsRestoreChecklistDialog
import com.televault.aakif.ui.screens.TelegramConnectDialog
import com.televault.aakif.ui.theme.TeleVaultTheme
import kotlinx.serialization.Serializable

@Serializable object RoutePermissions
@Serializable object RouteHome
@Serializable object RouteBackups
@Serializable object RouteDrive
@Serializable object RouteSettings

private data class TopLevelNavItem<T : Any>(
    val route: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private data class PendingRestoreChecklistRequest(
    val manifest: CloudBackupManifest,
    val password: String,
    val categories: Set<CloudBackupCategory>,
    val specificFiles: Set<String>?
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            TeleVaultTheme(settings = settings) {
                TeleVaultAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun TeleVaultAppRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appUnlocked by viewModel.appUnlocked.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val backupAccessMode by viewModel.backupAccessMode.collectAsStateWithLifecycle()
    val filteredBackupApps by viewModel.filteredBackupApps.collectAsStateWithLifecycle()
    val backupSearchQuery by viewModel.backupSearchQuery.collectAsStateWithLifecycle()
    val includeSystemApps by viewModel.includeSystemAppsInBackup.collectAsStateWithLifecycle()
    val selectedBackupPackages by viewModel.selectedBackupPackages.collectAsStateWithLifecycle()
    val personalBackupSummary by viewModel.personalBackupSummary.collectAsStateWithLifecycle()
    val extrasBackupSummary by viewModel.extrasBackupSummary.collectAsStateWithLifecycle()
    val isScanningBackups by viewModel.isScanningBackups.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val backupBusyMessage by viewModel.backupBusyMessage.collectAsStateWithLifecycle()
    val localBackupStorageBytes by viewModel.localBackupStorageBytes.collectAsStateWithLifecycle()
    val appCacheBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val selectedCloudCategories by viewModel.selectedCloudCategories.collectAsStateWithLifecycle()
    val safFolders by viewModel.safFolders.collectAsStateWithLifecycle()
    val pickedCloudFiles by viewModel.pickedCloudFileUris.collectAsStateWithLifecycle()
    val cloudProgress by viewModel.cloudProgress.collectAsStateWithLifecycle()
    val telegramAuthState by viewModel.telegramAuthUiState.collectAsStateWithLifecycle()
    val remoteBackups by viewModel.remoteBackups.collectAsStateWithLifecycle()
    val isLoadingDrive by viewModel.isLoadingDrive.collectAsStateWithLifecycle()
    val driveSearchQuery by viewModel.driveSearchQuery.collectAsStateWithLifecycle()
    val driveCategoryFilter by viewModel.driveCategoryFilter.collectAsStateWithLifecycle()
    val driveViewMode by viewModel.driveViewMode.collectAsStateWithLifecycle()
    val driveSortOrder by viewModel.driveSortOrder.collectAsStateWithLifecycle()
    val selectedDriveBackupIds by viewModel.selectedDriveBackupIds.collectAsStateWithLifecycle()
    val cloudBackupRuns by viewModel.cloudBackupRuns.collectAsStateWithLifecycle()
    val cloudRestoreRuns by viewModel.cloudRestoreRuns.collectAsStateWithLifecycle()
    val cloudStorageUsedBytes by viewModel.cloudStorageUsedBytes.collectAsStateWithLifecycle()
    val unlockedManifest by viewModel.unlockedManifestForRestore.collectAsStateWithLifecycle()
    val lastRestoreReport by viewModel.lastRestoreReport.collectAsStateWithLifecycle()
    val uiNotice by viewModel.uiNotice.collectAsStateWithLifecycle()

    // Shared root-level dialog states (accessible across Home, Backups, Drive, Settings)
    var showTelegramConnectDialog by remember { mutableStateOf(false) }
    var showBackupPasswordDialog by remember { mutableStateOf(false) }
    var pendingSingleFileUploadUri by remember { mutableStateOf<Uri?>(null) }
    var pendingUnlockRemote by remember { mutableStateOf<Pair<TelegramRemoteBackupSummary, Boolean>?>(null) }
    var cachedDecryptPassword by remember { mutableStateOf("") }
    var inspectedBackup by remember { mutableStateOf<TelegramRemoteBackupSummary?>(null) }
    var showSettingsChecklistOnly by remember { mutableStateOf(false) }
    var pendingRestoreWithChecklist by remember { mutableStateOf<PendingRestoreChecklistRequest?>(null) }

    LaunchedEffect(uiNotice) {
        val msg = uiNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUiNotice()
        }
    }

    val setupCompleted by viewModel.setupCompletedState.collectAsStateWithLifecycle()

    if (setupCompleted == null) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    // Security App Lock Gate
    if (settings.appLockEnabled && settings.hasPinConfigured && !appUnlocked) {
        AppLockScreen(
            biometricPreferred = settings.appLockBiometricPreferred,
            hasPinConfigured = settings.hasPinConfigured,
            onVerifyPin = { pin -> viewModel.verifyAndUnlockWithPin(pin) },
            onBiometricSuccess = { viewModel.unlockViaBiometric() }
        )
        return
    }

    val startDest: Any = if (setupCompleted == true) RouteHome else RoutePermissions

    val topLevelNavItems = remember {
        listOf(
            TopLevelNavItem(
                route = RouteHome,
                label = "Home",
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "bottom_nav_home"
            ),
            TopLevelNavItem(
                route = RouteBackups,
                label = "Backups",
                selectedIcon = Icons.Rounded.Backup,
                unselectedIcon = Icons.Outlined.Backup,
                testTag = "bottom_nav_backups"
            ),
            TopLevelNavItem(
                route = RouteDrive,
                label = "Drive",
                selectedIcon = Icons.Rounded.CloudQueue,
                unselectedIcon = Icons.Outlined.CloudQueue,
                testTag = "bottom_nav_drive"
            ),
            TopLevelNavItem(
                route = RouteSettings,
                label = "Settings",
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "bottom_nav_settings"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelRoute = currentDestination?.hierarchy?.any { dest ->
        dest.hasRoute(RouteHome::class) ||
            dest.hasRoute(RouteBackups::class) ||
            dest.hasRoute(RouteDrive::class) ||
            dest.hasRoute(RouteSettings::class)
    } == true

    val navigateToTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val animDuration = if (settings.animationsEnabled) 220 else 0

    // Root-level dialogs
    if (showTelegramConnectDialog) {
        TelegramConnectDialog(
            initialBackendUrl = settings.telegramBackendUrl,
            authState = telegramAuthState,
            onSendCode = { url, phone, apiId, apiHash ->
                viewModel.sendTelegramLoginCode(url, phone, apiId, apiHash)
            },
            onVerifyOtp = { otp -> viewModel.verifyTelegramLoginOtp(otp) },
            onVerify2fa = { pw2fa -> viewModel.verifyTelegramTwoFactorPassword(pw2fa) },
            onResetFlow = { viewModel.resetTelegramAuthFlow() },
            onDismiss = { showTelegramConnectDialog = false }
        )
    }

    if (showBackupPasswordDialog) {
        val rawUri = pendingSingleFileUploadUri
        BackupPasswordPromptDialog(
            title = if (rawUri != null) "Encrypt & Upload File" else "Encrypt Cloud Backup",
            subtitle = if (rawUri != null) {
                "Your file will be encrypted locally with AES-256-GCM, split into SHA-256 verified parts, and uploaded to Saved Messages."
            } else {
                "Your snapshot will be encrypted locally with AES-256-GCM before uploading to Telegram Saved Messages. Remember this password for restore."
            },
            showScheduleStoreOption = rawUri == null,
            confirmLabel = if (rawUri != null) "Encrypt & Upload" else "Start Backup",
            onConfirm = { password, storeForSchedule ->
                showBackupPasswordDialog = false
                pendingSingleFileUploadUri = null
                viewModel.startCloudBackup(
                    password = password,
                    incrementalOnly = settings.cloudIncrementalEnabled,
                    storeForSchedule = storeForSchedule,
                    rawLargeFileUri = rawUri
                )
            },
            onDismiss = {
                showBackupPasswordDialog = false
                pendingSingleFileUploadUri = null
            }
        )
    }

    val unlockReq = pendingUnlockRemote
    if (unlockReq != null) {
        val (remote, restoreAllImmediately) = unlockReq
        BackupPasswordPromptDialog(
            title = if (restoreAllImmediately) "Decrypt & Restore All" else "Unlock Backup Manifest",
            subtitle = "Enter the encryption password used for ${remote.originalFileName.ifBlank { remote.backupId }}.",
            showScheduleStoreOption = false,
            confirmLabel = if (restoreAllImmediately) "Restore All" else "Unlock",
            onConfirm = { password, _ ->
                pendingUnlockRemote = null
                cachedDecryptPassword = password
                viewModel.unlockRemoteBackupManifest(remote, password, restoreAllImmediately)
            },
            onDismiss = { pendingUnlockRemote = null }
        )
    }

    val inspectItem = inspectedBackup
    if (inspectItem != null) {
        BackupPartsInspectorDialog(
            backupId = inspectItem.backupId,
            originalFileName = inspectItem.originalFileName,
            libraryCategoryId = inspectItem.libraryCategoryId,
            deviceId = inspectItem.deviceId,
            backupDateUtc = inspectItem.backupDateUtc,
            backupMode = inspectItem.backupMode,
            totalBytes = inspectItem.totalEncryptedBytes,
            plainSha256 = inspectItem.plainArchiveSha256,
            parts = inspectItem.parts,
            onOneTapRestore = {
                inspectedBackup = null
                pendingUnlockRemote = inspectItem to true
            },
            onDismiss = { inspectedBackup = null }
        )
    }

    val manifest = unlockedManifest
    if (manifest != null) {
        SmartRestorePickerDialog(
            manifest = manifest,
            onRestore = { selectedCats, specificFiles ->
                val includesSystemSettings = specificFiles == null && (
                    CloudBackupCategory.SYSTEM_SETTINGS in selectedCats ||
                        CloudBackupCategory.DISPLAY_SETTINGS in selectedCats ||
                        CloudBackupCategory.SOUND_SETTINGS in selectedCats
                    )
                if (includesSystemSettings) {
                    viewModel.dismissUnlockedManifest()
                    pendingRestoreWithChecklist = PendingRestoreChecklistRequest(
                        manifest = manifest,
                        password = cachedDecryptPassword,
                        categories = selectedCats,
                        specificFiles = null
                    )
                } else {
                    viewModel.startCloudRestore(manifest, cachedDecryptPassword, selectedCats, specificFiles, null)
                }
            },
            onDismiss = { viewModel.dismissUnlockedManifest() }
        )
    }

    val checklistRestoreReq = pendingRestoreWithChecklist
    if (checklistRestoreReq != null) {
        SystemSettingsRestoreChecklistDialog(
            accessMode = backupAccessMode,
            onConfirm = { selection ->
                pendingRestoreWithChecklist = null
                viewModel.startCloudRestore(
                    manifest = checklistRestoreReq.manifest,
                    password = checklistRestoreReq.password,
                    selectedCategories = checklistRestoreReq.categories,
                    specificEntryPaths = checklistRestoreReq.specificFiles,
                    settingsSelection = selection
                )
            },
            onDismiss = { pendingRestoreWithChecklist = null }
        )
    } else if (showSettingsChecklistOnly) {
        SystemSettingsRestoreChecklistDialog(
            accessMode = backupAccessMode,
            onConfirm = { _ ->
                showSettingsChecklistOnly = false
                navigateToTopLevel(RouteDrive)
                viewModel.postNotice("Pick a System Settings backup in Drive to restore with your checklist.")
            },
            onDismiss = { showSettingsChecklistOnly = false }
        )
    }

    val report = lastRestoreReport
    if (report != null) {
        RestoreReportDialog(
            report = report,
            onInstallApk = { apkPath -> viewModel.installApk(apkPath) },
            onDismiss = { viewModel.clearRestoreReport() }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = isTopLevelRoute,
                enter = slideInVertically(tween(animDuration)) { it } + fadeIn(tween(animDuration)),
                exit = slideOutVertically(tween(animDuration)) { it } + fadeOut(tween(animDuration))
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    topLevelNavItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.hasRoute(item.route::class)
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) navigateToTopLevel(item.route)
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = startDest,
                enterTransition = { fadeIn(tween(if (settings.animationsEnabled) 180 else 0)) },
                exitTransition = { fadeOut(tween(if (settings.animationsEnabled) 150 else 0)) },
                popEnterTransition = { fadeIn(tween(if (settings.animationsEnabled) 180 else 0)) },
                popExitTransition = { fadeOut(tween(if (settings.animationsEnabled) 150 else 0)) }
            ) {
                composable<RoutePermissions> {
                    PermissionsOnboardingScreen(
                        permissions = permissions,
                        onRefreshPermissions = { viewModel.refreshPermissions() },
                        onContinueToHome = {
                            viewModel.markSetupCompleted(true)
                            navController.navigate(RouteHome) {
                                popUpTo<RoutePermissions> { inclusive = true }
                            }
                        }
                    )
                }

                composable<RouteHome> {
                    val missingCore = permissions.count { it.isRequiredForCore && !it.isGranted }
                    val chatLabel = remember(settings.telegramChatLabel, settings.telegramPhoneMasked) {
                        when {
                            settings.telegramChatLabel.isNotBlank() -> settings.telegramChatLabel
                            settings.telegramPhoneMasked.isNotBlank() -> "Saved Messages (${settings.telegramPhoneMasked})"
                            else -> "Saved Messages"
                        }
                    }
                    HomeScreen(
                        deviceName = settings.deviceName,
                        telegramLinked = settings.telegramLinked,
                        telegramChatLabel = chatLabel,
                        shizukuStatus = shizukuStatus,
                        cloudStorageUsedBytes = cloudStorageUsedBytes,
                        lastBackupTimestampMillis = settings.lastBackupTimestampMillis,
                        lastBackupSummary = settings.lastBackupSummary,
                        backupRuns = cloudBackupRuns,
                        restoreRuns = cloudRestoreRuns,
                        cloudProgress = cloudProgress,
                        themeMode = settings.themeMode,
                        missingCorePermissionsCount = missingCore,
                        onBackUpNowClick = {
                            pendingSingleFileUploadUri = null
                            showBackupPasswordDialog = true
                        },
                        onOpenDriveClick = { navigateToTopLevel(RouteDrive) },
                        onOpenBackupsClick = { navigateToTopLevel(RouteBackups) },
                        onConnectTelegramClick = { showTelegramConnectDialog = true },
                        onOpenPermissionsClick = { navController.navigate(RoutePermissions) },
                        onToggleThemeQuick = {
                            val nextMode = when (settings.themeMode) {
                                ThemeMode.LIGHT -> ThemeMode.DARK
                                ThemeMode.DARK -> ThemeMode.AMOLED
                                ThemeMode.AMOLED -> ThemeMode.SYSTEM
                                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                            }
                            viewModel.updateThemeMode(nextMode)
                        },
                        onTogglePauseCloud = { viewModel.togglePauseCloudTransfer() },
                        onCancelCloud = { viewModel.cancelCloudTransfer() }
                    )
                }

                composable<RouteBackups> {
                    BackupsScreen(
                        settings = settings,
                        shizukuStatus = shizukuStatus,
                        apps = filteredBackupApps,
                        searchQuery = backupSearchQuery,
                        includeSystemApps = includeSystemApps,
                        selectedPackages = selectedBackupPackages,
                        personalSummary = personalBackupSummary,
                        extrasSummary = extrasBackupSummary,
                        localStorageBytes = localBackupStorageBytes,
                        isScanning = isScanningBackups,
                        isBusy = isBackupBusy,
                        busyMessage = backupBusyMessage,
                        selectedCloudCategories = selectedCloudCategories,
                        safFolders = safFolders,
                        pickedFilesCount = pickedCloudFiles.size,
                        cloudProgress = cloudProgress,
                        onRefresh = { viewModel.refreshBackupCenter() },
                        onRecheckEngine = { viewModel.recheckEngineStatus() },
                        onSearchChange = { viewModel.updateBackupSearchQuery(it) },
                        onToggleSystemApps = { viewModel.toggleSystemAppsInBackup() },
                        onToggleSelectApp = { viewModel.toggleAppSelectedForBackup(it) },
                        onClearAppSelection = { viewModel.clearBackupAppSelection() },
                        onBackupSingleApp = { app, includeData -> viewModel.backupSingleApp(app, includeData) },
                        onBackupSelectedApps = { includeData -> viewModel.backupSelectedApps(includeData) },
                        onRestoreSingleApp = { pkg -> viewModel.restoreSingleApp(pkg) },
                        onDeleteAppBackup = { pkg -> viewModel.deleteAppBackup(pkg) },
                        onBackupPersonal = { kind -> viewModel.backupPersonal(kind) },
                        onRestorePersonal = { kind -> viewModel.restorePersonal(kind) },
                        onBackupAllPersonal = { viewModel.backupAllPersonal() },
                        onBackupWallpaper = { viewModel.backupWallpaper() },
                        onRestoreWallpaper = { viewModel.restoreWallpaper() },
                        onBackupWifi = { viewModel.backupWifiConfigs() },
                        onToggleCloudCategory = { viewModel.toggleCloudCategory(it) },
                        onSelectAllCloudCategories = { viewModel.selectAllCloudCategories() },
                        onSelectEssentialCloudCategories = { viewModel.selectEssentialCloudPreset() },
                        onAddSafFolder = { viewModel.addSafFolder(it) },
                        onRemoveSafFolder = { viewModel.removeSafFolder(it) },
                        onSetPickedCloudFiles = { viewModel.setPickedCloudFiles(it) },
                        onUpdateChunkPreset = { viewModel.updateTelegramChunkPreset(it) },
                        onUpdateWifiOnly = { viewModel.updateCloudWifiOnly(it) },
                        onUpdateIncremental = { viewModel.updateCloudIncremental(it) },
                        onConnectTelegramClick = { showTelegramConnectDialog = true },
                        onRequestCloudBackupClick = {
                            pendingSingleFileUploadUri = null
                            showBackupPasswordDialog = true
                        },
                        onOpenSettingsRestoreChecklist = { showSettingsChecklistOnly = true },
                        onTogglePauseCloud = { viewModel.togglePauseCloudTransfer() },
                        onCancelCloud = { viewModel.cancelCloudTransfer() }
                    )
                }

                composable<RouteDrive> {
                    DriveScreen(
                        telegramLinked = settings.telegramLinked,
                        remoteBackups = remoteBackups,
                        isLoadingDrive = isLoadingDrive,
                        searchQuery = driveSearchQuery,
                        categoryFilter = driveCategoryFilter,
                        viewMode = driveViewMode,
                        sortOrder = driveSortOrder,
                        selectedBackupIds = selectedDriveBackupIds,
                        cloudProgress = cloudProgress,
                        onSearchChange = { viewModel.updateDriveSearchQuery(it) },
                        onSelectCategory = { viewModel.selectDriveCategoryFilter(it) },
                        onToggleViewMode = { viewModel.toggleDriveViewMode() },
                        onSelectSortOrder = { viewModel.updateDriveSortOrder(it) },
                        onToggleSelectBackup = { viewModel.toggleDriveBackupSelected(it) },
                        onClearSelection = { viewModel.clearDriveSelection() },
                        onDeleteSelected = { viewModel.deleteSelectedDriveBackups() },
                        onRefresh = { viewModel.refreshRemoteBackups() },
                        onConnectTelegramClick = { showTelegramConnectDialog = true },
                        onRestoreAllClick = { remote -> pendingUnlockRemote = remote to true },
                        onSelectiveRestoreClick = { remote -> pendingUnlockRemote = remote to false },
                        onInspectPartsClick = { remote -> inspectedBackup = remote },
                        onDeleteSingleClick = { remote -> viewModel.deleteCloudBackup(remote) },
                        onUploadSingleFile = { uri ->
                            pendingSingleFileUploadUri = uri
                            showBackupPasswordDialog = true
                        },
                        onAddSafFolder = { uri -> viewModel.addSafFolder(uri) },
                        onTogglePauseCloud = { viewModel.togglePauseCloudTransfer() },
                        onCancelCloud = { viewModel.cancelCloudTransfer() }
                    )
                }

                composable<RouteSettings> {
                    SettingsScreen(
                        settings = settings,
                        saveLocationPath = viewModel.getSaveLocationDisplay(),
                        shizukuStatus = shizukuStatus,
                        localBackupBytes = localBackupStorageBytes,
                        cacheBytes = appCacheBytes,
                        cloudRunsCount = cloudBackupRuns.size,
                        onBack = null,
                        onRefreshStorage = { viewModel.refreshStorageMetrics() },
                        onRecheckEngine = { viewModel.recheckEngineStatus() },
                        onUpdateDeviceName = { viewModel.updateDeviceName(it) },
                        onUpdateThemeMode = { viewModel.updateThemeMode(it) },
                        onUpdateAccentPreset = { viewModel.updateAccentPreset(it) },
                        onUpdateCustomAccentArgb = { viewModel.updateCustomAccentArgb(it) },
                        onUpdateDynamicColor = { viewModel.updateDynamicColor(it) },
                        onUpdateFontScale = { viewModel.updateFontScale(it) },
                        onUpdateCompactUi = { viewModel.updateCompactUi(it) },
                        onUpdateAnimationsEnabled = { viewModel.updateAnimationsEnabled(it) },
                        onUpdateAppLanguage = { viewModel.updateAppLanguage(it) },
                        onUpdateNotificationsEnabled = { viewModel.updateNotificationsEnabled(it) },
                        onUpdateSoundHapticsEnabled = { viewModel.updateSoundHapticsEnabled(it) },
                        onClearCache = { viewModel.clearAppCache() },
                        onOpenBackupCenter = { navigateToTopLevel(RouteBackups) },
                        onConnectTelegram = { showTelegramConnectDialog = true },
                        onSignOutTelegram = { viewModel.unlinkTelegramAccount() },
                        onUpdateCloudSchedule = { viewModel.updateCloudSchedule(it) },
                        onUpdateChunkPreset = { viewModel.updateTelegramChunkPreset(it) },
                        onUpdateCloudWifiOnly = { viewModel.updateCloudWifiOnly(it) },
                        onUpdateCloudIncremental = { viewModel.updateCloudIncremental(it) },
                        onUpdateBackupNotifications = { viewModel.updateBackupNotifications(it) },
                        onToggleAppLock = { viewModel.setAppLockEnabled(it) },
                        onSaveAppLockPin = { viewModel.setAppLockPin(it) },
                        onUpdateBiometricPreferred = { viewModel.setAppLockBiometricPreferred(it) },
                        onUpdateHideSensitivePreviews = { viewModel.updateHideSensitivePreviews(it) },
                        onUpdateAutoVerifySha256 = { viewModel.updateAutoVerifySha256(it) },
                        onOpenPermissionsSetup = { navController.navigate(RoutePermissions) },
                        onResetPreferences = { viewModel.resetPreferencesToDefaults() }
                    )
                }
            }
        }
    }
}
