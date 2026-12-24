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
import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.ui.screens.ActiveMediaViewer
import com.televault.aakif.ui.screens.AppLockScreen
import com.televault.aakif.ui.screens.AudioMiniPlayerBar
import com.televault.aakif.ui.screens.BackupPartsInspectorDialog
import com.televault.aakif.ui.screens.BackupPasswordPromptDialog
import com.televault.aakif.ui.screens.BackupsScreen
import com.televault.aakif.ui.screens.FilesManagerScreen
import com.televault.aakif.ui.screens.HomeScreen
import com.televault.aakif.ui.screens.PdfViewerDialog
import com.televault.aakif.ui.screens.PermissionsOnboardingScreen
import com.televault.aakif.ui.screens.PhotoViewerDialog
import com.televault.aakif.ui.screens.PhotosGalleryScreen
import com.televault.aakif.ui.screens.PreparingViewerDialog
import com.televault.aakif.ui.screens.RestoreReportDialog
import com.televault.aakif.ui.screens.SettingsScreen
import com.televault.aakif.ui.screens.SmartRestorePickerDialog
import com.televault.aakif.ui.screens.SystemSettingsRestoreChecklistDialog
import com.televault.aakif.ui.screens.TelegramConnectDialog
import com.televault.aakif.ui.screens.TextCodeViewerDialog
import com.televault.aakif.ui.screens.VideoViewerDialog
import com.televault.aakif.ui.theme.TeleVaultTheme
import kotlinx.serialization.Serializable
import java.io.File

