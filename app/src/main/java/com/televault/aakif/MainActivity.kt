package com.televault.aakif

import android.app.Activity
import android.content.Intent
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupManifest
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.DirectTelegramMtprotoManager
import com.televault.aakif.backup.TelegramRemoteBackupSummary
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.data.model.FileCategoryFilter
import com.televault.aakif.data.model.FileManagerSource
import com.televault.aakif.data.model.PhotoAlbumFilter
import com.televault.aakif.ui.MainViewModel
import com.televault.aakif.ui.components.GlobalFloatingTransferBar
import com.televault.aakif.ui.components.GoogleAccountPopupDialog
import com.televault.aakif.ui.components.InAppUpdatePopupDialog
import com.televault.aakif.ui.components.VaultGroupedCard
import com.televault.aakif.ui.components.VaultTintedIconBox
import com.televault.aakif.ui.components.computeStorageBreakdown
import com.televault.aakif.ui.theme.LocalAppDesignTokens
import com.televault.aakif.ui.screens.ActiveMediaViewer
import com.televault.aakif.ui.screens.AppLockScreen
import com.televault.aakif.ui.screens.ArchiveViewerDialog
import com.televault.aakif.ui.screens.AudioMiniPlayerBar
import com.televault.aakif.ui.screens.AutoBackupScheduleScreen
import com.televault.aakif.ui.screens.BackupPartsInspectorDialog
import com.televault.aakif.ui.screens.BackupPasswordPromptDialog
import com.televault.aakif.ui.screens.DeviceBackupSimpleScreen
import com.televault.aakif.ui.screens.DuplicateCleanerScreen
import com.televault.aakif.ui.screens.FilesManagerScreen
import com.televault.aakif.ui.screens.HomeScreen
import com.televault.aakif.ui.screens.LockedFolderScreen
import com.televault.aakif.ui.screens.OfflineFilesScreen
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
import com.televault.aakif.util.Formatters
import com.televault.aakif.ui.screens.TextCodeViewerDialog
import com.televault.aakif.ui.screens.TrashScreen
import com.televault.aakif.ui.screens.VideoViewerDialog
import com.televault.aakif.ui.theme.TeleVaultTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.File

@Serializable object RoutePermissions
@Serializable object RouteHome
@Serializable object RoutePhotos
@Serializable object RouteFiles
@Serializable object RouteBackup
@Serializable object RouteSettings
@Serializable object RouteLockedFolder
@Serializable object RouteTrash
@Serializable object RouteOffline
@Serializable object RouteCleaner
@Serializable object RouteAutoBackupSchedule
@Serializable object RouteTransferQueue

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

/**
 * Selects the highest supported display refresh rate matching the active physical resolution
 * when [enabled] is true, enabling smooth 90Hz/120Hz scrolling on capable devices.
 */
private fun applyPreferredRefreshRate(activity: Activity, enabled: Boolean) {
    val displayManager = activity.getSystemService(DisplayManager::class.java) ?: return
    val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return
    val currentMode = display.mode
    val targetModeId = if (enabled) {
        display.supportedModes
            .filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            .maxByOrNull { it.refreshRate }
            ?.modeId ?: 0
    } else {
        0
    }
    val params = activity.window.attributes
    if (params.preferredDisplayModeId != targetModeId) {
        params.preferredDisplayModeId = targetModeId
        activity.window.attributes = params
    }
}

