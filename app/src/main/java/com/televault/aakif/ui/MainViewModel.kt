package com.televault.aakif.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.televault.aakif.backup.BackupAccessMode
import com.televault.aakif.backup.BackupAppEntry
import com.televault.aakif.backup.BackupEngine
import com.televault.aakif.backup.BackupScheduleMode
import com.televault.aakif.backup.CloudBackupCategory
import com.televault.aakif.backup.CloudBackupEngine
import com.televault.aakif.backup.CloudBackupManifest
import com.televault.aakif.backup.CloudBackupProgressState
import com.televault.aakif.backup.CloudRestoreManager
import com.televault.aakif.backup.CloudTransferStage
import com.televault.aakif.backup.DirectTelegramMtprotoManager
import com.televault.aakif.backup.ExtrasBackupSummary
import com.televault.aakif.backup.KeystorePassphraseVault
import com.televault.aakif.backup.PersonalBackupSummary
import com.televault.aakif.backup.RestoreReportSummary
import com.televault.aakif.backup.SavedMessagesLibraryCategory
import com.televault.aakif.backup.ShizukuEngineStatus
import com.televault.aakif.backup.SystemSettingsRestoreSelection
import com.televault.aakif.backup.TelegramBackupWorker
import com.televault.aakif.backup.TelegramChunkPreset
import com.televault.aakif.backup.TelegramCloudClient
import com.televault.aakif.backup.TelegramMtprotoAuthStage
import com.televault.aakif.backup.TelegramMtprotoAuthUiState
import com.televault.aakif.backup.TelegramRemoteBackupSummary
import com.televault.aakif.data.clone.CloneDataHelpers
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.AppSettings
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.CloudRestoreRunEntity
import com.televault.aakif.data.local.SafFolderEntity
import com.televault.aakif.data.local.SettingsRepository
import com.televault.aakif.data.model.AppLanguage
import com.televault.aakif.data.model.DriveSortOrder
import com.televault.aakif.data.model.DriveViewMode
import com.televault.aakif.data.model.ThemeAccentPreset
import com.televault.aakif.data.model.ThemeMode
import com.televault.aakif.permissions.PermissionItemUi
import com.televault.aakif.permissions.PermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val settingsRepo = SettingsRepository(context)
    private val db = AppDatabase.getInstance(context)
    private val cloudDao = db.cloudBackupDao()

    private val telegramClient = TelegramCloudClient()
    private val cloudBackupEngine = CloudBackupEngine(context, telegramClient)
    private val cloudRestoreManager = CloudRestoreManager(context, telegramClient)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val setupCompletedState: StateFlow<Boolean?> = settingsRepo.settingsFlow
        .map<AppSettings, Boolean?> { it.setupCompleted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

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
        refreshPermissions()
        refreshEngineStatus()
        refreshStorageMetrics()
        viewModelScope.launch {
            val s = settingsRepo.settingsFlow.first()
            if (!s.appLockEnabled || !s.hasPinConfigured) {
                _appUnlocked.value = true
            }
            if (s.telegramLinked) {
                refreshRemoteBackups()
            }
        }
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
        viewModelScope.launch { settingsRepo.setSetupCompleted(done) }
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

    fun updateCloudSchedule(mode: BackupScheduleMode) {
        viewModelScope.launch {
            settingsRepo.setCloudSchedule(mode)
            TelegramBackupWorker.schedule(context, mode, settings.value.cloudWifiOnly)
            _uiNotice.value = if (mode == BackupScheduleMode.OFF) {
                "Auto backup schedule turned off"
            } else {
                "Auto backup scheduled: ${mode.label}"
            }
        }
    }

    fun updateCloudWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            settingsRepo.setCloudWifiOnly(wifiOnly)
            if (settings.value.cloudScheduleMode != BackupScheduleMode.OFF) {
                TelegramBackupWorker.schedule(context, settings.value.cloudScheduleMode, wifiOnly)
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
            _cacheBytes.value = computeDirBytes(context.cacheDir)
        }
    }

    fun clearAppCache() {
        viewModelScope.launch(Dispatchers.IO) {
            context.cacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
            refreshStorageMetrics()
            _uiNotice.value = "App cache cleared"
        }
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

    fun recheckEngineStatus() {
        viewModelScope.launch {
            val status = BackupEngine.inspectEngineStatus(context)
            _shizukuStatus.value = status
            _uiNotice.value = status.summaryLabel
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
            if (backupAccessMode.value != BackupAccessMode.STANDARD_NON_ROOT) {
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
                backendUrl = effectiveUrl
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
                    completeTelegramLogin(current.backendUrl, resp.sessionToken, resp.accountLabel, resp.username, resp.phoneMasked, resp.storagePeer)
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
                errorMessage = null
            )
            val res = telegramClient.verifyTwoFactorPassword(current.backendUrl, current.authAttemptId, pwdChars)
            pwdChars.fill('\u0000')
            res.onSuccess { resp ->
                if (resp.authenticated && resp.sessionToken.isNotBlank()) {
                    completeTelegramLogin(current.backendUrl, resp.sessionToken, resp.accountLabel, resp.username, resp.phoneMasked, resp.storagePeer)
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
        storagePeer: String
    ) {
        settingsRepo.saveTelegramConnection(
            backendUrl = backendUrl,
            linked = true,
            sessionToken = sessionToken,
            chatLabel = accountLabel.ifBlank { "Saved Messages ($phoneMasked)" },
            botUsername = username,
            phoneMasked = phoneMasked,
            storagePeer = storagePeer.ifBlank { "Saved Messages" }
        )
        _telegramAuthUiState.value = TelegramMtprotoAuthUiState(stage = TelegramMtprotoAuthStage.AUTHENTICATED)
        _uiNotice.value = "Connected to Telegram Saved Messages"
        refreshRemoteBackups()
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
            _remoteBackups.value = emptyList()
            _telegramAuthUiState.value = TelegramMtprotoAuthUiState()
            _uiNotice.value = "Signed out of Telegram Saved Messages"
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
            }
            pwChars.fill('\u0000')
            res.onSuccess { manifest ->
                _uiNotice.value = "Uploaded ${manifest.parts.size} encrypted part(s) to Saved Messages"
                refreshRemoteBackups()
            }.onFailure { err ->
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
        val next = !(cloudBackupEngine.isPausedFlag.get() || cloudRestoreManager.isPausedFlag.get())
        cloudBackupEngine.isPausedFlag.set(next)
        cloudRestoreManager.isPausedFlag.set(next)
        _cloudProgress.value = _cloudProgress.value.copy(
            isPaused = next,
            stage = if (next) CloudTransferStage.PAUSED else _cloudProgress.value.stage
        )
    }

    fun cancelCloudTransfer() {
        cloudBackupEngine.isCancelledFlag.set(true)
        cloudBackupEngine.isPausedFlag.set(false)
        cloudRestoreManager.isCancelledFlag.set(true)
        cloudRestoreManager.isPausedFlag.set(false)
        _cloudProgress.value = CloudBackupProgressState()
        _uiNotice.value = "Cloud operation cancelled"
    }

    fun refreshRemoteBackups() {
        val s = settings.value
        if (!s.telegramLinked || s.telegramSessionToken.isBlank()) return
        viewModelScope.launch {
            _isLoadingDrive.value = true
            try {
                telegramClient.fetchRemoteBackups(
                    backendBaseUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                    sessionToken = s.telegramSessionToken
                ).onSuccess { list ->
                    _remoteBackups.value = list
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
        val s = settings.value
        val pwChars = password.toCharArray()
        _unlockedManifestForRestore.value = null
        viewModelScope.launch {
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
            }
            pwChars.fill('\u0000')
            res.onSuccess { report ->
                _lastRestoreReport.value = report
                _uiNotice.value = "Restore complete: ${report.restoredItems.size} item(s) restored"
            }.onFailure { err ->
                _cloudProgress.value = _cloudProgress.value.copy(
                    isRunning = false,
                    stage = CloudTransferStage.FAILED,
                    errorMessage = err.message
                )
                _uiNotice.value = err.message ?: "Restore failed"
            }
        }
    }

    fun clearRestoreReport() { _lastRestoreReport.value = null }

    fun deleteCloudBackup(remote: TelegramRemoteBackupSummary) {
        val s = settings.value
        viewModelScope.launch {
            val msgIds = buildList {
                if (remote.manifestMessageId > 0L) add(remote.manifestMessageId)
                remote.parts.forEach { if (it.telegramMessageId > 0L) add(it.telegramMessageId) }
            }
            telegramClient.deleteCloudBackup(
                backendBaseUrl = s.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
                sessionToken = s.telegramSessionToken,
                backupId = remote.backupId,
                messageIds = msgIds
            ).onSuccess {
                cloudDao.deleteBackupRun(remote.backupId)
                cloudDao.deletePartsForBackup(remote.backupId)
                _uiNotice.value = "Deleted ${remote.backupId} from Saved Messages"
                refreshRemoteBackups()
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Delete failed"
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
