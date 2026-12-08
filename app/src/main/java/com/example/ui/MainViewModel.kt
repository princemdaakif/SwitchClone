package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.backup.BackupAccessMode
import com.example.backup.BackupAppEntry
import com.example.backup.BackupCryptoEngine
import com.example.backup.BackupEngine
import com.example.backup.BackupScheduleMode
import com.example.backup.CloudBackupCategory
import com.example.backup.CloudBackupEngine
import com.example.backup.CloudBackupManifest
import com.example.backup.CloudBackupProgressState
import com.example.backup.CloudRestoreManager
import com.example.backup.ExtrasBackupSummary
import com.example.backup.KeystorePassphraseVault
import com.example.backup.PersonalBackupSummary
import com.example.backup.RestoreReportSummary
import com.example.backup.TelegramBackupWorker
import com.example.backup.TelegramChunkPreset
import com.example.backup.TelegramCloudClient
import com.example.backup.TelegramMtprotoAuthStage
import com.example.backup.TelegramMtprotoAuthUiState
import com.example.backup.TelegramRemoteBackupSummary
import com.example.data.clone.CloneDataHelpers
import com.example.data.device.DeviceDataScanner
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettings
import com.example.data.local.CloudBackupRunEntity
import com.example.data.local.CloudRestoreRunEntity
import com.example.data.local.SafFolderEntity
import com.example.data.local.SettingsRepository
import com.example.data.local.TransferHistoryEntity
import com.example.data.local.TransferHistoryRepository
import com.example.data.model.AppLanguage
import com.example.data.model.CategoryTransferState
import com.example.data.model.CloneCategorySummary
import com.example.data.model.CloneCategoryType
import com.example.data.model.CloneRole
import com.example.data.model.DeviceFileItem
import com.example.data.model.FileCategoryTab
import com.example.data.model.PairingPayload
import com.example.data.model.PeerDevice
import com.example.data.model.ThemeAccentPreset
import com.example.data.model.ThemeMode
import com.example.data.model.TransferQueueItem
import com.example.data.model.TransferSessionStats
import com.example.data.model.TransferStatus
import com.example.permissions.PermissionItemUi
import com.example.permissions.PermissionManager
import com.example.transfer.OutgoingPayload
import com.example.transfer.TcpTransferEngine
import com.example.transfer.TransferForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class CloneWizardStep {
    ROLE_SELECTION,
    PAIRING,
    DATA_SELECTION,
    CLONING_DASHBOARD
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val settingsRepo = SettingsRepository(context)
    private val database = AppDatabase.getInstance(context)
    private val historyRepo = TransferHistoryRepository(database.transferHistoryDao())
    private val cloudBackupDao = database.cloudBackupDao()
    private val scanner = DeviceDataScanner(context)
    val wifiDirectManager = com.example.transfer.TransferCoordinator.getWifiDirectManager(context)
    private val transferEngine = com.example.transfer.TransferCoordinator.getTransferEngine(context)
    private val telegramClient = TelegramCloudClient()
    private val cloudBackupEngine = CloudBackupEngine(context, telegramClient)
    private val cloudRestoreManager = CloudRestoreManager(context, telegramClient)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    private val _setupCompletedState = MutableStateFlow<Boolean?>(null)
    val setupCompletedState: StateFlow<Boolean?> = _setupCompletedState.asStateFlow()

    private val _appUnlocked = MutableStateFlow(true)
    val appUnlocked: StateFlow<Boolean> = _appUnlocked.asStateFlow()

    val transferHistory: StateFlow<List<TransferHistoryEntity>> = historyRepo.allHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val cloudBackupRuns: StateFlow<List<CloudBackupRunEntity>> = cloudBackupDao.observeBackupRuns().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val cloudRestoreRuns: StateFlow<List<CloudRestoreRunEntity>> = cloudBackupDao.observeRestoreRuns().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val safFolders: StateFlow<List<SafFolderEntity>> = cloudBackupDao.observeSafFolders().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val transferQueue: StateFlow<List<TransferQueueItem>> = transferEngine.queue
    val sessionStats: StateFlow<TransferSessionStats> = transferEngine.sessionStats
    val discoveredPeers: StateFlow<List<PeerDevice>> = wifiDirectManager.discoveredPeers
    val wifiStatus: StateFlow<String> = wifiDirectManager.connectionState
    val pairingPayload: StateFlow<PairingPayload?> = wifiDirectManager.pairingPayload

    private val _permissions = MutableStateFlow(PermissionManager.evaluateAllPermissions(context))
    val permissions: StateFlow<List<PermissionItemUi>> = _permissions.asStateFlow()

    // Multi-tab File Picker state
    private val _activeFileTab = MutableStateFlow(FileCategoryTab.APPS)
    val activeFileTab: StateFlow<FileCategoryTab> = _activeFileTab.asStateFlow()

    private val _fileSearchQuery = MutableStateFlow("")
    val fileSearchQuery: StateFlow<String> = _fileSearchQuery.asStateFlow()

    private val _isLoadingFiles = MutableStateFlow(false)
    val isLoadingFiles: StateFlow<Boolean> = _isLoadingFiles.asStateFlow()

    private val _filesInTab = MutableStateFlow<List<DeviceFileItem>>(emptyList())
    val filteredFiles: StateFlow<List<DeviceFileItem>> = combine(_filesInTab, _fileSearchQuery) { list, query ->
        if (query.isBlank()) list
        else list.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.subtitle.contains(query, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedFiles = MutableStateFlow<Map<String, DeviceFileItem>>(emptyMap())
    val selectedFiles: StateFlow<Map<String, DeviceFileItem>> = _selectedFiles.asStateFlow()

    private val _currentFolder = MutableStateFlow<File?>(null)
    val currentFolder: StateFlow<File?> = _currentFolder.asStateFlow()

    private val _isFolderBrowseMode = MutableStateFlow(false)
    val isFolderBrowseMode: StateFlow<Boolean> = _isFolderBrowseMode.asStateFlow()

    // Phone Clone Wizard state
    private val _cloneStep = MutableStateFlow(CloneWizardStep.ROLE_SELECTION)
    val cloneStep: StateFlow<CloneWizardStep> = _cloneStep.asStateFlow()

    private val _cloneRole = MutableStateFlow<CloneRole?>(null)
    val cloneRole: StateFlow<CloneRole?> = _cloneRole.asStateFlow()

    private val _cloneCategories = MutableStateFlow<List<CloneCategorySummary>>(emptyList())
    val cloneCategories: StateFlow<List<CloneCategorySummary>> = _cloneCategories.asStateFlow()

    private val _isScanningCloneData = MutableStateFlow(false)
    val isScanningCloneData: StateFlow<Boolean> = _isScanningCloneData.asStateFlow()

    private val _connectedPeerForSend = MutableStateFlow<PeerDevice?>(null)
    private val _prePairedTarget = MutableStateFlow<PairingPayload?>(null)

    // Swift Backup state (Local Root/Non-Root + Telegram Cloud)
    private val _backupAccessMode = MutableStateFlow(BackupAccessMode.STANDARD_NON_ROOT)
    val backupAccessMode: StateFlow<BackupAccessMode> = _backupAccessMode.asStateFlow()

    private val _backupApps = MutableStateFlow<List<BackupAppEntry>>(emptyList())
    private val _backupSearchQuery = MutableStateFlow("")
    val backupSearchQuery: StateFlow<String> = _backupSearchQuery.asStateFlow()

    val filteredBackupApps: StateFlow<List<BackupAppEntry>> = combine(_backupApps, _backupSearchQuery) { list, q ->
        if (q.isBlank()) list
        else list.filter {
            it.appName.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _includeSystemAppsInBackup = MutableStateFlow(false)
    val includeSystemAppsInBackup: StateFlow<Boolean> = _includeSystemAppsInBackup.asStateFlow()

    private val _selectedBackupPackages = MutableStateFlow<Set<String>>(emptySet())
    val selectedBackupPackages: StateFlow<Set<String>> = _selectedBackupPackages.asStateFlow()

    private val _personalBackupSummary = MutableStateFlow(PersonalBackupSummary())
    val personalBackupSummary: StateFlow<PersonalBackupSummary> = _personalBackupSummary.asStateFlow()

    private val _extrasBackupSummary = MutableStateFlow(ExtrasBackupSummary())
    val extrasBackupSummary: StateFlow<ExtrasBackupSummary> = _extrasBackupSummary.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _backupBusyMessage = MutableStateFlow<String?>(null)
    val backupBusyMessage: StateFlow<String?> = _backupBusyMessage.asStateFlow()

    // Telegram Cloud Backup State
    private val _selectedCloudCategories = MutableStateFlow(
        setOf(
            CloudBackupCategory.SYSTEM_SETTINGS,
            CloudBackupCategory.DISPLAY_SETTINGS,
            CloudBackupCategory.SOUND_SETTINGS,
            CloudBackupCategory.DEVICE_INFO,
            CloudBackupCategory.CONTACTS,
            CloudBackupCategory.SMS,
            CloudBackupCategory.CALL_LOGS,
            CloudBackupCategory.DOCUMENTS,
            CloudBackupCategory.PDFS,
            CloudBackupCategory.APPS_LIST
        )
    )
    val selectedCloudCategories: StateFlow<Set<CloudBackupCategory>> = _selectedCloudCategories.asStateFlow()

    private val _pickedCloudFileUris = MutableStateFlow<List<String>>(emptyList())
    val pickedCloudFileUris: StateFlow<List<String>> = _pickedCloudFileUris.asStateFlow()

    private val _cloudProgress = MutableStateFlow(CloudBackupProgressState())
    val cloudProgress: StateFlow<CloudBackupProgressState> = _cloudProgress.asStateFlow()

    private val _telegramAuthUiState = MutableStateFlow(TelegramMtprotoAuthUiState())
    val telegramAuthUiState: StateFlow<TelegramMtprotoAuthUiState> = _telegramAuthUiState.asStateFlow()

    private val _remoteBackups = MutableStateFlow<List<TelegramRemoteBackupSummary>>(emptyList())
    val remoteBackups: StateFlow<List<TelegramRemoteBackupSummary>> = _remoteBackups.asStateFlow()

    private val _unlockedManifestForRestore = MutableStateFlow<CloudBackupManifest?>(null)
    val unlockedManifestForRestore: StateFlow<CloudBackupManifest?> = _unlockedManifestForRestore.asStateFlow()

    private val _lastRestoreReport = MutableStateFlow<RestoreReportSummary?>(null)
    val lastRestoreReport: StateFlow<RestoreReportSummary?> = _lastRestoreReport.asStateFlow()

    private val _localBackupStorageBytes = MutableStateFlow(0L)
    val localBackupStorageBytes: StateFlow<Long> = _localBackupStorageBytes.asStateFlow()

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    private var telegramPollJob: Job? = null
    private var activeCloudJob: Job? = null
    private var initialAppLockChecked = false

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                _setupCompletedState.value = s.setupCompleted
                if (!initialAppLockChecked) {
                    initialAppLockChecked = true
                    _appUnlocked.value = !s.appLockEnabled
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _backupAccessMode.value = BackupEngine.detectAccessMode(context)
        }
        viewModelScope.launch {
            transferEngine.queue.collect { queue ->
                if (_cloneStep.value == CloneWizardStep.CLONING_DASHBOARD && queue.isNotEmpty()) {
                    _cloneCategories.update { categories ->
                        categories.map { cat ->
                            if (!cat.isSelected) {
                                cat.copy(transferState = CategoryTransferState.SKIPPED)
                            } else {
                                val matching = queue.filter { it.categoryLabel.equals(cat.type.displayName, ignoreCase = true) }
                                val nextState = when {
                                    matching.isEmpty() -> cat.transferState
                                    matching.all { it.status == TransferStatus.COMPLETED } -> CategoryTransferState.COMPLETED
                                    matching.any { it.status == TransferStatus.FAILED } &&
                                        matching.none { it.status == TransferStatus.TRANSFERRING || it.status == TransferStatus.QUEUED } ->
                                        CategoryTransferState.FAILED
                                    matching.any { it.status == TransferStatus.TRANSFERRING || it.status == TransferStatus.VERIFYING_SHA256 } ->
                                        CategoryTransferState.IN_PROGRESS
                                    else -> CategoryTransferState.PENDING
                                }
                                cat.copy(
                                    transferState = nextState,
                                    completedItems = matching.count { it.status == TransferStatus.COMPLETED }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshPermissions() {
        _permissions.value = PermissionManager.evaluateAllPermissions(context)
    }

    fun markSetupCompleted(completed: Boolean) = viewModelScope.launch { settingsRepo.setSetupCompleted(completed) }
    fun clearUiNotice() { _uiNotice.value = null }

    // App Lock
    fun verifyAndUnlockWithPin(pin: String): Boolean {
        val ok = settingsRepo.verifyPin(settings.value, pin)
        if (ok) _appUnlocked.value = true
        return ok
    }

    fun unlockViaBiometric() { _appUnlocked.value = true }
    fun setAppLockPin(pin: String) = viewModelScope.launch {
        settingsRepo.setAppLockPin(pin)
        _uiNotice.value = "App Lock PIN enabled"
    }
    fun setAppLockEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAppLockEnabled(enabled) }
    fun setAppLockBiometricPreferred(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAppLockBiometricPreferred(enabled) }
    fun updateHideSensitivePreviews(hide: Boolean) = viewModelScope.launch { settingsRepo.setHideSensitivePreviews(hide) }

    // Centralized Theme Engine & Advanced Settings
    fun updateThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun updateAccentPreset(preset: ThemeAccentPreset) = viewModelScope.launch { settingsRepo.setAccentPreset(preset) }
    fun updateCustomAccentArgb(argb: Long) = viewModelScope.launch { settingsRepo.setCustomAccentArgb(argb) }
    fun updateDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDynamicColorEnabled(enabled) }
    fun updateFontScale(scale: Float) = viewModelScope.launch { settingsRepo.setFontScale(scale) }
    fun updateCompactUi(compact: Boolean) = viewModelScope.launch { settingsRepo.setCompactUi(compact) }
    fun updateAnimationsEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAnimationsEnabled(enabled) }
    fun updateAppLanguage(lang: AppLanguage) = viewModelScope.launch { settingsRepo.setAppLanguage(lang) }
    fun updateNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setNotificationsEnabled(enabled) }
    fun updateSoundHapticsEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setSoundHapticsEnabled(enabled) }
    fun updateDeviceName(name: String) = viewModelScope.launch {
        settingsRepo.setDeviceName(name)
        _uiNotice.value = "Device name updated"
    }
    fun updateShizukuMode(enabled: Boolean) = viewModelScope.launch { settingsRepo.setShizukuMode(enabled) }
    fun updateParallelThreads(count: Int) = viewModelScope.launch { settingsRepo.setParallelThreads(count) }
    fun updateAutoVerifySha256(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoVerifySha256(enabled) }

    fun refreshStorageMetrics() {
        viewModelScope.launch(Dispatchers.IO) {
            _cacheBytes.value = folderSize(context.cacheDir)
            _localBackupStorageBytes.value = folderSize(BackupEngine.getBackupRootDir(context))
        }
    }

    fun clearAppCache() {
        viewModelScope.launch(Dispatchers.IO) {
            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            _cacheBytes.value = folderSize(context.cacheDir)
            _uiNotice.value = "App cache cleared"
        }
    }

    fun resetPreferencesToDefaults() {
        viewModelScope.launch {
            settingsRepo.resetAllPreferencesToDefaults()
            TelegramBackupWorker.schedule(context, BackupScheduleMode.OFF, true)
            _uiNotice.value = "Preferences restored to defaults"
        }
    }

    // File Picker
    fun selectFileTab(tab: FileCategoryTab) {
        _activeFileTab.value = tab
        _isFolderBrowseMode.value = false
        _currentFolder.value = null
        loadFilesForTab(tab)
    }

    fun updateFileSearchQuery(query: String) { _fileSearchQuery.value = query }

    fun toggleFolderBrowseMode(enabled: Boolean) {
        _isFolderBrowseMode.value = enabled
        if (enabled) {
            val root = scanner.getRootStorageDirectory()
            _currentFolder.value = root
            loadDirectory(root)
        } else {
            _currentFolder.value = null
            loadFilesForTab(_activeFileTab.value)
        }
    }

    fun openDirectory(item: DeviceFileItem) {
        if (!item.isDirectory) return
        val dir = File(item.pathOrUri)
        _currentFolder.value = dir
        loadDirectory(dir)
    }

    fun navigateUpDirectory(): Boolean {
        val current = _currentFolder.value ?: return false
        val root = scanner.getRootStorageDirectory()
        if (current.absolutePath == root.absolutePath) {
            toggleFolderBrowseMode(false)
            return true
        }
        val parent = current.parentFile ?: return false
        _currentFolder.value = parent
        loadDirectory(parent)
        return true
    }

    private fun loadDirectory(dir: File) {
        viewModelScope.launch {
            _isLoadingFiles.value = true
            _filesInTab.value = scanner.listDirectory(dir)
            _isLoadingFiles.value = false
        }
    }

    fun loadFilesForTab(tab: FileCategoryTab = _activeFileTab.value) {
        viewModelScope.launch {
            _isLoadingFiles.value = true
            _filesInTab.value = scanner.scanMediaFiles(tab)
            _isLoadingFiles.value = false
        }
    }

    fun toggleFileSelected(item: DeviceFileItem) {
        if (item.isDirectory) {
            openDirectory(item)
            return
        }
        _selectedFiles.update { current ->
            if (current.containsKey(item.id)) current - item.id
            else current + (item.id to item)
        }
    }

    fun clearFileSelection() { _selectedFiles.value = emptyMap() }

    // Transfers & Phone Clone
    fun startRadarDiscovery() {
        wifiDirectManager.startDiscovery { notice -> _uiNotice.value = notice }
    }

    fun startReceiverSession(isPhoneClone: Boolean = false) {
        val name = settings.value.deviceName
        wifiDirectManager.startReceiverHost(name, TcpTransferEngine.DEFAULT_PORT)
        TransferForegroundService.start(
            context,
            if (isPhoneClone) "Receiving Phone Clone data" else "Receiving files over Wi-Fi Direct"
        )
        transferEngine.startServer(
            port = TcpTransferEngine.DEFAULT_PORT,
            peerName = "Incoming Phone",
            isPhoneClone = isPhoneClone
        ) { importedLabel ->
            _uiNotice.value = "$importedLabel imported successfully"
        }
    }

    fun stopReceiverSession() {
        transferEngine.stopServer()
        wifiDirectManager.stopAll()
        TransferForegroundService.stop(context)
    }

    fun connectAndSendSelectedFiles(peer: PeerDevice) {
        _connectedPeerForSend.value = peer
        val selected = _selectedFiles.value.values.toList()
        if (selected.isEmpty()) {
            _uiNotice.value = "Select at least one file to send."
            return
        }
        wifiDirectManager.connectToPeer(
            peer = peer,
            onConnected = { hostIp ->
                launchSendPayloads(hostIp, peer.port, peer.name, selected)
            },
            onError = { err -> _uiNotice.value = err }
        )
    }

    fun setPrePairedTarget(payload: PairingPayload?) {
        _prePairedTarget.value = payload
        if (payload != null) _uiNotice.value = "Paired with ${payload.deviceName}. Pick files to send."
    }

    fun sendToPrePairedIfReady(): Boolean {
        val target = _prePairedTarget.value ?: return false
        val selected = _selectedFiles.value.values.toList()
        if (selected.isEmpty()) return false
        _prePairedTarget.value = null
        connectWithQrPayloadForFileSend(target)
        return true
    }

    fun connectWithQrPayloadForFileSend(payload: PairingPayload) {
        val peer = PeerDevice(
            id = payload.hostIp,
            name = payload.deviceName,
            address = payload.hostIp,
            port = payload.port,
            isWifiDirect = false,
            hotspotSsid = payload.ssid,
            hotspotPassphrase = payload.passphrase
        )
        _connectedPeerForSend.value = peer
        val selected = _selectedFiles.value.values.toList()
        if (selected.isNotEmpty()) {
            launchSendPayloads(payload.hostIp, payload.port, payload.deviceName, selected)
        }
    }

    private fun launchSendPayloads(hostIp: String, port: Int, peerName: String, items: List<DeviceFileItem>) {
        val payloads = items.map { item ->
            OutgoingPayload(
                fileName = item.name,
                category = item.category.title,
                sizeBytes = item.sizeBytes,
                pathOrUri = item.pathOrUri,
                isApk = item.category == FileCategoryTab.APPS
            )
        }
        TransferForegroundService.start(context, "Sending ${payloads.size} files to $peerName")
        transferEngine.startSending(
            hostIp = hostIp,
            port = port,
            payloads = payloads,
            peerName = peerName,
            parallelThreads = settings.value.parallelThreads,
            isPhoneClone = false
        ) {
            TransferForegroundService.stop(context)
            _selectedFiles.value = emptyMap()
        }
    }

    fun selectCloneRole(role: CloneRole) {
        _cloneRole.value = role
        _cloneStep.value = CloneWizardStep.PAIRING
        if (role == CloneRole.NEW_PHONE_RECEIVER) {
            startReceiverSession(isPhoneClone = true)
        } else {
            startRadarDiscovery()
            scanCloneDataSummary()
        }
    }

    fun scanCloneDataSummary() {
        viewModelScope.launch {
            _isScanningCloneData.value = true
            _cloneCategories.value = scanner.scanPhoneCloneCategories()
            _isScanningCloneData.value = false
        }
    }

    fun toggleCloneCategory(type: CloneCategoryType) {
        _cloneCategories.update { list ->
            list.map { if (it.type == type) it.copy(isSelected = !it.isSelected) else it }
        }
    }

    fun pairOldPhoneWithPeer(peer: PeerDevice) {
        _connectedPeerForSend.value = peer
        wifiDirectManager.connectToPeer(
            peer = peer,
            onConnected = { ip ->
                _connectedPeerForSend.value = peer.copy(address = ip)
                _cloneStep.value = CloneWizardStep.DATA_SELECTION
                if (_cloneCategories.value.isEmpty()) scanCloneDataSummary()
            },
            onError = { err -> _uiNotice.value = err }
        )
    }

    fun pairOldPhoneWithQr(payload: PairingPayload) {
        _connectedPeerForSend.value = PeerDevice(
            id = payload.hostIp,
            name = payload.deviceName,
            address = payload.hostIp,
            port = payload.port,
            isWifiDirect = false,
            hotspotSsid = payload.ssid,
            hotspotPassphrase = payload.passphrase
        )
        _cloneStep.value = CloneWizardStep.DATA_SELECTION
        if (_cloneCategories.value.isEmpty()) scanCloneDataSummary()
    }

    fun startPhoneCloneMigration() {
        val peer = _connectedPeerForSend.value ?: run {
            _uiNotice.value = "Connect to the New Phone first."
            return
        }
        val selectedCats = _cloneCategories.value.filter { it.isSelected }
        if (selectedCats.isEmpty()) {
            _uiNotice.value = "Select at least one data category to clone."
            return
        }

        _cloneStep.value = CloneWizardStep.CLONING_DASHBOARD
        viewModelScope.launch(Dispatchers.IO) {
            val exportDir = File(context.cacheDir, "clone_export").apply { mkdirs() }
            val payloads = mutableListOf<OutgoingPayload>()

            for (cat in selectedCats) {
                when (cat.type) {
                    CloneCategoryType.CONTACTS -> {
                        val file = File(exportDir, "contacts_backup.json")
                        CloneDataHelpers.exportContactsToJson(context, file)
                        if (file.exists() && file.length() > 2) {
                            payloads += OutgoingPayload(file.name, cat.type.displayName, file.length(), file.absolutePath, cloneImportKind = "CONTACTS")
                        }
                    }
                    CloneCategoryType.SMS -> {
                        val file = File(exportDir, "sms_backup.json")
                        CloneDataHelpers.exportSmsToJson(context, file)
                        if (file.exists() && file.length() > 2) {
                            payloads += OutgoingPayload(file.name, cat.type.displayName, file.length(), file.absolutePath, cloneImportKind = "SMS")
                        }
                    }
                    CloneCategoryType.CALL_LOGS -> {
                        val file = File(exportDir, "call_logs_backup.json")
                        CloneDataHelpers.exportCallLogsToJson(context, file)
                        if (file.exists() && file.length() > 2) {
                            payloads += OutgoingPayload(file.name, cat.type.displayName, file.length(), file.absolutePath, cloneImportKind = "CALL_LOGS")
                        }
                    }
                    CloneCategoryType.PHOTOS -> scanner.scanMediaFiles(FileCategoryTab.PHOTOS).forEach {
                        payloads += OutgoingPayload(it.name, cat.type.displayName, it.sizeBytes, it.pathOrUri)
                    }
                    CloneCategoryType.VIDEOS -> scanner.scanMediaFiles(FileCategoryTab.VIDEOS).forEach {
                        payloads += OutgoingPayload(it.name, cat.type.displayName, it.sizeBytes, it.pathOrUri)
                    }
                    CloneCategoryType.MUSIC -> scanner.scanMediaFiles(FileCategoryTab.MUSIC).forEach {
                        payloads += OutgoingPayload(it.name, cat.type.displayName, it.sizeBytes, it.pathOrUri)
                    }
                    CloneCategoryType.DOCUMENTS -> scanner.scanMediaFiles(FileCategoryTab.FILES).forEach {
                        payloads += OutgoingPayload(it.name, cat.type.displayName, it.sizeBytes, it.pathOrUri)
                    }
                    CloneCategoryType.APPS -> scanner.scanInstalledApps().forEach {
                        payloads += OutgoingPayload(it.name, cat.type.displayName, it.sizeBytes, it.pathOrUri, isApk = true)
                    }
                    CloneCategoryType.APP_DATA -> scanner.scanAccessibleAppDataFiles().forEach { f ->
                        payloads += OutgoingPayload(f.name, cat.type.displayName, f.length(), f.absolutePath)
                    }
                }
            }

            if (payloads.isEmpty()) {
                _uiNotice.value = "No readable items found for selected categories."
                return@launch
            }

            TransferForegroundService.start(context, "Phone Clone in progress (${payloads.size} items)")
            transferEngine.startSending(
                hostIp = peer.address,
                port = peer.port,
                payloads = payloads,
                peerName = peer.name,
                parallelThreads = settings.value.parallelThreads,
                isPhoneClone = true
            ) {
                TransferForegroundService.stop(context)
            }
        }
    }

    fun resetPhoneCloneWizard() {
        stopReceiverSession()
        _cloneRole.value = null
        _cloneStep.value = CloneWizardStep.ROLE_SELECTION
        _connectedPeerForSend.value = null
    }

    fun goBackCloneWizardStep() {
        when (_cloneStep.value) {
            CloneWizardStep.CLONING_DASHBOARD -> {
                transferEngine.cancelAll()
                _cloneStep.value = CloneWizardStep.DATA_SELECTION
            }
            CloneWizardStep.DATA_SELECTION -> _cloneStep.value = CloneWizardStep.PAIRING
            CloneWizardStep.PAIRING -> resetPhoneCloneWizard()
            CloneWizardStep.ROLE_SELECTION -> Unit
        }
    }

    fun togglePauseTransfer() = transferEngine.togglePause()
    fun cancelTransfer() {
        transferEngine.cancelAll()
        TransferForegroundService.stop(context)
    }

    fun installApk(path: String) {
        val file = File(path)
        if (!file.exists()) {
            _uiNotice.value = "APK file not found at $path"
            return
        }
        val launched = CloneDataHelpers.launchApkInstaller(context, file)
        if (!launched) {
            _uiNotice.value = "Enable 'Install Unknown Apps' in Permissions to install APKs."
        }
    }

    fun deleteHistoryItem(id: Long) = viewModelScope.launch { historyRepo.deleteEntry(id) }
    fun clearHistory() = viewModelScope.launch { historyRepo.clearAll() }

    // Local Swift Backup Actions (Root + Non-Root)
    fun refreshBackupCenter() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Scanning apps & backups..."
            _backupAccessMode.value = BackupEngine.detectAccessMode(context)
            _backupApps.value = BackupEngine.scanInstalledApps(context, _includeSystemAppsInBackup.value)
            _personalBackupSummary.value = BackupEngine.scanPersonalSummary(context)
            _extrasBackupSummary.value = BackupEngine.scanExtrasSummary(context)
            refreshStorageMetrics()
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
        }
    }

    fun recheckRootAccess() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Checking Root (su) / Shizuku..."
            val mode = BackupEngine.detectAccessMode(context)
            _backupAccessMode.value = mode
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = "Active mode: ${mode.label}"
        }
    }

    fun updateBackupSearchQuery(query: String) { _backupSearchQuery.value = query }
    fun toggleSystemAppsInBackup() {
        _includeSystemAppsInBackup.update { !it }
        refreshBackupCenter()
    }
    fun toggleAppSelectedForBackup(packageName: String) {
        _selectedBackupPackages.update { cur -> if (packageName in cur) cur - packageName else cur + packageName }
    }
    fun clearBackupAppSelection() { _selectedBackupPackages.value = emptySet() }

    fun backupSingleApp(app: BackupAppEntry, includeAppData: Boolean = true) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Backing up ${app.appName}..."
            val result = BackupEngine.backupApp(context, app, _backupAccessMode.value, includeAppData)
            _backupApps.value = BackupEngine.scanInstalledApps(context, _includeSystemAppsInBackup.value)
            refreshStorageMetrics()
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = result.getOrElse { it.message ?: "Backup failed" }
        }
    }

    fun backupSelectedApps(includeAppData: Boolean = true) {
        val pkgs = _selectedBackupPackages.value
        val targets = _backupApps.value.filter { it.packageName in pkgs }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            var okCount = 0
            targets.forEachIndexed { idx, app ->
                _backupBusyMessage.value = "Backing up ${idx + 1}/${targets.size}: ${app.appName}"
                if (BackupEngine.backupApp(context, app, _backupAccessMode.value, includeAppData).isSuccess) okCount++
            }
            _selectedBackupPackages.value = emptySet()
            _backupApps.value = BackupEngine.scanInstalledApps(context, _includeSystemAppsInBackup.value)
            refreshStorageMetrics()
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = "Backed up $okCount of ${targets.size} app(s)"
        }
    }

    fun restoreSingleApp(packageName: String) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Restoring $packageName..."
            val result = BackupEngine.restoreApp(context, packageName, _backupAccessMode.value)
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = result.getOrElse { it.message ?: "Restore failed" }
        }
    }

    fun deleteAppBackup(packageName: String) {
        viewModelScope.launch {
            BackupEngine.deleteAppBackup(context, packageName)
            _backupApps.value = BackupEngine.scanInstalledApps(context, _includeSystemAppsInBackup.value)
            refreshStorageMetrics()
            _uiNotice.value = "Backup removed for $packageName"
        }
    }

    fun backupPersonal(kind: String) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Backing up $kind..."
            val res = BackupEngine.backupPersonalCategory(context, kind)
            _personalBackupSummary.value = BackupEngine.scanPersonalSummary(context)
            refreshStorageMetrics()
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = res.getOrElse { it.message ?: "Backup failed" }
        }
    }

    fun restorePersonal(kind: String) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Restoring $kind..."
            val res = BackupEngine.restorePersonalCategory(context, kind, _backupAccessMode.value)
            _personalBackupSummary.value = BackupEngine.scanPersonalSummary(context)
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = res.getOrElse { it.message ?: "Restore failed" }
        }
    }

    fun backupAllPersonal() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Backing up Contacts, SMS & Call Logs..."
            BackupEngine.backupPersonalCategory(context, "CONTACTS")
            BackupEngine.backupPersonalCategory(context, "SMS")
            BackupEngine.backupPersonalCategory(context, "CALL_LOGS")
            _personalBackupSummary.value = BackupEngine.scanPersonalSummary(context)
            refreshStorageMetrics()
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            _uiNotice.value = "Personal backups updated"
        }
    }

    fun backupWallpaper() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = BackupEngine.backupWallpaper(context)
            _extrasBackupSummary.value = BackupEngine.scanExtrasSummary(context)
            refreshStorageMetrics()
            _isBackupBusy.value = false
            _uiNotice.value = res.getOrElse { it.message ?: "Wallpaper backup failed" }
        }
    }

    fun restoreWallpaper() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = BackupEngine.restoreWallpaper(context)
            _isBackupBusy.value = false
            _uiNotice.value = res.getOrElse { it.message ?: "Wallpaper restore failed" }
        }
    }

    fun backupWifiConfigs() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            val res = BackupEngine.backupWifiConfigs(context, _backupAccessMode.value)
            _extrasBackupSummary.value = BackupEngine.scanExtrasSummary(context)
            refreshStorageMetrics()
            _isBackupBusy.value = false
            _uiNotice.value = res.getOrElse { it.message ?: "Wi-Fi backup failed" }
        }
    }

    fun prepareBackupFilesForTransfer(onReady: (Boolean) -> Unit) {
        viewModelScope.launch {
            val items = BackupEngine.collectShareableBackupItems(context)
            if (items.isEmpty()) {
                _uiNotice.value = "Create at least one backup first before sending."
                onReady(false)
            } else {
                _selectedFiles.value = items.associateBy { it.id }
                onReady(true)
            }
        }
    }

    // Official Telegram MTProto User Authentication (Phone -> OTP -> 2FA) & Saved Messages Actions
    fun sendTelegramLoginCode(
        backendUrlInput: String,
        phoneNumber: String,
        apiIdInput: String = "",
        apiHashInput: String = ""
    ) {
        viewModelScope.launch {
            val urlRes = telegramClient.validateBackendUrl(backendUrlInput)
            val validUrl = urlRes.getOrElse {
                _telegramAuthUiState.update { state ->
                    state.copy(errorMessage = it.message ?: "Invalid HTTPS backend URL")
                }
                return@launch
            }
            settingsRepo.setTelegramBackendUrl(validUrl)
            _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                stage = TelegramMtprotoAuthStage.SENDING_CODE,
                backendUrl = validUrl
            )
            val parsedApiId = apiIdInput.trim().toIntOrNull() ?: 0
            val sendRes = telegramClient.sendPhoneLoginCode(
                backendBaseUrl = validUrl,
                phoneNumber = phoneNumber,
                deviceName = settings.value.deviceName,
                apiId = parsedApiId,
                apiHash = apiHashInput.trim()
            )
            sendRes.onSuccess { resp ->
                _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                    stage = TelegramMtprotoAuthStage.OTP_ENTRY,
                    backendUrl = validUrl,
                    authAttemptId = resp.authAttemptId,
                    phoneMasked = resp.phoneMasked,
                    codeDeliveryType = resp.codeDeliveryType,
                    errorMessage = null
                )
            }.onFailure { err ->
                _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                    stage = TelegramMtprotoAuthStage.PHONE_ENTRY,
                    backendUrl = validUrl,
                    errorMessage = err.message ?: "Could not send Telegram OTP code"
                )
            }
        }
    }

    /**
     * Verifies the numeric OTP login code via MTProto auth.SignIn.
     * Converts [otpInput] to a CharArray that is immediately wiped after transmission;
     * the OTP code is NEVER stored on disk or in state.
     */
    fun verifyTelegramLoginOtp(otpInput: String) {
        val currentAuth = _telegramAuthUiState.value
        val validUrl = currentAuth.backendUrl.ifBlank { settings.value.telegramBackendUrl }
        val otpChars = otpInput.trim().toCharArray()
        if (otpChars.size < 4) {
            otpChars.fill('\u0000')
            _telegramAuthUiState.update { it.copy(errorMessage = "Enter the login code sent to your Telegram account") }
            return
        }

        viewModelScope.launch {
            _telegramAuthUiState.update {
                it.copy(stage = TelegramMtprotoAuthStage.VERIFYING_OTP, errorMessage = null)
            }
            val verifyRes = telegramClient.verifyPhoneLoginOtp(
                backendBaseUrl = validUrl,
                authAttemptId = currentAuth.authAttemptId,
                otpCode = otpChars
            )
            verifyRes.onSuccess { resp ->
                if (resp.requires2fa) {
                    _telegramAuthUiState.update {
                        it.copy(
                            stage = TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                            authAttemptId = resp.authAttemptId.ifBlank { currentAuth.authAttemptId },
                            passwordHint = resp.passwordHint,
                            errorMessage = null
                        )
                    }
                } else if (resp.authenticated && resp.sessionToken.isNotBlank()) {
                    settingsRepo.saveTelegramConnection(
                        backendUrl = validUrl,
                        linked = true,
                        sessionToken = resp.sessionToken,
                        chatLabel = resp.accountLabel.ifBlank { "Saved Messages (${resp.phoneMasked})" },
                        botUsername = resp.username,
                        phoneMasked = resp.phoneMasked,
                        storagePeer = "Saved Messages"
                    )
                    _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                        stage = TelegramMtprotoAuthStage.AUTHENTICATED,
                        backendUrl = validUrl,
                        phoneMasked = resp.phoneMasked
                    )
                    _uiNotice.value = "Connected to Telegram Saved Messages (${resp.accountLabel})"
                    refreshRemoteBackups()
                }
            }.onFailure { err ->
                _telegramAuthUiState.update {
                    it.copy(
                        stage = TelegramMtprotoAuthStage.OTP_ENTRY,
                        errorMessage = err.message ?: "Invalid or expired OTP code"
                    )
                }
            }
        }
    }

    /**
     * Verifies the user's Telegram 2FA Cloud Password via MTProto SRP auth.CheckPassword.
     * Converts [passwordInput] to a CharArray that is immediately wiped after transmission;
     * the 2FA password is NEVER stored on disk or in state.
     */
    fun verifyTelegramTwoFactorPassword(passwordInput: String) {
        val currentAuth = _telegramAuthUiState.value
        val validUrl = currentAuth.backendUrl.ifBlank { settings.value.telegramBackendUrl }
        val pwChars = passwordInput.toCharArray()
        if (pwChars.isEmpty()) {
            _telegramAuthUiState.update { it.copy(errorMessage = "Enter your Telegram 2FA Cloud Password") }
            return
        }

        viewModelScope.launch {
            _telegramAuthUiState.update {
                it.copy(stage = TelegramMtprotoAuthStage.VERIFYING_2FA, errorMessage = null)
            }
            val verifyRes = telegramClient.verifyTwoFactorPassword(
                backendBaseUrl = validUrl,
                authAttemptId = currentAuth.authAttemptId,
                password2fa = pwChars
            )
            verifyRes.onSuccess { resp ->
                if (resp.authenticated && resp.sessionToken.isNotBlank()) {
                    settingsRepo.saveTelegramConnection(
                        backendUrl = validUrl,
                        linked = true,
                        sessionToken = resp.sessionToken,
                        chatLabel = resp.accountLabel.ifBlank { "Saved Messages (${resp.phoneMasked})" },
                        botUsername = resp.username,
                        phoneMasked = resp.phoneMasked,
                        storagePeer = "Saved Messages"
                    )
                    _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
                        stage = TelegramMtprotoAuthStage.AUTHENTICATED,
                        backendUrl = validUrl,
                        phoneMasked = resp.phoneMasked
                    )
                    _uiNotice.value = "Connected to Telegram Saved Messages (${resp.accountLabel})"
                    refreshRemoteBackups()
                }
            }.onFailure { err ->
                _telegramAuthUiState.update {
                    it.copy(
                        stage = TelegramMtprotoAuthStage.PASSWORD_2FA_ENTRY,
                        errorMessage = err.message ?: "2FA password verification failed"
                    )
                }
            }
        }
    }

    fun resetTelegramAuthFlow() {
        telegramPollJob?.cancel()
        _telegramAuthUiState.value = TelegramMtprotoAuthUiState(
            stage = TelegramMtprotoAuthStage.PHONE_ENTRY,
            backendUrl = settings.value.telegramBackendUrl
        )
    }

    fun unlinkTelegramAccount() {
        viewModelScope.launch {
            val s = settings.value
            if (s.telegramBackendUrl.isNotBlank() && s.telegramSessionToken.isNotBlank()) {
                telegramClient.unlinkAccount(s.telegramBackendUrl, s.telegramSessionToken)
            }
            settingsRepo.clearTelegramConnection()
            _telegramAuthUiState.value = TelegramMtprotoAuthUiState(stage = TelegramMtprotoAuthStage.PHONE_ENTRY)
            _remoteBackups.value = emptyList()
            _unlockedManifestForRestore.value = null
            _uiNotice.value = "Logged out of Telegram Saved Messages & wiped KeyStore session"
        }
    }

    fun toggleCloudCategory(category: CloudBackupCategory) {
        _selectedCloudCategories.update { cur ->
            if (category in cur) cur - category else cur + category
        }
    }

    fun selectAllCloudCategories() {
        _selectedCloudCategories.value = CloudBackupCategory.entries.toSet()
    }

    fun selectEssentialCloudPreset() {
        _selectedCloudCategories.value = setOf(
            CloudBackupCategory.SYSTEM_SETTINGS,
            CloudBackupCategory.DISPLAY_SETTINGS,
            CloudBackupCategory.SOUND_SETTINGS,
            CloudBackupCategory.DEVICE_INFO,
            CloudBackupCategory.CONTACTS,
            CloudBackupCategory.SMS,
            CloudBackupCategory.CALL_LOGS,
            CloudBackupCategory.DOCUMENTS,
            CloudBackupCategory.PDFS,
            CloudBackupCategory.APPS_LIST
        )
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: treeUri.lastPathSegment ?: "Folder"
            val label = docId.substringAfterLast(':').ifBlank { "Custom Folder" }
            cloudBackupDao.upsertSafFolder(SafFolderEntity(treeUri = treeUri.toString(), displayName = label))
            _selectedCloudCategories.update { it + CloudBackupCategory.SAF_FOLDERS }
            _uiNotice.value = "Added SAF folder: $label"
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch(Dispatchers.IO) {
            cloudBackupDao.deleteSafFolder(treeUri)
        }
    }

    fun setPickedCloudFiles(uris: List<Uri>) {
        _pickedCloudFileUris.value = uris.map { it.toString() }
        if (uris.isNotEmpty()) {
            _selectedCloudCategories.update { it + CloudBackupCategory.CUSTOM_FILES }
            _uiNotice.value = "Selected ${uris.size} custom file(s)"
        }
    }

    fun startCloudBackup(
        passwordText: String,
        incrementalOnly: Boolean,
        storeForScheduledSync: Boolean,
        rawLargeFileUri: Uri? = null
    ) {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank() || s.telegramBackendUrl.isBlank()) {
            _uiNotice.value = "Connect your Telegram account first."
            return
        }
        if (cloudBackupEngine.isOperationActive.get() || cloudRestoreManager.isRestoreActive.get()) {
            _uiNotice.value = "A cloud transfer is already running."
            return
        }
        val pwChars = passwordText.toCharArray()
        if (pwChars.size < 6) {
            _uiNotice.value = "Use a backup encryption password of at least 6 characters."
            return
        }

        activeCloudJob?.cancel()
        activeCloudJob = viewModelScope.launch {
            val sealed = if (storeForScheduledSync) KeystorePassphraseVault.sealForSchedule(passwordText) else ""
            settingsRepo.saveBackupPasswordVerifier(pwChars, sealed)
            settingsRepo.setCloudIncremental(incrementalOnly)

            TransferForegroundService.start(context, "Encrypting & uploading backup to Telegram")
            val result = cloudBackupEngine.performCloudBackup(
                backendUrl = s.telegramBackendUrl,
                sessionToken = s.telegramSessionToken,
                deviceName = s.deviceName,
                password = pwChars,
                selectedCategories = _selectedCloudCategories.value,
                incrementalOnly = incrementalOnly,
                wifiOnly = s.cloudWifiOnly,
                pickedFileUris = _pickedCloudFileUris.value,
                accessMode = _backupAccessMode.value,
                requestedChunkBytes = s.telegramChunkPreset.sizeBytes,
                rawLargeFileUri = rawLargeFileUri
            ) { state ->
                _cloudProgress.value = state
            }
            pwChars.fill('\u0000')
            TransferForegroundService.stop(context)

            result.onSuccess { manifest ->
                _uiNotice.value = "Uploaded ${manifest.originalFileName} (${manifest.parts.size} verified part(s))"
                refreshRemoteBackups()
            }.onFailure { err ->
                _cloudProgress.update { it.copy(isRunning = false, errorMessage = err.message) }
                _uiNotice.value = err.message ?: "Cloud backup failed"
            }
        }
    }

    fun togglePauseCloudTransfer() {
        val next = !(cloudBackupEngine.isPausedFlag.get() || cloudRestoreManager.isPausedFlag.get())
        cloudBackupEngine.isPausedFlag.set(next)
        cloudRestoreManager.isPausedFlag.set(next)
        _cloudProgress.update { it.copy(isPaused = next) }
    }

    fun cancelCloudTransfer() {
        cloudBackupEngine.isCancelledFlag.set(true)
        cloudBackupEngine.isPausedFlag.set(false)
        cloudRestoreManager.isCancelledFlag.set(true)
        cloudRestoreManager.isPausedFlag.set(false)
        activeCloudJob?.cancel()
        TransferForegroundService.stop(context)
        _cloudProgress.value = CloudBackupProgressState()
    }

    fun refreshRemoteBackups() {
        viewModelScope.launch {
            val s = settings.value
            if (!s.telegramLinked || s.telegramBackendUrl.isBlank() || s.telegramSessionToken.isBlank()) return@launch
            telegramClient.fetchRemoteBackups(s.telegramBackendUrl, s.telegramSessionToken)
                .onSuccess { _remoteBackups.value = it }
                .onFailure { _uiNotice.value = it.message ?: "Could not load cloud backups" }
        }
    }

    fun unlockRemoteBackupManifest(
        summary: TelegramRemoteBackupSummary,
        passwordText: String,
        restoreCompleteImmediately: Boolean = false
    ) {
        viewModelScope.launch {
            val s = settings.value
            val pw = passwordText.toCharArray()
            _isBackupBusy.value = true
            _backupBusyMessage.value = "Decrypting backup manifest..."
            val res = cloudRestoreManager.decryptRemoteManifest(
                remote = summary,
                backendUrl = s.telegramBackendUrl,
                sessionToken = s.telegramSessionToken,
                password = pw
            )
            _isBackupBusy.value = false
            _backupBusyMessage.value = null
            res.onSuccess { manifest ->
                if (restoreCompleteImmediately) {
                    val cats = CloudBackupCategory.entries.filter { it.id in manifest.categoriesIncluded }.toSet()
                        .ifEmpty { setOf(CloudBackupCategory.CUSTOM_FILES) }
                    pw.fill('\u0000')
                    startCloudRestore(manifest, passwordText, cats, null)
                } else {
                    pw.fill('\u0000')
                    _unlockedManifestForRestore.value = manifest
                }
            }.onFailure {
                pw.fill('\u0000')
                _uiNotice.value = "Wrong password or corrupt manifest: ${it.message}"
            }
        }
    }

    fun dismissUnlockedManifest() { _unlockedManifestForRestore.value = null }

    fun startCloudRestore(
        manifest: CloudBackupManifest,
        passwordText: String,
        selectedCategories: Set<CloudBackupCategory>,
        specificEntryPaths: Set<String>? = null
    ) {
        if (cloudBackupEngine.isOperationActive.get() || cloudRestoreManager.isRestoreActive.get()) {
            _uiNotice.value = "Another backup or restore is already running."
            return
        }
        val s = settings.value
        val pw = passwordText.toCharArray()
        activeCloudJob = viewModelScope.launch {
            TransferForegroundService.start(context, "Downloading & merging Telegram backup")
            val res = cloudRestoreManager.performCloudRestore(
                backendUrl = s.telegramBackendUrl,
                sessionToken = s.telegramSessionToken,
                manifest = manifest,
                password = pw,
                selectedCategories = selectedCategories,
                specificEntryPaths = specificEntryPaths,
                accessMode = _backupAccessMode.value
            ) { state ->
                _cloudProgress.value = state
            }
            pw.fill('\u0000')
            TransferForegroundService.stop(context)
            res.onSuccess { report ->
                _unlockedManifestForRestore.value = null
                _lastRestoreReport.value = report
            }.onFailure { err ->
                _cloudProgress.update { it.copy(isRunning = false, errorMessage = err.message) }
                _uiNotice.value = err.message ?: "Restore failed"
            }
        }
    }

    fun clearRestoreReport() { _lastRestoreReport.value = null }

    fun deleteCloudBackup(summary: TelegramRemoteBackupSummary) {
        viewModelScope.launch {
            val s = settings.value
            val msgIds = (summary.parts.map { it.telegramMessageId } + summary.manifestMessageId).filter { it > 0L }
            telegramClient.deleteCloudBackup(s.telegramBackendUrl, s.telegramSessionToken, summary.backupId, msgIds)
                .onSuccess {
                    cloudBackupDao.deletePartsForBackup(summary.backupId)
                    cloudBackupDao.deleteBackupRun(summary.backupId)
                    _remoteBackups.update { list -> list.filterNot { it.backupId == summary.backupId } }
                    _uiNotice.value = "Deleted encrypted cloud backup ${summary.backupId}"
                }
                .onFailure { _uiNotice.value = it.message ?: "Delete failed" }
        }
    }

    fun updateCloudSchedule(mode: BackupScheduleMode) {
        viewModelScope.launch {
            settingsRepo.setCloudSchedule(mode)
            TelegramBackupWorker.schedule(context, mode, settings.value.cloudWifiOnly)
            _uiNotice.value = "Auto backup schedule: ${mode.label}"
        }
    }

    fun updateTelegramChunkPreset(preset: TelegramChunkPreset) {
        viewModelScope.launch {
            settingsRepo.setTelegramChunkPreset(preset)
            _uiNotice.value = "Split chunk size set to ${preset.label}"
        }
    }

    fun updateCloudWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            settingsRepo.setCloudWifiOnly(wifiOnly)
            TelegramBackupWorker.schedule(context, settings.value.cloudScheduleMode, wifiOnly)
        }
    }

    fun updateCloudIncremental(enabled: Boolean) = viewModelScope.launch { settingsRepo.setCloudIncremental(enabled) }
    fun updateBackupNotifications(enabled: Boolean) = viewModelScope.launch { settingsRepo.setBackupNotifications(enabled) }

    fun getBackupDirectoryDisplay(): String = BackupEngine.getBackupRootDir(context).absolutePath

    fun getSaveLocationDisplay(): String {
        return File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "SwitchClone"
        ).absolutePath
    }

    private fun folderSize(file: File): Long {
        if (!file.exists()) return 0L
        var sum = 0L
        file.walkTopDown().take(2000).forEach { if (it.isFile) sum += it.length() }
        return sum
    }

    override fun onCleared() {
        super.onCleared()
        telegramPollJob?.cancel()
        if (!transferEngine.sessionStats.value.isActive) {
            wifiDirectManager.stopAll()
            transferEngine.stopServer()
        }
    }
}