class MainActivity : ComponentActivity() {
    private val appViewModel: MainViewModel by viewModels()
    private val sharedUrisState = mutableStateOf<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyPreferredRefreshRate(this, enabled = true)
        extractSharedUris(intent)
        setContent {
            val viewModel = appViewModel
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            LaunchedEffect(settings.smooth120HzEnabled) {
                applyPreferredRefreshRate(this@MainActivity, enabled = settings.smooth120HzEnabled)
            }

            TeleVaultTheme(settings = settings) {
                TeleVaultAppRoot(
                    viewModel = viewModel,
                    incomingSharedUris = sharedUrisState.value,
                    onConsumeSharedUris = { sharedUrisState.value = emptyList() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appViewModel.refreshPermissions()
        appViewModel.recheckEngineStatus(showNotice = false)
        appViewModel.autoCheckForUpdatesOnLaunch()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            appViewModel.refreshPermissions()
            appViewModel.recheckEngineStatus(showNotice = false)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedUris(intent)
    }

    private fun extractSharedUris(intent: Intent?) {
        if (intent == null) return
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> {
                val single = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(single)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list.orEmpty()
            }
            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            sharedUrisState.value = uris
        }
    }
}

@Composable
private fun TeleVaultAppRoot(
    viewModel: MainViewModel,
    incomingSharedUris: List<Uri> = emptyList(),
    onConsumeSharedUris: () -> Unit = {}
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appUnlocked by viewModel.appUnlocked.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val shizukuStatus by viewModel.shizukuStatus.collectAsStateWithLifecycle()
    val backupAccessMode by viewModel.backupAccessMode.collectAsStateWithLifecycle()
    val localBackupStorageBytes by viewModel.localBackupStorageBytes.collectAsStateWithLifecycle()
    val appCacheBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val selectedCloudCategories by viewModel.selectedCloudCategories.collectAsStateWithLifecycle()
    val cloudProgress by viewModel.cloudProgress.collectAsStateWithLifecycle()
    val restoreQueueItems by viewModel.restoreQueueItems.collectAsStateWithLifecycle()
    val telegramAuthState by viewModel.telegramAuthUiState.collectAsStateWithLifecycle()
    val isLoadingDrive by viewModel.isLoadingDrive.collectAsStateWithLifecycle()
    val cloudBackupRuns by viewModel.cloudBackupRuns.collectAsStateWithLifecycle()
    val cloudStorageUsedBytes by viewModel.cloudStorageUsedBytes.collectAsStateWithLifecycle()
    val unlockedManifest by viewModel.unlockedManifestForRestore.collectAsStateWithLifecycle()
    val lastRestoreReport by viewModel.lastRestoreReport.collectAsStateWithLifecycle()
    val uiNotice by viewModel.uiNotice.collectAsStateWithLifecycle()
    val cloudVaultEntries by viewModel.cloudVaultEntries.collectAsStateWithLifecycle()
    val cloudVirtualFolders by viewModel.cloudVirtualFolders.collectAsStateWithLifecycle()
    val galleryMediaItems by viewModel.galleryMediaItems.collectAsStateWithLifecycle()
    val lockedCloudEntries by viewModel.lockedCloudEntries.collectAsStateWithLifecycle()
    val lockedGalleryItems by viewModel.lockedGalleryItems.collectAsStateWithLifecycle()
    val trashedCloudEntries by viewModel.trashedCloudEntries.collectAsStateWithLifecycle()
    val offlineCloudEntries by viewModel.offlineCloudEntries.collectAsStateWithLifecycle()
    val duplicateCloudEntries by viewModel.duplicateCloudEntries.collectAsStateWithLifecycle()
    val largestCloudEntries by viewModel.largestCloudEntries.collectAsStateWithLifecycle()
    val deviceModelsInBackups by viewModel.deviceModelsInBackups.collectAsStateWithLifecycle()
    val isSyncingGallery by viewModel.isSyncingGallery.collectAsStateWithLifecycle()
    val photoAlbumFilter by viewModel.photoAlbumFilter.collectAsStateWithLifecycle()
    val activeMediaViewer by viewModel.activeMediaViewer.collectAsStateWithLifecycle()
    val audioPlayerState by viewModel.audioPlayerState.collectAsStateWithLifecycle()
    val thumbnailCacheBytes by viewModel.thumbnailCacheBytes.collectAsStateWithLifecycle()
    val streamCacheBytes by viewModel.streamCacheBytes.collectAsStateWithLifecycle()
    val workCacheBytes by viewModel.workCacheBytes.collectAsStateWithLifecycle()
    val updatesCacheBytes by viewModel.updatesCacheBytes.collectAsStateWithLifecycle()
    val appUpdateInfo by viewModel.appUpdateInfo.collectAsStateWithLifecycle()
    val appUpdateInstallState by viewModel.appUpdateInstallState.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val freeUpSpacePrompt by viewModel.freeUpSpacePrompt.collectAsStateWithLifecycle()
    var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.autoCheckForUpdatesOnLaunch()
    }
    val whatsappInstallations by viewModel.whatsappInstallations.collectAsStateWithLifecycle()
    val appDataTargets by viewModel.appDataTargets.collectAsStateWithLifecycle()
    val installedAppCandidates by viewModel.installedAppCandidates.collectAsStateWithLifecycle()
    val unifiedAppCandidates by viewModel.unifiedAppCandidates.collectAsStateWithLifecycle()
    val perAppConfigs by viewModel.perAppConfigs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val activity = context as? Activity
                    if (activity?.isChangingConfigurations != true) {
                        viewModel.onAppBackgrounded()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForegrounded()
                }
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshPermissions()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Shared root-level dialog & UI states
    var showTelegramConnectDialog by remember { mutableStateOf(false) }
    var showAccountPopup by remember { mutableStateOf(false) }
    var showBackupPasswordDialog by remember { mutableStateOf(false) }
    var pendingSingleFileUploadUri by remember { mutableStateOf<Uri?>(null) }
    var pendingUnlockRemote by remember { mutableStateOf<Pair<TelegramRemoteBackupSummary, Boolean>?>(null) }
    var pendingVaultPasswordAction by remember { mutableStateOf<Pair<CloudVaultEntryEntity, Boolean>?>(null) }
    var pendingPinOfflineEntry by remember { mutableStateOf<CloudVaultEntryEntity?>(null) }
    var pendingAppDataPasswordAction by remember { mutableStateOf<Pair<String, (String) -> Unit>?>(null) }
    var cachedDecryptPassword by remember { mutableStateOf("") }
    var inspectedBackup by remember { mutableStateOf<TelegramRemoteBackupSummary?>(null) }
    var pendingRestoreWithChecklist by remember { mutableStateOf<PendingRestoreChecklistRequest?>(null) }
    var pendingFreeUpItems by remember { mutableStateOf<List<GalleryMediaEntity>>(emptyList()) }
    var pendingDeleteRawUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var globalSearchQuery by remember { mutableStateOf("") }
    var openPermissionsAtStep2 by remember { mutableStateOf(false) }
    var selectedBackupDeviceModel by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    var filesInitialSource by remember { mutableStateOf<FileManagerSource?>(null) }
    var filesInitialCategory by remember { mutableStateOf<FileCategoryFilter?>(null) }
    var filesNavNonce by remember { mutableIntStateOf(0) }
    var openSettingsCacheCleanerNonce by remember { mutableIntStateOf(0) }

    val launchCloudBackupOrPrompt: (Uri?) -> Unit = { rawUri ->
        if (!settings.telegramLinked) {
            pendingSingleFileUploadUri = rawUri
            showTelegramConnectDialog = true
        } else {
            val savedPw = viewModel.resolveSavedVaultPassword()
            if (savedPw.isNotBlank()) {
                cachedDecryptPassword = savedPw
                viewModel.startCloudBackup(
                    password = savedPw,
                    incrementalOnly = settings.cloudIncrementalEnabled,
                    storeForSchedule = true,
                    rawLargeFileUri = rawUri
                )
            } else {
                pendingSingleFileUploadUri = rawUri
                showBackupPasswordDialog = true
            }
        }
    }

    LaunchedEffect(incomingSharedUris) {
        if (incomingSharedUris.isNotEmpty()) {
            val singleUri = if (incomingSharedUris.size == 1) {
                incomingSharedUris.first()
            } else {
                viewModel.setPickedCloudFiles(incomingSharedUris)
                null
            }
            onConsumeSharedUris()
            launchCloudBackupOrPrompt(singleUri)
        }
    }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingFreeUpItems.isNotEmpty()) {
            viewModel.markItemsCloudOnlyAfterDelete(pendingFreeUpItems)
        }
        pendingFreeUpItems = emptyList()
    }

    val rawUriDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingDeleteRawUris.isNotEmpty()) {
            viewModel.postNotice("Removed ${pendingDeleteRawUris.size} original item(s) from phone gallery")
        }
        pendingDeleteRawUris = emptyList()
    }

    val requestDeleteOriginalGalleryUris: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    pendingDeleteRawUris = uris
                    val pi = MediaStore.createDeleteRequest(context.contentResolver, uris)
                    rawUriDeleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                }.onFailure {
                    pendingDeleteRawUris = emptyList()
                    viewModel.postNotice("Originals kept in gallery (could not request system removal)")
                }
            } else {
                var removed = 0
                uris.forEach { uri ->
                    if (runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false)) {
                        removed++
                    }
                }
                if (removed > 0) viewModel.postNotice("Removed $removed original item(s) from gallery")
            }
        }
    }

    val requestFreeUpDeviceSpace: (List<GalleryMediaEntity>) -> Unit = { items ->
        if (items.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val uris = items.mapNotNull { runCatching { Uri.parse(it.localUri) }.getOrNull() }
                if (uris.isNotEmpty()) {
                    pendingFreeUpItems = items
                    val pi = MediaStore.createDeleteRequest(context.contentResolver, uris)
                    deleteRequestLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                }
            } else {
                items.forEach {
                    it.localUri.takeIf { u -> u.isNotBlank() }?.let { u ->
                        runCatching { context.contentResolver.delete(Uri.parse(u), null, null) }
                    }
                }
                viewModel.markItemsCloudOnlyAfterDelete(items)
            }
        }
    }

    LaunchedEffect(uiNotice) {
        val msg = uiNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUiNotice()
        }
    }

    val setupCompleted by viewModel.setupCompletedState.collectAsStateWithLifecycle()
    val onboardingCompleted by viewModel.onboardingCompleted.collectAsStateWithLifecycle()
    val needsVaultPasswordForAccount by viewModel.needsVaultPasswordForAccount.collectAsStateWithLifecycle()
    val detectedRemoteMasterIndex by viewModel.detectedRemoteMasterIndex.collectAsStateWithLifecycle()

    if (setupCompleted == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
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
                route = RouteFiles,
                label = "Files",
                selectedIcon = Icons.Rounded.Folder,
                unselectedIcon = Icons.Outlined.Folder,
                testTag = "bottom_nav_files"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevelRoute = currentDestination?.hierarchy?.any { dest ->
        dest.hasRoute(RouteHome::class) ||
            dest.hasRoute(RouteFiles::class)
    } == true

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 88.dp.toPx() } }

    val currentTabIndex = remember(currentDestination, topLevelNavItems) {
        topLevelNavItems.indexOfFirst { item ->
            currentDestination?.hierarchy?.any { it.hasRoute(item.route::class) } == true
        }
    }

    val navigateToTopLevel: (Any) -> Unit = { route ->
        if (settings.soundHapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val accountLabel = remember(settings.telegramChatLabel, settings.telegramPhoneMasked) {
        when {
            settings.telegramChatLabel.isNotBlank() -> settings.telegramChatLabel
            settings.telegramPhoneMasked.isNotBlank() -> "Saved Messages (${settings.telegramPhoneMasked})"
            else -> "Saved Messages"
        }
    }

    val animDuration = if (settings.animationsEnabled) 200 else 0

    // Profile Avatar Account & Settings Popup
    if (showAccountPopup) {
        GoogleAccountPopupDialog(
            telegramLinked = settings.telegramLinked,
            accountLabel = accountLabel,
            phoneMasked = settings.telegramPhoneMasked,
            cloudUsedBytes = cloudStorageUsedBytes,
            cacheBytes = appCacheBytes,
            onConnectTelegram = {
                showAccountPopup = false
                showTelegramConnectDialog = true
            },
            onOpenFreeUpSpace = {
                showAccountPopup = false
                navController.navigate(RoutePhotos) {
                    launchSingleTop = true
                }
            },
            onOpenCacheCleaner = {
                showAccountPopup = false
                openSettingsCacheCleanerNonce += 1
                navController.navigate(RouteSettings) {
                    launchSingleTop = true
                }
            },
            onOpenSettings = {
                showAccountPopup = false
                navController.navigate(RouteSettings) {
                    launchSingleTop = true
                }
            },
            onSwitchAccount = {
                showAccountPopup = false
                showTelegramConnectDialog = true
            },
            onSignOut = {
                showAccountPopup = false
                viewModel.unlinkTelegramAccount()
            },
            onDismiss = { showAccountPopup = false }
        )
    }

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
                "Your file will be encrypted locally before uploading to your Telegram Saved Messages."
            } else {
                "Your backup will be encrypted locally before uploading to Telegram Saved Messages. Remember this password for restore."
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
            title = if (restoreAllImmediately) "Decrypt & Restore All" else "Unlock Backup",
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
    }

    val vaultPwAction = pendingVaultPasswordAction
    if (vaultPwAction != null) {
        val (entry, downloadOnly) = vaultPwAction
        BackupPasswordPromptDialog(
            title = if (downloadOnly) "Download File" else "Unlock & Open File",
            subtitle = "Enter the encryption password for ${entry.originalFileName}.",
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

    val offlineTarget = pendingPinOfflineEntry
    if (offlineTarget != null) {
        BackupPasswordPromptDialog(
            title = "Make Available Offline",
            subtitle = "Enter the encryption password to save an offline copy of ${offlineTarget.originalFileName}.",
            showScheduleStoreOption = false,
            confirmLabel = "Save Offline",
            onConfirm = { password, _ ->
                pendingPinOfflineEntry = null
                cachedDecryptPassword = password
                viewModel.pinCloudFileOffline(offlineTarget, password)
            },
            onDismiss = { pendingPinOfflineEntry = null }
        )
    }

    val appDataPwReq = pendingAppDataPasswordAction
    if (appDataPwReq != null) {
        val (titleText, callback) = appDataPwReq
        BackupPasswordPromptDialog(
            title = titleText,
            subtitle = "Enter your encryption password to encrypt or decrypt App Data in Telegram Saved Messages.",
            showScheduleStoreOption = true,
            confirmLabel = "Continue",
            onConfirm = { password, _ ->
                pendingAppDataPasswordAction = null
                cachedDecryptPassword = password
                callback(password)
            },
            onDismiss = { pendingAppDataPasswordAction = null }
        )
    }

    val currentDestRouteIsPermissions = currentDestination?.hasRoute(RoutePermissions::class) == true
    val detectedIndex = detectedRemoteMasterIndex
    if (settings.telegramLinked && detectedIndex != null && !currentDestRouteIsPermissions && !showTelegramConnectDialog) {
        val dateText = if (detectedIndex.timestampMillis > 0L) {
            " • ${com.televault.aakif.util.Formatters.formatTimestamp(detectedIndex.timestampMillis)}"
        } else ""
        BackupPasswordPromptDialog(
            title = "Cloud Vault Index Detected",
            subtitle = "Found your encrypted Saved Messages index (${com.televault.aakif.util.Formatters.formatBytes(detectedIndex.fileSize)}$dateText). Enter your Vault Password or 12-word recovery phrase to restore your cloud library.",
            showScheduleStoreOption = false,
            confirmLabel = "Unlock & Restore",
            onConfirm = { secret, _ ->
                viewModel.restoreDetectedMasterIndex(secret)
            },
            onDismiss = {
                viewModel.dismissDetectedRemoteMasterIndex()
            }
        )
    } else if (settings.telegramLinked && needsVaultPasswordForAccount && !currentDestRouteIsPermissions && !showTelegramConnectDialog) {
        BackupPasswordPromptDialog(
            title = "Set Vault Password (One-Time)",
            subtitle = "First time using this Telegram account on this phone. Your Vault Password will be saved securely in Android Keystore so you won't be asked again on this account.",
            showScheduleStoreOption = false,
            confirmLabel = "Save & Continue",
            onConfirm = { secret, _ ->
                val clean = secret.trim()
                val type = if (clean.split(Regex("\\s+")).size >= 12) "PHRASE_12" else "PASSWORD"
                viewModel.saveVaultRecoveryKey(clean, type)
            },
            onDismiss = { /* Encourage completing one-time key for new account */ }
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
                        val pw = viewModel.resolveSavedVaultPassword()
                        if (pw.isNotBlank()) viewModel.downloadCloudVaultEntryToDownloads(entry, pw)
                        else pendingVaultPasswordAction = entry to true
                    }
                },
                onRequestOriginalHd = { item, onLoaded, onError ->
                    viewModel.resolveCloudOriginalPhotoToCache(item.cloudBackupId, onLoaded, onError)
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
        is ActiveMediaViewer.Archive -> {
            ArchiveViewerDialog(
                title = viewer.title,
                archiveFile = viewer.file,
                onExtractedMessage = { msg -> viewModel.postNotice(msg) },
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

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isTopLevelRoute,
        drawerContent = {
            val activeTransferBadge = if (cloudProgress.isRunning) 1 else 0
            val attentionTransferCount = cloudBackupRuns.count {
                it.status == "FAILED" || it.status == "PAUSED" || it.status == "IN_PROGRESS"
            } + restoreQueueItems.count {
                it.status == com.televault.aakif.backup.TransferQueueStatus.FAILED ||
                    it.status == com.televault.aakif.backup.TransferQueueStatus.PAUSED
            }
            val totalTransferBadge = maxOf(activeTransferBadge, attentionTransferCount)
            val lockedTotal = lockedCloudEntries.size + lockedGalleryItems.size

            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.background,
                windowInsets = WindowInsets(0, 0, 0, 0),
                modifier = Modifier.width(320.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = "TeleVault",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )

                    VaultGroupedCard(cornerRadius = 22.dp) {
                        TeleVaultDrawerRow(
                            icon = Icons.Rounded.Home,
                            title = "Home",
                            selected = currentDestination?.hasRoute(RouteHome::class) == true,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateToTopLevel(RouteHome)
                            }
                        )
                        DrawerCardDivider()
                        TeleVaultDrawerRow(
                            icon = Icons.Rounded.Lock,
                            title = if (lockedTotal > 0) "Locked folder ($lockedTotal)" else "Locked folder",
                            subtitle = "Private files",
                            selected = currentDestination?.hasRoute(RouteLockedFolder::class) == true,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(RouteLockedFolder) { launchSingleTop = true }
                            },
                            testTag = "drawer_locked_folder"
                        )
                        DrawerCardDivider()
                        TeleVaultDrawerRow(
                            icon = Icons.Rounded.DeleteOutline,
                            title = if (trashedCloudEntries.isNotEmpty()) "Trash (${trashedCloudEntries.size})" else "Trash",
                            subtitle = "Kept for 30 days",
                            selected = currentDestination?.hasRoute(RouteTrash::class) == true,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(RouteTrash) { launchSingleTop = true }
                            },
                            testTag = "drawer_trash"
                        )
                        DrawerCardDivider()
                        TeleVaultDrawerRow(
                            icon = Icons.Rounded.OfflinePin,
                            title = if (offlineCloudEntries.isNotEmpty()) "Offline files (${offlineCloudEntries.size})" else "Offline files",
                            subtitle = "Open without internet",
                            selected = currentDestination?.hasRoute(RouteOffline::class) == true,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(RouteOffline) { launchSingleTop = true }
                            },
                            testTag = "drawer_offline_files"
                        )
                        DrawerCardDivider()
                        TeleVaultDrawerRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Cleaner",
                            subtitle = "Duplicates and large files",
                            selected = currentDestination?.hasRoute(RouteCleaner::class) == true,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.refreshCleanerScan()
                                navController.navigate(RouteCleaner) { launchSingleTop = true }
                            },
                            testTag = "drawer_cleaner"
                        )
                    }

                    VaultGroupedCard(cornerRadius = 22.dp) {
                        TeleVaultDrawerRow(
                            icon = Icons.Rounded.SwapVert,
                            title = if (totalTransferBadge > 0) "Transfer queue ($totalTransferBadge)" else "Transfer queue",
                            subtitle = "Uploads and downloads",
                            selected = currentDestination?.hasRoute(RouteTransferQueue::class) == true,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(RouteTransferQueue) { launchSingleTop = true }
                            },
                            testTag = "drawer_transfer_queue"
                        )
                        DrawerCardDivider()
                        TeleVaultDrawerRow(
                            icon = Icons.Rounded.Settings,
                            title = "Settings",
                            selected = currentDestination?.hasRoute(RouteSettings::class) == true,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(RouteSettings) { launchSingleTop = true }
                            },
                            testTag = "drawer_settings"
                        )
                    }

                    Spacer(Modifier.weight(1f, fill = true))

                    Text(
                        text = "Developed by: AAKIF",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 8.dp)
                    )
                }
            }
        }
    ) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                val showGlobalTransferBar = isTopLevelRoute && (
                    cloudProgress.isRunning ||
                        (cloudProgress.stage == CloudTransferStage.FAILED &&
                            (cloudProgress.operationLabel.isNotBlank() || cloudProgress.originalFileName.isNotBlank()))
                    )
                AnimatedVisibility(
                    visible = showGlobalTransferBar,
                    enter = slideInVertically(tween(animDuration)) { it } + fadeIn(tween(animDuration)),
                    exit = slideOutVertically(tween(animDuration)) { it } + fadeOut(tween(animDuration))
                ) {
                    GlobalFloatingTransferBar(
                        state = cloudProgress,
                        onTogglePause = { viewModel.togglePauseCloudTransfer() },
                        onCancel = { viewModel.cancelCloudTransfer() },
                        onRetry = { viewModel.retryActiveOrLastFailedTransfer() },
                        onDismiss = { viewModel.dismissFailedCloudProgress() },
                        modifier = Modifier.clickable {
                            navController.navigate(RouteTransferQueue) { launchSingleTop = true }
                        }
                    )
                }
                val activeAudio = audioPlayerState
                if (activeAudio != null && isTopLevelRoute) {
                    AudioMiniPlayerBar(
                        audio = activeAudio,
                        onSelectQueueTrack = { idx -> viewModel.selectAudioQueueTrack(idx) },
                        onClose = { viewModel.closeAudioPlayer() }
                    )
                }
                AnimatedVisibility(
                    visible = isTopLevelRoute,
                    enter = slideInVertically(tween(animDuration)) { it } + fadeIn(tween(animDuration)),
                    exit = slideOutVertically(tween(animDuration)) { it } + fadeOut(tween(animDuration))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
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
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = LocalAppDesignTokens.current.iconBoxBg
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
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
                .pointerInput(isTopLevelRoute, currentTabIndex, swipeThresholdPx) {
                    if (!isTopLevelRoute || currentTabIndex < 0) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        val startY = down.position.y
                        var lastDx = 0f
                        var lastDy = 0f
                        var multiTouch = false
                        var abortedByChild = false
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.size > 1) {
                                multiTouch = true
                            }
                            val primary = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (primary.isConsumed && abs(primary.position.x - startX) > 12f) {
                                abortedByChild = true
                            }
                            lastDx = primary.position.x - startX
                            lastDy = primary.position.y - startY
                            if (!primary.pressed) break
                        }
                        if (!multiTouch &&
                            !abortedByChild &&
                            abs(lastDx) >= swipeThresholdPx &&
                            abs(lastDx) > abs(lastDy) * 2.2f
                        ) {
                            val targetIndex = if (lastDx < 0f) currentTabIndex + 1 else currentTabIndex - 1
                            if (targetIndex in topLevelNavItems.indices) {
                                navigateToTopLevel(topLevelNavItems[targetIndex].route)
                            }
                        }
                    }
                }
        ) {
            NavHost(
                navController = navController,
                startDestination = startDest,
                enterTransition = {
                    val m3Easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
                    if (!settings.animationsEnabled) {
                        androidx.compose.animation.EnterTransition.None
                    } else {
                        val fromIdx = topLevelNavItems.indexOfFirst { initialState.destination.hasRoute(it.route::class) }
                        val toIdx = topLevelNavItems.indexOfFirst { targetState.destination.hasRoute(it.route::class) }
                        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                            val dir = if (toIdx > fromIdx) 1 else -1
                            slideInHorizontally(
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                            ) { fullWidth -> (fullWidth * 0.22f * dir).toInt() } + fadeIn(tween(180, easing = m3Easing))
                        } else {
                            fadeIn(tween(180, easing = m3Easing)) +
                                androidx.compose.animation.scaleIn(initialScale = 0.98f, animationSpec = tween(180, easing = m3Easing))
                        }
                    }
                },
                exitTransition = {
                    val m3Easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
                    if (!settings.animationsEnabled) {
                        androidx.compose.animation.ExitTransition.None
                    } else {
                        val fromIdx = topLevelNavItems.indexOfFirst { initialState.destination.hasRoute(it.route::class) }
                        val toIdx = topLevelNavItems.indexOfFirst { targetState.destination.hasRoute(it.route::class) }
                        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                            val dir = if (toIdx > fromIdx) -1 else 1
                            slideOutHorizontally(
                                animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMedium)
                            ) { fullWidth -> (fullWidth * 0.16f * dir).toInt() } + fadeOut(tween(140, easing = m3Easing))
                        } else {
                            fadeOut(tween(140, easing = m3Easing))
                        }
                    }
                },
                popEnterTransition = {
                    val m3Easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
                    if (settings.animationsEnabled) {
                        fadeIn(tween(180, easing = m3Easing)) +
                            androidx.compose.animation.scaleIn(initialScale = 0.98f, animationSpec = tween(180, easing = m3Easing))
                    } else androidx.compose.animation.EnterTransition.None
                },
                popExitTransition = {
                    val m3Easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
                    if (settings.animationsEnabled) fadeOut(tween(140, easing = m3Easing))
                    else androidx.compose.animation.ExitTransition.None
                }
            ) {
                composable<RoutePermissions> {
                    PermissionsOnboardingScreen(
                        permissions = permissions,
                        onboardingCompleted = onboardingCompleted,
                        telegramLinked = settings.telegramLinked,
                        recoveryKeyConfigured = settings.vaultRecoveryConfigured,
                        needsVaultPasswordForAccount = needsVaultPasswordForAccount,
                        authState = telegramAuthState,
                        shizukuStatus = shizukuStatus,
                        startAtPermissionsStep = openPermissionsAtStep2,
                        onIntroTourCompleted = { viewModel.markOnboardingTourCompleted() },
                        onSendCode = { phone ->
                            viewModel.sendTelegramLoginCode(
                                backendUrl = settings.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                                phoneNumber = phone
                            )
                        },
                        onVerifyOtp = { otp -> viewModel.verifyTelegramLoginOtp(otp) },
                        onVerify2fa = { pw2fa -> viewModel.verifyTelegramTwoFactorPassword(pw2fa) },
                        onResetAuth = { viewModel.resetTelegramAuthFlow() },
                        onSaveRecoveryKey = { secret, type -> viewModel.saveVaultRecoveryKey(secret, type) },
                        onRefreshPermissions = { viewModel.refreshPermissions() },
                        onRecheckShizuku = { viewModel.recheckEngineStatus(showNotice = false) },
                        onContinueToHome = {
                            openPermissionsAtStep2 = false
                            viewModel.markSetupCompleted(true)
                            navController.navigate(RouteHome) {
                                popUpTo<RoutePermissions> { inclusive = true }
                            }
                        }
                    )
                }

                composable<RouteHome> {
                    val totalPhotosCount = remember(galleryMediaItems) { galleryMediaItems.count { !it.isVideo } }
                    val totalVideosCount = remember(galleryMediaItems) { galleryMediaItems.count { it.isVideo } }
                    val backedUpMediaCount = remember(galleryMediaItems) {
                        galleryMediaItems.count {
                            it.syncState == com.televault.aakif.data.model.MediaSyncState.BACKED_UP ||
                                it.syncState == com.televault.aakif.data.model.MediaSyncState.CLOUD_ONLY
                        }
                    }
                    val lockedItemsCount = remember(lockedCloudEntries, lockedGalleryItems) {
                        lockedCloudEntries.size + lockedGalleryItems.size
                    }
                    HomeScreen(
                        telegramLinked = settings.telegramLinked,
                        telegramChatLabel = accountLabel,
                        searchQuery = globalSearchQuery,
                        onSearchQueryChange = { globalSearchQuery = it },
                        onAvatarClick = { showAccountPopup = true },
                        onMenuClick = { scope.launch { drawerState.open() } },
                        cloudStorageUsedBytes = cloudStorageUsedBytes,
                        lastBackupTimestampMillis = settings.lastBackupTimestampMillis,
                        photoBackupSchedule = settings.photoBackupSchedule,
                        recentPhotos = galleryMediaItems,
                        recentFiles = cloudVaultEntries,
                        totalPhotosCount = totalPhotosCount,
                        totalVideosCount = totalVideosCount,
                        backedUpMediaCount = backedUpMediaCount,
                        totalFilesCount = cloudVaultEntries.size,
                        lockedItemsCount = lockedItemsCount,
                        availableUpdate = appUpdateInfo,
                        onOpenUpdateClick = {
                            if (appUpdateInfo != null) {
                                dismissedUpdateVersion = null
                            } else {
                                dismissedUpdateVersion = null
                                viewModel.checkForAppUpdates()
                            }
                        },
                        cloudProgress = cloudProgress,
                        backupRuns = cloudBackupRuns,
                        restoreQueue = restoreQueueItems,
                        onBackUpNowClick = {
                            launchCloudBackupOrPrompt(null)
                        },
                        onRetryQueueClick = { viewModel.retryBackupQueue() },
                        onRetryRunClick = { run -> viewModel.retryBackupRun(run) },
                        onDismissRunClick = { run -> viewModel.dismissBackupRun(run) },
                        onRestoreRunClick = { run -> viewModel.openRestorePickerForRun(run) },
                        onRetryRestoreClick = { item -> viewModel.retryRestoreQueueItem(item) },
                        onDismissRestoreClick = { item -> viewModel.dismissRestoreQueueItem(item) },
                        onRetryFailedTransfer = { viewModel.retryActiveOrLastFailedTransfer() },
                        onDismissFailedTransfer = { viewModel.dismissFailedCloudProgress() },
                        onOpenPhotosClick = {
                            viewModel.updatePhotoAlbumFilter(PhotoAlbumFilter.ALL)
                            navController.navigate(RoutePhotos) { launchSingleTop = true }
                        },
                        onOpenVaultClick = {
                            navController.navigate(RouteLockedFolder) { launchSingleTop = true }
                        },
                        onOpenAppBackupsClick = {
                            viewModel.refreshAppDataBackups()
                            navController.navigate(RouteBackup) { launchSingleTop = true }
                        },
                        onOpenFilesClick = {
                            filesInitialSource = null
                            filesInitialCategory = null
                            navigateToTopLevel(RouteFiles)
                        },
                        onOpenPhotoItem = { item ->
                            viewModel.openGalleryMediaItem(item, galleryMediaItems) { entry ->
                                pendingVaultPasswordAction = entry to false
                            }
                        },
                        onOpenFileItem = { entry ->
                            val pw = viewModel.resolveSavedVaultPassword()
                            if (pw.isNotBlank()) viewModel.openCloudVaultEntryWithPassword(entry, pw)
                            else pendingVaultPasswordAction = entry to false
                        },
                        onConnectTelegramClick = { showTelegramConnectDialog = true },
                        onTogglePauseCloud = { viewModel.togglePauseCloudTransfer() },
                        onCancelCloud = { viewModel.cancelCloudTransfer() },
                        onOpenQueueClick = {
                            navController.navigate(RouteTransferQueue) { launchSingleTop = true }
                        }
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
                        onRequestFreeUpSpace = requestFreeUpDeviceSpace,
                        onBulkMoveToLocked = { items -> viewModel.moveGalleryItemsToLockedFolder(items) },
                        onBulkToggleFavorite = { items ->
                            items.forEach { viewModel.toggleGalleryFavorite(it.mediaKey, it.isFavorite) }
                        },
                        onBulkDownload = { items ->
                            val pw = viewModel.resolveSavedVaultPassword()
                            if (pw.isNotBlank()) {
                                viewModel.bulkDownloadGalleryItems(items, pw)
                            } else {
                                val firstEntry = items.firstOrNull()?.cloudBackupId?.let { id ->
                                    cloudVaultEntries.firstOrNull { it.backupId == id }
                                }
                                if (firstEntry != null) {
                                    pendingVaultPasswordAction = firstEntry to true
                                } else {
                                    viewModel.postNotice("Sign in & unlock vault password first")
                                }
                            }
                        },
                        onBulkBackup = { items ->
                            val uris = items.mapNotNull { item ->
                                item.localUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            }
                            if (uris.isNotEmpty()) {
                                if (!settings.telegramLinked) {
                                    showTelegramConnectDialog = true
                                } else {
                                    val pw = viewModel.resolveSavedVaultPassword()
                                    if (pw.isNotBlank()) {
                                        viewModel.bulkBackupUris(uris, pw)
                                    } else {
                                        viewModel.setPickedCloudFiles(uris)
                                        pendingSingleFileUploadUri = if (uris.size == 1) uris.first() else null
                                        showBackupPasswordDialog = true
                                    }
                                }
                            }
                        },
                        onBulkDelete = { items ->
                            val localUris = items.mapNotNull { item ->
                                item.localUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            }
                            viewModel.deleteGalleryCloudCopies(items)
                            if (localUris.isNotEmpty()) {
                                requestDeleteOriginalGalleryUris(localUris)
                            }
                        },
                        cloudProgress = cloudProgress,
                        onBack = { navController.popBackStack() }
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
                            val pw = viewModel.resolveSavedVaultPassword()
                            if (pw.isNotBlank()) viewModel.openCloudVaultEntryWithPassword(entry, pw)
                            else pendingVaultPasswordAction = entry to false
                        },
                        onDownloadCloudEntry = { entry ->
                            val pw = viewModel.resolveSavedVaultPassword()
                            if (pw.isNotBlank()) viewModel.downloadCloudVaultEntryToDownloads(entry, pw)
                            else pendingVaultPasswordAction = entry to true
                        },
                        onRenameCloudEntry = { entry, newName -> viewModel.renameCloudVaultEntry(entry, newName) },
                        onMoveCloudEntry = { entry, folder -> viewModel.moveCloudVaultEntry(entry, folder) },
                        onToggleCloudFavorite = { entry -> viewModel.toggleCloudVaultFavorite(entry) },
                        onDeleteCloudEntries = { list -> viewModel.deleteCloudVaultEntries(list) },
                        onCreateVirtualFolder = { name, parent -> viewModel.createVirtualCloudFolder(name, parent) },
                        onUploadSingleFileUri = { uri ->
                            launchCloudBackupOrPrompt(uri)
                        },
                        onAddSafFolder = { uri -> viewModel.addSafFolder(uri) },
                        onOpenLocalFile = { item -> viewModel.openLocalStorageItem(item) },
                        onUploadLocalFile = { item ->
                            val targetUri = if (item.contentUri.isNotBlank()) {
                                Uri.parse(item.contentUri)
                            } else {
                                Uri.fromFile(File(item.path))
                            }
                            launchCloudBackupOrPrompt(targetUri)
                        },
                        onDeleteLocalItems = { items -> viewModel.deleteLocalStorageItems(items) },
                        onMoveLocalItemsToLocked = { items -> viewModel.moveLocalStorageItemsToLockedFolder(items) },
                        onPinOffline = { entry ->
                            if (entry.isAvailableOffline) {
                                viewModel.unpinCloudFileOffline(entry)
                            } else {
                                val pw = viewModel.resolveSavedVaultPassword()
                                if (pw.isNotBlank()) viewModel.pinCloudFileOffline(entry, pw)
                                else pendingPinOfflineEntry = entry
                            }
                        },
                        onMoveToLocked = { entry -> viewModel.toggleCloudLocked(entry) },
                        onMoveToTrash = { list -> viewModel.moveCloudToTrash(list) },
                        onBulkMoveCloudEntries = { list, folder -> viewModel.bulkMoveCloudVaultEntries(list, folder) },
                        onBulkMoveToLocked = { list -> viewModel.bulkMoveCloudToLocked(list) },
                        onBulkToggleFavorite = { list -> viewModel.bulkToggleCloudFavorite(list) },
                        onBulkDownloadCloudEntries = { list ->
                            val pw = viewModel.resolveSavedVaultPassword()
                            if (pw.isNotBlank()) {
                                viewModel.bulkDownloadCloudEntries(list, pw)
                            } else if (list.isNotEmpty()) {
                                pendingVaultPasswordAction = list.first() to true
                            }
                        },
                        onBulkUploadLocalItems = { items ->
                            val uris = items.map { item ->
                                if (item.contentUri.isNotBlank()) Uri.parse(item.contentUri)
                                else Uri.fromFile(File(item.path))
                            }
                            if (uris.isNotEmpty()) {
                                if (!settings.telegramLinked) {
                                    showTelegramConnectDialog = true
                                } else {
                                    val pw = viewModel.resolveSavedVaultPassword()
                                    if (pw.isNotBlank()) {
                                        viewModel.bulkBackupUris(uris, pw)
                                    } else {
                                        viewModel.setPickedCloudFiles(uris)
                                        pendingSingleFileUploadUri = if (uris.size == 1) uris.first() else null
                                        showBackupPasswordDialog = true
                                    }
                                }
                            }
                        },
                        initialSource = filesInitialSource,
                        initialCategory = filesInitialCategory,
                        initialNavNonce = filesNavNonce,
                        cloudProgress = cloudProgress
                    )
                }

                composable<RouteBackup> {
                    val runWithPassword: (String, (String) -> Unit) -> Unit = { title, action ->
                        val pw = viewModel.resolveSavedVaultPassword().ifBlank { cachedDecryptPassword }
                        if (pw.isNotBlank()) action(pw)
                        else pendingAppDataPasswordAction = title to action
                    }
                    DeviceBackupSimpleScreen(
                        deviceName = settings.deviceName,
                        telegramLinked = settings.telegramLinked,
                        accountLabel = accountLabel,
                        searchQuery = globalSearchQuery,
                        onSearchQueryChange = { globalSearchQuery = it },
                        onAvatarClick = { showAccountPopup = true },
                        onMenuClick = { scope.launch { drawerState.open() } },
                        deviceModels = deviceModelsInBackups,
                        selectedDeviceModel = selectedBackupDeviceModel,
                        onSelectDeviceModel = { selectedBackupDeviceModel = it },
                        shizukuStatus = shizukuStatus,
                        lastBackupTimestampMillis = settings.lastBackupTimestampMillis,
                        selectedCategories = selectedCloudCategories,
                        cloudProgress = cloudProgress,
                        onToggleGroup = { cats, enabled -> viewModel.toggleCloudCategoryGroup(cats, enabled) },
                        onBackUpNowClick = {
                            launchCloudBackupOrPrompt(null)
                        },
                        onRestoreClick = { navigateToTopLevel(RouteFiles) },
                        onConnectTelegramClick = { showTelegramConnectDialog = true },
                        onTogglePauseCloud = { viewModel.togglePauseCloudTransfer() },
                        onCancelCloud = { viewModel.cancelCloudTransfer() },
                        onRetryFailedTransfer = { viewModel.retryActiveOrLastFailedTransfer() },
                        onDismissFailedTransfer = { viewModel.dismissFailedCloudProgress() },
                        unifiedApps = unifiedAppCandidates,
                        perAppConfigs = perAppConfigs,
                        appDataTargets = appDataTargets,
                        onRefreshAppDataBackups = { viewModel.refreshAppDataBackups() },
                        onToggleUnifiedAppEnabled = { viewModel.toggleUnifiedAppEnabled(it) },
                        onSetAllUnifiedAppsEnabled = { viewModel.setAllUnifiedAppsEnabled(it) },
                        onUpdatePerAppConfig = { app, sched, vids, wifi, data ->
                            viewModel.updatePerAppConfig(app, sched, vids, wifi, data)
                        },
                        onBackupSelectedAppsNow = {
                            runWithPassword("Back Up Selected Apps") { pw ->
                                viewModel.backupSelectedUnifiedAppsNow(pw)
                            }
                        },
                        onBackupSingleUnifiedApp = { app ->
                            runWithPassword("Back Up ${app.appName}") { pw ->
                                viewModel.backupSingleUnifiedApp(app, pw)
                            }
                        },
                        onRestoreSingleUnifiedApp = { app ->
                            runWithPassword("Restore ${app.appName}") { pw ->
                                viewModel.restoreSingleUnifiedApp(app, pw)
                            }
                        },
                        onAddCustomFolderTarget = { uri ->
                            viewModel.addCustomFolderBackupTarget(uri)
                        },
                        onBackupAppDataTarget = { target ->
                            runWithPassword("Back Up ${target.label}") { pw ->
                                viewModel.backupAppDataTarget(target, pw)
                            }
                        },
                        onRemoveAppDataTarget = { targetId ->
                            viewModel.removeAppDataTarget(targetId)
                        }
                    )
                }

                composable<RouteSettings> {
                    val storageBreakdown = remember(cloudVaultEntries, localBackupStorageBytes) {
                        computeStorageBreakdown(cloudVaultEntries, localBackupStorageBytes)
                    }
                    SettingsScreen(
                        settings = settings,
                        saveLocationPath = viewModel.getSaveLocationDisplay(),
                        shizukuStatus = shizukuStatus,
                        localBackupBytes = localBackupStorageBytes,
                        cacheBytes = appCacheBytes,
                        cloudRunsCount = cloudBackupRuns.size,
                        storageBreakdown = storageBreakdown,
                        onOpenAutoBackupSchedule = { navController.navigate(RouteAutoBackupSchedule) },
                        onBack = { navController.popBackStack() },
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
                        onOpenBackupCenter = {
                            navController.popBackStack()
                            navigateToTopLevel(RouteBackup)
                        },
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
                        onOpenPermissionsSetup = {
                            openPermissionsAtStep2 = true
                            navController.navigate(RoutePermissions)
                        },
                        onResetPreferences = { viewModel.resetPreferencesToDefaults() },
                        thumbnailCacheBytes = thumbnailCacheBytes,
                        streamCacheBytes = streamCacheBytes,
                        workCacheBytes = workCacheBytes,
                        updatesCacheBytes = updatesCacheBytes,
                        onClearCacheCategory = { category -> viewModel.clearCacheCategory(category) },
                        onUpdateCacheLimitPreset = { viewModel.updateCacheLimitPreset(it) },
                        onUpdateParallelDownloadStreams = { viewModel.updateParallelDownloadStreams(it) },
                        onUpdatePhotoBackupSchedule = { viewModel.updatePhotoBackupSchedule(it) },
                        onUpdatePhotoBackupWifiOnly = { viewModel.updatePhotoBackupWifiOnly(it) },
                        onUpdateSmooth120Hz = { viewModel.updateSmooth120HzEnabled(it) },
                        onUpdateSilentAppRestore = { viewModel.updateSilentAppRestoreEnabled(it) },
                        onUpdateNetworkMode = { viewModel.updateNetworkMode(it) },
                        onUpdateLowDataMode = { viewModel.updateLowDataMode(it) },
                        onCheckForUpdates = {
                            dismissedUpdateVersion = null
                            viewModel.checkForAppUpdates()
                        },
                        onInstallLocalApkUri = { uri -> viewModel.installLocalUpdateApk(uri) },
                        isCheckingUpdate = isCheckingUpdate,
                        appUpdateInfo = appUpdateInfo,
                        onDismissUpdateInfo = { viewModel.clearAppUpdateInfo() },
                        onSaveVaultRecoveryKey = { secret, type -> viewModel.saveVaultRecoveryKey(secret, type) },
                        onExportMasterIndex = { secret -> viewModel.exportMasterIndexNow(secret) },
                        onRestoreMasterIndex = { secret -> viewModel.restoreFromLocalMasterIndex(secret) },
                        openCacheCleanerNonce = openSettingsCacheCleanerNonce
                    )
                }

                composable<RouteLockedFolder> {
                    LockedFolderScreen(
                        hasPinConfigured = settings.hasPinConfigured,
                        biometricPreferred = settings.appLockBiometricPreferred,
                        lockedFiles = lockedCloudEntries,
                        lockedPhotos = lockedGalleryItems,
                        unlockedCloudFiles = cloudVaultEntries,
                        onVerifyPin = { pin -> viewModel.verifyAndUnlockWithPin(pin) },
                        onOpenFile = { entry ->
                            if (entry.verificationStatus == "LOCAL_LOCKED") {
                                viewModel.openCloudVaultEntryWithPassword(entry, viewModel.resolveSavedVaultPassword())
                            } else {
                                val pw = viewModel.resolveSavedVaultPassword()
                                if (pw.isNotBlank()) viewModel.openCloudVaultEntryWithPassword(entry, pw)
                                else pendingVaultPasswordAction = entry to false
                            }
                        },
                        onOpenPhoto = { media ->
                            viewModel.openGalleryMediaItem(media, lockedGalleryItems) { entry ->
                                pendingVaultPasswordAction = entry to false
                            }
                        },
                        onUnlockFile = { entry -> viewModel.toggleCloudLocked(entry) },
                        onUnlockPhoto = { media -> viewModel.toggleGalleryLocked(media) },
                        onImportPhotos = { uris -> viewModel.importPhotosToLockedFolder(uris) },
                        onImportDocuments = { uris -> viewModel.importDocumentsToLockedFolder(uris) },
                        onLockCloudEntries = { entries -> viewModel.bulkMoveCloudToLocked(entries) },
                        onRequestDeleteOriginalUris = requestDeleteOriginalGalleryUris,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<RouteTrash> {
                    TrashScreen(
                        trashedEntries = trashedCloudEntries,
                        onRestore = { entry -> viewModel.restoreCloudFromTrash(entry) },
                        onDeleteForever = { entry -> viewModel.deleteTrashedForever(entry) },
                        onEmptyTrash = { viewModel.emptyTrash() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<RouteOffline> {
                    OfflineFilesScreen(
                        offlineEntries = offlineCloudEntries,
                        autoPinFavoritesEnabled = settings.autoPinFavoritesOffline,
                        offlineBudgetBytes = settings.cacheLimitPreset.maxBytes,
                        onToggleAutoPinFavorites = { enabled -> viewModel.setAutoPinFavoritesOffline(enabled) },
                        onOpenEntry = { entry ->
                            val pw = viewModel.resolveSavedVaultPassword()
                            if (pw.isNotBlank()) viewModel.openCloudVaultEntryWithPassword(entry, pw)
                            else pendingVaultPasswordAction = entry to false
                        },
                        onUnpinEntry = { entry -> viewModel.unpinCloudFileOffline(entry) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<RouteCleaner> {
                    DuplicateCleanerScreen(
                        duplicateEntries = duplicateCloudEntries,
                        largestEntries = largestCloudEntries,
                        onOpenEntry = { entry ->
                            val pw = viewModel.resolveSavedVaultPassword()
                            if (pw.isNotBlank()) viewModel.openCloudVaultEntryWithPassword(entry, pw)
                            else pendingVaultPasswordAction = entry to false
                        },
                        onMoveToTrash = { entry -> viewModel.moveCloudToTrash(listOf(entry)) },
                        onRefresh = { viewModel.refreshCleanerScan() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<RouteAutoBackupSchedule> {
                    AutoBackupScheduleScreen(
                        settings = settings,
                        onSave = { mode, hour, minute, wifiOnly, chargingOnly, batteryNotLow, syncPhotosSameTime ->
                            viewModel.saveCloudScheduleConfig(
                                mode = mode,
                                hour = hour,
                                minute = minute,
                                wifiOnly = wifiOnly,
                                chargingOnly = chargingOnly,
                                batteryNotLow = batteryNotLow,
                                syncPhotosSameTime = syncPhotosSameTime
                            )
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<RouteTransferQueue> {
                    com.televault.aakif.ui.screens.TransferQueueScreen(
                        cloudProgress = cloudProgress,
                        backupRuns = cloudBackupRuns,
                        restoreQueue = restoreQueueItems,
                        onTogglePause = { viewModel.togglePauseCloudTransfer() },
                        onCancelActive = { viewModel.cancelCloudTransfer() },
                        onRetryAll = { viewModel.retryBackupQueue() },
                        onRetryRun = { run -> viewModel.retryBackupRun(run) },
                        onDismissRun = { run -> viewModel.dismissBackupRun(run) },
                        onRestoreRun = { run -> viewModel.openRestorePickerForRun(run) },
                        onRetryRestore = { item -> viewModel.retryRestoreQueueItem(item) },
                        onDismissRestore = { item -> viewModel.dismissRestoreQueueItem(item) },
                        onRetryFailedBanner = { viewModel.retryActiveOrLastFailedTransfer() },
                        onDismissFailedBanner = { viewModel.dismissFailedCloudProgress() },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
    }

    val pendingAppUpdate = appUpdateInfo
    if (pendingAppUpdate != null && dismissedUpdateVersion != pendingAppUpdate.latestVersion) {
        InAppUpdatePopupDialog(
            update = pendingAppUpdate,
            installState = appUpdateInstallState,
            onUpdateNow = { viewModel.downloadAndInstallAppUpdate(pendingAppUpdate) },
            onDismiss = {
                if (pendingAppUpdate.hasUpdate) {
                    dismissedUpdateVersion = pendingAppUpdate.latestVersion
                } else {
                    dismissedUpdateVersion = null
                    viewModel.clearAppUpdateInfo()
                }
            }
        )
    }

    val reclaimPrompt = freeUpSpacePrompt
    if (reclaimPrompt != null) {
        var cleanPhoneCopies by remember(reclaimPrompt) { mutableStateOf(reclaimPrompt.items.isNotEmpty()) }
        var trashDuplicates by remember(reclaimPrompt) { mutableStateOf(reclaimPrompt.duplicateEntries.isNotEmpty()) }
        val selectedReclaimBytes =
            (if (cleanPhoneCopies) reclaimPrompt.totalBytes else 0L) +
                (if (trashDuplicates) reclaimPrompt.duplicateBytes else 0L)

        AlertDialog(
            onDismissRequest = { viewModel.dismissFreeUpSpacePrompt() },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CleaningServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Backup complete — cleanup ready") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Reclaim up to ${Formatters.formatBytes(reclaimPrompt.totalBytes + reclaimPrompt.duplicateBytes)} safely without losing any original files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (reclaimPrompt.items.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { cleanPhoneCopies = !cleanPhoneCopies }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Checkbox(
                                    checked = cleanPhoneCopies,
                                    onCheckedChange = { cleanPhoneCopies = it }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Free up phone copies (${reclaimPrompt.items.size})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(reclaimPrompt.totalBytes)} • Verified in Telegram Saved Messages",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (reclaimPrompt.duplicateEntries.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { trashDuplicates = !trashDuplicates }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Checkbox(
                                    checked = trashDuplicates,
                                    onCheckedChange = { trashDuplicates = it }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Trash duplicate backups (${reclaimPrompt.duplicateEntries.size})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${Formatters.formatBytes(reclaimPrompt.duplicateBytes)} • Keeps newest copy & moves extras to 30-day Trash",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = cleanPhoneCopies || trashDuplicates,
                    onClick = {
                        viewModel.dismissFreeUpSpacePrompt()
                        if (trashDuplicates && reclaimPrompt.duplicateEntries.isNotEmpty()) {
                            viewModel.trashPostBackupDuplicates(reclaimPrompt.duplicateEntries)
                        }
                        if (cleanPhoneCopies && reclaimPrompt.items.isNotEmpty()) {
                            requestFreeUpDeviceSpace(reclaimPrompt.items)
                        }
                    },
                    modifier = Modifier.testTag("post_backup_free_up_button")
                ) {
                    Text(
                        if (selectedReclaimBytes > 0L) "Clean (${Formatters.formatBytes(selectedReclaimBytes)})"
                        else "Clean Selected"
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (reclaimPrompt.duplicateEntries.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                viewModel.dismissFreeUpSpacePrompt()
                                viewModel.refreshCleanerScan()
                                navController.navigate(RouteCleaner) { launchSingleTop = true }
                            }
                        ) {
                            Text("Review")
                        }
                    }
                    TextButton(
                        onClick = { viewModel.dismissFreeUpSpacePrompt() },
                        modifier = Modifier.testTag("post_backup_free_up_dismiss")
                    ) {
                        Text("Not Now")
                    }
                }
            }
        )
    }
}

@Composable
private fun DrawerCardDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        modifier = Modifier.padding(start = 70.dp, end = 16.dp)
    )
}

@Composable
private fun TeleVaultDrawerRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val tokens = LocalAppDesignTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(if (selected) tokens.iconBoxBg.copy(alpha = 0.55f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        VaultTintedIconBox(
            icon = icon,
            containerColor = if (selected) MaterialTheme.colorScheme.primary else tokens.iconBoxBg,
            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
    }
}