@Serializable object RoutePermissions
@Serializable object RouteHome
@Serializable object RoutePhotos
@Serializable object RouteFiles
@Serializable object RouteBackups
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
    val cloudVaultEntries by viewModel.cloudVaultEntries.collectAsStateWithLifecycle()
    val cloudVirtualFolders by viewModel.cloudVirtualFolders.collectAsStateWithLifecycle()
    val galleryMediaItems by viewModel.galleryMediaItems.collectAsStateWithLifecycle()
    val isSyncingGallery by viewModel.isSyncingGallery.collectAsStateWithLifecycle()
    val photoAlbumFilter by viewModel.photoAlbumFilter.collectAsStateWithLifecycle()
    val activeMediaViewer by viewModel.activeMediaViewer.collectAsStateWithLifecycle()
    val audioPlayerState by viewModel.audioPlayerState.collectAsStateWithLifecycle()
    val thumbnailCacheBytes by viewModel.thumbnailCacheBytes.collectAsStateWithLifecycle()
    val streamCacheBytes by viewModel.streamCacheBytes.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Shared root-level dialog states
    var showTelegramConnectDialog by remember { mutableStateOf(false) }
    var showBackupPasswordDialog by remember { mutableStateOf(false) }
    var pendingSingleFileUploadUri by remember { mutableStateOf<Uri?>(null) }
    var pendingUnlockRemote by remember { mutableStateOf<Pair<TelegramRemoteBackupSummary, Boolean>?>(null) }
    var pendingVaultPasswordAction by remember { mutableStateOf<Pair<CloudVaultEntryEntity, Boolean>?>(null) } // entry to downloadInsteadOfOpen
    var cachedDecryptPassword by remember { mutableStateOf("") }
    var inspectedBackup by remember { mutableStateOf<TelegramRemoteBackupSummary?>(null) }
    var showSettingsChecklistOnly by remember { mutableStateOf(false) }
    var pendingRestoreWithChecklist by remember { mutableStateOf<PendingRestoreChecklistRequest?>(null) }
    var pendingFreeUpItems by remember { mutableStateOf<List<GalleryMediaEntity>>(emptyList()) }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingFreeUpItems.isNotEmpty()) {
            viewModel.markItemsCloudOnlyAfterDelete(pendingFreeUpItems)
        }
        pendingFreeUpItems = emptyList()
    }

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
                route = RoutePhotos,
                label = "Photos",
                selectedIcon = Icons.Rounded.PhotoLibrary,
                unselectedIcon = Icons.Outlined.PhotoLibrary,
                testTag = "bottom_nav_photos"
            ),
            TopLevelNavItem(
                route = RouteFiles,
                label = "Files",
                selectedIcon = Icons.Rounded.Folder,
                unselectedIcon = Icons.Outlined.Folder,
                testTag = "bottom_nav_files"
            ),
            TopLevelNavItem(
                route = RouteBackups,
                label = "Backups",
                selectedIcon = Icons.Rounded.Backup,
                unselectedIcon = Icons.Outlined.Backup,
                testTag = "bottom_nav_backups"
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
            dest.hasRoute(RoutePhotos::class) ||
            dest.hasRoute(RouteFiles::class) ||
            dest.hasRoute(RouteBackups::class) ||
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
                navigateToTopLevel(RouteFiles)
                viewModel.postNotice("Pick a System Settings backup in Files to restore with your checklist.")
            },
            onDismiss = { showSettingsChecklistOnly = false }
        )
    }

    val vaultPwAction = pendingVaultPasswordAction
    if (vaultPwAction != null) {
        val (entry, downloadOnly) = vaultPwAction
        BackupPasswordPromptDialog(
            title = if (downloadOnly) "Download & Auto-Merge" else "Unlock & Stream File",
            subtitle = "Enter the AES-256-GCM password for ${entry.originalFileName}.",
            showScheduleStoreOption = false,
            confirmLabel = if (downloadOnly) "Download" else "Open",
            onConfirm = { password, _ ->
                pendingVaultPasswordAction = null
                cachedDecryptPassword = password
                if (downloadOnly) {
                    viewModel.downloadCloudVaultEntryToDownloads(entry, password)
                } else {
                    viewModel.openCloudVaultEntryWithPassword(entry, password)
                }
            },
            onDismiss = { pendingVaultPasswordAction = null }
        )
    }

    // Active built-in media & document viewers
    when (val viewer = activeMediaViewer) {
        is ActiveMediaViewer.Video -> {
            VideoViewerDialog(
                title = viewer.title,
                uri = viewer.uri,
                isTeleVaultStream = viewer.isTeleVaultStream,
                streamBackupId = viewer.streamBackupId,
                onDismiss = { viewModel.dismissMediaViewer() }
            )
        }
        is ActiveMediaViewer.PhotoGallery -> {
            PhotoViewerDialog(
                items = viewer.items,
                initialIndex = viewer.initialIndex,
                onToggleFavorite = { item ->
                    viewModel.toggleGalleryFavorite(item.key, item.isFavorite)
                },
                onDownloadCloudItem = { item ->
                    val entry = cloudVaultEntries.firstOrNull { it.backupId == item.cloudBackupId }
                    if (entry != null) {
                        val pw = viewModel.getSessionDecryptPassword()
                        if (pw.isNotBlank()) viewModel.downloadCloudVaultEntryToDownloads(entry, pw)
                        else pendingVaultPasswordAction = entry to true
                    }
                },
                onDismiss = { viewModel.dismissMediaViewer() }
            )
        }
        is ActiveMediaViewer.Pdf -> {
            PdfViewerDialog(
                title = viewer.title,
                file = viewer.file,
                onDismiss = { viewModel.dismissMediaViewer() }
            )
        }
        is ActiveMediaViewer.TextCode -> {
            TextCodeViewerDialog(
                title = viewer.title,
                file = viewer.file,
                onDismiss = { viewModel.dismissMediaViewer() }
            )
        }
        is ActiveMediaViewer.Preparing -> {
            PreparingViewerDialog(
                title = viewer.title,
                statusText = viewer.statusText,
                completed = viewer.completed,
                total = viewer.total,
                onDismiss = { viewModel.dismissMediaViewer() }
            )
        }
        null -> Unit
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
            Column {
                val activeAudio = audioPlayerState
                if (activeAudio != null && isTopLevelRoute) {
                    AudioMiniPlayerBar(
                        audio = activeAudio,
                        onClose = { viewModel.closeAudioPlayer() }
                    )
                }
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
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                        photoBackupSchedule = settings.photoBackupSchedule,
                        onBackUpNowClick = {
                            pendingSingleFileUploadUri = null
                            showBackupPasswordDialog = true
                        },
                        onOpenDriveClick = { navigateToTopLevel(RouteFiles) },
                        onOpenPhotosClick = { navigateToTopLevel(RoutePhotos) },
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

                composable<RoutePhotos> {
                    PhotosGalleryScreen(
                        settings = settings,
                        mediaItems = galleryMediaItems,
                        isSyncing = isSyncingGallery,
                        albumFilter = photoAlbumFilter,
                        onSelectAlbum = { viewModel.updatePhotoAlbumFilter(it) },
                        onRefreshGallery = { viewModel.refreshGalleryAndVaultIndex() },
                        onOpenMedia = { item, list ->
                            viewModel.openGalleryMediaItem(item, list) { entry ->
                                pendingVaultPasswordAction = entry to false
                            }
                        },
                        onTriggerBackupNow = { viewModel.triggerPhotoBackupNow() },
                        onUpdatePhotoSchedule = { viewModel.updatePhotoBackupSchedule(it) },
                        onUpdatePhotoWifiOnly = { viewModel.updatePhotoBackupWifiOnly(it) },
                        onUpdatePhotoChargingOnly = { viewModel.updatePhotoBackupChargingOnly(it) },
                        onUpdatePhotoBatteryNotLow = { viewModel.updatePhotoBackupBatteryNotLow(it) },
                        onUpdatePhotoFolders = { viewModel.updatePhotoBackupFolders(it) },
                        onRequestFreeUpSpace = { items ->
                            if (items.isEmpty()) return@PhotosGalleryScreen
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val uris = items.mapNotNull { runCatching { Uri.parse(it.localUri) }.getOrNull() }
                                if (uris.isNotEmpty()) {
                                    pendingFreeUpItems = items
                                    val pi = MediaStore.createDeleteRequest(context.contentResolver, uris)
                                    deleteRequestLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                                }
                            } else {
                                items.forEach { it.localUri.takeIf { u -> u.isNotBlank() }?.let { u ->
                                    runCatching { context.contentResolver.delete(Uri.parse(u), null, null) }
                                } }
                                viewModel.markItemsCloudOnlyAfterDelete(items)
                            }
                        }
                    )
                }

                composable<RouteFiles> {
                    FilesManagerScreen(
                        telegramLinked = settings.telegramLinked,
                        cloudEntries = cloudVaultEntries,
                        virtualFolders = cloudVirtualFolders,
                        isLoadingCloud = isLoadingDrive,
                        onRefreshCloud = { viewModel.refreshRemoteBackups() },
                        onConnectTelegramClick = { showTelegramConnectDialog = true },
                        onOpenCloudEntry = { entry ->
                            val pw = viewModel.getSessionDecryptPassword()
                            if (pw.isNotBlank()) viewModel.openCloudVaultEntryWithPassword(entry, pw)
                            else pendingVaultPasswordAction = entry to false
                        },
                        onDownloadCloudEntry = { entry ->
                            val pw = viewModel.getSessionDecryptPassword()
                            if (pw.isNotBlank()) viewModel.downloadCloudVaultEntryToDownloads(entry, pw)
                            else pendingVaultPasswordAction = entry to true
                        },
                        onRenameCloudEntry = { entry, newName -> viewModel.renameCloudVaultEntry(entry, newName) },
                        onMoveCloudEntry = { entry, folder -> viewModel.moveCloudVaultEntry(entry, folder) },
                        onToggleCloudFavorite = { entry -> viewModel.toggleCloudVaultFavorite(entry) },
                        onDeleteCloudEntries = { list -> viewModel.deleteCloudVaultEntries(list) },
                        onCreateVirtualFolder = { name, parent -> viewModel.createVirtualCloudFolder(name, parent) },
                        onUploadSingleFileUri = { uri ->
                            pendingSingleFileUploadUri = uri
                            showBackupPasswordDialog = true
                        },
                        onAddSafFolder = { uri -> viewModel.addSafFolder(uri) },
                        onOpenLocalFile = { item -> viewModel.openLocalStorageItem(item) },
                        onUploadLocalFile = { item ->
                            pendingSingleFileUploadUri = Uri.fromFile(File(item.path))
                            showBackupPasswordDialog = true
                        },
                        onDeleteLocalItems = { items -> viewModel.deleteLocalStorageItems(items) }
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
                        onResetPreferences = { viewModel.resetPreferencesToDefaults() },
                        thumbnailCacheBytes = thumbnailCacheBytes,
                        streamCacheBytes = streamCacheBytes,
                        onUpdateCacheLimitPreset = { viewModel.updateCacheLimitPreset(it) },
                        onUpdateParallelDownloadStreams = { viewModel.updateParallelDownloadStreams(it) },
                        onUpdatePhotoBackupSchedule = { viewModel.updatePhotoBackupSchedule(it) },
                        onUpdatePhotoBackupWifiOnly = { viewModel.updatePhotoBackupWifiOnly(it) }
                    )
                }
            }
        }
    }
}
