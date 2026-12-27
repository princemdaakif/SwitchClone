package com.televault.aakif.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.televault.aakif.backup.AppDataBackupManager
import com.televault.aakif.backup.AppDataBackupTarget
import com.televault.aakif.backup.ArchiveInspectorHelper
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.BackupAppEntry
import com.televault.aakif.backup.BackupEngine
import com.televault.aakif.backup.BackupScheduleMode
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupEngine
import com.televault.aakif.backup.CloudBackupManifest
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudRestoreManager
import com.televault.aakif.backup.CloudTransferManager
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.DailyPhotosBackupWorker
import com.televault.aakif.backup.RestoreQueueEntry
import com.televault.aakif.backup.TransferCommandHandler
import com.televault.aakif.backup.TransferDirection
import com.televault.aakif.backup.TransferQueueStatus
import com.televault.aakif.backup.DetectedMasterIndexInfo
import com.televault.aakif.backup.DiagnosticLogBuffer
import com.televault.aakif.backup.DirectTelegramMtprotoManager
import com.televault.aakif.backup.EncryptedVaultPrefs
import com.televault.aakif.backup.ExtrasBackupSummary
import com.televault.aakif.backup.InstalledAppCandidate
import com.televault.aakif.backup.KeystorePassphraseVault
import com.televault.aakif.backup.MasterIndexRecoveryEngine
import com.televault.aakif.backup.MediaIndexSyncEngine
import com.televault.aakif.backup.NetworkAdaptationEngine
import com.televault.aakif.backup.ParallelChunkDownloader
import com.televault.aakif.backup.PendingCloudActionQueue
import com.televault.aakif.backup.PerAppBackupConfig
import com.televault.aakif.backup.PersonalBackupSummary
import com.televault.aakif.backup.RestoreReportSummary
import com.televault.aakif.backup.SavedMessagesLibraryCategory
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.SystemSettingsRestoreSelection
import com.televault.aakif.backup.TeleVaultStreamHelper
import com.televault.aakif.backup.TeleVaultStreamRegistry
import com.televault.aakif.backup.TeleVaultStreamSession
import com.televault.aakif.backup.TelegramBackupWorker
import com.televault.aakif.backup.TelegramChunkPreset
import com.televault.aakif.backup.TelegramCloudClient
import com.televault.aakif.backup.TelegramMtprotoAuthStage
import com.televault.aakif.backup.TelegramMtprotoAuthUiState
import com.televault.aakif.backup.TelegramRemoteBackupSummary
import com.televault.aakif.backup.ThumbnailHelper
import com.televault.aakif.backup.TransferNotificationHelper
import com.televault.aakif.backup.UnifiedAppBackupCandidate
import com.televault.aakif.backup.VaultCacheManager
import com.televault.aakif.backup.WhatsAppInstallationInfo
import com.televault.aakif.data.clone.CloneDataHelpers
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.CloudFolderEntity
import com.televault.aakif.data.local.CloudRestoreRunEntity
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.data.local.SafFolderEntity
import com.televault.aakif.data.local.SettingsRepository
import com.televault.aakif.data.model.AppLanguage
import com.televault.aakif.data.model.CacheLimitPreset
import com.televault.aakif.data.model.DriveSortOrder
import com.televault.aakif.data.model.DriveViewMode
import com.televault.aakif.data.model.MediaSyncState
import com.televault.aakif.data.model.NetworkPerformanceMode
import com.televault.aakif.data.model.PhotoAlbumFilter
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.data.model.ThemeAccentPreset
import com.televault.aakif.data.model.ThemeMode
import com.televault.aakif.data.model.WhatsAppBackupSchedule
import com.televault.aakif.permissions.PermissionItemUi
import com.televault.aakif.permissions.PermissionManager
import com.televault.aakif.system.TeleVaultStatusWidget
import com.televault.aakif.ui.screens.ActiveMediaViewer
import com.televault.aakif.ui.screens.AudioPlayerState
import com.televault.aakif.ui.screens.AudioTrackItem
import com.televault.aakif.ui.screens.LocalStorageItem
import com.televault.aakif.ui.screens.PhotoViewerItem
import com.televault.aakif.util.AppUpdateInfo
import com.televault.aakif.util.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val settingsRepo = SettingsRepository(context)
    private val db = AppDatabase.getInstance(context)
    private val cloudDao = db.cloudBackupDao()
    private val vaultDao = db.cloudVaultDao()
    private val galleryDao = db.galleryMediaDao()

    private val telegramClient = TelegramCloudClient()
    private val cloudBackupEngine = CloudBackupEngine(context, telegramClient)
    private val cloudRestoreManager = CloudRestoreManager(context, telegramClient)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val setupCompletedState: StateFlow<Boolean?> = settingsRepo.settingsFlow
        .map<AppSettings, Boolean?> { it.setupCompleted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _onboardingCompleted = MutableStateFlow(EncryptedVaultPrefs.isOnboardingCompleted(context))
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    private val _needsVaultPasswordForAccount = MutableStateFlow(false)
    val needsVaultPasswordForAccount: StateFlow<Boolean> = _needsVaultPasswordForAccount.asStateFlow()

    private val _appUnlocked = MutableStateFlow(false)
    val appUnlocked: StateFlow<Boolean> = _appUnlocked.asStateFlow()

    private val _permissions = MutableStateFlow<List<PermissionItemUi>>(emptyList())
    val permissions: StateFlow<List<PermissionItemUi>> = _permissions.asStateFlow()

    private val _shizukuStatus = MutableStateFlow(ShizukuEngineStatus())
    val shizukuStatus: StateFlow<ShizukuEngineStatus> = _shizukuStatus.asStateFlow()

    val backupAccessMode: StateFlow<BackupAccessMode> = _shizukuStatus
        .map { it.activeMode }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BackupAccessMode.STANDARD_NON_ROOT)

    private val _backupApps = MutableStateFlow<List<BackupAppEntry>>(emptyList())
    private val _backupSearchQuery = MutableStateFlow("")
    val backupSearchQuery: StateFlow<String> = _backupSearchQuery.asStateFlow()

    private val _includeSystemAppsInBackup = MutableStateFlow(false)
    val includeSystemAppsInBackup: StateFlow<Boolean> = _includeSystemAppsInBackup.asStateFlow()

    val filteredBackupApps: StateFlow<List<BackupAppEntry>> = combine(
        _backupApps, _backupSearchQuery
    ) { list, q ->
        val term = q.trim().lowercase()
        if (term.isEmpty()) list
        else list.filter {
            it.appName.lowercase().contains(term) || it.packageName.lowercase().contains(term)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedBackupPackages = MutableStateFlow<Set<String>>(emptySet())
    val selectedBackupPackages: StateFlow<Set<String>> = _selectedBackupPackages.asStateFlow()

    private val _personalBackupSummary = MutableStateFlow(PersonalBackupSummary())
    val personalBackupSummary: StateFlow<PersonalBackupSummary> = _personalBackupSummary.asStateFlow()

    private val _extrasBackupSummary = MutableStateFlow(ExtrasBackupSummary())
    val extrasBackupSummary: StateFlow<ExtrasBackupSummary> = _extrasBackupSummary.asStateFlow()

    private val _whatsappInstallations = MutableStateFlow<List<WhatsAppInstallationInfo>>(emptyList())
    val whatsappInstallations: StateFlow<List<WhatsAppInstallationInfo>> = _whatsappInstallations.asStateFlow()

    private val _installedAppCandidates = MutableStateFlow<List<InstalledAppCandidate>>(emptyList())
    val installedAppCandidates: StateFlow<List<InstalledAppCandidate>> = _installedAppCandidates.asStateFlow()

    private val _unifiedAppCandidates = MutableStateFlow<List<UnifiedAppBackupCandidate>>(emptyList())
    val unifiedAppCandidates: StateFlow<List<UnifiedAppBackupCandidate>> = _unifiedAppCandidates.asStateFlow()

    val appDataTargets: StateFlow<List<AppDataBackupTarget>> = settings
        .map { AppDataBackupManager.decodeTargets(it.appDataTargetsJson) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val perAppConfigs: StateFlow<Map<String, PerAppBackupConfig>> = settings
        .map { AppDataBackupManager.decodePerAppConfigs(it.perAppBackupConfigsJson) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _isScanningBackups = MutableStateFlow(false)
    val isScanningBackups: StateFlow<Boolean> = _isScanningBackups.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _backupBusyMessage = MutableStateFlow<String?>(null)
    val backupBusyMessage: StateFlow<String?> = _backupBusyMessage.asStateFlow()

    private val _localBackupStorageBytes = MutableStateFlow(0L)
    val localBackupStorageBytes: StateFlow<Long> = _localBackupStorageBytes.asStateFlow()

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    private val _thumbnailCacheBytes = MutableStateFlow(0L)
    val thumbnailCacheBytes: StateFlow<Long> = _thumbnailCacheBytes.asStateFlow()

    private val _streamCacheBytes = MutableStateFlow(0L)
    val streamCacheBytes: StateFlow<Long> = _streamCacheBytes.asStateFlow()

    private val _workCacheBytes = MutableStateFlow(0L)
    val workCacheBytes: StateFlow<Long> = _workCacheBytes.asStateFlow()

    private val _updatesCacheBytes = MutableStateFlow(0L)
    val updatesCacheBytes: StateFlow<Long> = _updatesCacheBytes.asStateFlow()

    private val _optimisticVaultOverrides = MutableStateFlow<Map<String, CloudVaultEntryEntity>>(emptyMap())
    private val _optimisticTrashedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _optimisticFolders = MutableStateFlow<List<CloudFolderEntity>>(emptyList())

    // Zero-loading Room-backed Vault & Gallery timelines layered with 0ms optimistic state
    val cloudVaultEntries: StateFlow<List<CloudVaultEntryEntity>> = combine(
        vaultDao.observeAll(),
        _optimisticVaultOverrides,
        _optimisticTrashedIds
    ) { persisted, overrides, trashed ->
        if (overrides.isEmpty() && trashed.isEmpty()) {
            persisted
        } else {
            persisted.mapNotNull { entry ->
                if (entry.backupId in trashed) null else (overrides[entry.backupId] ?: entry)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cloudVirtualFolders: StateFlow<List<CloudFolderEntity>> = combine(
        vaultDao.observeFolders(),
        _optimisticFolders
    ) { persisted, optimistic ->
        if (optimistic.isEmpty()) persisted
        else (persisted + optimistic).distinctBy { it.folderPath }.sortedBy { it.displayName }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val galleryMediaItems: StateFlow<List<GalleryMediaEntity>> = galleryDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lockedCloudEntries: StateFlow<List<CloudVaultEntryEntity>> = vaultDao.observeLocked()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lockedGalleryItems: StateFlow<List<GalleryMediaEntity>> = galleryDao.observeLocked()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    data class FreeUpSpacePrompt(
        val items: List<GalleryMediaEntity>,
        val totalBytes: Long,
        val duplicateEntries: List<CloudVaultEntryEntity> = emptyList(),
        val duplicateBytes: Long = 0L
    )

    private val _freeUpSpacePrompt = MutableStateFlow<FreeUpSpacePrompt?>(null)
    val freeUpSpacePrompt: StateFlow<FreeUpSpacePrompt?> = _freeUpSpacePrompt.asStateFlow()

    fun dismissFreeUpSpacePrompt() { _freeUpSpacePrompt.value = null }

    fun trashPostBackupDuplicates(duplicates: List<CloudVaultEntryEntity>) {
        if (duplicates.isEmpty()) return
        moveCloudToTrash(duplicates)
        refreshCleanerScan()
    }

    private suspend fun checkAndOfferFreeUpSpace() {
        val (verified, removableDuplicates) = withContext(Dispatchers.IO) {
            val localVerified = galleryDao.getVerifiedBackedUpLocalItems()
            val allDups = vaultDao.findDuplicateEntries()
            val extras = allDups
                .groupBy { it.sha256 }
                .values
                .flatMap { group -> group.sortedByDescending { it.dateModifiedMillis }.drop(1) }
            localVerified to extras
        }
        val localTotal = verified.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val dupTotal = removableDuplicates.sumOf { it.totalPlainSizeBytes.coerceAtLeast(0L) }
        if ((verified.isNotEmpty() && localTotal > 0L) || removableDuplicates.isNotEmpty()) {
            _freeUpSpacePrompt.value = FreeUpSpacePrompt(
                items = verified,
                totalBytes = localTotal,
                duplicateEntries = removableDuplicates,
                duplicateBytes = dupTotal
            )
        }
    }

    val trashedCloudEntries: StateFlow<List<CloudVaultEntryEntity>> = vaultDao.observeTrashed()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val offlineCloudEntries: StateFlow<List<CloudVaultEntryEntity>> = vaultDao.observeOffline()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _duplicateCloudEntries = MutableStateFlow<List<CloudVaultEntryEntity>>(emptyList())
    val duplicateCloudEntries: StateFlow<List<CloudVaultEntryEntity>> = _duplicateCloudEntries.asStateFlow()

    private val _largestCloudEntries = MutableStateFlow<List<CloudVaultEntryEntity>>(emptyList())
    val largestCloudEntries: StateFlow<List<CloudVaultEntryEntity>> = _largestCloudEntries.asStateFlow()

    val deviceModelsInBackups: StateFlow<List<String>> = combine(
        cloudVaultEntries, settings
    ) { entries, s ->
        val current = s.deviceName.trim()
        buildList {
            if (current.isNotBlank()) add(current)
            entries.map { it.deviceModel.trim() }
                .filter { it.isNotBlank() && it != current }
                .distinct()
                .sorted()
                .forEach { add(it) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isSyncingGallery = MutableStateFlow(false)
    val isSyncingGallery: StateFlow<Boolean> = _isSyncingGallery.asStateFlow()

    private val _photoAlbumFilter = MutableStateFlow(PhotoAlbumFilter.ALL)
    val photoAlbumFilter: StateFlow<PhotoAlbumFilter> = _photoAlbumFilter.asStateFlow()

    private val _activeMediaViewer = MutableStateFlow<ActiveMediaViewer?>(null)
    val activeMediaViewer: StateFlow<ActiveMediaViewer?> = _activeMediaViewer.asStateFlow()

    private val _audioPlayerState = MutableStateFlow<AudioPlayerState?>(null)
    val audioPlayerState: StateFlow<AudioPlayerState?> = _audioPlayerState.asStateFlow()

    private val _detectedRemoteMasterIndex = MutableStateFlow<DetectedMasterIndexInfo?>(null)
    val detectedRemoteMasterIndex: StateFlow<DetectedMasterIndexInfo?> = _detectedRemoteMasterIndex.asStateFlow()

    private val _offlinePinnedBytes = MutableStateFlow(0L)
    val offlinePinnedBytes: StateFlow<Long> = _offlinePinnedBytes.asStateFlow()

    @Volatile
    private var sessionDecryptPassword: String = ""

    @Volatile
    private var lastBackgroundedAtMillis: Long = 0L

    companion object {
        private const val APP_LOCK_GRACE_PERIOD_MS = 120_000L
    }

    private val _selectedCloudCategories = MutableStateFlow(
        setOf(
            CloudBackupCategory.SYSTEM_SETTINGS,
            CloudBackupCategory.DISPLAY_SETTINGS,
            CloudBackupCategory.SOUND_SETTINGS,
            CloudBackupCategory.WALLPAPER,
            CloudBackupCategory.CONTACTS,
            CloudBackupCategory.SMS,
            CloudBackupCategory.CALL_LOGS,
            CloudBackupCategory.DOCUMENTS,
            CloudBackupCategory.PDFS,
            CloudBackupCategory.PHOTOS,
            CloudBackupCategory.APPS_LIST
        )
    )
    val selectedCloudCategories: StateFlow<Set<CloudBackupCategory>> = _selectedCloudCategories.asStateFlow()

    val safFolders: StateFlow<List<SafFolderEntity>> = cloudDao.observeSafFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cloudBackupRuns: StateFlow<List<CloudBackupRunEntity>> = cloudDao.observeBackupRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cloudRestoreRuns: StateFlow<List<CloudRestoreRunEntity>> = cloudDao.observeRestoreRuns()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _pickedCloudFileUris = MutableStateFlow<List<String>>(emptyList())
    val pickedCloudFileUris: StateFlow<List<String>> = _pickedCloudFileUris.asStateFlow()

    private val _cloudProgress = MutableStateFlow(CloudBackupProgressState())
    val cloudProgress: StateFlow<CloudBackupProgressState> = _cloudProgress.asStateFlow()

    val restoreQueueItems: StateFlow<List<RestoreQueueEntry>> = CloudTransferManager.restoreQueue

    @Volatile
    private var lastFailedTransferDirection: TransferDirection = TransferDirection.BACKUP

    private val _telegramAuthUiState = MutableStateFlow(TelegramMtprotoAuthUiState())
    val telegramAuthUiState: StateFlow<TelegramMtprotoAuthUiState> = _telegramAuthUiState.asStateFlow()

    private val _remoteBackups = MutableStateFlow<List<TelegramRemoteBackupSummary>>(emptyList())
    val remoteBackups: StateFlow<List<TelegramRemoteBackupSummary>> = _remoteBackups.asStateFlow()

    private val _isLoadingDrive = MutableStateFlow(false)
    val isLoadingDrive: StateFlow<Boolean> = _isLoadingDrive.asStateFlow()

    // Drive browser state
    private val _driveSearchQuery = MutableStateFlow("")
    val driveSearchQuery: StateFlow<String> = _driveSearchQuery.asStateFlow()

    private val _driveCategoryFilter = MutableStateFlow(SavedMessagesLibraryCategory.TELEVAULT_BACKUPS)
    val driveCategoryFilter: StateFlow<SavedMessagesLibraryCategory> = _driveCategoryFilter.asStateFlow()

    private val _driveViewMode = MutableStateFlow(DriveViewMode.LIST)
    val driveViewMode: StateFlow<DriveViewMode> = _driveViewMode.asStateFlow()

    private val _driveSortOrder = MutableStateFlow(DriveSortOrder.DATE_DESC)
    val driveSortOrder: StateFlow<DriveSortOrder> = _driveSortOrder.asStateFlow()

    private val _selectedDriveBackupIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedDriveBackupIds: StateFlow<Set<String>> = _selectedDriveBackupIds.asStateFlow()

    private val _unlockedManifestForRestore = MutableStateFlow<CloudBackupManifest?>(null)
    val unlockedManifestForRestore: StateFlow<CloudBackupManifest?> = _unlockedManifestForRestore.asStateFlow()

    private val _lastRestoreReport = MutableStateFlow<RestoreReportSummary?>(null)
    val lastRestoreReport: StateFlow<RestoreReportSummary?> = _lastRestoreReport.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    private val _appUpdateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val appUpdateInfo: StateFlow<AppUpdateInfo?> = _appUpdateInfo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    val cloudStorageUsedBytes: StateFlow<Long> = combine(
        _remoteBackups, cloudBackupRuns, settings
    ) { remote, runs, s ->
        when {
            remote.isNotEmpty() -> remote.sumOf { it.totalEncryptedBytes }
            runs.isNotEmpty() -> runs.filter { it.status == "COMPLETED" }.sumOf { it.encryptedSizeBytes }
            else -> s.cloudStorageUsedBytes
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    init {
        DirectTelegramMtprotoManager.attachContext(context)
        CloudTransferManager.registerHandler(object : TransferCommandHandler {
            override fun pauseActive() { setTransferPaused(true) }
            override fun resumeActive() { setTransferPaused(false) }
            override fun togglePauseActive() { togglePauseCloudTransfer() }
            override fun retryTransfer(id: String, direction: TransferDirection) {
                if (direction == TransferDirection.RESTORE) {
                    retryRestoreQueueById(id)
                } else {
                    viewModelScope.launch {
                        val run = withContext(Dispatchers.IO) { cloudDao.getBackupRun(id) }
                        if (run != null) retryBackupRun(run) else retryBackupQueue()
                    }
                }
            }
            override fun retryAll() { retryBackupQueue() }
            override fun cancelActive() { cancelCloudTransfer() }
        })
        DirectTelegramMtprotoManager.onAuthProgressListener = { msg ->
            val current = _telegramAuthUiState.value
            val busy = current.stage == TelegramMtprotoAuthStage.SENDING_CODE ||
                current.stage == TelegramMtprotoAuthStage.VERIFYING_OTP ||
                current.stage == TelegramMtprotoAuthStage.VERIFYING_2FA
            if (busy) {
                _telegramAuthUiState.value = current.copy(progressMessage = msg)
            }
        }
        // Fast path: read cached settings & unseal saved vault key without blocking first frame
        viewModelScope.launch(Dispatchers.IO) {
            val s = settingsRepo.settingsFlow.first()
            // Migrate legacy setupCompleted users so existing users never see the first-launch tour again
            if (s.setupCompleted && !EncryptedVaultPrefs.isOnboardingCompleted(context)) {
                EncryptedVaultPrefs.setOnboardingCompleted(context, true)
                _onboardingCompleted.value = true
            }
            if (!s.appLockEnabled || !s.hasPinConfigured) {
                _appUnlocked.value = true
            }
            val accountId = resolveEffectiveTelegramUserId(s.telegramUserId, s.telegramPhoneMasked, s.telegramChatLabel)
            if (accountId.isNotBlank()) {
                val perAccountChars = EncryptedVaultPrefs.loadVaultKeyForAccount(context, accountId)
                if (perAccountChars != null && perAccountChars.isNotEmpty()) {
                    val restored = String(perAccountChars)
                    perAccountChars.fill('\u0000')
                    if (restored.isNotBlank()) {
                        sessionDecryptPassword = restored
                        _needsVaultPasswordForAccount.value = false
                        if (!s.vaultRecoveryConfigured) {
                            val recoveryType = EncryptedVaultPrefs.getRecoveryTypeForAccount(context, accountId)
                            settingsRepo.saveVaultRecoverySecret(restored, recoveryType)
                        }
                    }
                }
            }
            val sealedSecret = s.sealedSchedulePassphrase.ifBlank { s.sealedMasterRecoverySecret }
            if (sealedSecret.isNotBlank() && sessionDecryptPassword.isBlank()) {
                val restoredChars = KeystorePassphraseVault.unsealForSchedule(sealedSecret)
                if (restoredChars != null && restoredChars.isNotEmpty()) {
                    val restored = String(restoredChars)
                    restoredChars.fill('\u0000')
                    if (restored.isNotBlank()) {
                        sessionDecryptPassword = restored
                        if (accountId.isNotBlank()) {
                            val charsCopy = restored.toCharArray()
                            EncryptedVaultPrefs.saveVaultKeyForAccount(context, accountId, charsCopy, s.vaultRecoveryType)
                            charsCopy.fill('\u0000')
                        }
                    }
                }
            }
            // Defer non-critical checks/scans until after first frame paints for instant cold start
            delay(180L)
            refreshPermissions()
            refreshEngineStatus()
            refreshStorageMetrics()
            refreshAppDataBackups()
            refreshGalleryAndVaultIndex(remoteList = emptyList())
            purgeExpiredTrash()
            refreshCleanerScan()
            if (s.telegramLinked) {
                refreshRemoteBackups()
            }
            TeleVaultStatusWidget.refreshAll(context, s.lastBackupTimestampMillis, s.telegramLinked)
        }
    }

    private fun resolveEffectiveTelegramUserId(
        userId: String,
        phoneMasked: String,
        accountLabel: String
    ): String {
        val clean = userId.trim()
        if (clean.isNotBlank()) return clean
        val seed = phoneMasked.trim().ifBlank { accountLabel.trim() }
        return if (seed.isNotBlank()) EncryptedVaultPrefs.deriveDeterministicAccountId(seed) else ""
    }

    fun clearUiNotice() { _uiNotice.value = null }
    fun postNotice(message: String) { _uiNotice.value = message }

    fun refreshPermissions() {
        _permissions.value = PermissionManager.evaluateAllPermissions(context)
    }

    fun refreshEngineStatus() {
        viewModelScope.launch {
            _shizukuStatus.value = BackupEngine.inspectEngineStatus(context)
        }
    }

    fun markSetupCompleted(done: Boolean) {
        if (done) {
            EncryptedVaultPrefs.setOnboardingCompleted(context, true)
            _onboardingCompleted.value = true
        }
        viewModelScope.launch { settingsRepo.setSetupCompleted(done) }
    }

    fun markOnboardingTourCompleted() {
        EncryptedVaultPrefs.setOnboardingCompleted(context, true)
        _onboardingCompleted.value = true
    }

    // -------------------------------------------------------------------------
    // Security & App Lock
    // -------------------------------------------------------------------------
    fun verifyAndUnlockWithPin(pin: String): Boolean {
        val ok = settingsRepo.verifyPin(settings.value, pin)
        if (ok) _appUnlocked.value = true
        return ok
    }

    fun unlockViaBiometric() { _appUnlocked.value = true }

    fun onAppBackgrounded() {
        lastBackgroundedAtMillis = System.currentTimeMillis()
    }

    fun onAppForegrounded() {
        val s = settings.value
        if (s.telegramLinked && s.telegramSessionToken.isNotBlank() && NetworkAdaptationEngine.isOnline(context)) {
            viewModelScope.launch(Dispatchers.IO) {
                PendingCloudActionQueue.flush(
                    context = context,
                    telegramClient = telegramClient,
                    backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                    sessionToken = s.telegramSessionToken
                )
            }
        }
        if (!s.appLockEnabled || !s.hasPinConfigured) {
            _appUnlocked.value = true
            lastBackgroundedAtMillis = 0L
            return
        }
        val bgAt = lastBackgroundedAtMillis
        if (bgAt > 0L && (System.currentTimeMillis() - bgAt) > APP_LOCK_GRACE_PERIOD_MS) {
            _appUnlocked.value = false
        }
        lastBackgroundedAtMillis = 0L
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !settings.value.hasPinConfigured) {
                _uiNotice.value = "Set a 4–6 digit PIN first to enable App Lock."
                return@launch
            }
            settingsRepo.setAppLockEnabled(enabled)
            _uiNotice.value = if (enabled) "App Lock enabled" else "App Lock disabled"
        }
    }

    fun setAppLockPin(pin: String) {
        viewModelScope.launch {
            settingsRepo.setAppLockPin(pin)
            _appUnlocked.value = true
            _uiNotice.value = "App Lock PIN saved securely"
        }
    }

    fun setAppLockBiometricPreferred(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAppLockBiometricPreferred(enabled) }
    }

    // -------------------------------------------------------------------------
    // Appearance & Preferences (Single Source of Truth)
    // -------------------------------------------------------------------------
    fun updateDeviceName(name: String) {
        viewModelScope.launch {
            settingsRepo.setDeviceName(name)
            _uiNotice.value = "Device name updated"
        }
    }

    fun updateThemeMode(mode: ThemeMode) { viewModelScope.launch { settingsRepo.setThemeMode(mode) } }
    fun updateAccentPreset(preset: ThemeAccentPreset) { viewModelScope.launch { settingsRepo.setAccentPreset(preset) } }
    fun updateCustomAccentArgb(argb: Long) { viewModelScope.launch { settingsRepo.setCustomAccentArgb(argb) } }
    fun updateDynamicColor(enabled: Boolean) { viewModelScope.launch { settingsRepo.setDynamicColorEnabled(enabled) } }
    fun updateFontScale(scale: Float) { viewModelScope.launch { settingsRepo.setFontScale(scale) } }
    fun updateCompactUi(compact: Boolean) { viewModelScope.launch { settingsRepo.setCompactUi(compact) } }
    fun updateAnimationsEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepo.setAnimationsEnabled(enabled) } }
    fun updateAppLanguage(lang: AppLanguage) { viewModelScope.launch { settingsRepo.setAppLanguage(lang) } }
    fun updateNotificationsEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepo.setNotificationsEnabled(enabled) } }
    fun updateSoundHapticsEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepo.setSoundHapticsEnabled(enabled) } }
    fun updateHideSensitivePreviews(hide: Boolean) { viewModelScope.launch { settingsRepo.setHideSensitivePreviews(hide) } }
    fun updateAutoVerifySha256(enabled: Boolean) { viewModelScope.launch { settingsRepo.setAutoVerifySha256(enabled) } }
    fun updateParallelThreads(count: Int) { viewModelScope.launch { settingsRepo.setParallelThreads(count) } }
    fun updateSmooth120HzEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepo.setSmooth120HzEnabled(enabled) } }
    fun updateSilentAppRestoreEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepo.setSilentAppRestoreEnabled(enabled) } }

    val appUpdateInstallState = UpdateChecker.installState

    private val autoAttemptedUpdateVersions = mutableSetOf<String>()
    private var lastAutoUpdateCheckMillis = 0L

    fun autoCheckForUpdatesOnLaunch(force: Boolean = false) {
        if (_isCheckingUpdate.value) return
        val now = System.currentTimeMillis()
        if (!force && lastAutoUpdateCheckMillis > 0L && (now - lastAutoUpdateCheckMillis) < 120_000L) return
        lastAutoUpdateCheckMillis = now
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            val res = UpdateChecker.checkForUpdates()
            _isCheckingUpdate.value = false
            res.onSuccess { info ->
                if (info.hasUpdate && autoAttemptedUpdateVersions.add(info.latestVersion)) {
                    _appUpdateInfo.value = info
                }
            }
        }
    }

    fun checkForAppUpdates() {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            UpdateChecker.resetInstallState()
            val res = UpdateChecker.checkForUpdates()
            _isCheckingUpdate.value = false
            res.onSuccess { info ->
                _appUpdateInfo.value = info
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Unable to check for updates"
            }
        }
    }

    fun downloadAndInstallAppUpdate(info: AppUpdateInfo) {
        viewModelScope.launch {
            if (!UpdateChecker.canInstallPackages(context)) {
                UpdateChecker.emitInstallState(
                    com.televault.aakif.util.ApkInstallState.Error(
                        "Enable 'Install unknown apps' for TeleVault, then tap Update Now again."
                    )
                )
                UpdateChecker.openInstallUnknownAppsSettings(context)
                return@launch
            }
            val dl = UpdateChecker.downloadUpdateApk(context, info)
            dl.onSuccess { apkFile ->
                UpdateChecker.installApkSilentlyInPlace(context, apkFile)
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Failed to download update APK"
            }
        }
    }

    fun installLocalUpdateApk(uri: Uri) {
        viewModelScope.launch {
            UpdateChecker.installLocalApkUri(context, uri)
                .onFailure { err ->
                    _uiNotice.value = err.message ?: "Unable to install update APK"
                }
        }
    }

    fun clearAppUpdateInfo() {
        _appUpdateInfo.value = null
        UpdateChecker.resetInstallState()
    }

    fun updateCloudSchedule(mode: BackupScheduleMode) {
        viewModelScope.launch {
            val s = settings.value
            settingsRepo.setCloudSchedule(mode)
            TelegramBackupWorker.schedule(
                context = context,
                mode = mode,
                wifiOnly = s.cloudWifiOnly,
                targetHour = s.cloudScheduleHour,
                targetMinute = s.cloudScheduleMinute,
                chargingOnly = s.cloudChargingOnly,
                batteryNotLow = s.cloudBatteryNotLow
            )
            _uiNotice.value = if (mode == BackupScheduleMode.OFF) {
                "Auto backup schedule turned off"
            } else {
                "Auto backup scheduled: ${mode.label}"
            }
        }
    }

    fun saveCloudScheduleConfig(
        mode: BackupScheduleMode,
        hour: Int,
        minute: Int,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        batteryNotLow: Boolean,
        syncPhotosSameTime: Boolean
    ) {
        viewModelScope.launch {
            settingsRepo.setCloudScheduleConfig(
                mode = mode,
                hour = hour,
                minute = minute,
                wifiOnly = wifiOnly,
                chargingOnly = chargingOnly,
                batteryNotLow = batteryNotLow
            )
            TelegramBackupWorker.schedule(
                context = context,
                mode = mode,
                wifiOnly = wifiOnly,
                targetHour = hour,
                targetMinute = minute,
                chargingOnly = chargingOnly,
                batteryNotLow = batteryNotLow
            )
            if (syncPhotosSameTime) {
                val mappedPhotoSchedule = when (mode) {
                    BackupScheduleMode.OFF -> PhotoBackupSchedule.OFF
                    BackupScheduleMode.EVERY_12_HOURS -> PhotoBackupSchedule.EVERY_6_HOURS
                    BackupScheduleMode.DAILY,
                    BackupScheduleMode.EVERY_3_DAYS,
                    BackupScheduleMode.WEEKLY -> PhotoBackupSchedule.DAILY
                }
                settingsRepo.setPhotoBackupSchedule(mappedPhotoSchedule)
                DailyPhotosBackupWorker.schedule(
                    context = context,
                    schedule = mappedPhotoSchedule,
                    wifiOnly = wifiOnly,
                    chargingOnly = chargingOnly,
                    batteryNotLow = batteryNotLow,
                    targetHour = hour,
                    targetMinute = minute
                )
            }
            val displayHour = if (hour % 12 == 0) 12 else hour % 12
            val amPm = if (hour < 12) "AM" else "PM"
            val formattedTime = "%d:%02d %s".format(displayHour, minute, amPm)
            _uiNotice.value = if (mode == BackupScheduleMode.OFF) {
                "Automatic backups paused"
            } else {
                "Scheduled ${mode.label.lowercase()} around $formattedTime"
            }
        }
    }

    fun updateCloudWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            settingsRepo.setCloudWifiOnly(wifiOnly)
            if (s.cloudScheduleMode != BackupScheduleMode.OFF) {
                TelegramBackupWorker.schedule(
                    context = context,
                    mode = s.cloudScheduleMode,
                    wifiOnly = wifiOnly,
                    targetHour = s.cloudScheduleHour,
                    targetMinute = s.cloudScheduleMinute,
                    chargingOnly = s.cloudChargingOnly,
                    batteryNotLow = s.cloudBatteryNotLow
                )
            }
        }
    }

    fun updateCloudIncremental(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setCloudIncremental(enabled) }
    }

    fun updateTelegramChunkPreset(preset: TelegramChunkPreset) {
        viewModelScope.launch { settingsRepo.setTelegramChunkPreset(preset) }
    }

    fun updateBackupNotifications(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setBackupNotifications(enabled) }
    }

    fun resetPreferencesToDefaults() {
        viewModelScope.launch {
            settingsRepo.resetAllPreferencesToDefaults()
            TelegramBackupWorker.schedule(context, BackupScheduleMode.OFF, true)
            _uiNotice.value = "Preferences reset to defaults"
        }
    }

    fun getSaveLocationDisplay(): String =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TeleVault").absolutePath

    fun getBackupDirectoryDisplay(): String = BackupEngine.getBackupRootDir(context).absolutePath

    fun refreshStorageMetrics() {
        viewModelScope.launch(Dispatchers.IO) {
            val backupDir = BackupEngine.getBackupRootDir(context)
            _localBackupStorageBytes.value = computeDirBytes(backupDir)
            _thumbnailCacheBytes.value = VaultCacheManager.thumbnailCacheBytes(context)
            _streamCacheBytes.value = VaultCacheManager.streamCacheBytes(context)
            _workCacheBytes.value = VaultCacheManager.workCacheBytes(context)
            _updatesCacheBytes.value = VaultCacheManager.updatesCacheBytes(context)
            _offlinePinnedBytes.value = VaultCacheManager.offlinePinnedBytes(context)
            _cacheBytes.value = computeDirBytes(context.cacheDir)
        }
    }

    fun clearAppCache() {
        clearCacheCategory(com.televault.aakif.backup.CacheCategory.ALL)
    }

    fun clearCacheCategory(category: com.televault.aakif.backup.CacheCategory) {
        viewModelScope.launch(Dispatchers.IO) {
            val before = when (category) {
                com.televault.aakif.backup.CacheCategory.THUMBNAILS -> VaultCacheManager.thumbnailCacheBytes(context)
                com.televault.aakif.backup.CacheCategory.STREAM_PREVIEWS -> VaultCacheManager.streamCacheBytes(context)
                com.televault.aakif.backup.CacheCategory.WORK_FILES -> VaultCacheManager.workCacheBytes(context)
                com.televault.aakif.backup.CacheCategory.UPDATES_TEMP -> VaultCacheManager.updatesCacheBytes(context)
                com.televault.aakif.backup.CacheCategory.ALL -> computeDirBytes(context.cacheDir)
            }
            VaultCacheManager.clearCategory(context, category)
            refreshStorageMetrics()
            _uiNotice.value = if (before > 0L) {
                "Cleared ${com.televault.aakif.util.Formatters.formatBytes(before)} • ${category.label} (cloud data untouched)"
            } else {
                "${category.label} is already empty"
            }
        }
    }

    fun updateCacheLimitPreset(preset: CacheLimitPreset) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setCacheLimitPreset(preset)
            VaultCacheManager.trimCachesToLimit(context, preset.maxBytes)
            enforceOfflineSmartCap(preset.maxBytes)
            refreshStorageMetrics()
            _uiNotice.value = "Cache limit set to ${preset.label}"
        }
    }

    fun setAutoPinFavoritesOffline(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.setAutoPinFavoritesOffline(enabled)
            if (enabled) {
                val favs = cloudVaultEntries.value.filter { it.isFavorite && !it.isAvailableOffline }
                favs.forEach { autoPinFavoriteIfWithinCap(it) }
            }
            refreshStorageMetrics()
            _uiNotice.value = if (enabled) {
                "Starred favorites will auto-cache offline within your smart cap"
            } else {
                "Auto-pin Favorites offline paused"
            }
        }
    }

    fun updateParallelDownloadStreams(streams: Int) {
        viewModelScope.launch { settingsRepo.setParallelDownloadStreams(streams) }
    }

    fun updateNetworkMode(mode: NetworkPerformanceMode) {
        viewModelScope.launch { settingsRepo.setNetworkMode(mode) }
    }

    fun updateLowDataMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setLowDataMode(enabled) }
    }

    // -------------------------------------------------------------------------
    // Local Backup & Shizuku Engine
    // -------------------------------------------------------------------------
    fun refreshBackupCenter() {
        if (_isScanningBackups.value) return
        viewModelScope.launch {
            _isScanningBackups.value = true
            try {
                val status = BackupEngine.inspectEngineStatus(context)
                _shizukuStatus.value = status
                _backupApps.value = BackupEngine.scanInstalledApps(context, _includeSystemAppsInBackup.value)
                _personalBackupSummary.value = BackupEngine.scanPersonalSummary(context)
                _extrasBackupSummary.value = BackupEngine.scanExtrasSummary(context)
                refreshStorageMetrics()
            } finally {
                _isScanningBackups.value = false
            }
        }
    }

    fun recheckEngineStatus(showNotice: Boolean = true) {
        viewModelScope.launch {
            val status = BackupEngine.inspectEngineStatus(context)
            _shizukuStatus.value = status
            if (showNotice) {
                _uiNotice.value = status.summaryLabel
            }
        }
    }

    // -------------------------------------------------------------------------
    // WhatsApp (Google Drive Style) & Third-Party App Data Backup / Restore
    // -------------------------------------------------------------------------
    fun refreshAppDataBackups() {
        viewModelScope.launch(Dispatchers.IO) {
            _whatsappInstallations.value = AppDataBackupManager.detectWhatsAppInstallations(context)
            _installedAppCandidates.value = AppDataBackupManager.listThirdPartyAppCandidates(context)
            val unified = AppDataBackupManager.listUnifiedApps(context)
            _unifiedAppCandidates.value = unified

            // Auto-preselect WhatsApp / WhatsApp Business once if config map is pristine
            val currentMap = AppDataBackupManager.decodePerAppConfigs(settings.value.perAppBackupConfigsJson)
            if (currentMap.isEmpty()) {
                val seeded = unified.filter { it.isWhatsApp }.associate { app ->
                    app.packageName to PerAppBackupConfig(
                        packageName = app.packageName,
                        label = app.appName,
                        enabled = true,
                        schedule = settings.value.whatsappSchedule,
                        includeVideosMedia = settings.value.whatsappIncludeVideos,
                        wifiOnly = settings.value.whatsappWifiOnly
                    )
                }
                if (seeded.isNotEmpty()) {
                    settingsRepo.setPerAppBackupConfigsJson(AppDataBackupManager.encodePerAppConfigs(seeded))
                }
            }
        }
    }

    fun toggleUnifiedAppEnabled(candidate: UnifiedAppBackupCandidate) {
        viewModelScope.launch {
            val map = AppDataBackupManager.decodePerAppConfigs(settings.value.perAppBackupConfigsJson).toMutableMap()
            val cur = map[candidate.packageName] ?: PerAppBackupConfig(
                packageName = candidate.packageName,
                label = candidate.appName,
                enabled = false,
                includeVideosMedia = !candidate.isWhatsApp || settings.value.whatsappIncludeVideos
            )
            map[candidate.packageName] = cur.copy(
                label = candidate.appName,
                enabled = !cur.enabled
            )
            settingsRepo.setPerAppBackupConfigsJson(AppDataBackupManager.encodePerAppConfigs(map))
        }
    }

    fun setAllUnifiedAppsEnabled(enableAll: Boolean) {
        viewModelScope.launch {
            val currentMap = AppDataBackupManager.decodePerAppConfigs(settings.value.perAppBackupConfigsJson).toMutableMap()
            _unifiedAppCandidates.value.forEach { candidate ->
                val cur = currentMap[candidate.packageName] ?: PerAppBackupConfig(
                    packageName = candidate.packageName,
                    label = candidate.appName
                )
                currentMap[candidate.packageName] = cur.copy(label = candidate.appName, enabled = enableAll)
            }
            settingsRepo.setPerAppBackupConfigsJson(AppDataBackupManager.encodePerAppConfigs(currentMap))
        }
    }

    fun updatePerAppConfig(
        candidate: UnifiedAppBackupCandidate,
        schedule: WhatsAppBackupSchedule,
        includeVideosMedia: Boolean,
        wifiOnly: Boolean,
        includeAppDataWhenShizuku: Boolean
    ) {
        viewModelScope.launch {
            val map = AppDataBackupManager.decodePerAppConfigs(settings.value.perAppBackupConfigsJson).toMutableMap()
            val cur = map[candidate.packageName] ?: PerAppBackupConfig(packageName = candidate.packageName, label = candidate.appName)
            map[candidate.packageName] = cur.copy(
                label = candidate.appName,
                schedule = schedule,
                includeVideosMedia = includeVideosMedia,
                wifiOnly = wifiOnly,
                includeAppDataWhenShizuku = includeAppDataWhenShizuku
            )
            settingsRepo.setPerAppBackupConfigsJson(AppDataBackupManager.encodePerAppConfigs(map))
            if (candidate.packageName == "com.whatsapp" || candidate.packageName == "com.whatsapp.w4b") {
                settingsRepo.setWhatsAppSchedule(schedule)
                settingsRepo.setWhatsAppIncludeVideos(includeVideosMedia)
                settingsRepo.setWhatsAppWifiOnly(wifiOnly)
            }
        }
    }

    fun backupSingleUnifiedApp(candidate: UnifiedAppBackupCandidate, password: String) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        rememberSessionDecryptPassword(password)
        val pwChars = password.toCharArray()
        viewModelScope.launch {
            val cfg = AppDataBackupManager.decodePerAppConfigs(s.perAppBackupConfigsJson)[candidate.packageName]
                ?: PerAppBackupConfig(packageName = candidate.packageName, label = candidate.appName, enabled = true)
            val itemsRes = AppDataBackupManager.collectUnifiedAppBackupItems(context, candidate, cfg, backupAccessMode.value)
            val items = itemsRes.getOrElse { err ->
                pwChars.fill('\u0000')
                _uiNotice.value = err.message ?: "Unable to stage ${candidate.appName}"
                return@launch
            }
            if (items.isEmpty()) {
                pwChars.fill('\u0000')
                _uiNotice.value = "No readable APK or data files found for ${candidate.appName}"
                return@launch
            }
            val safeName = candidate.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val archiveName = "App_${safeName}_${dateStamp}.zip"
            val res = cloudBackupEngine.performCloudBackup(
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                deviceName = s.deviceName,
                password = pwChars,
                selectedCategories = setOf(CloudBackupCategory.APPS_DATA, CloudBackupCategory.APPS_APK),
                incrementalOnly = true,
                wifiOnly = cfg.wifiOnly,
                pickedFileUris = emptyList(),
                accessMode = backupAccessMode.value,
                requestedChunkBytes = s.telegramChunkPreset.sizeBytes,
                customCollectedItems = archiveName to items
            ) { state -> _cloudProgress.value = state }
            pwChars.fill('\u0000')
            res.onSuccess { manifest ->
                val map = AppDataBackupManager.decodePerAppConfigs(settings.value.perAppBackupConfigsJson).toMutableMap()
                map[candidate.packageName] = cfg.copy(
                    label = candidate.appName,
                    enabled = true,
                    lastBackupMillis = manifest.createdAtMillis,
                    lastBackupBytes = manifest.plainArchiveSizeBytes,
                    lastBackupId = manifest.backupId
                )
                settingsRepo.setPerAppBackupConfigsJson(AppDataBackupManager.encodePerAppConfigs(map))
                refreshRemoteBackups()
                _uiNotice.value = "${candidate.appName} backed up (${manifest.itemCount} file(s))"
            }.onFailure { err ->
                _cloudProgress.value = _cloudProgress.value.copy(isRunning = false, stage = CloudTransferStage.FAILED, errorMessage = err.message)
                _uiNotice.value = err.message ?: "${candidate.appName} backup failed"
            }
        }
    }

    fun backupSelectedUnifiedAppsNow(password: String) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        val map = AppDataBackupManager.decodePerAppConfigs(s.perAppBackupConfigsJson)
        val targets = _unifiedAppCandidates.value.filter { map[it.packageName]?.enabled == true }
        if (targets.isEmpty()) {
            _uiNotice.value = "Select at least one app in Manage Apps first."
            return
        }
        rememberSessionDecryptPassword(password)
        viewModelScope.launch {
            var okCount = 0
            val updatedMap = map.toMutableMap()
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            targets.forEach { app ->
                val cfg = updatedMap[app.packageName] ?: PerAppBackupConfig(packageName = app.packageName, label = app.appName, enabled = true)
                val items = AppDataBackupManager.collectUnifiedAppBackupItems(context, app, cfg, backupAccessMode.value).getOrDefault(emptyList())
                if (items.isNotEmpty()) {
                    val safeName = app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val pwChars = password.toCharArray()
                    val res = cloudBackupEngine.performCloudBackup(
                        backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                        sessionToken = s.telegramSessionToken,
                        deviceName = s.deviceName,
                        password = pwChars,
                        selectedCategories = setOf(CloudBackupCategory.APPS_DATA, CloudBackupCategory.APPS_APK),
                        incrementalOnly = true,
                        wifiOnly = cfg.wifiOnly,
                        pickedFileUris = emptyList(),
                        accessMode = backupAccessMode.value,
                        requestedChunkBytes = s.telegramChunkPreset.sizeBytes,
                        customCollectedItems = "App_${safeName}_${dateStamp}.zip" to items
                    ) { state -> _cloudProgress.value = state }
                    pwChars.fill('\u0000')
                    res.onSuccess { manifest ->
                        okCount++
                        updatedMap[app.packageName] = cfg.copy(
                            lastBackupMillis = manifest.createdAtMillis,
                            lastBackupBytes = manifest.plainArchiveSizeBytes,
                            lastBackupId = manifest.backupId
                        )
                    }
                }
            }
            settingsRepo.setPerAppBackupConfigsJson(AppDataBackupManager.encodePerAppConfigs(updatedMap))
            refreshRemoteBackups()
            _uiNotice.value = "Backed up $okCount of ${targets.size} app(s)"
        }
    }

    fun restoreSingleUnifiedApp(candidate: UnifiedAppBackupCandidate, password: String) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        rememberSessionDecryptPassword(password)
        val pwChars = password.toCharArray()
        viewModelScope.launch {
            val map = AppDataBackupManager.decodePerAppConfigs(s.perAppBackupConfigsJson)
            val savedId = map[candidate.packageName]?.lastBackupId.orEmpty()
            val safePrefix = "App_${candidate.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}_"
            val entry = withContext(Dispatchers.IO) {
                savedId.takeIf { it.isNotBlank() }?.let { vaultDao.getById(it) }
                    ?: cloudVaultEntries.value
                        .filter {
                            it.originalFileName.startsWith(safePrefix, ignoreCase = true) ||
                                (candidate.isWhatsApp && it.originalFileName.contains("WhatsApp", ignoreCase = true))
                        }
                        .maxByOrNull { it.createdAtMillis }
            }
            if (entry == null) {
                pwChars.fill('\u0000')
                _uiNotice.value = "No cloud backup found yet for ${candidate.appName}."
                return@launch
            }
            val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
            if (chunks.isEmpty()) {
                pwChars.fill('\u0000')
                _uiNotice.value = "Backup chunks unavailable for ${entry.originalFileName}."
                return@launch
            }
            val tempZip = File(context.cacheDir, "app_restore_${entry.backupId}.zip")
            _cloudProgress.value = CloudBackupProgressState(
                isRunning = true,
                backupId = entry.backupId,
                originalFileName = entry.originalFileName,
                stage = CloudTransferStage.DOWNLOADING_PARTS,
                operationLabel = "Restoring ${candidate.appName}",
                phaseLabel = "Downloading & decrypting ${chunks.size} part(s)...",
                totalParts = chunks.size,
                totalBytes = entry.totalPlainSizeBytes
            )
            val dl = ParallelChunkDownloader.downloadDecryptAndMerge(
                context = context,
                telegramClient = telegramClient,
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                backupId = entry.backupId,
                chunks = chunks,
                password = pwChars,
                outputFile = tempZip,
                expectedPlainSha256 = entry.sha256,
                parallelStreams = s.parallelDownloadStreams,
                maxCacheBytes = s.cacheLimitPreset.maxBytes
            ) { done, total, msg ->
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = true,
                    completedParts = done,
                    totalParts = total,
                    phaseLabel = msg,
                    progressFraction = if (total > 0) (done.toFloat() / total) * 0.8f else 0.1f
                )
            }
            pwChars.fill('\u0000')
            dl.onSuccess { zipFile ->
                val res = AppDataBackupManager.restoreUnifiedAppArchive(context, zipFile, candidate, backupAccessMode.value)
                runCatching { zipFile.delete() }
                _cloudProgress.value = CloudBackupProgressState()
                _uiNotice.value = res.getOrElse { it.message ?: "Restore failed for ${candidate.appName}" }
            }.onFailure { err ->
                runCatching { tempZip.delete() }
                _cloudProgress.value = _cloudProgress.value.copy(isRunning = false, stage = CloudTransferStage.FAILED, errorMessage = err.message)
                _uiNotice.value = err.message ?: "Restore failed"
            }
        }
    }

    fun updateWhatsAppSchedule(schedule: WhatsAppBackupSchedule) {
        viewModelScope.launch {
            settingsRepo.setWhatsAppSchedule(schedule)
            val mode = when (schedule) {
                WhatsAppBackupSchedule.DAILY -> BackupScheduleMode.DAILY
                WhatsAppBackupSchedule.WEEKLY -> BackupScheduleMode.WEEKLY
                WhatsAppBackupSchedule.MANUAL_ONLY -> settings.value.cloudScheduleMode
            }
            if (schedule != WhatsAppBackupSchedule.MANUAL_ONLY) {
                TelegramBackupWorker.schedule(
                    context = context,
                    mode = mode,
                    wifiOnly = settings.value.whatsappWifiOnly,
                    targetHour = settings.value.cloudScheduleHour,
                    targetMinute = settings.value.cloudScheduleMinute
                )
            }
            _uiNotice.value = "WhatsApp backup schedule: ${schedule.label}"
        }
    }

    fun updateWhatsAppIncludeVideos(includeVideos: Boolean) {
        viewModelScope.launch { settingsRepo.setWhatsAppIncludeVideos(includeVideos) }
    }

    fun updateWhatsAppWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch { settingsRepo.setWhatsAppWifiOnly(wifiOnly) }
    }

    fun addThirdPartyAppTarget(candidate: InstalledAppCandidate, useDataFolder: Boolean) {
        viewModelScope.launch {
            val current = AppDataBackupManager.decodeTargets(settings.value.appDataTargetsJson).toMutableList()
            val id = if (useDataFolder) "data:${candidate.packageName}" else "media:${candidate.packageName}"
            if (current.any { it.id == id }) {
                _uiNotice.value = "${candidate.appName} is already added"
                return@launch
            }
            val path = if (useDataFolder) candidate.dataFolderPath else candidate.mediaFolderPath
            current += AppDataBackupTarget(
                id = id,
                label = candidate.appName,
                packageName = candidate.packageName,
                folderPath = path,
                requiresShizuku = useDataFolder
            )
            settingsRepo.setAppDataTargetsJson(AppDataBackupManager.encodeTargets(current))
            _uiNotice.value = "Added ${candidate.appName}"
        }
    }

    fun addCustomFolderBackupTarget(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val label = runCatching {
                DocumentsContract.getTreeDocumentId(treeUri).substringAfter(':').substringAfterLast('/')
            }.getOrDefault("Custom Folder").ifBlank { "Custom Folder" }
            val current = AppDataBackupManager.decodeTargets(settings.value.appDataTargetsJson).toMutableList()
            val uriStr = treeUri.toString()
            if (current.none { it.treeUri == uriStr }) {
                current += AppDataBackupTarget(
                    id = "folder:${UUID.randomUUID().toString().take(8)}",
                    label = label,
                    folderPath = label,
                    treeUri = uriStr,
                    requiresShizuku = false
                )
                settingsRepo.setAppDataTargetsJson(AppDataBackupManager.encodeTargets(current))
            }
            addSafFolder(treeUri)
        }
    }

    fun removeAppDataTarget(targetId: String) {
        viewModelScope.launch {
            val current = AppDataBackupManager.decodeTargets(settings.value.appDataTargetsJson)
                .filterNot { it.id == targetId }
            settingsRepo.setAppDataTargetsJson(AppDataBackupManager.encodeTargets(current))
        }
    }

    fun backupWhatsAppNow(info: WhatsAppInstallationInfo, password: String) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        rememberSessionDecryptPassword(password)
        val pwChars = password.toCharArray()
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                AppDataBackupManager.collectWhatsAppItems(info, includeVideos = s.whatsappIncludeVideos)
            }
            if (items.isEmpty()) {
                pwChars.fill('\u0000')
                _uiNotice.value = "Grant All Files Access or open ${info.displayName} first — no readable local backup files found."
                return@launch
            }
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val archiveName = "${info.displayName.replace(" ", "_")}_Backup_${dateStamp}.zip"
            val res = cloudBackupEngine.performCloudBackup(
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                deviceName = s.deviceName,
                password = pwChars,
                selectedCategories = setOf(CloudBackupCategory.APPS_DATA),
                incrementalOnly = true,
                wifiOnly = s.whatsappWifiOnly,
                pickedFileUris = emptyList(),
                accessMode = backupAccessMode.value,
                requestedChunkBytes = s.telegramChunkPreset.sizeBytes,
                customCollectedItems = archiveName to items
            ) { state -> _cloudProgress.value = state }
            pwChars.fill('\u0000')
            res.onSuccess { manifest ->
                settingsRepo.recordWhatsAppBackup(
                    timestampMillis = manifest.createdAtMillis,
                    sizeBytes = manifest.plainArchiveSizeBytes,
                    backupId = manifest.backupId
                )
                refreshRemoteBackups()
                refreshAppDataBackups()
                _uiNotice.value = "${info.displayName} backup complete (${manifest.itemCount} file(s))"
            }.onFailure { err ->
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = false,
                    stage = CloudTransferStage.FAILED,
                    errorMessage = err.message
                )
                _uiNotice.value = err.message ?: "${info.displayName} backup failed"
            }
        }
    }

    fun restoreWhatsAppToPhone(info: WhatsAppInstallationInfo, password: String) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        rememberSessionDecryptPassword(password)
        val pwChars = password.toCharArray()
        viewModelScope.launch {
            val targetIdPrefix = info.displayName.replace(" ", "_") + "_Backup_"
            val entry = withContext(Dispatchers.IO) {
                val bySavedId = s.whatsappLastBackupId.takeIf { it.isNotBlank() }?.let { vaultDao.getById(it) }
                bySavedId ?: cloudVaultEntries.value
                    .filter { it.originalFileName.startsWith(targetIdPrefix, ignoreCase = true) || it.originalFileName.contains("WhatsApp", ignoreCase = true) }
                    .maxByOrNull { it.createdAtMillis }
            }
            if (entry == null) {
                pwChars.fill('\u0000')
                _uiNotice.value = "No ${info.displayName} cloud backup found yet."
                return@launch
            }
            val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
            if (chunks.isEmpty()) {
                pwChars.fill('\u0000')
                _uiNotice.value = "Backup chunks unavailable for ${entry.originalFileName}."
                return@launch
            }
            val tempZip = File(context.cacheDir, "wa_restore_${entry.backupId}.zip")
            _cloudProgress.value = CloudBackupProgressState(
                isRunning = true,
                backupId = entry.backupId,
                originalFileName = entry.originalFileName,
                stage = CloudTransferStage.DOWNLOADING_PARTS,
                operationLabel = "Restoring ${info.displayName}",
                phaseLabel = "Downloading & decrypting ${chunks.size} part(s)...",
                totalParts = chunks.size,
                totalBytes = entry.totalPlainSizeBytes
            )
            val dl = ParallelChunkDownloader.downloadDecryptAndMerge(
                context = context,
                telegramClient = telegramClient,
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                backupId = entry.backupId,
                chunks = chunks,
                password = pwChars,
                outputFile = tempZip,
                expectedPlainSha256 = entry.sha256,
                parallelStreams = s.parallelDownloadStreams,
                maxCacheBytes = s.cacheLimitPreset.maxBytes
            ) { done, total, msg ->
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = true,
                    completedParts = done,
                    totalParts = total,
                    phaseLabel = msg,
                    progressFraction = if (total > 0) (done.toFloat() / total) * 0.8f else 0.1f
                )
            }
            pwChars.fill('\u0000')

            dl.onSuccess { zipFile ->
                val extractRes = AppDataBackupManager.restoreWhatsAppZipArchive(zipFile, info)
                runCatching { zipFile.delete() }
                _cloudProgress.value = CloudBackupProgressState()
                extractRes.onSuccess { count ->
                    refreshAppDataBackups()
                    _uiNotice.value = "Restored $count ${info.displayName} file(s) to ${info.rootDirPath}"
                }.onFailure { err ->
                    _uiNotice.value = err.message ?: "Could not extract WhatsApp files"
                }
            }.onFailure { err ->
                runCatching { tempZip.delete() }
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = false,
                    stage = CloudTransferStage.FAILED,
                    errorMessage = err.message
                )
                _uiNotice.value = err.message ?: "WhatsApp restore failed"
            }
        }
    }

    fun backupAppDataTarget(target: AppDataBackupTarget, password: String) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        rememberSessionDecryptPassword(password)
        val pwChars = password.toCharArray()
        viewModelScope.launch {
            val collectedRes = AppDataBackupManager.collectAppDataTargetItems(
                context = context,
                target = target,
                accessMode = backupAccessMode.value
            )
            val items = collectedRes.getOrElse { err ->
                pwChars.fill('\u0000')
                _uiNotice.value = err.message ?: "Unable to read ${target.label}"
                return@launch
            }
            if (items.isEmpty()) {
                pwChars.fill('\u0000')
                _uiNotice.value = "No readable files found in ${target.label}"
                return@launch
            }
            val safeName = target.label.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val archiveName = "AppData_${safeName}_${dateStamp}.zip"
            val res = cloudBackupEngine.performCloudBackup(
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                deviceName = s.deviceName,
                password = pwChars,
                selectedCategories = setOf(CloudBackupCategory.APPS_DATA),
                incrementalOnly = true,
                wifiOnly = s.cloudWifiOnly,
                pickedFileUris = emptyList(),
                accessMode = backupAccessMode.value,
                requestedChunkBytes = s.telegramChunkPreset.sizeBytes,
                customCollectedItems = archiveName to items
            ) { state -> _cloudProgress.value = state }
            pwChars.fill('\u0000')
            res.onSuccess { manifest ->
                val updated = AppDataBackupManager.decodeTargets(settings.value.appDataTargetsJson).map {
                    if (it.id == target.id) {
                        it.copy(
                            lastBackupMillis = manifest.createdAtMillis,
                            lastBackupBytes = manifest.plainArchiveSizeBytes,
                            lastBackupId = manifest.backupId
                        )
                    } else it
                }
                settingsRepo.setAppDataTargetsJson(AppDataBackupManager.encodeTargets(updated))
                refreshRemoteBackups()
                _uiNotice.value = "Backed up ${target.label} (${manifest.itemCount} file(s))"
            }.onFailure { err ->
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = false,
                    stage = CloudTransferStage.FAILED,
                    errorMessage = err.message
                )
                _uiNotice.value = err.message ?: "${target.label} backup failed"
            }
        }
    }

    fun updateBackupSearchQuery(q: String) { _backupSearchQuery.value = q }

    fun toggleSystemAppsInBackup() {
        _includeSystemAppsInBackup.value = !_includeSystemAppsInBackup.value
        refreshBackupCenter()
    }

    fun toggleAppSelectedForBackup(packageName: String) {
        val current = _selectedBackupPackages.value.toMutableSet()
        if (!current.add(packageName)) current.remove(packageName)
        _selectedBackupPackages.value = current
    }

    fun clearBackupAppSelection() { _selectedBackupPackages.value = emptySet() }

    fun backupSingleApp(app: BackupAppEntry, includeData: Boolean) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Backing up ${app.appName}..."
            val res = BackupEngine.backupApp(context, app, backupAccessMode.value, includeData)
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = res.getOrElse { it.message ?: "Backup failed" }
            refreshBackupCenter()
        }
    }

    fun backupSelectedApps(includeData: Boolean) {
        val targets = _backupApps.value.filter { it.packageName in _selectedBackupPackages.value }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            var ok = 0
            targets.forEachIndexed { i, app ->
                _backupBusyMessage.value = "Backing up ${i + 1}/${targets.size}: ${app.appName}"
                if (BackupEngine.backupApp(context, app, backupAccessMode.value, includeData).isSuccess) ok++
            }
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _selectedBackupPackages.value = emptySet()
            _uiNotice.value = "Backed up $ok of ${targets.size} app(s)"
            refreshBackupCenter()
        }
    }

    fun restoreSingleApp(packageName: String) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Restoring $packageName..."
            val res = BackupEngine.restoreApp(context, packageName, backupAccessMode.value)
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = res.getOrElse { it.message ?: "Restore failed" }
        }
    }

    fun deleteAppBackup(packageName: String) {
        viewModelScope.launch {
            BackupEngine.deleteAppBackup(context, packageName)
            _uiNotice.value = "Deleted local backup for $packageName"
            refreshBackupCenter()
        }
    }

    fun backupPersonal(kind: String) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Backing up $kind..."
            val res = BackupEngine.backupPersonalCategory(context, kind)
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = res.getOrElse { it.message ?: "Backup failed" }
            refreshBackupCenter()
        }
    }

    fun restorePersonal(kind: String) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Restoring $kind..."
            val res = BackupEngine.restorePersonalCategory(context, kind, backupAccessMode.value)
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = res.getOrElse { it.message ?: "Restore failed" }
        }
    }

    fun backupAllPersonal() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Backing up Contacts (VCF+JSON), SMS & Call Logs..."
            val c = BackupEngine.backupPersonalCategory(context, "CONTACTS").getOrNull().orEmpty()
            val s = BackupEngine.backupPersonalCategory(context, "SMS").getOrNull().orEmpty()
            val l = BackupEngine.backupPersonalCategory(context, "CALL_LOGS").getOrNull().orEmpty()
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = listOf(c, s, l).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Check permissions to export data" }
            refreshBackupCenter()
        }
    }

    fun backupWallpaper() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = BackupEngine.backupWallpaper(context)
            _isBackupBusy.value = false
            _uiNotice.value = res.getOrElse { it.message ?: "Wallpaper backup failed" }
            refreshBackupCenter()
        }
    }

    fun restoreWallpaper() {
        viewModelScope.launch {
            val res = BackupEngine.restoreWallpaper(context)
            _uiNotice.value = res.getOrElse { it.message ?: "Wallpaper restore failed" }
        }
    }

    fun backupWifiConfigs() {
        viewModelScope.launch {
            val res = BackupEngine.backupWifiConfigs(context, backupAccessMode.value)
            _uiNotice.value = res.getOrElse { it.message ?: "Wi-Fi backup requires Root or Shizuku" }
            refreshBackupCenter()
        }
    }

    fun installApk(path: String) {
        val f = File(path)
        if (!f.exists()) {
            _uiNotice.value = "APK file not found."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (settings.value.silentAppRestoreEnabled && backupAccessMode.value != BackupAccessMode.STANDARD_NON_ROOT) {
                val (ok, _) = BackupEngine.installApkSetSilently(listOf(f), backupAccessMode.value)
                if (ok) {
                    _uiNotice.value = "Installed ${f.name} silently"
                    return@launch
                }
            }
            withContext(Dispatchers.Main) {
                if (!CloneDataHelpers.launchApkInstaller(context, f)) {
                    _uiNotice.value = "Enable 'Install Unknown Apps' permission to install APKs."
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Drive Tab Filters, Sort & Multi-Select
    // -------------------------------------------------------------------------
    fun updateDriveSearchQuery(q: String) { _driveSearchQuery.value = q }
    fun selectDriveCategoryFilter(cat: SavedMessagesLibraryCategory) { _driveCategoryFilter.value = cat }
    fun toggleDriveViewMode() {
        _driveViewMode.value = if (_driveViewMode.value == DriveViewMode.LIST) DriveViewMode.GRID else DriveViewMode.LIST
    }
    fun updateDriveSortOrder(order: DriveSortOrder) { _driveSortOrder.value = order }

    fun toggleDriveBackupSelected(backupId: String) {
        val cur = _selectedDriveBackupIds.value.toMutableSet()
        if (!cur.add(backupId)) cur.remove(backupId)
        _selectedDriveBackupIds.value = cur
    }

    fun clearDriveSelection() { _selectedDriveBackupIds.value = emptySet() }

    fun deleteSelectedDriveBackups() {
        val ids = _selectedDriveBackupIds.value.toSet()
        if (ids.isEmpty()) return
        val targets = _remoteBackups.value.filter { it.backupId in ids }
        viewModelScope.launch {
            targets.forEach { b ->
                telegramClient.deleteCloudBackup(
                    backendBaseUrl = settings.value.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                    sessionToken = settings.value.telegramSessionToken,
                    backupId = b.backupId,
                    messageIds = buildList {
                        if (b.manifestMessageId > 0L) add(b.manifestMessageId)
                        b.parts.forEach { if (it.telegramMessageId > 0L) add(it.telegramMessageId) }
                    }
                )
                cloudDao.deleteBackupRun(b.backupId)
                cloudDao.deletePartsForBackup(b.backupId)
            }
            _selectedDriveBackupIds.value = emptySet()
            _uiNotice.value = "Deleted ${targets.size} backup(s) from Saved Messages"
            refreshRemoteBackups()
        }
    }

    // -------------------------------------------------------------------------
    // Direct On-Device Telegram MTProto Login (Phone -> OTP -> 2FA Password)
    // -------------------------------------------------------------------------
    fun sendTelegramLoginCode(backendUrl: String, phoneNumber: String, apiId: String = "", apiHash: String = "") {
        val cleanPhone = phoneNumber.trim()
        val effectiveUrl = backendUrl.trim().ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
        if (cleanPhone.isBlank()) {
            _telegramAuthUiState.value = _telegramAuthUiState.value.copy(
                errorMessage = "Enter your Telegram phone number with country code (e.g., +919876543210)."
            )
            return
        }
        viewModelScope.launch {
            _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                stage = TelegramMtprotoAuthStage.SENDING_CODE,
                backendUrl = effectiveUrl,
                progressMessage = "Connecting to Telegram..."
            )
            val res = telegramClient.sendPhoneLoginCode(
                backendBaseUrl = effectiveUrl,
                phoneNumber = cleanPhone,
                deviceName = settings.value.deviceName,
                apiId = apiId.toIntOrNull() ?: 0,
                apiHash = apiHash
            )
            res.onSuccess { resp ->
                _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                    stage = TelegramMtprotoAuthStage.OTP_ENTRY,
                    backendUrl = effectiveUrl,
                    authAttemptId = resp.authAttemptId,
                    phoneMasked = resp.phoneMasked,
                    codeDeliveryType = resp.codeDeliveryType
                )
            }.onFailure { err ->
                _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                    stage = TelegramMtprotoAuthStage.PHONE_ENTRY,
                    backendUrl = effectiveUrl,
                    errorMessage = err.message ?: "Unable to request OTP from Telegram"
                )
            }
        }
    }

    fun verifyTelegramLoginOtp(otpCode: String) {
        val current = _telegramAuthUiState.value
        val otpChars = otpCode.trim().toCharArray()
        if (otpChars.isEmpty()) {
            _telegramAuthUiState.value = current.copy(errorMessage = "Enter the 5-digit OTP code from Telegram.")
            return
        }
        viewModelScope.launch {
            _telegramAuthUiState.value = current.copy(
                stage = TelegramMtprotoAuthStage.VERIFYING_OTP,
                progressMessage = "Signing in & syncing vault...",
                errorMessage = null
            )
            val res = telegramClient.verifyPhoneLoginOtp(current.backendUrl, current.authAttemptId, otpChars)
            otpChars.fill('\u0000')
            res.onSuccess { resp ->
                if (resp.requires2fa) {
                    _telegramAuthUiState.value = current.copy(
                        stage = TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                        passwordHint = resp.passwordHint,
                        errorMessage = null
                    )
                } else if (resp.authenticated && resp.sessionToken.isNotBlank()) {
                    completeTelegramLogin(current.backendUrl, resp.sessionToken, resp.accountLabel, resp.username, resp.phoneMasked, resp.storagePeer, resp.userId)
                }
            }.onFailure { err ->
                _telegramAuthUiState.value = current.copy(
                    stage = TelegramMtprotoAuthStage.OTP_ENTRY,
                    errorMessage = err.message ?: "Invalid OTP code"
                )
            }
        }
    }

    fun verifyTelegramTwoFactorPassword(password2fa: String) {
        val current = _telegramAuthUiState.value
        val pwdChars = password2fa.toCharArray()
        if (pwdChars.isEmpty()) {
            _telegramAuthUiState.value = current.copy(errorMessage = "Enter your Telegram 2FA Cloud Password.")
            return
        }
        viewModelScope.launch {
            _telegramAuthUiState.value = current.copy(
                stage = TelegramMtprotoAuthStage.VERIFYING_2FA,
                progressMessage = "Signing in & syncing vault...",
                errorMessage = null
            )
            val res = telegramClient.verifyTwoFactorPassword(current.backendUrl, current.authAttemptId, pwdChars)
            pwdChars.fill('\u0000')
            res.onSuccess { resp ->
                if (resp.authenticated && resp.sessionToken.isNotBlank()) {
                    completeTelegramLogin(current.backendUrl, resp.sessionToken, resp.accountLabel, resp.username, resp.phoneMasked, resp.storagePeer, resp.userId)
                }
            }.onFailure { err ->
                _telegramAuthUiState.value = current.copy(
                    stage = TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                    errorMessage = err.message ?: "Incorrect 2FA password"
                )
            }
        }
    }

    private suspend fun completeTelegramLogin(
        backendUrl: String,
        sessionToken: String,
        accountLabel: String,
        username: String,
        phoneMasked: String,
        storagePeer: String,
        userId: String = ""
    ) {
        val effectiveUserId = resolveEffectiveTelegramUserId(userId, phoneMasked, accountLabel)
        settingsRepo.saveTelegramConnection(
            backendUrl = backendUrl,
            linked = true,
            sessionToken = sessionToken,
            chatLabel = accountLabel.ifBlank { "Saved Messages ($phoneMasked)" },
            botUsername = username,
            phoneMasked = phoneMasked,
            storagePeer = storagePeer.ifBlank { "Saved Messages" },
            userId = effectiveUserId
        )

        // One-Time Password Rule:
        // If vault_key_<telegramUserId> exists in KeyStore-backed EncryptedVaultPrefs, unlock
        // automatically and NEVER ask the user for their Vault Password again for the same account.
        val existingChars = if (effectiveUserId.isNotBlank()) {
            EncryptedVaultPrefs.loadVaultKeyForAccount(context, effectiveUserId)
        } else null
        if (existingChars != null && existingChars.isNotEmpty()) {
            val restored = String(existingChars)
            existingChars.fill('\u0000')
            sessionDecryptPassword = restored
            val recoveryType = EncryptedVaultPrefs.getRecoveryTypeForAccount(context, effectiveUserId)
            settingsRepo.saveVaultRecoverySecret(restored, recoveryType)
            _needsVaultPasswordForAccount.value = false
            // If onboarding tour was already completed on this device, skip straight to Home
            if (EncryptedVaultPrefs.isOnboardingCompleted(context)) {
                settingsRepo.setSetupCompleted(true)
            }
        } else {
            sessionDecryptPassword = ""
            _needsVaultPasswordForAccount.value = true
        }
        if (effectiveUserId.isNotBlank()) {
            EncryptedVaultPrefs.saveLastTelegramUserId(context, effectiveUserId)
        }

        _telegramAuthUiState.value = TelegramMtprotoAuthUiState(stage = TelegramMtprotoAuthStage.AUTHENTICATED)
        _uiNotice.value = "Connected to Telegram Saved Messages"
        TeleVaultStatusWidget.refreshAll(context, settings.value.lastBackupTimestampMillis, true)
        refreshRemoteBackups()
        autoDetectRemoteMasterIndexAfterLogin()
    }

    fun autoDetectRemoteMasterIndexAfterLogin() {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) return
        val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
        viewModelScope.launch(Dispatchers.IO) {
            telegramClient.detectMasterIndexInSavedMessages(backendUrl, s.telegramSessionToken)
                .onSuccess { detected ->
                    if (detected != null) {
                        settingsRepo.setPinnedMasterIndexMessageId(detected.messageId)
                        DiagnosticLogBuffer.recordInfo("INDEX", "AUTO_DETECTED", "Found pinned master index (${detected.fileSize} bytes)")
                        val existingCount = vaultDao.getActiveEntriesList().size
                        val knownKey = sessionDecryptPassword
                        if (knownKey.isNotBlank() && existingCount == 0) {
                            restoreDetectedMasterIndexInternal(detected, knownKey)
                        } else if (existingCount == 0 || _needsVaultPasswordForAccount.value) {
                            _detectedRemoteMasterIndex.value = detected
                        }
                    }
                }
                .onFailure { err ->
                    DiagnosticLogBuffer.recordWarn("INDEX", "AUTO_DETECT_FAIL", err.message ?: "Master index scan failed")
                }
        }
    }

    fun dismissDetectedRemoteMasterIndex() {
        _detectedRemoteMasterIndex.value = null
    }

    fun restoreDetectedMasterIndex(secret: String) {
        val detected = _detectedRemoteMasterIndex.value ?: return
        val clean = secret.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            restoreDetectedMasterIndexInternal(detected, clean)
        }
    }

    private suspend fun restoreDetectedMasterIndexInternal(
        detected: DetectedMasterIndexInfo,
        secret: String
    ) {
        val s = settings.value
        val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
        val tmpFile = File(context.cacheDir, "detected_master_index_${detected.messageId}.tvidx.tmp")
        telegramClient.downloadFileByIdWithRetry(
            backendBaseUrl = backendUrl,
            sessionToken = s.telegramSessionToken,
            fileId = detected.fileId,
            outFile = tmpFile
        ).onSuccess { downloaded ->
            MasterIndexRecoveryEngine.importEncryptedIndex(downloaded, db, secret)
                .onSuccess { count ->
                    val recoveryType = if (secret.split(Regex("\\s+")).size >= 12) "PHRASE_12" else "PASSWORD"
                    sessionDecryptPassword = secret
                    _needsVaultPasswordForAccount.value = false
                    val accountId = resolveEffectiveTelegramUserId(s.telegramUserId, s.telegramPhoneMasked, s.telegramChatLabel)
                    if (accountId.isNotBlank()) {
                        val chars = secret.toCharArray()
                        EncryptedVaultPrefs.saveVaultKeyForAccount(context, accountId, chars, recoveryType)
                        chars.fill('\u0000')
                    }
                    settingsRepo.saveVaultRecoverySecret(secret, recoveryType)
                    _detectedRemoteMasterIndex.value = null
                    refreshGalleryAndVaultIndex(remoteList = _remoteBackups.value)
                    refreshRemoteBackups()
                    refreshCleanerScan()
                    refreshStorageMetrics()
                    _uiNotice.value = "Recovered $count vault item(s) from Telegram Saved Messages!"
                }
                .onFailure { err ->
                    _uiNotice.value = err.message ?: "Incorrect recovery password or phrase"
                }
            runCatching { downloaded.delete() }
        }.onFailure { err ->
            _uiNotice.value = err.message ?: "Failed to download pinned master index"
        }
    }

    fun resetTelegramAuthFlow() {
        _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
            stage = TelegramMtprotoAuthStage.PHONE_ENTRY,
            backendUrl = settings.value.telegramBackendUrl
        )
    }

    fun unlinkTelegramAccount() {
        viewModelScope.launch {
            val s = settings.value
            if (s.telegramSessionToken.isNotBlank()) {
                telegramClient.unlinkAccount(s.telegramBackendUrl, s.telegramSessionToken)
            }
            settingsRepo.clearTelegramConnection()
            sessionDecryptPassword = ""
            _needsVaultPasswordForAccount.value = false
            TeleVaultStreamRegistry.clearAll()
            _remoteBackups.value = emptyList()
            _telegramAuthUiState.value = TelegramMtprotoAuthUiState()
            _uiNotice.value = "Signed out of Telegram Saved Messages"
            TeleVaultStatusWidget.refreshAll(context, 0L, false)
        }
    }

    // -------------------------------------------------------------------------
    // Cloud Backup Categories, SAF Folders & Upload / Restore
    // -------------------------------------------------------------------------
    fun toggleCloudCategory(category: CloudBackupCategory) {
        val set = _selectedCloudCategories.value.toMutableSet()
        if (!set.add(category)) set.remove(category)
        _selectedCloudCategories.value = set
    }

    fun toggleCloudCategoryGroup(categories: List<CloudBackupCategory>, enabled: Boolean) {
        val set = _selectedCloudCategories.value.toMutableSet()
        if (enabled) set.addAll(categories) else set.removeAll(categories.toSet())
        _selectedCloudCategories.value = set
    }

    fun selectAllCloudCategories() {
        _selectedCloudCategories.value = CloudBackupCategory.entries.toSet()
    }

    fun selectEssentialCloudPreset() {
        _selectedCloudCategories.value = setOf(
            CloudBackupCategory.SYSTEM_SETTINGS,
            CloudBackupCategory.DISPLAY_SETTINGS,
            CloudBackupCategory.SOUND_SETTINGS,
            CloudBackupCategory.CONTACTS,
            CloudBackupCategory.SMS,
            CloudBackupCategory.CALL_LOGS,
            CloudBackupCategory.APPS_LIST
        )
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val displayName = runCatching {
                DocumentsContract.getTreeDocumentId(treeUri).substringAfter(':')
            }.getOrDefault("Folder").ifBlank { "Custom Folder" }
            cloudDao.upsertSafFolder(SafFolderEntity(treeUri = treeUri.toString(), displayName = displayName))
            _selectedCloudCategories.value = _selectedCloudCategories.value + CloudBackupCategory.SAF_FOLDERS
            _uiNotice.value = "Added folder: $displayName"
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch(Dispatchers.IO) { cloudDao.deleteSafFolder(treeUri) }
    }

    fun setPickedCloudFiles(uris: List<Uri>) {
        _pickedCloudFileUris.value = uris.map { it.toString() }
        if (uris.isNotEmpty()) {
            _selectedCloudCategories.value = _selectedCloudCategories.value + CloudBackupCategory.CUSTOM_FILES
            _uiNotice.value = "${uris.size} file(s) staged for cloud upload"
        }
    }

    fun startCloudBackup(
        password: String,
        incrementalOnly: Boolean,
        storeForSchedule: Boolean,
        rawLargeFileUri: Uri? = null
    ) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        val pwChars = password.toCharArray()
        viewModelScope.launch {
            sessionDecryptPassword = password
            val accountId = resolveEffectiveTelegramUserId(s.telegramUserId, s.telegramPhoneMasked, s.telegramChatLabel)
            if (accountId.isNotBlank()) {
                val keyCopy = password.toCharArray()
                EncryptedVaultPrefs.saveVaultKeyForAccount(context, accountId, keyCopy, s.vaultRecoveryType)
                keyCopy.fill('\u0000')
                _needsVaultPasswordForAccount.value = false
            }
            if (storeForSchedule) {
                val sealed = KeystorePassphraseVault.sealForSchedule(password)
                settingsRepo.saveBackupPasswordVerifier(pwChars, sealed)
            } else {
                settingsRepo.saveBackupPasswordVerifier(pwChars)
            }

            val res = cloudBackupEngine.performCloudBackup(
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                deviceName = s.deviceName,
                password = pwChars,
                selectedCategories = _selectedCloudCategories.value,
                incrementalOnly = incrementalOnly,
                wifiOnly = s.cloudWifiOnly,
                pickedFileUris = _pickedCloudFileUris.value,
                accessMode = backupAccessMode.value,
                requestedChunkBytes = s.telegramChunkPreset.sizeBytes,
                rawLargeFileUri = rawLargeFileUri
            ) { state ->
                _cloudProgress.value = state
                TransferNotificationHelper.showLiveProgress(
                    context = context,
                    state = state,
                    isRestore = false,
                    enabledByUser = settings.value.backupNotificationsEnabled
                )
            }
            pwChars.fill('\u0000')
            res.onSuccess { manifest ->
                TransferNotificationHelper.showCompletion(
                    context = context,
                    title = "TeleVault Backup Complete",
                    message = "${manifest.parts.size} encrypted part(s) saved to Saved Messages",
                    enabledByUser = settings.value.backupNotificationsEnabled
                )
                _uiNotice.value = "Uploaded ${manifest.parts.size} encrypted part(s) to Saved Messages"
                TeleVaultStatusWidget.refreshAll(context, System.currentTimeMillis(), true)
                refreshGalleryAndVaultIndex(remoteList = _remoteBackups.value)
                refreshRemoteBackups()
                refreshCleanerScan()
                autoSyncMasterIndexIfKeyAvailable()
                checkAndOfferFreeUpSpace()
            }.onFailure { err ->
                lastFailedTransferDirection = TransferDirection.BACKUP
                val failedId = _cloudProgress.value.backupId
                TransferNotificationHelper.showRetryableFailure(
                    context = context,
                    transferId = failedId,
                    isRestore = false,
                    title = "TeleVault Backup Interrupted",
                    message = err.message ?: "Tap Retry to resume from checkpoint.",
                    enabledByUser = settings.value.backupNotificationsEnabled
                )
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = false,
                    stage = CloudTransferStage.FAILED,
                    errorMessage = err.message
                )
                _uiNotice.value = err.message ?: "Cloud backup failed"
            }
        }
    }

    fun togglePauseCloudTransfer() {
        val currentlyPaused = cloudBackupEngine.isPausedFlag.get() || cloudRestoreManager.isPausedFlag.get()
        setTransferPaused(!currentlyPaused)
    }

    fun setTransferPaused(paused: Boolean) {
        val isRestore = cloudRestoreManager.isRestoreActive.get()
        cloudBackupEngine.isPausedFlag.set(paused)
        cloudRestoreManager.isPausedFlag.set(paused)
        val current = _cloudProgress.value
        if (!current.isRunning) return
        val nextStage = when {
            paused -> CloudTransferStage.PAUSED
            isRestore -> CloudTransferStage.DOWNLOADING_PARTS
            else -> CloudTransferStage.UPLOADING_PARTS
        }
        val updated = current.copy(
            isPaused = paused,
            stage = nextStage
        )
        _cloudProgress.value = updated
        if (isRestore) {
            CloudTransferManager.updateRestoreFromProgress(updated)
        }
        TransferNotificationHelper.showLiveProgress(
            context = context,
            state = updated,
            isRestore = isRestore,
            enabledByUser = settings.value.backupNotificationsEnabled
        )
        val activeRunId = updated.backupId
        if (activeRunId.isNotBlank() && !isRestore) {
            viewModelScope.launch(Dispatchers.IO) {
                val run = cloudDao.getBackupRun(activeRunId)
                if (run != null && run.status != "COMPLETED") {
                    cloudDao.upsertBackupRun(
                        run.copy(
                            status = if (paused) "PAUSED" else "IN_PROGRESS",
                            errorMessage = if (paused) "Paused by user — tap Resume anytime" else null
                        )
                    )
                }
            }
        }
    }

    fun cancelCloudTransfer() {
        val wasRestore = cloudRestoreManager.isRestoreActive.get()
        cloudBackupEngine.isCancelledFlag.set(true)
        cloudBackupEngine.isPausedFlag.set(false)
        cloudRestoreManager.isCancelledFlag.set(true)
        cloudRestoreManager.isPausedFlag.set(false)
        TransferNotificationHelper.cancelLive(context)
        val activeRunId = _cloudProgress.value.backupId
        if (activeRunId.isNotBlank()) {
            if (wasRestore) {
                CloudTransferManager.markRestorePaused(
                    activeRunId,
                    "Cancelled mid-restore — tap Resume to continue"
                )
            } else {
                viewModelScope.launch(Dispatchers.IO) {
                    val run = cloudDao.getBackupRun(activeRunId)
                    if (run != null && run.status != "COMPLETED") {
                        cloudDao.upsertBackupRun(
                            run.copy(
                                status = "PAUSED",
                                errorMessage = "Cancelled mid-transfer — tap Resume to continue"
                            )
                        )
                    }
                }
            }
        }
        _cloudProgress.value = CloudBackupProgressState()
        _uiNotice.value = "Cloud operation cancelled"
    }

    fun dismissFailedCloudProgress() {
        if (!_cloudProgress.value.isRunning) {
            _cloudProgress.value = CloudBackupProgressState()
        }
    }

    fun retryActiveOrLastFailedTransfer() {
        val state = _cloudProgress.value
        val id = state.backupId
        if (id.isNotBlank() && lastFailedTransferDirection == TransferDirection.RESTORE) {
            retryRestoreQueueById(id)
            return
        }
        if (id.isNotBlank()) {
            viewModelScope.launch {
                val run = withContext(Dispatchers.IO) { cloudDao.getBackupRun(id) }
                if (run != null) {
                    retryBackupRun(run)
                } else {
                    retryBackupQueue()
                }
            }
        } else {
            retryBackupQueue()
        }
    }

    private fun resolvePasswordForQueueRetry(): String {
        if (sessionDecryptPassword.isNotBlank()) return sessionDecryptPassword
        val s = settings.value
        val accountId = resolveEffectiveTelegramUserId(s.telegramUserId, s.telegramPhoneMasked, s.telegramChatLabel)
        val accountKey = if (accountId.isNotBlank()) {
            EncryptedVaultPrefs.loadVaultKeyForAccount(context, accountId)?.concatToString().orEmpty()
        } else ""
        if (accountKey.isNotBlank()) return accountKey
        return KeystorePassphraseVault.unsealForSchedule(s.sealedSchedulePassphrase)?.concatToString().orEmpty()
    }

    fun retryBackupQueue() {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Connect Telegram first to retry queued transfers"
            return
        }
        val queuedRuns = cloudBackupRuns.value.filter { it.status == "FAILED" || it.status == "PAUSED" || it.status == "IN_PROGRESS" }
        val queuedRestores = CloudTransferManager.restoreQueue.value.filter {
            it.status == TransferQueueStatus.FAILED ||
                it.status == TransferQueueStatus.PAUSED ||
                it.status == TransferQueueStatus.QUEUED
        }
        if (queuedRuns.isEmpty() && queuedRestores.isEmpty()) {
            TelegramBackupWorker.enqueueImmediate(context, s.cloudWifiOnly)
            _uiNotice.value = "Checking queued transfers..."
            return
        }
        val pw = resolvePasswordForQueueRetry()
        if (pw.isBlank()) {
            TelegramBackupWorker.enqueueImmediate(context, s.cloudWifiOnly)
            _uiNotice.value = "Enter your vault password to retry queued transfers"
            return
        }
        viewModelScope.launch {
            var resumedBackups = 0
            for (run in queuedRuns) {
                val ok = executeSingleBackupRunRetry(run, pw, showCompletionCleanup = false)
                if (ok) resumedBackups++
            }
            for (restoreItem in queuedRestores) {
                executeRestoreWithResult(
                    manifest = restoreItem.manifest,
                    password = pw,
                    selectedCategories = restoreItem.selectedCategories,
                    specificEntryPaths = restoreItem.specificEntryPaths,
                    settingsSelection = restoreItem.settingsSelection
                )
            }
            if (resumedBackups > 0) {
                refreshRemoteBackups()
                refreshCleanerScan()
                checkAndOfferFreeUpSpace()
            }
        }
    }

    fun retryBackupRun(run: CloudBackupRunEntity) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Connect Telegram first to resume ${run.originalFileName.ifBlank { "backup" }}"
            return
        }
        val pw = resolvePasswordForQueueRetry()
        if (pw.isBlank()) {
            TelegramBackupWorker.enqueueImmediate(context, s.cloudWifiOnly)
            _uiNotice.value = "Queued retry for ${run.originalFileName.ifBlank { "backup" }}..."
            return
        }
        viewModelScope.launch {
            val ok = executeSingleBackupRunRetry(run, pw, showCompletionCleanup = true)
            if (ok) {
                refreshRemoteBackups()
                refreshCleanerScan()
            }
        }
    }

    private suspend fun executeSingleBackupRunRetry(
        run: CloudBackupRunEntity,
        password: String,
        showCompletionCleanup: Boolean
    ): Boolean {
        val s = settings.value
        val cats = run.categoriesCsv
            .split(',')
            .mapNotNull { id -> CloudBackupCategory.entries.firstOrNull { it.id == id.trim() } }
            .toSet()
        val rawUri = CloudBackupEngine.getRawUriForRun(context, run.backupId)?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val effectiveCats = if (cats.isEmpty() && rawUri == null) _selectedCloudCategories.value else cats
        val pwChars = password.toCharArray()
        val res = cloudBackupEngine.performCloudBackup(
            backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
            sessionToken = s.telegramSessionToken,
            deviceName = s.deviceName,
            password = pwChars,
            selectedCategories = effectiveCats,
            incrementalOnly = run.backupMode == "INCREMENTAL",
            wifiOnly = s.cloudWifiOnly,
            pickedFileUris = emptyList(),
            accessMode = backupAccessMode.value,
            requestedChunkBytes = s.telegramChunkPreset.sizeBytes,
            rawLargeFileUri = rawUri,
            resumeRunId = run.backupId
        ) { state ->
            _cloudProgress.value = state
            TransferNotificationHelper.showLiveProgress(
                context = context,
                state = state,
                isRestore = false,
                enabledByUser = settings.value.backupNotificationsEnabled
            )
        }
        pwChars.fill('\u0000')
        return res.fold(
            onSuccess = { manifest ->
                TransferNotificationHelper.showCompletion(
                    context = context,
                    title = "TeleVault Backup Resumed & Complete",
                    message = "${manifest.originalFileName.ifBlank { manifest.backupId }} • ${manifest.parts.size} part(s) verified",
                    enabledByUser = settings.value.backupNotificationsEnabled
                )
                _uiNotice.value = "Resumed and completed ${manifest.originalFileName.ifBlank { manifest.backupId }}"
                TeleVaultStatusWidget.refreshAll(context, System.currentTimeMillis(), true)
                autoSyncMasterIndexIfKeyAvailable()
                if (showCompletionCleanup) checkAndOfferFreeUpSpace()
                true
            },
            onFailure = { err ->
                lastFailedTransferDirection = TransferDirection.BACKUP
                TransferNotificationHelper.showRetryableFailure(
                    context = context,
                    transferId = run.backupId,
                    isRestore = false,
                    title = "TeleVault Backup Failed",
                    message = err.message ?: "Retry interrupted",
                    enabledByUser = settings.value.backupNotificationsEnabled
                )
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = false,
                    stage = CloudTransferStage.FAILED,
                    errorMessage = err.message
                )
                _uiNotice.value = err.message ?: "Failed to resume ${run.originalFileName}"
                false
            }
        )
    }

    fun openRestorePickerForRun(run: CloudBackupRunEntity) {
        if (run.manifestJson.isNotBlank()) {
            val decoded = runCatching {
                kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                    .decodeFromString<CloudBackupManifest>(run.manifestJson)
            }.getOrNull()
            if (decoded != null) {
                _unlockedManifestForRestore.value = decoded
                return
            }
        }
        val matchingRemote = _remoteBackups.value.firstOrNull { it.backupId == run.backupId }
        val pw = resolvePasswordForQueueRetry()
        if (matchingRemote != null && pw.isNotBlank()) {
            unlockRemoteBackupManifest(matchingRemote, pw, restoreAllImmediately = false)
        } else {
            _uiNotice.value = "Open Cloud Drive to unlock and restore this backup"
        }
    }

    fun dismissBackupRun(run: CloudBackupRunEntity) {
        CloudBackupEngine.clearRawUriForRun(context, run.backupId)
        viewModelScope.launch(Dispatchers.IO) {
            cloudDao.deleteBackupRun(run.backupId)
            cloudDao.deletePartsForBackup(run.backupId)
        }
        _uiNotice.value = "Removed from backup queue"
    }

    fun retryRestoreQueueItem(entry: RestoreQueueEntry) {
        retryRestoreQueueById(entry.backupId)
    }

    fun retryRestoreQueueById(backupId: String) {
        val entry = CloudTransferManager.getRestoreEntry(backupId)
        if (entry == null) {
            _uiNotice.value = "Restore request no longer in queue"
            return
        }
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) {
            _uiNotice.value = "Connect Telegram first to resume restoring ${entry.title}"
            return
        }
        val pw = resolvePasswordForQueueRetry()
        if (pw.isBlank()) {
            _uiNotice.value = "Enter your vault password in Cloud Drive to retry restore"
            return
        }
        startCloudRestore(
            manifest = entry.manifest,
            password = pw,
            selectedCategories = entry.selectedCategories,
            specificEntryPaths = entry.specificEntryPaths,
            settingsSelection = entry.settingsSelection
        )
    }

    fun dismissRestoreQueueItem(entry: RestoreQueueEntry) {
        CloudTransferManager.removeRestore(entry.backupId)
        if (!_cloudProgress.value.isRunning && _cloudProgress.value.backupId == entry.backupId) {
            _cloudProgress.value = CloudBackupProgressState()
        }
        _uiNotice.value = "Removed restore from queue"
    }

    fun refreshRemoteBackups() {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) return
        val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
        viewModelScope.launch {
            _isLoadingDrive.value = true
            try {
                if (NetworkAdaptationEngine.isOnline(context)) {
                    PendingCloudActionQueue.flush(
                        context = context,
                        telegramClient = telegramClient,
                        backendUrl = backendUrl,
                        sessionToken = s.telegramSessionToken
                    )
                }
                telegramClient.fetchRemoteBackups(
                    backendBaseUrl = backendUrl,
                    sessionToken = s.telegramSessionToken
                ).onSuccess { list ->
                    _remoteBackups.value = list
                    refreshGalleryAndVaultIndex(remoteList = list)
                }.onFailure { err ->
                    _uiNotice.value = err.message ?: "Could not fetch Saved Messages backups"
                }
            } finally {
                _isLoadingDrive.value = false
            }
        }
    }

    fun unlockRemoteBackupManifest(
        remote: TelegramRemoteBackupSummary,
        password: String,
        restoreAllImmediately: Boolean = false
    ) {
        val s = settings.value
        val pwChars = password.toCharArray()
        viewModelScope.launch {
            val res = cloudRestoreManager.decryptRemoteManifest(
                remote = remote,
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                password = pwChars
            )
            res.onSuccess { manifest ->
                if (restoreAllImmediately) {
                    val cats = manifest.categoriesIncluded.mapNotNull { id ->
                        CloudBackupCategory.entries.firstOrNull { it.id == id }
                    }.toSet().ifEmpty { CloudBackupCategory.entries.toSet() }
                    startCloudRestore(manifest, password, cats, null, null)
                } else {
                    _unlockedManifestForRestore.value = manifest
                }
            }.onFailure {
                _uiNotice.value = "Incorrect decryption password or manifest unavailable."
            }
            pwChars.fill('\u0000')
        }
    }

    fun dismissUnlockedManifest() { _unlockedManifestForRestore.value = null }

    fun startCloudRestore(
        manifest: CloudBackupManifest,
        password: String,
        selectedCategories: Set<CloudBackupCategory>,
        specificEntryPaths: Set<String>?,
        settingsSelection: SystemSettingsRestoreSelection? = null
    ) {
        _unlockedManifestForRestore.value = null
        viewModelScope.launch {
            executeRestoreWithResult(
                manifest = manifest,
                password = password,
                selectedCategories = selectedCategories,
                specificEntryPaths = specificEntryPaths,
                settingsSelection = settingsSelection
            )
        }
    }

    private suspend fun executeRestoreWithResult(
        manifest: CloudBackupManifest,
        password: String,
        selectedCategories: Set<CloudBackupCategory>,
        specificEntryPaths: Set<String>?,
        settingsSelection: SystemSettingsRestoreSelection?
    ): Boolean {
        val s = settings.value
        val pwChars = password.toCharArray()
        CloudTransferManager.enqueueOrActivateRestore(
            manifest = manifest,
            selectedCategories = selectedCategories,
            specificEntryPaths = specificEntryPaths,
            settingsSelection = settingsSelection
        )
        val res = cloudRestoreManager.performCloudRestore(
            backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
            sessionToken = s.telegramSessionToken,
            manifest = manifest,
            password = pwChars,
            selectedCategories = selectedCategories,
            specificEntryPaths = specificEntryPaths,
            accessMode = backupAccessMode.value,
            settingsSelection = settingsSelection
        ) { state ->
            _cloudProgress.value = state
            CloudTransferManager.updateRestoreFromProgress(state)
            TransferNotificationHelper.showLiveProgress(
                context = context,
                state = state,
                isRestore = true,
                enabledByUser = settings.value.backupNotificationsEnabled
            )
        }
        pwChars.fill('\u0000')
        return res.fold(
            onSuccess = { report ->
                CloudTransferManager.markRestoreCompleted(manifest.backupId)
                TransferNotificationHelper.showCompletion(
                    context = context,
                    title = "TeleVault Restore Complete",
                    message = "${report.restoredItems.size} item(s) restored safely",
                    enabledByUser = settings.value.backupNotificationsEnabled
                )
                _lastRestoreReport.value = report
                _uiNotice.value = "Restore complete: ${report.restoredItems.size} item(s) restored"
                true
            },
            onFailure = { err ->
                if (cloudRestoreManager.isCancelledFlag.get()) {
                    CloudTransferManager.markRestorePaused(
                        manifest.backupId,
                        "Cancelled mid-restore — tap Resume to continue"
                    )
                } else {
                    lastFailedTransferDirection = TransferDirection.RESTORE
                    CloudTransferManager.markRestoreFailed(manifest.backupId, err.message)
                    TransferNotificationHelper.showRetryableFailure(
                        context = context,
                        transferId = manifest.backupId,
                        isRestore = true,
                        title = "TeleVault Restore Interrupted",
                        message = err.message ?: "Tap Retry to resume from verified part.",
                        enabledByUser = settings.value.backupNotificationsEnabled
                    )
                    _cloudProgress.value = _cloudProgress.value.copy(
                        isRunning = false,
                        stage = CloudTransferStage.FAILED,
                        errorMessage = err.message
                    )
                }
                _uiNotice.value = err.message ?: "Restore failed"
                false
            }
        )
    }

    fun clearRestoreReport() { _lastRestoreReport.value = null }

    fun deleteCloudBackup(remote: TelegramRemoteBackupSummary) {
        val s = settings.value
        viewModelScope.launch {
            val msgIds = buildList {
                if (remote.manifestMessageId > 0L) add(remote.manifestMessageId)
                remote.parts.forEach { if (it.telegramMessageId > 0L) add(it.telegramMessageId) }
            }
            // Optimistic local removal first for instant UI response
            withContext(Dispatchers.IO) {
                vaultDao.deleteById(remote.backupId)
                cloudDao.deleteBackupRun(remote.backupId)
                cloudDao.deletePartsForBackup(remote.backupId)
            }
            _remoteBackups.value = _remoteBackups.value.filterNot { it.backupId == remote.backupId }

            val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
            val online = NetworkAdaptationEngine.isOnline(context)
            val remoteOk = if (online && s.telegramLinked && s.telegramSessionToken.isNotBlank()) {
                telegramClient.deleteCloudBackup(
                    backendBaseUrl = backendUrl,
                    sessionToken = s.telegramSessionToken,
                    backupId = remote.backupId,
                    messageIds = msgIds
                ).isSuccess
            } else {
                false
            }
            if (remoteOk) {
                _uiNotice.value = "Deleted ${remote.backupId} from Saved Messages"
                refreshRemoteBackups()
            } else {
                PendingCloudActionQueue.enqueueDelete(context, remote.backupId, msgIds)
                _uiNotice.value = "Deleted locally — will sync with Telegram when online"
            }
        }
    }

    // -------------------------------------------------------------------------
    // Photos Gallery, Zero-Loading Index, Daily Auto-Backup & Streaming Viewers
    // -------------------------------------------------------------------------
    fun rememberSessionDecryptPassword(password: String) {
        sessionDecryptPassword = password
        if (password.isNotBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                val sealed = KeystorePassphraseVault.sealForSchedule(password)
                if (sealed.isNotBlank()) {
                    settingsRepo.setSealedSchedulePassphrase(sealed)
                }
            }
        }
    }

    fun getSessionDecryptPassword(): String = sessionDecryptPassword

    fun resolveSavedVaultPassword(): String {
        if (sessionDecryptPassword.isNotBlank()) return sessionDecryptPassword
        val s = settings.value
        val accountId = resolveEffectiveTelegramUserId(s.telegramUserId, s.telegramPhoneMasked, s.telegramChatLabel)
        if (accountId.isNotBlank()) {
            val savedChars = EncryptedVaultPrefs.loadVaultKeyForAccount(context, accountId)
            if (savedChars != null && savedChars.isNotEmpty()) {
                val resolved = String(savedChars)
                savedChars.fill('\u0000')
                if (resolved.isNotBlank()) {
                    sessionDecryptPassword = resolved
                    _needsVaultPasswordForAccount.value = false
                    return resolved
                }
            }
        }
        val sealed = s.sealedSchedulePassphrase
        if (sealed.isNotBlank()) {
            val unsealedChars = KeystorePassphraseVault.unsealForSchedule(sealed)
            if (unsealedChars != null && unsealedChars.isNotEmpty()) {
                val resolved = String(unsealedChars)
                unsealedChars.fill('\u0000')
                if (resolved.isNotBlank()) {
                    sessionDecryptPassword = resolved
                    _needsVaultPasswordForAccount.value = false
                    return resolved
                }
            }
        }
        return ""
    }

    fun updatePhotoAlbumFilter(filter: PhotoAlbumFilter) {
        _photoAlbumFilter.value = filter
    }

    fun refreshGalleryAndVaultIndex(remoteList: List<TelegramRemoteBackupSummary> = _remoteBackups.value) {
        if (_isSyncingGallery.value) return
        viewModelScope.launch {
            _isSyncingGallery.value = true
            try {
                val localRuns = cloudDao.getBackupRunsList()
                MediaIndexSyncEngine.syncVaultEntries(db, localRuns, remoteList)
                MediaIndexSyncEngine.syncGalleryMediaIndex(context, vaultDao, galleryDao)
                // Warm lightweight WebP thumbnails in background for the newest items
                val newest = galleryDao.getPendingUploadItems().take(40)
                val maxCache = settings.value.cacheLimitPreset.maxBytes
                withContext(Dispatchers.IO) {
                    newest.forEach { item ->
                        if (item.thumbnailPath.isBlank() && item.localUri.isNotBlank()) {
                            val file = ThumbnailHelper.getOrGenerateMediaThumbnail(
                                context = context,
                                mediaKey = item.mediaKey,
                                localUriString = item.localUri,
                                isVideo = item.isVideo,
                                maxTotalCacheBytes = maxCache
                            )
                            if (file != null) galleryDao.updateThumbnail(item.mediaKey, file.absolutePath)
                        }
                    }
                }
                refreshStorageMetrics()
            } finally {
                _isSyncingGallery.value = false
            }
        }
    }

    fun updatePhotoBackupSchedule(schedule: PhotoBackupSchedule) {
        viewModelScope.launch {
            val s = settings.value
            settingsRepo.setPhotoBackupSchedule(schedule)
            DailyPhotosBackupWorker.schedule(
                context = context,
                schedule = schedule,
                wifiOnly = s.photoBackupWifiOnly,
                chargingOnly = s.photoBackupChargingOnly,
                batteryNotLow = s.photoBackupBatteryNotLow,
                targetHour = s.cloudScheduleHour,
                targetMinute = s.cloudScheduleMinute
            )
            _uiNotice.value = if (schedule == PhotoBackupSchedule.OFF) "Daily photo auto-backup turned off"
            else "Photo auto-backup scheduled: ${schedule.label}"
        }
    }

    fun updatePhotoBackupWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setPhotoBackupWifiOnly(enabled)
            val s = settings.value
            DailyPhotosBackupWorker.schedule(
                context, s.photoBackupSchedule, enabled, s.photoBackupChargingOnly, s.photoBackupBatteryNotLow,
                s.cloudScheduleHour, s.cloudScheduleMinute
            )
        }
    }

    fun updatePhotoBackupChargingOnly(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setPhotoBackupChargingOnly(enabled)
            val s = settings.value
            DailyPhotosBackupWorker.schedule(
                context, s.photoBackupSchedule, s.photoBackupWifiOnly, enabled, s.photoBackupBatteryNotLow,
                s.cloudScheduleHour, s.cloudScheduleMinute
            )
        }
    }

    fun updatePhotoBackupBatteryNotLow(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setPhotoBackupBatteryNotLow(enabled)
            val s = settings.value
            DailyPhotosBackupWorker.schedule(
                context, s.photoBackupSchedule, s.photoBackupWifiOnly, s.photoBackupChargingOnly, enabled,
                s.cloudScheduleHour, s.cloudScheduleMinute
            )
        }
    }

    fun updatePhotoBackupFolders(csv: String) {
        viewModelScope.launch { settingsRepo.setPhotoBackupFoldersCsv(csv) }
    }

    fun triggerPhotoBackupNow() {
        val s = settings.value
        if (!s.telegramLinked) {
            _uiNotice.value = "Sign in to Telegram Saved Messages first."
            return
        }
        if (s.sealedSchedulePassphrase.isBlank()) {
            _uiNotice.value = "Run one backup with 'Save for scheduled backups' enabled first."
            return
        }
        DailyPhotosBackupWorker.enqueueImmediate(context, s.photoBackupWifiOnly)
        _uiNotice.value = "Queued background photo backup"
    }

    fun toggleGalleryFavorite(mediaKey: String, currentlyFavorite: Boolean) {
        _activeMediaViewer.update { current ->
            if (current is ActiveMediaViewer.PhotoGallery) {
                current.copy(
                    items = current.items.map { photo ->
                        if (photo.key == mediaKey) photo.copy(isFavorite = !currentlyFavorite) else photo
                    }
                )
            } else {
                current
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            galleryDao.setFavorite(mediaKey, !currentlyFavorite)
        }
    }

    fun markItemsCloudOnlyAfterDelete(items: List<GalleryMediaEntity>) {
        viewModelScope.launch(Dispatchers.IO) {
            items.forEach { galleryDao.markCloudOnly(it.mediaKey) }
            _uiNotice.value = "Freed up device space for ${items.size} verified item(s)"
        }
    }

    fun createVirtualCloudFolder(displayName: String, parentPath: String) {
        val clean = displayName.trim().replace('/', '_')
        if (clean.isEmpty()) return
        val path = if (parentPath == "/") "/$clean" else "${parentPath.trimEnd('/')}/$clean"
        val folder = CloudFolderEntity(folderPath = path, displayName = clean, parentPath = parentPath)
        _optimisticFolders.update { it + folder }
        _uiNotice.value = "Created virtual folder: $clean"
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                vaultDao.upsertFolder(folder)
            }.onFailure { err ->
                _optimisticFolders.update { list -> list.filterNot { it.folderPath == path } }
                DiagnosticLogBuffer.recordError("VAULT", "FOLDER_FAIL", err.message ?: "Folder create failed")
                _uiNotice.value = "Couldn't save folder — reverted change"
            }.onSuccess {
                _optimisticFolders.update { list -> list.filterNot { it.folderPath == path } }
            }
        }
    }

    fun renameCloudVaultEntry(entry: CloudVaultEntryEntity, newName: String) {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return
        val optimistic = entry.copy(originalFileName = cleanName, dateModifiedMillis = System.currentTimeMillis())
        _optimisticVaultOverrides.update { it + (entry.backupId to optimistic) }
        _uiNotice.value = "Renamed to $cleanName"
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                vaultDao.rename(entry.backupId, cleanName)
            }.onFailure { err ->
                _optimisticVaultOverrides.update { it - entry.backupId }
                DiagnosticLogBuffer.recordError("VAULT", "RENAME_FAIL", err.message ?: "Rename failed")
                _uiNotice.value = "Rename failed — reverted to ${entry.originalFileName}"
            }.onSuccess {
                _optimisticVaultOverrides.update { it - entry.backupId }
                autoSyncMasterIndexIfKeyAvailable()
            }
        }
    }

    fun moveCloudVaultEntry(entry: CloudVaultEntryEntity, folderPath: String) {
        val optimistic = entry.copy(virtualFolderPath = folderPath)
        _optimisticVaultOverrides.update { it + (entry.backupId to optimistic) }
        _uiNotice.value = "Moved to $folderPath"
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                vaultDao.moveToFolder(entry.backupId, folderPath)
            }.onFailure { err ->
                _optimisticVaultOverrides.update { it - entry.backupId }
                DiagnosticLogBuffer.recordError("VAULT", "MOVE_FAIL", err.message ?: "Move failed")
                _uiNotice.value = "Move failed — reverted"
            }.onSuccess {
                _optimisticVaultOverrides.update { it - entry.backupId }
                autoSyncMasterIndexIfKeyAvailable()
            }
        }
    }

    fun toggleCloudVaultFavorite(entry: CloudVaultEntryEntity) {
        val nextFav = !entry.isFavorite
        val optimistic = entry.copy(isFavorite = nextFav)
        _optimisticVaultOverrides.update { it + (entry.backupId to optimistic) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                vaultDao.setFavorite(entry.backupId, nextFav)
            }.onFailure { err ->
                _optimisticVaultOverrides.update { it - entry.backupId }
                DiagnosticLogBuffer.recordError("VAULT", "FAV_FAIL", err.message ?: "Favorite toggle failed")
                _uiNotice.value = "Couldn't update favorite — reverted"
            }.onSuccess {
                _optimisticVaultOverrides.update { it - entry.backupId }
                if (nextFav && settings.value.autoPinFavoritesOffline) {
                    autoPinFavoriteIfWithinCap(entry.copy(isFavorite = true))
                }
            }
        }
    }

    fun toggleCloudLocked(entry: CloudVaultEntryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val next = !entry.isLocked
            vaultDao.setLocked(entry.backupId, next)
            autoSyncMasterIndexIfKeyAvailable()
            _uiNotice.value = if (next) "Moved to Locked Folder" else "Removed from Locked Folder"
        }
    }

    fun bulkMoveCloudVaultEntries(entries: List<CloudVaultEntryEntity>, folderPath: String) {
        if (entries.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            entries.forEach { vaultDao.moveToFolder(it.backupId, folderPath) }
            _uiNotice.value = "Moved ${entries.size} item(s) to $folderPath"
        }
    }

    fun bulkMoveCloudToLocked(entries: List<CloudVaultEntryEntity>) {
        if (entries.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            entries.forEach { vaultDao.setLocked(it.backupId, true) }
            _uiNotice.value = "Moved ${entries.size} item(s) to Secure Locked Folder"
        }
    }

    fun bulkToggleCloudFavorite(entries: List<CloudVaultEntryEntity>) {
        if (entries.isEmpty()) return
        val targetFav = entries.any { !it.isFavorite }
        viewModelScope.launch(Dispatchers.IO) {
            entries.forEach { vaultDao.setFavorite(it.backupId, targetFav) }
            _uiNotice.value = if (targetFav) "Starred ${entries.size} item(s)" else "Removed stars from ${entries.size} item(s)"
            if (targetFav && settings.value.autoPinFavoritesOffline) {
                entries.forEach { autoPinFavoriteIfWithinCap(it.copy(isFavorite = true)) }
            }
        }
    }

    fun toggleGalleryLocked(media: GalleryMediaEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val next = !media.isLocked
            galleryDao.setLocked(media.mediaKey, next)
            _uiNotice.value = if (next) "Photo moved to Locked Folder" else "Photo returned to Photos"
        }
    }

    fun moveCloudToTrash(entries: List<CloudVaultEntryEntity>) {
        if (entries.isEmpty()) return
        val ids = entries.map { it.backupId }.toSet()
        _optimisticTrashedIds.update { it + ids }
        _uiNotice.value = "Moved ${entries.size} item(s) to Trash (30 days)"
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            runCatching {
                entries.forEach { vaultDao.moveToTrash(it.backupId, now) }
                refreshCleanerScan()
            }.onFailure { err ->
                _optimisticTrashedIds.update { it - ids }
                DiagnosticLogBuffer.recordError("VAULT", "TRASH_FAIL", err.message ?: "Move to trash failed")
                _uiNotice.value = "Couldn't move to Trash — reverted"
            }.onSuccess {
                _optimisticTrashedIds.update { it - ids }
            }
        }
    }

    fun restoreCloudFromTrash(entry: CloudVaultEntryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            vaultDao.restoreFromTrash(entry.backupId)
            refreshCleanerScan()
            _uiNotice.value = "Restored ${entry.originalFileName}"
        }
    }

    fun deleteTrashedForever(entry: CloudVaultEntryEntity) {
        deleteCloudVaultEntries(listOf(entry))
    }

    fun emptyTrash() {
        val all = trashedCloudEntries.value
        if (all.isNotEmpty()) deleteCloudVaultEntries(all)
    }

    fun purgeExpiredTrash() {
        viewModelScope.launch(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
            val expired = vaultDao.getExpiredTrashedEntries(cutoff)
            if (expired.isNotEmpty()) {
                deleteCloudVaultEntries(expired)
            }
        }
    }

    fun pinCloudFileOffline(entry: CloudVaultEntryEntity, password: String) {
        rememberSessionDecryptPassword(password)
        val s = settings.value
        val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
        if (chunks.isEmpty()) {
            _uiNotice.value = "No cloud chunks found for ${entry.originalFileName}"
            return
        }
        viewModelScope.launch {
            val offlineDir = File(context.filesDir, "offline_vault").apply { mkdirs() }
            val safeName = entry.originalFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(offlineDir, "${entry.backupId}_$safeName")
            _activeMediaViewer.value = ActiveMediaViewer.Preparing(
                title = entry.originalFileName,
                statusText = "Saving offline copy...",
                completed = 0,
                total = chunks.size
            )
            val res = ParallelChunkDownloader.downloadDecryptAndMerge(
                context = context,
                telegramClient = telegramClient,
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                backupId = entry.backupId,
                chunks = chunks,
                password = password.toCharArray(),
                outputFile = target,
                expectedPlainSha256 = entry.sha256,
                parallelStreams = s.parallelDownloadStreams,
                maxCacheBytes = s.cacheLimitPreset.maxBytes
            ) { done, total, msg ->
                _activeMediaViewer.value = ActiveMediaViewer.Preparing(entry.originalFileName, msg, done, total)
            }
            _activeMediaViewer.value = null
            res.onSuccess { saved ->
                withContext(Dispatchers.IO) {
                    vaultDao.setOfflinePinned(entry.backupId, true, saved.absolutePath)
                }
                _uiNotice.value = "${entry.originalFileName} is now available offline"
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Unable to pin file offline"
            }
        }
    }

    fun unpinCloudFileOffline(entry: CloudVaultEntryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            if (entry.offlineLocalPath.isNotBlank()) {
                runCatching { File(entry.offlineLocalPath).delete() }
            }
            vaultDao.setOfflinePinned(entry.backupId, false, "")
            _uiNotice.value = "Removed offline copy for ${entry.originalFileName}"
        }
    }

    fun refreshCleanerScan() {
        viewModelScope.launch(Dispatchers.IO) {
            _duplicateCloudEntries.value = vaultDao.findDuplicateEntries()
            _largestCloudEntries.value = vaultDao.getLargestActiveEntries(50)
        }
    }

    fun saveVaultRecoveryKey(secret: String, recoveryType: String) {
        sessionDecryptPassword = secret
        _needsVaultPasswordForAccount.value = false
        val s = settings.value
        val accountId = resolveEffectiveTelegramUserId(s.telegramUserId, s.telegramPhoneMasked, s.telegramChatLabel)
        if (accountId.isNotBlank()) {
            val chars = secret.toCharArray()
            EncryptedVaultPrefs.saveVaultKeyForAccount(context, accountId, chars, recoveryType)
            chars.fill('\u0000')
        }
        viewModelScope.launch {
            settingsRepo.saveVaultRecoverySecret(secret, recoveryType)
            MasterIndexRecoveryEngine.exportEncryptedIndex(context, db, secret)
                .onSuccess { indexFile ->
                    syncMasterIndexToTelegramInBackground(indexFile)
                }
            _uiNotice.value = if (recoveryType == "PHRASE_12") {
                "12-word recovery key saved securely"
            } else {
                "Vault recovery password saved securely"
            }
        }
    }

    fun exportMasterIndexNow(secret: String) {
        viewModelScope.launch {
            MasterIndexRecoveryEngine.exportEncryptedIndex(context, db, secret)
                .onSuccess { file ->
                    syncMasterIndexToTelegramInBackground(file)
                    _uiNotice.value = "Encrypted master index saved & synced (${file.name})"
                }
                .onFailure { err ->
                    _uiNotice.value = err.message ?: "Failed to export master index"
                }
        }
    }

    private fun syncMasterIndexToTelegramInBackground(indexFile: File) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) return
        val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
        viewModelScope.launch(Dispatchers.IO) {
            val count = vaultDao.getActiveEntriesList().size
            telegramClient.uploadMasterIndex(
                backendBaseUrl = backendUrl,
                sessionToken = s.telegramSessionToken,
                indexFile = indexFile,
                deviceId = s.deviceUniqueId,
                entryCount = count
            ).onSuccess { resp ->
                if (resp.messageId > 0L) {
                    settingsRepo.setPinnedMasterIndexMessageId(resp.messageId)
                    DiagnosticLogBuffer.recordInfo("INDEX", "CLOUD_SYNC_OK", "Synced master index to Saved Messages")
                }
            }.onFailure { err ->
                DiagnosticLogBuffer.recordWarn("INDEX", "CLOUD_SYNC_FAIL", err.message ?: "Master index upload failed")
            }
        }
    }

    private fun autoSyncMasterIndexIfKeyAvailable() {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) return
        val secret = resolveSavedVaultPassword()
        if (secret.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            MasterIndexRecoveryEngine.exportEncryptedIndex(context, db, secret)
                .onSuccess { indexFile ->
                    if (indexFile.length() > 0L) {
                        syncMasterIndexToTelegramInBackground(indexFile)
                    }
                }
        }
    }

    fun restoreFromLocalMasterIndex(secret: String) {
        viewModelScope.launch {
            val file = MasterIndexRecoveryEngine.getLocalIndexFile(context)
            if (!file.exists()) {
                _uiNotice.value = "No local master index found yet."
                return@launch
            }
            MasterIndexRecoveryEngine.importEncryptedIndex(file, db, secret)
                .onSuccess { count ->
                    refreshGalleryAndVaultIndex(remoteList = _remoteBackups.value)
                    refreshCleanerScan()
                    refreshStorageMetrics()
                    _uiNotice.value = "Recovered $count vault item(s) from master index"
                }
                .onFailure { err ->
                    _uiNotice.value = err.message ?: "Unable to decrypt master index (check key)"
                }
        }
    }

    private suspend fun enforceOfflineSmartCap(maxBudgetBytes: Long) {
        var currentBytes = VaultCacheManager.offlinePinnedBytes(context)
        if (currentBytes <= maxBudgetBytes) return
        val pinned = offlineCloudEntries.value
            .sortedWith(compareBy<CloudVaultEntryEntity> { it.isFavorite }.thenBy { it.dateModifiedMillis })
        for (item in pinned) {
            if (currentBytes <= maxBudgetBytes) break
            val localFile = item.offlineLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }
            val freed = localFile?.takeIf { it.exists() }?.length() ?: item.totalPlainSizeBytes
            runCatching { localFile?.delete() }
            vaultDao.setOfflinePinned(item.backupId, false, "")
            currentBytes = (currentBytes - freed).coerceAtLeast(0L)
        }
        _offlinePinnedBytes.value = VaultCacheManager.offlinePinnedBytes(context)
    }

    private suspend fun autoPinFavoriteIfWithinCap(entry: CloudVaultEntryEntity) {
        val s = settings.value
        if (!s.autoPinFavoritesOffline || entry.isAvailableOffline) return
        val password = sessionDecryptPassword
        if (password.isBlank()) return
        if (!NetworkAdaptationEngine.isOnline(context) || !s.telegramLinked || s.telegramSessionToken.isBlank()) return

        val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
        if (chunks.isEmpty()) return

        val maxBudget = s.cacheLimitPreset.maxBytes
        var currentOffline = VaultCacheManager.offlinePinnedBytes(context)
        if (!VaultCacheManager.canAutoPinWithinCap(entry.totalPlainSizeBytes, currentOffline, maxBudget)) {
            // Try freeing non-favorite pinned files first so Favorites get priority
            val evictCandidates = offlineCloudEntries.value
                .filter { !it.isFavorite }
                .sortedBy { it.dateModifiedMillis }
            for (cand in evictCandidates) {
                if (VaultCacheManager.canAutoPinWithinCap(entry.totalPlainSizeBytes, currentOffline, maxBudget)) break
                val f = cand.offlineLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }
                val freed = f?.takeIf { it.exists() }?.length() ?: 0L
                runCatching { f?.delete() }
                vaultDao.setOfflinePinned(cand.backupId, false, "")
                currentOffline = (currentOffline - freed).coerceAtLeast(0L)
            }
        }

        if (!VaultCacheManager.canAutoPinWithinCap(entry.totalPlainSizeBytes, currentOffline, maxBudget)) {
            DiagnosticLogBuffer.recordInfo("OFFLINE", "SKIP_CAP", "Favorite exceeds smart offline cache cap")
            return
        }

        val offlineDir = VaultCacheManager.getOfflineDir(context)
        val safeName = entry.originalFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val target = File(offlineDir, "${entry.backupId}_$safeName")
        val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
        ParallelChunkDownloader.downloadDecryptAndMerge(
            context = context,
            telegramClient = telegramClient,
            backendUrl = backendUrl,
            sessionToken = s.telegramSessionToken,
            backupId = entry.backupId,
            chunks = chunks,
            password = password.toCharArray(),
            outputFile = target,
            expectedPlainSha256 = entry.sha256,
            parallelStreams = s.parallelDownloadStreams,
            maxCacheBytes = maxBudget
        ).onSuccess { saved ->
            vaultDao.setOfflinePinned(entry.backupId, true, saved.absolutePath)
            _offlinePinnedBytes.value = VaultCacheManager.offlinePinnedBytes(context)
            DiagnosticLogBuffer.recordInfo("OFFLINE", "AUTOPIN_OK", "Auto-pinned favorite offline")
        }.onFailure { err ->
            DiagnosticLogBuffer.recordWarn("OFFLINE", "AUTOPIN_FAIL", err.message ?: "Favorite auto-pin failed")
        }
    }

    fun deleteCloudVaultEntries(entries: List<CloudVaultEntryEntity>) {
        if (entries.isEmpty()) return
        val s = settings.value
        viewModelScope.launch {
            val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
            val online = NetworkAdaptationEngine.isOnline(context) && s.telegramLinked && s.telegramSessionToken.isNotBlank()
            var queuedOffline = 0
            entries.forEach { entry ->
                val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
                val msgIds = chunks.mapNotNull { it.telegramMessageId.takeIf { id -> id > 0L } }
                // Optimistic local removal first so UI updates in 0ms
                withContext(Dispatchers.IO) {
                    if (entry.offlineLocalPath.isNotBlank()) {
                        runCatching { File(entry.offlineLocalPath).delete() }
                    }
                    vaultDao.deleteById(entry.backupId)
                    cloudDao.deleteBackupRun(entry.backupId)
                    cloudDao.deletePartsForBackup(entry.backupId)
                }
                if (msgIds.isNotEmpty() || !entry.backupId.startsWith("LOCKED_")) {
                    val deletedRemote = if (online) {
                        telegramClient.deleteCloudBackup(
                            backendBaseUrl = backendUrl,
                            sessionToken = s.telegramSessionToken,
                            backupId = entry.backupId,
                            messageIds = msgIds
                        ).isSuccess
                    } else {
                        false
                    }
                    if (!deletedRemote) {
                        queuedOffline++
                        PendingCloudActionQueue.enqueueDelete(context, entry.backupId, msgIds)
                    }
                }
            }
            refreshCleanerScan()
            if (queuedOffline > 0) {
                _uiNotice.value = "Deleted locally — will sync with Telegram when online"
            } else {
                _uiNotice.value = "Deleted ${entries.size} file(s) from Cloud Vault"
                refreshRemoteBackups()
            }
        }
    }

    fun deleteLocalStorageItems(items: List<LocalStorageItem>) {
        viewModelScope.launch(Dispatchers.IO) {
            var count = 0
            items.forEach { item ->
                val f = File(item.path)
                val deletedFile = f.exists() && runCatching {
                    if (f.isDirectory) f.deleteRecursively() else f.delete()
                }.getOrDefault(false)
                if (deletedFile) {
                    count++
                } else if (item.contentUri.isNotBlank()) {
                    val deletedUri = runCatching {
                        context.contentResolver.delete(Uri.parse(item.contentUri), null, null) > 0
                    }.getOrDefault(false)
                    if (deletedUri) count++
                }
            }
            _uiNotice.value = "Deleted $count local item(s)"
        }
    }

    fun dismissMediaViewer() { _activeMediaViewer.value = null }
    fun closeAudioPlayer() { _audioPlayerState.value = null }

    fun selectAudioQueueTrack(index: Int) {
        val current = _audioPlayerState.value ?: return
        if (index !in current.queue.indices) return
        val next = current.queue[index]
        _audioPlayerState.value = current.copy(
            title = next.title,
            subtitle = next.subtitle,
            uri = next.uri,
            isTeleVaultStream = next.isTeleVaultStream,
            streamBackupId = next.streamBackupId,
            currentIndex = index
        )
    }

    fun openLocalStorageItem(item: LocalStorageItem) {
        val file = File(item.path)
        val hasDirectFile = file.exists() && file.canRead()
        val uri = when {
            item.contentUri.isNotBlank() -> Uri.parse(item.contentUri)
            hasDirectFile -> Uri.fromFile(file)
            else -> {
                _uiNotice.value = "File no longer accessible"
                return
            }
        }
        val mime = item.mimeType
        val ext = item.name.substringAfterLast('.', "").lowercase()
        when {
            mime.startsWith("video/") -> {
                _activeMediaViewer.value = ActiveMediaViewer.Video(item.name, uri, isTeleVaultStream = false)
            }
            mime.startsWith("audio/") -> {
                val siblingTracks = file.parentFile?.listFiles()
                    ?.filter { f ->
                        f.isFile && f.extension.lowercase() in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus")
                    }
                    ?.sortedBy { it.name.lowercase() }
                    ?.map { AudioTrackItem(it.name, "Local Storage", Uri.fromFile(it), isTeleVaultStream = false) }
                    ?: emptyList()
                val idx = siblingTracks.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } ?: 0
                val queue = if (siblingTracks.size > 1) siblingTracks else listOf(
                    AudioTrackItem(item.name, "Local Storage", uri, isTeleVaultStream = false)
                )
                _audioPlayerState.value = AudioPlayerState(
                    title = item.name,
                    subtitle = "Local Storage",
                    uri = uri,
                    isTeleVaultStream = false,
                    queue = queue,
                    currentIndex = idx
                )
            }
            mime.startsWith("image/") -> {
                viewModelScope.launch {
                    val imageExts = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "dng")
                    val siblingPhotos = withContext(Dispatchers.IO) {
                        val parent = file.parentFile
                        val listed = if (parent != null && parent.isDirectory && parent.canRead()) {
                            parent.listFiles()
                                ?.filter { f -> f.isFile && f.extension.lowercase() in imageExts }
                                ?.sortedBy { it.name.lowercase() }
                                .orEmpty()
                        } else {
                            emptyList()
                        }
                        listed.map { sibling ->
                            val isTapped = sibling.absolutePath == file.absolutePath || Uri.fromFile(sibling) == uri
                            PhotoViewerItem(
                                key = if (isTapped) item.path else sibling.absolutePath,
                                title = if (isTapped) item.name else sibling.name,
                                localUri = if (isTapped) uri.toString() else Uri.fromFile(sibling).toString(),
                                thumbnailPath = "",
                                cloudBackupId = "",
                                sizeBytes = if (isTapped) item.sizeBytes else sibling.length(),
                                dateTakenMillis = if (isTapped) item.lastModifiedMillis else sibling.lastModified(),
                                isFavorite = false,
                                isCloudOnly = false
                            )
                        }
                    }
                    val fallbackItem = PhotoViewerItem(
                        key = item.path,
                        title = item.name,
                        localUri = uri.toString(),
                        thumbnailPath = "",
                        cloudBackupId = "",
                        sizeBytes = item.sizeBytes,
                        dateTakenMillis = item.lastModifiedMillis,
                        isFavorite = false,
                        isCloudOnly = false
                    )
                    val items = if (siblingPhotos.isNotEmpty() && siblingPhotos.any { it.key == item.path || it.localUri == uri.toString() }) {
                        siblingPhotos
                    } else {
                        listOf(fallbackItem)
                    }
                    val initialIdx = items.indexOfFirst {
                        it.key == item.path || it.localUri == uri.toString()
                    }.coerceAtLeast(0)
                    _activeMediaViewer.value = ActiveMediaViewer.PhotoGallery(
                        items = items,
                        initialIndex = initialIdx
                    )
                }
            }
            ext == "pdf" || mime.startsWith("text/") ||
                ext in setOf("json", "xml", "log", "md", "csv", "kt", "java", "py", "js", "ts", "yml", "yaml", "apk") ||
                ArchiveInspectorHelper.isSupportedArchive(item.name) -> {
                viewModelScope.launch {
                    val targetFile = if (hasDirectFile) {
                        file
                    } else {
                        withContext(Dispatchers.IO) {
                            val cached = File(context.cacheDir, "preview_${item.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
                            runCatching {
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    cached.outputStream().use { out -> input.copyTo(out) }
                                }
                                cached.takeIf { it.exists() && it.length() > 0L }
                            }.getOrNull()
                        }
                    }
                    if (targetFile == null) {
                        _uiNotice.value = "Unable to open ${item.name}"
                        return@launch
                    }
                    when {
                        ext == "pdf" -> _activeMediaViewer.value = ActiveMediaViewer.Pdf(item.name, targetFile)
                        ext == "apk" -> installApk(targetFile.absolutePath)
                        ArchiveInspectorHelper.isSupportedArchive(item.name) -> _activeMediaViewer.value = ActiveMediaViewer.Archive(item.name, targetFile)
                        else -> _activeMediaViewer.value = ActiveMediaViewer.TextCode(item.name, targetFile)
                    }
                }
            }
            else -> _uiNotice.value = "Preview not supported for .$ext — upload or open externally"
        }
    }

    fun openGalleryMediaItem(
        item: GalleryMediaEntity,
        currentList: List<GalleryMediaEntity>,
        onNeedPassword: (CloudVaultEntryEntity) -> Unit
    ) {
        if (item.isVideo) {
            if (item.localUri.isNotBlank()) {
                _activeMediaViewer.value = ActiveMediaViewer.Video(
                    item.displayName,
                    Uri.parse(item.localUri),
                    isTeleVaultStream = false
                )
                return
            }
            if (item.cloudBackupId.isNotBlank()) {
                viewModelScope.launch {
                    val entry = vaultDao.getById(item.cloudBackupId)
                    if (entry == null) {
                        _uiNotice.value = "Cloud video metadata missing — pull to refresh"
                        return@launch
                    }
                    val pw = resolveSavedVaultPassword()
                    if (pw.isNotBlank()) openCloudVaultEntryWithPassword(entry, pw)
                    else onNeedPassword(entry)
                }
            }
            return
        }

        // Google Photos-style progressive preview: ALWAYS open PhotoViewerDialog immediately
        // with cached low-res thumbnail + sibling swipe, and seamlessly upgrade cloud-only
        // photos to Ultra HD Original in the background!
        val photoList = currentList.filter { !it.isVideo }.map {
            PhotoViewerItem(
                key = it.mediaKey,
                title = it.displayName,
                localUri = it.localUri,
                thumbnailPath = it.thumbnailPath,
                cloudBackupId = it.cloudBackupId,
                sizeBytes = it.sizeBytes,
                dateTakenMillis = it.dateTakenMillis,
                isFavorite = it.isFavorite,
                isCloudOnly = it.localUri.isBlank() || it.syncState == MediaSyncState.CLOUD_ONLY
            )
        }
        val idx = photoList.indexOfFirst { it.key == item.mediaKey }.coerceAtLeast(0)
        val safeItems = if (photoList.isNotEmpty()) {
            photoList
        } else {
            listOf(
                PhotoViewerItem(
                    key = item.mediaKey,
                    title = item.displayName,
                    localUri = item.localUri,
                    thumbnailPath = item.thumbnailPath,
                    cloudBackupId = item.cloudBackupId,
                    sizeBytes = item.sizeBytes,
                    dateTakenMillis = item.dateTakenMillis,
                    isFavorite = item.isFavorite,
                    isCloudOnly = item.localUri.isBlank()
                )
            )
        }
        _activeMediaViewer.value = ActiveMediaViewer.PhotoGallery(safeItems, idx)
    }

    fun resolveCloudOriginalPhotoToCache(
        cloudBackupId: String,
        onLoaded: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (cloudBackupId.isBlank()) {
            onError("Missing cloud backup reference")
            return
        }
        val s = settings.value
        val pw = resolveSavedVaultPassword()
        if (pw.isBlank()) {
            onError("Unlock vault password to load Ultra HD original")
            return
        }
        viewModelScope.launch {
            val entry = vaultDao.getById(cloudBackupId)
            if (entry == null) {
                onError("Cloud entry missing — refresh to sync")
                return@launch
            }
            val offlineFile = entry.offlineLocalPath.takeIf { it.isNotBlank() }?.let(::File)
            if (offlineFile != null && offlineFile.exists() && offlineFile.length() > 0L) {
                onLoaded(Uri.fromFile(offlineFile).toString())
                return@launch
            }
            val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
            if (chunks.isEmpty()) {
                onError("No cloud chunks found")
                return@launch
            }
            val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
            val res = TeleVaultStreamHelper.materializeToCacheFile(
                context = context,
                telegramClient = telegramClient,
                backendUrl = backendUrl,
                sessionToken = s.telegramSessionToken,
                backupId = entry.backupId,
                originalFileName = entry.originalFileName,
                chunks = chunks,
                password = pw.toCharArray(),
                expectedSha256 = entry.sha256,
                parallelStreams = s.parallelDownloadStreams,
                maxCacheBytes = s.cacheLimitPreset.maxBytes
            ) { _, _, _ -> }
            res.onSuccess { file ->
                // Cache a lightweight WebP thumbnail so future grid/preview loads are instant
                if (entry.thumbnailLocalPath.isBlank()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val thumb = ThumbnailHelper.generateThumbnailFromFile(
                            context = context,
                            cacheKey = entry.backupId,
                            sourceFile = file,
                            isVideo = false,
                            maxTotalCacheBytes = s.cacheLimitPreset.maxBytes
                        )
                        if (thumb != null) {
                            vaultDao.upsert(entry.copy(thumbnailLocalPath = thumb.absolutePath))
                        }
                    }
                }
                refreshStorageMetrics()
                onLoaded(Uri.fromFile(file).toString())
            }.onFailure { err ->
                onError(err.message ?: "Failed to load original HD photo")
            }
        }
    }

    fun importPhotosToLockedFolder(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val lockedDir = ensureLockedVaultDir()
            var imported = 0
            val now = System.currentTimeMillis()
            uris.forEach { uri ->
                val result = copyUriToLockedVault(uri, lockedDir, "media")
                if (result != null) {
                    val (dest, displayName, mime) = result
                    val ext = displayName.substringAfterLast('.', "").lowercase()
                    val isVideo = mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi", "3gp")
                    val mediaKey = "locked_${UUID.randomUUID()}"
                    val thumb = ThumbnailHelper.generateThumbnailFromFile(
                        context = context,
                        cacheKey = mediaKey,
                        sourceFile = dest,
                        isVideo = isVideo,
                        maxTotalCacheBytes = settings.value.cacheLimitPreset.maxBytes
                    )
                    galleryDao.upsert(
                        GalleryMediaEntity(
                            mediaKey = mediaKey,
                            displayName = displayName,
                            mimeType = if (mime.isNotBlank()) mime else if (isVideo) "video/mp4" else "image/jpeg",
                            isVideo = isVideo,
                            localUri = Uri.fromFile(dest).toString(),
                            localPath = dest.absolutePath,
                            thumbnailPath = thumb?.absolutePath.orEmpty(),
                            bucketName = "Locked Folder",
                            dateTakenMillis = now,
                            sizeBytes = dest.length(),
                            durationMs = 0L,
                            syncState = MediaSyncState.LOCAL_ONLY,
                            isLocked = true
                        )
                    )
                    imported++
                }
            }
            if (imported > 0) {
                refreshStorageMetrics()
                _uiNotice.value = "Added $imported private photo(s)/video(s) to Locked Folder"
            } else {
                _uiNotice.value = "Unable to import selected media"
            }
        }
    }

    fun importDocumentsToLockedFolder(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val lockedDir = ensureLockedVaultDir()
            var imported = 0
            val now = System.currentTimeMillis()
            val devModel = settings.value.deviceName
            uris.forEach { uri ->
                val result = copyUriToLockedVault(uri, lockedDir, "doc")
                if (result != null) {
                    val (dest, displayName, mime) = result
                    val backupId = "locked_doc_${UUID.randomUUID()}"
                    vaultDao.upsert(
                        CloudVaultEntryEntity(
                            backupId = backupId,
                            originalFileName = displayName,
                            virtualFolderPath = "/Locked",
                            mimeType = mime,
                            categoryId = "LOCKED_VAULT",
                            deviceModel = devModel,
                            totalPlainSizeBytes = dest.length(),
                            totalEncryptedSizeBytes = dest.length(),
                            verificationStatus = "LOCAL_LOCKED",
                            isLocked = true,
                            isAvailableOffline = true,
                            offlineLocalPath = dest.absolutePath,
                            createdAtMillis = now,
                            dateModifiedMillis = now
                        )
                    )
                    imported++
                }
            }
            if (imported > 0) {
                refreshStorageMetrics()
                _uiNotice.value = "Added $imported file(s) to Secure Locked Folder"
            } else {
                _uiNotice.value = "Unable to import selected files"
            }
        }
    }

    fun moveGalleryItemsToLockedFolder(items: List<GalleryMediaEntity>) {
        if (items.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            items.forEach { galleryDao.setLocked(it.mediaKey, true) }
            _uiNotice.value = "Moved ${items.size} item(s) to Secure Locked Folder"
        }
    }

    fun moveLocalStorageItemsToLockedFolder(items: List<LocalStorageItem>) {
        val fileItems = items.filter { !it.isDirectory }
        if (fileItems.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val lockedDir = ensureLockedVaultDir()
            var lockedCount = 0
            val now = System.currentTimeMillis()
            val devModel = settings.value.deviceName
            fileItems.forEach { item ->
                val safeBase = item.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file" }
                val dest = File(lockedDir, "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}_$safeBase")
                val copied = runCatching {
                    val srcFile = File(item.path)
                    if (srcFile.exists() && srcFile.canRead()) {
                        srcFile.inputStream().use { input ->
                            dest.outputStream().use { out -> input.copyTo(out) }
                        }
                        true
                    } else if (item.contentUri.isNotBlank()) {
                        context.contentResolver.openInputStream(Uri.parse(item.contentUri))?.use { input ->
                            dest.outputStream().use { out -> input.copyTo(out) }
                        } != null
                    } else false
                }.getOrDefault(false)
                if (copied && dest.exists()) {
                    val ext = item.name.substringAfterLast('.', "").lowercase()
                    val mime = item.mimeType.ifBlank {
                        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                    }
                    if (mime.startsWith("image/") || mime.startsWith("video/")) {
                        val isVideo = mime.startsWith("video/")
                        val mediaKey = "locked_${UUID.randomUUID()}"
                        val thumb = ThumbnailHelper.generateThumbnailFromFile(
                            context = context,
                            cacheKey = mediaKey,
                            sourceFile = dest,
                            isVideo = isVideo,
                            maxTotalCacheBytes = settings.value.cacheLimitPreset.maxBytes
                        )
                        galleryDao.upsert(
                            GalleryMediaEntity(
                                mediaKey = mediaKey,
                                displayName = item.name,
                                mimeType = mime,
                                isVideo = isVideo,
                                localUri = Uri.fromFile(dest).toString(),
                                localPath = dest.absolutePath,
                                thumbnailPath = thumb?.absolutePath.orEmpty(),
                                bucketName = "Locked Folder",
                                dateTakenMillis = item.lastModifiedMillis.takeIf { it > 0L } ?: now,
                                sizeBytes = dest.length(),
                                durationMs = 0L,
                                syncState = MediaSyncState.LOCAL_ONLY,
                                isLocked = true
                            )
                        )
                    } else {
                        vaultDao.upsert(
                            CloudVaultEntryEntity(
                                backupId = "locked_doc_${UUID.randomUUID()}",
                                originalFileName = item.name,
                                virtualFolderPath = "/Locked",
                                mimeType = mime,
                                categoryId = "LOCKED_VAULT",
                                deviceModel = devModel,
                                totalPlainSizeBytes = dest.length(),
                                totalEncryptedSizeBytes = dest.length(),
                                verificationStatus = "LOCAL_LOCKED",
                                isLocked = true,
                                isAvailableOffline = true,
                                offlineLocalPath = dest.absolutePath,
                                createdAtMillis = now,
                                dateModifiedMillis = now
                            )
                        )
                    }
                    lockedCount++
                }
            }
            if (lockedCount > 0) {
                refreshStorageMetrics()
                _uiNotice.value = "Moved $lockedCount file(s) to Secure Locked Folder"
            } else {
                _uiNotice.value = "Unable to lock selected file(s)"
            }
        }
    }

    private fun ensureLockedVaultDir(): File {
        val dir = File(context.filesDir, "locked_vault").apply { mkdirs() }
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    private fun copyUriToLockedVault(uri: Uri, lockedDir: File, fallbackPrefix: String): Triple<File, String, String>? {
        return runCatching {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val displayName = resolveUriDisplayName(uri) ?: run {
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
                if (ext.isNotBlank()) "${fallbackPrefix}_${System.currentTimeMillis()}.$ext"
                else "${fallbackPrefix}_${System.currentTimeMillis()}"
            }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(lockedDir, "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}_$safeName")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            } ?: return null
            if (!dest.exists() || dest.length() <= 0L) return null
            val resolvedMime = mime.ifBlank {
                val ext = displayName.substringAfterLast('.', "").lowercase()
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
            }
            Triple(dest, displayName, resolvedMime)
        }.getOrNull()
    }

    private fun resolveUriDisplayName(uri: Uri): String? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    fun openCloudVaultEntryWithPassword(entry: CloudVaultEntryEntity, password: String) {
        rememberSessionDecryptPassword(password)
        val s = settings.value
        val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
        val localLockedFile = entry.offlineLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
        val mime = entry.mimeType
        val ext = entry.originalFileName.substringAfterLast('.', "").lowercase()

        if (chunks.isEmpty() && localLockedFile != null) {
            val localUri = Uri.fromFile(localLockedFile)
            when {
                mime.startsWith("video/") -> {
                    _activeMediaViewer.value = ActiveMediaViewer.Video(entry.originalFileName, localUri, isTeleVaultStream = false)
                }
                mime.startsWith("audio/") -> {
                    _audioPlayerState.value = AudioPlayerState(entry.originalFileName, "Locked Folder", localUri, isTeleVaultStream = false)
                }
                mime.startsWith("image/") -> {
                    val siblingLockedPhotos = lockedCloudEntries.value
                        .asSequence()
                        .filter { it.verificationStatus == "LOCAL_LOCKED" && it.mimeType.startsWith("image/") }
                        .mapNotNull { candidate ->
                            val lockedFile = candidate.offlineLocalPath.takeIf { it.isNotBlank() }?.let(::File)
                                ?.takeIf { it.exists() && it.canRead() }
                                ?: return@mapNotNull null
                            PhotoViewerItem(
                                key = candidate.backupId,
                                title = candidate.originalFileName,
                                localUri = Uri.fromFile(lockedFile).toString(),
                                thumbnailPath = "",
                                cloudBackupId = candidate.backupId,
                                sizeBytes = lockedFile.length(),
                                dateTakenMillis = candidate.createdAtMillis,
                                isFavorite = candidate.isFavorite,
                                isCloudOnly = false
                            )
                        }
                        .toList()
                    val fallbackItem = PhotoViewerItem(
                        key = entry.backupId,
                        title = entry.originalFileName,
                        localUri = localUri.toString(),
                        thumbnailPath = "",
                        cloudBackupId = entry.backupId,
                        sizeBytes = localLockedFile.length(),
                        dateTakenMillis = entry.createdAtMillis,
                        isFavorite = entry.isFavorite,
                        isCloudOnly = false
                    )
                    val items = if (siblingLockedPhotos.any { it.key == entry.backupId }) {
                        siblingLockedPhotos
                    } else {
                        listOf(fallbackItem)
                    }
                    val initialIdx = items.indexOfFirst { it.key == entry.backupId }.coerceAtLeast(0)
                    _activeMediaViewer.value = ActiveMediaViewer.PhotoGallery(
                        items = items,
                        initialIndex = initialIdx
                    )
                }
                ext == "pdf" -> _activeMediaViewer.value = ActiveMediaViewer.Pdf(entry.originalFileName, localLockedFile)
                ext == "apk" -> installApk(localLockedFile.absolutePath)
                ArchiveInspectorHelper.isSupportedArchive(entry.originalFileName) -> {
                    _activeMediaViewer.value = ActiveMediaViewer.Archive(entry.originalFileName, localLockedFile)
                }
                mime.startsWith("text/") || ext in setOf("json", "xml", "log", "md", "csv", "kt", "java", "py", "js", "ts", "yml", "yaml") -> {
                    _activeMediaViewer.value = ActiveMediaViewer.TextCode(entry.originalFileName, localLockedFile)
                }
                else -> _uiNotice.value = "Locked locally: ${entry.originalFileName} (${com.televault.aakif.util.Formatters.formatBytes(localLockedFile.length())})"
            }
            return
        }

        if (chunks.isEmpty()) {
            _uiNotice.value = "No cloud chunks found for ${entry.originalFileName}"
            return
        }
        val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }

        when {
            mime.startsWith("video/") -> {
                val streamUri = TeleVaultStreamRegistry.register(
                    TeleVaultStreamSession(
                        backupId = entry.backupId,
                        originalFileName = entry.originalFileName,
                        mimeType = mime,
                        totalPlainSizeBytes = entry.totalPlainSizeBytes,
                        chunks = chunks,
                        backendUrl = backendUrl,
                        sessionToken = s.telegramSessionToken,
                        password = password.toCharArray(),
                        maxCacheBytes = s.cacheLimitPreset.maxBytes
                    )
                )
                _activeMediaViewer.value = ActiveMediaViewer.Video(
                    title = entry.originalFileName,
                    uri = streamUri,
                    isTeleVaultStream = true,
                    streamBackupId = entry.backupId
                )
            }
            mime.startsWith("audio/") -> {
                val streamUri = TeleVaultStreamRegistry.register(
                    TeleVaultStreamSession(
                        backupId = entry.backupId,
                        originalFileName = entry.originalFileName,
                        mimeType = mime,
                        totalPlainSizeBytes = entry.totalPlainSizeBytes,
                        chunks = chunks,
                        backendUrl = backendUrl,
                        sessionToken = s.telegramSessionToken,
                        password = password.toCharArray(),
                        maxCacheBytes = s.cacheLimitPreset.maxBytes
                    )
                )
                _audioPlayerState.value = AudioPlayerState(
                    title = entry.originalFileName,
                    subtitle = "Encrypted Cloud Stream",
                    uri = streamUri,
                    isTeleVaultStream = true,
                    streamBackupId = entry.backupId
                )
            }
            mime.startsWith("image/") || ext == "pdf" ||
                (ext != "apk" && ArchiveInspectorHelper.isSupportedArchive(entry.originalFileName)) ||
                mime.startsWith("text/") ||
                ext in setOf("json", "xml", "log", "md", "csv", "kt", "java", "py", "js", "ts", "yml", "yaml") -> {
                viewModelScope.launch {
                    val offlineFile = entry.offlineLocalPath.takeIf { it.isNotBlank() }?.let { File(it) }
                    val res = if (entry.isAvailableOffline && offlineFile != null && offlineFile.exists()) {
                        Result.success(offlineFile)
                    } else {
                        _activeMediaViewer.value = ActiveMediaViewer.Preparing(entry.originalFileName, "Decrypting from Saved Messages...", 0, chunks.size)
                        TeleVaultStreamHelper.materializeToCacheFile(
                            context = context,
                            telegramClient = telegramClient,
                            backendUrl = backendUrl,
                            sessionToken = s.telegramSessionToken,
                            backupId = entry.backupId,
                            originalFileName = entry.originalFileName,
                            chunks = chunks,
                            password = password.toCharArray(),
                            expectedSha256 = entry.sha256,
                            parallelStreams = s.parallelDownloadStreams,
                            maxCacheBytes = s.cacheLimitPreset.maxBytes
                        ) { done, total, msg ->
                            _activeMediaViewer.value = ActiveMediaViewer.Preparing(entry.originalFileName, msg, done, total)
                        }
                    }
                    res.onSuccess { file ->
                        refreshStorageMetrics()
                        _activeMediaViewer.value = when {
                            mime.startsWith("image/") -> {
                                val siblingCloudPhotos = cloudVaultEntries.value
                                    .filter { !it.isTrashed && it.mimeType.startsWith("image/") }
                                    .map { candidate ->
                                        val isCurrent = candidate.backupId == entry.backupId
                                        val offlinePath = candidate.offlineLocalPath.takeIf { it.isNotBlank() && File(it).exists() }
                                        PhotoViewerItem(
                                            key = candidate.backupId,
                                            title = candidate.originalFileName,
                                            localUri = if (isCurrent) Uri.fromFile(file).toString() else offlinePath?.let { Uri.fromFile(File(it)).toString() }.orEmpty(),
                                            thumbnailPath = candidate.thumbnailLocalPath,
                                            cloudBackupId = candidate.backupId,
                                            sizeBytes = if (isCurrent) file.length() else candidate.totalPlainSizeBytes,
                                            dateTakenMillis = candidate.createdAtMillis,
                                            isFavorite = candidate.isFavorite,
                                            isCloudOnly = offlinePath == null
                                        )
                                    }
                                val finalItems = if (siblingCloudPhotos.any { it.key == entry.backupId }) {
                                    siblingCloudPhotos
                                } else {
                                    listOf(
                                        PhotoViewerItem(
                                            key = entry.backupId,
                                            title = entry.originalFileName,
                                            localUri = Uri.fromFile(file).toString(),
                                            thumbnailPath = entry.thumbnailLocalPath,
                                            cloudBackupId = entry.backupId,
                                            sizeBytes = file.length(),
                                            dateTakenMillis = entry.createdAtMillis,
                                            isFavorite = entry.isFavorite,
                                            isCloudOnly = !entry.isAvailableOffline
                                        )
                                    )
                                }
                                val initialIdx = finalItems.indexOfFirst { it.key == entry.backupId }.coerceAtLeast(0)
                                ActiveMediaViewer.PhotoGallery(
                                    items = finalItems,
                                    initialIndex = initialIdx
                                )
                            }
                            ext == "pdf" -> ActiveMediaViewer.Pdf(entry.originalFileName, file)
                            ext != "apk" && ArchiveInspectorHelper.isSupportedArchive(entry.originalFileName) -> {
                                ActiveMediaViewer.Archive(entry.originalFileName, file)
                            }
                            else -> ActiveMediaViewer.TextCode(entry.originalFileName, file)
                        }
                    }.onFailure { err ->
                        _activeMediaViewer.value = null
                        _uiNotice.value = err.message ?: "Unable to decrypt file (check password)"
                    }
                }
            }
            else -> {
                downloadCloudVaultEntryToDownloads(entry, password)
            }
        }
    }

    fun downloadCloudVaultEntryToDownloads(entry: CloudVaultEntryEntity, password: String) {
        rememberSessionDecryptPassword(password)
        val s = settings.value
        val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
        if (chunks.isEmpty()) {
            _uiNotice.value = "No cloud chunks available for ${entry.originalFileName}"
            return
        }
        viewModelScope.launch {
            val outDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TeleVault").apply { mkdirs() }
            val outFile = File(outDir, entry.originalFileName)
            _cloudProgress.value = CloudBackupProgressState(
                isRunning = true,
                backupId = entry.backupId,
                originalFileName = entry.originalFileName,
                stage = CloudTransferStage.DOWNLOADING_PARTS,
                phaseLabel = "Starting ${s.parallelDownloadStreams}-stream parallel download...",
                totalParts = chunks.size,
                totalBytes = entry.totalPlainSizeBytes
            )
            val res = ParallelChunkDownloader.downloadDecryptAndMerge(
                context = context,
                telegramClient = telegramClient,
                backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                backupId = entry.backupId,
                chunks = chunks,
                password = password.toCharArray(),
                outputFile = outFile,
                expectedPlainSha256 = entry.sha256,
                parallelStreams = s.parallelDownloadStreams,
                maxCacheBytes = s.cacheLimitPreset.maxBytes
            ) { done, total, statusText ->
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = true,
                    completedParts = done,
                    totalParts = total,
                    phaseLabel = statusText,
                    progressFraction = if (total > 0) done.toFloat() / total.toFloat() else 0f
                )
            }
            res.onSuccess { merged ->
                _cloudProgress.value = CloudBackupProgressState()
                refreshStorageMetrics()
                _uiNotice.value = "Saved & verified: Downloads/TeleVault/${merged.name}"
            }.onFailure { err ->
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = false,
                    stage = CloudTransferStage.FAILED,
                    errorMessage = err.message
                )
                _uiNotice.value = err.message ?: "Download & auto-merge failed"
            }
        }
    }

    fun bulkDownloadCloudEntries(entries: List<CloudVaultEntryEntity>, password: String) {
        val valid = entries.filter { !it.isTrashed && it.chunkManifestJson.isNotBlank() }
        if (valid.isEmpty()) {
            _uiNotice.value = "No backed-up cloud items selected"
            return
        }
        rememberSessionDecryptPassword(password)
        val s = settings.value
        val backendUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER }
        viewModelScope.launch {
            val outDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "TeleVault"
            ).apply { mkdirs() }
            var savedCount = 0
            val totalFiles = valid.size
            valid.forEachIndexed { idx, entry ->
                val chunks = MediaIndexSyncEngine.decodeSeekableChunks(entry.chunkManifestJson)
                if (chunks.isEmpty()) return@forEachIndexed
                val outFile = File(outDir, entry.originalFileName)
                val baseProgress = idx.toFloat() / totalFiles.toFloat()
                val fileSpan = 1f / totalFiles.toFloat()
                _cloudProgress.value = CloudBackupProgressState(
                    isRunning = true,
                    backupId = entry.backupId,
                    originalFileName = entry.originalFileName,
                    operationLabel = "Downloading ${idx + 1}/$totalFiles",
                    stage = CloudTransferStage.DOWNLOADING_PARTS,
                    phaseLabel = "File ${idx + 1} of $totalFiles",
                    completedParts = idx,
                    totalParts = totalFiles,
                    progressFraction = baseProgress
                )
                TransferNotificationHelper.showLiveProgress(
                    context = context,
                    state = _cloudProgress.value,
                    isRestore = true,
                    enabledByUser = s.backupNotificationsEnabled
                )
                val res = ParallelChunkDownloader.downloadDecryptAndMerge(
                    context = context,
                    telegramClient = telegramClient,
                    backendUrl = backendUrl,
                    sessionToken = s.telegramSessionToken,
                    backupId = entry.backupId,
                    chunks = chunks,
                    password = password.toCharArray(),
                    outputFile = outFile,
                    expectedPlainSha256 = entry.sha256,
                    parallelStreams = s.parallelDownloadStreams,
                    maxCacheBytes = s.cacheLimitPreset.maxBytes
                ) { done, total, statusText ->
                    val innerFrac = if (total > 0) done.toFloat() / total.toFloat() else 0f
                    val overall = (baseProgress + innerFrac * fileSpan).coerceIn(0f, 1f)
                    val nextState = _cloudProgress.value.copy(
                        isRunning = true,
                        phaseLabel = "File ${idx + 1}/$totalFiles • $statusText",
                        progressFraction = overall
                    )
                    _cloudProgress.value = nextState
                    TransferNotificationHelper.showLiveProgress(
                        context = context,
                        state = nextState,
                        isRestore = true,
                        enabledByUser = settings.value.backupNotificationsEnabled
                    )
                }
                if (res.isSuccess) {
                    savedCount++
                }
            }
            _cloudProgress.value = CloudBackupProgressState()
            TransferNotificationHelper.cancelLive(context)
            refreshStorageMetrics()
            if (savedCount > 0) {
                TransferNotificationHelper.showCompletion(
                    context = context,
                    title = "Download Complete",
                    message = "Saved $savedCount of $totalFiles original file(s) to Downloads/TeleVault",
                    enabledByUser = settings.value.backupNotificationsEnabled
                )
                _uiNotice.value = "Downloaded $savedCount/$totalFiles original file(s) to Downloads/TeleVault"
            } else {
                _uiNotice.value = "Unable to download selected files"
            }
        }
    }

    fun bulkDownloadGalleryItems(items: List<GalleryMediaEntity>, password: String) {
        val ids = items.map { it.cloudBackupId }.filter { it.isNotBlank() }.toSet()
        if (ids.isEmpty()) {
            _uiNotice.value = "Selected photos are not backed up yet"
            return
        }
        viewModelScope.launch {
            val entries = ids.mapNotNull { vaultDao.getById(it) }
            if (entries.isEmpty()) {
                _uiNotice.value = "Cloud metadata missing — pull to refresh"
                return@launch
            }
            bulkDownloadCloudEntries(entries, password)
        }
    }

    fun bulkBackupUris(uris: List<Uri>, password: String) {
        if (uris.isEmpty()) return
        if (!settings.value.telegramLinked) {
            _uiNotice.value = "Connect Telegram Saved Messages first"
            return
        }
        setPickedCloudFiles(uris)
        startCloudBackup(
            password = password,
            incrementalOnly = settings.value.cloudIncrementalEnabled,
            storeForSchedule = true,
            rawLargeFileUri = if (uris.size == 1) uris.first() else null
        )
    }

    fun deleteGalleryCloudCopies(items: List<GalleryMediaEntity>) {
        val ids = items.map { it.cloudBackupId }.filter { it.isNotBlank() }.toSet()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val entries = ids.mapNotNull { vaultDao.getById(it) }
            if (entries.isNotEmpty()) {
                moveCloudToTrash(entries)
            }
            val cloudOnlyKeys = items.filter { it.localUri.isBlank() }.map { it.mediaKey }
            cloudOnlyKeys.forEach { key ->
                runCatching { galleryDao.deleteByKey(key) }
            }
        }
    }

    private fun computeDirBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }
}
