package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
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
import androidx.compose.runtime.remember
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
import com.example.data.model.FileCategoryTab
import com.example.data.model.ThemeMode
import com.example.ui.MainViewModel
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveTransferQueueScreen
import com.example.ui.screens.PermissionsOnboardingScreen
import com.example.ui.screens.PhoneCloneScreen
import com.example.ui.screens.RadarConnectScreen
import com.example.ui.screens.ReceiveScreen
import com.example.ui.screens.SendPickerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SwitchCloneTheme
import kotlinx.serialization.Serializable

@Serializable object RoutePermissions
@Serializable object RouteHome
@Serializable object RoutePhoneClone
@Serializable object RouteBackup
@Serializable object RouteHistory
@Serializable object RouteSettings
@Serializable object RouteSendPicker
@Serializable object RouteRadarConnect
@Serializable object RouteReceive
@Serializable object RouteLiveQueue

private data class TopLevelNavItem<T : Any>(
    val route: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            SwitchCloneTheme(settings = settings) {
                SwitchCloneAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun SwitchCloneAppRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appUnlocked by viewModel.appUnlocked.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val activeFileTab by viewModel.activeFileTab.collectAsStateWithLifecycle()
    val fileSearchQuery by viewModel.fileSearchQuery.collectAsStateWithLifecycle()
    val isLoadingFiles by viewModel.isLoadingFiles.collectAsStateWithLifecycle()
    val filteredFiles by viewModel.filteredFiles.collectAsStateWithLifecycle()
    val selectedFiles by viewModel.selectedFiles.collectAsStateWithLifecycle()
    val isFolderBrowseMode by viewModel.isFolderBrowseMode.collectAsStateWithLifecycle()
    val currentFolder by viewModel.currentFolder.collectAsStateWithLifecycle()
    val discoveredPeers by viewModel.discoveredPeers.collectAsStateWithLifecycle()
    val wifiStatus by viewModel.wifiStatus.collectAsStateWithLifecycle()
    val pairingPayload by viewModel.pairingPayload.collectAsStateWithLifecycle()
    val transferQueue by viewModel.transferQueue.collectAsStateWithLifecycle()
    val sessionStats by viewModel.sessionStats.collectAsStateWithLifecycle()
    val cloneStep by viewModel.cloneStep.collectAsStateWithLifecycle()
    val cloneRole by viewModel.cloneRole.collectAsStateWithLifecycle()
    val cloneCategories by viewModel.cloneCategories.collectAsStateWithLifecycle()
    val isScanningCloneData by viewModel.isScanningCloneData.collectAsStateWithLifecycle()
    val history by viewModel.transferHistory.collectAsStateWithLifecycle()
    val backupAccessMode by viewModel.backupAccessMode.collectAsStateWithLifecycle()
    val filteredBackupApps by viewModel.filteredBackupApps.collectAsStateWithLifecycle()
    val backupSearchQuery by viewModel.backupSearchQuery.collectAsStateWithLifecycle()
    val includeSystemApps by viewModel.includeSystemAppsInBackup.collectAsStateWithLifecycle()
    val selectedBackupPackages by viewModel.selectedBackupPackages.collectAsStateWithLifecycle()
    val personalBackupSummary by viewModel.personalBackupSummary.collectAsStateWithLifecycle()
    val extrasBackupSummary by viewModel.extrasBackupSummary.collectAsStateWithLifecycle()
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
    val cloudBackupRuns by viewModel.cloudBackupRuns.collectAsStateWithLifecycle()
    val cloudRestoreRuns by viewModel.cloudRestoreRuns.collectAsStateWithLifecycle()
    val unlockedManifest by viewModel.unlockedManifestForRestore.collectAsStateWithLifecycle()
    val lastRestoreReport by viewModel.lastRestoreReport.collectAsStateWithLifecycle()
    val uiNotice by viewModel.uiNotice.collectAsStateWithLifecycle()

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
                route = RoutePhoneClone,
                label = "Phone Clone",
                selectedIcon = Icons.Rounded.PhoneAndroid,
                unselectedIcon = Icons.Outlined.PhoneAndroid,
                testTag = "bottom_nav_clone"
            ),
            TopLevelNavItem(
                route = RouteHistory,
                label = "History",
                selectedIcon = Icons.Rounded.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "bottom_nav_history"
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
            dest.hasRoute(RoutePhoneClone::class) ||
            dest.hasRoute(RouteHistory::class) ||
            dest.hasRoute(RouteSettings::class)
    } == true

    val animDuration = if (settings.animationsEnabled) 240 else 0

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
                                if (!selected) {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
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
                enterTransition = {
                    if (settings.animationsEnabled) {
                        fadeIn(tween(180))
                    } else {
                        fadeIn(tween(0))
                    }
                },
                exitTransition = {
                    if (settings.animationsEnabled) {
                        fadeOut(tween(150))
                    } else {
                        fadeOut(tween(0))
                    }
                },
                popEnterTransition = {
                    if (settings.animationsEnabled) {
                        fadeIn(tween(180))
                    } else {
                        fadeIn(tween(0))
                    }
                },
                popExitTransition = {
                    if (settings.animationsEnabled) {
                        fadeOut(tween(150))
                    } else {
                        fadeOut(tween(0))
                    }
                }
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
                        backupAccessMode = backupAccessMode,
                        telegramLinked = settings.telegramLinked,
                        telegramChatLabel = chatLabel,
                        themeMode = settings.themeMode,
                        missingCorePermissionsCount = missingCore,
                        onSendClick = { tab ->
                            viewModel.selectFileTab(tab ?: FileCategoryTab.APPS)
                            navController.navigate(RouteSendPicker)
                        },
                        onReceiveClick = {
                            viewModel.startReceiverSession(isPhoneClone = false)
                            navController.navigate(RouteReceive)
                        },
                        onPhoneCloneClick = {
                            navController.navigate(RoutePhoneClone) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onBackupClick = {
                            navController.navigate(RouteBackup)
                        },
                        onToggleThemeQuick = {
                            val nextMode = when (settings.themeMode) {
                                ThemeMode.LIGHT -> ThemeMode.DARK
                                ThemeMode.DARK -> ThemeMode.AMOLED
                                ThemeMode.AMOLED -> ThemeMode.SYSTEM
                                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                            }
                            viewModel.updateThemeMode(nextMode)
                        },
                        onOpenPermissionsClick = {
                            navController.navigate(RoutePermissions)
                        },
                        onQrQuickScanned = { payload ->
                            viewModel.setPrePairedTarget(payload)
                            viewModel.selectFileTab(FileCategoryTab.APPS)
                            navController.navigate(RouteSendPicker)
                        }
                    )
                }

                composable<RouteBackup> {
                    BackupScreen(
                        settings = settings,
                        accessMode = backupAccessMode,
                        apps = filteredBackupApps,
                        searchQuery = backupSearchQuery,
                        includeSystemApps = includeSystemApps,
                        selectedPackages = selectedBackupPackages,
                        personalSummary = personalBackupSummary,
                        extrasSummary = extrasBackupSummary,
                        backupDirectoryPath = viewModel.getBackupDirectoryDisplay(),
                        localStorageBytes = localBackupStorageBytes,
                        isBusy = isBackupBusy,
                        busyMessage = backupBusyMessage,
                        selectedCloudCategories = selectedCloudCategories,
                        safFolders = safFolders,
                        pickedFilesCount = pickedCloudFiles.size,
                        cloudProgress = cloudProgress,
                        telegramAuthState = telegramAuthState,
                        remoteBackups = remoteBackups,
                        cloudBackupRuns = cloudBackupRuns,
                        cloudRestoreRuns = cloudRestoreRuns,
                        unlockedManifest = unlockedManifest,
                        lastRestoreReport = lastRestoreReport,
                        onBack = { navController.popBackStack() },
                        onRefresh = { viewModel.refreshBackupCenter() },
                        onRecheckRoot = { viewModel.recheckRootAccess() },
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
                        onSendBackupsToPhone = {
                            viewModel.prepareBackupFilesForTransfer { ready ->
                                if (ready) {
                                    navController.navigate(RouteRadarConnect)
                                }
                            }
                        },
                        onSendTelegramCode = { url, phone, apiId, apiHash ->
                            viewModel.sendTelegramLoginCode(url, phone, apiId, apiHash)
                        },
                        onVerifyTelegramOtp = { otp -> viewModel.verifyTelegramLoginOtp(otp) },
                        onVerifyTelegram2fa = { pw2fa -> viewModel.verifyTelegramTwoFactorPassword(pw2fa) },
                        onResetTelegramAuth = { viewModel.resetTelegramAuthFlow() },
                        onUnlinkTelegram = { viewModel.unlinkTelegramAccount() },
                        onToggleCloudCategory = { viewModel.toggleCloudCategory(it) },
                        onSelectAllCloudCategories = { viewModel.selectAllCloudCategories() },
                        onSelectEssentialCloudCategories = { viewModel.selectEssentialCloudPreset() },
                        onAddSafFolder = { viewModel.addSafFolder(it) },
                        onRemoveSafFolder = { viewModel.removeSafFolder(it) },
                        onSetPickedCloudFiles = { viewModel.setPickedCloudFiles(it) },
                        onStartCloudBackup = { pwd, inc, store, rawUri ->
                            viewModel.startCloudBackup(pwd, inc, store, rawUri)
                        },
                        onTogglePauseCloud = { viewModel.togglePauseCloudTransfer() },
                        onCancelCloud = { viewModel.cancelCloudTransfer() },
                        onRefreshRemoteBackups = { viewModel.refreshRemoteBackups() },
                        onUnlockRemoteBackup = { summary, pwd, restoreAllNow ->
                            viewModel.unlockRemoteBackupManifest(summary, pwd, restoreAllNow)
                        },
                        onDismissUnlockedManifest = { viewModel.dismissUnlockedManifest() },
                        onStartCloudRestore = { manifest, pwd, cats, pkgs ->
                            viewModel.startCloudRestore(manifest, pwd, cats, pkgs)
                        },
                        onClearRestoreReport = { viewModel.clearRestoreReport() },
                        onInstallApk = { viewModel.installApk(it) },
                        onDeleteCloudBackup = { viewModel.deleteCloudBackup(it) },
                        onUpdateSchedule = { viewModel.updateCloudSchedule(it) },
                        onUpdateChunkPreset = { viewModel.updateTelegramChunkPreset(it) },
                        onUpdateWifiOnly = { viewModel.updateCloudWifiOnly(it) },
                        onUpdateIncremental = { viewModel.updateCloudIncremental(it) }
                    )
                }

                composable<RouteSendPicker> {
                    SendPickerScreen(
                        activeTab = activeFileTab,
                        searchQuery = fileSearchQuery,
                        isLoading = isLoadingFiles,
                        files = filteredFiles,
                        selectedFiles = selectedFiles,
                        isFolderBrowseMode = isFolderBrowseMode,
                        currentFolder = currentFolder,
                        onBack = {
                            viewModel.setPrePairedTarget(null)
                            navController.popBackStack()
                        },
                        onSelectTab = { viewModel.selectFileTab(it) },
                        onSearchChange = { viewModel.updateFileSearchQuery(it) },
                        onToggleFolderBrowse = { viewModel.toggleFolderBrowseMode(it) },
                        onNavigateFolderUp = { viewModel.navigateUpDirectory() },
                        onItemClick = { viewModel.toggleFileSelected(it) },
                        onClearSelection = { viewModel.clearFileSelection() },
                        onProceedToConnect = {
                            if (viewModel.sendToPrePairedIfReady()) {
                                navController.navigate(RouteLiveQueue)
                            } else {
                                navController.navigate(RouteRadarConnect)
                            }
                        }
                    )
                }

                composable<RouteRadarConnect> {
                    RadarConnectScreen(
                        selectedCount = selectedFiles.size,
                        wifiStatus = wifiStatus,
                        peers = discoveredPeers,
                        onBack = { navController.popBackStack() },
                        onRefreshRadar = { viewModel.startRadarDiscovery() },
                        onSelectPeer = { peer ->
                            viewModel.connectAndSendSelectedFiles(peer)
                            navController.navigate(RouteLiveQueue)
                        },
                        onQrPayloadScanned = { payload ->
                            viewModel.connectWithQrPayloadForFileSend(payload)
                            navController.navigate(RouteLiveQueue)
                        }
                    )
                }

                composable<RouteReceive> {
                    ReceiveScreen(
                        pairingPayload = pairingPayload,
                        wifiStatus = wifiStatus,
                        sessionStats = sessionStats,
                        queue = transferQueue,
                        onBack = {
                            viewModel.stopReceiverSession()
                            navController.popBackStack()
                        },
                        onInstallApk = { path -> viewModel.installApk(path) },
                        onTogglePause = { viewModel.togglePauseTransfer() },
                        onCancel = { viewModel.cancelTransfer() }
                    )
                }

                composable<RouteLiveQueue> {
                    LiveTransferQueueScreen(
                        stats = sessionStats,
                        queue = transferQueue,
                        onBack = { navController.popBackStack() },
                        onTogglePause = { viewModel.togglePauseTransfer() },
                        onCancel = { viewModel.cancelTransfer() },
                        onInstallApk = { path -> viewModel.installApk(path) }
                    )
                }

                composable<RoutePhoneClone> {
                    PhoneCloneScreen(
                        step = cloneStep,
                        role = cloneRole,
                        pairingPayload = pairingPayload,
                        wifiStatus = wifiStatus,
                        discoveredPeers = discoveredPeers,
                        categories = cloneCategories,
                        isScanningData = isScanningCloneData,
                        shizukuModeEnabled = settings.shizukuModeEnabled,
                        sessionStats = sessionStats,
                        queue = transferQueue,
                        onBackToHome = {
                            navController.navigate(RouteHome) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onSelectRole = { viewModel.selectCloneRole(it) },
                        onStepBack = { viewModel.goBackCloneWizardStep() },
                        onResetWizard = { viewModel.resetPhoneCloneWizard() },
                        onRefreshRadar = { viewModel.startRadarDiscovery() },
                        onPairPeer = { viewModel.pairOldPhoneWithPeer(it) },
                        onPairQr = { viewModel.pairOldPhoneWithQr(it) },
                        onToggleCategory = { viewModel.toggleCloneCategory(it) },
                        onToggleShizuku = { viewModel.updateShizukuMode(it) },
                        onStartCloning = { viewModel.startPhoneCloneMigration() },
                        onTogglePause = { viewModel.togglePauseTransfer() },
                        onCancelTransfer = { viewModel.cancelTransfer() },
                        onInstallApk = { path -> viewModel.installApk(path) }
                    )
                }

                composable<RouteHistory> {
                    HistoryScreen(
                        history = history,
                        onBack = {
                            navController.navigate(RouteHome) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onDeleteItem = { viewModel.deleteHistoryItem(it) },
                        onClearAll = { viewModel.clearHistory() },
                        onInstallApk = { viewModel.installApk(it) }
                    )
                }

                composable<RouteSettings> {
                    SettingsScreen(
                        settings = settings,
                        saveLocationPath = viewModel.getSaveLocationDisplay(),
                        backupAccessMode = backupAccessMode,
                        localBackupBytes = localBackupStorageBytes,
                        cacheBytes = appCacheBytes,
                        cloudRunsCount = cloudBackupRuns.size,
                        onBack = null,
                        onRefreshStorage = { viewModel.refreshStorageMetrics() },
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
                        onOpenBackupCenter = { navController.navigate(RouteBackup) },
                        onUpdateCloudSchedule = { viewModel.updateCloudSchedule(it) },
                        onUpdateCloudWifiOnly = { viewModel.updateCloudWifiOnly(it) },
                        onUpdateCloudIncremental = { viewModel.updateCloudIncremental(it) },
                        onUpdateBackupNotifications = { viewModel.updateBackupNotifications(it) },
                        onToggleAppLock = { viewModel.setAppLockEnabled(it) },
                        onSaveAppLockPin = { viewModel.setAppLockPin(it) },
                        onUpdateBiometricPreferred = { viewModel.setAppLockBiometricPreferred(it) },
                        onUpdateHideSensitivePreviews = { viewModel.updateHideSensitivePreviews(it) },
                        onUpdateParallelThreads = { viewModel.updateParallelThreads(it) },
                        onUpdateAutoVerifySha256 = { viewModel.updateAutoVerifySha256(it) },
                        onOpenPermissionsSetup = { navController.navigate(RoutePermissions) },
                        onClearHistory = { viewModel.clearHistory() },
                        onResetPreferences = { viewModel.resetPreferencesToDefaults() }
                    )
                }
            }
        }
    }
}
