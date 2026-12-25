package com.televault.aakif.data.local

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.televault.aakif.backup.BackupCryptoEngine
import com.televault.aakif.backup.BackupScheduleMode
import com.televault.aakif.backup.KeystorePassphraseVault
import com.televault.aakif.backup.TelegramChunkPreset
import com.televault.aakif.data.model.AppLanguage
import com.televault.aakif.data.model.CacheLimitPreset
import com.televault.aakif.data.model.NetworkPerformanceMode
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.data.model.ThemeAccentPreset
import com.televault.aakif.data.model.ThemeMode
import com.televault.aakif.data.model.WhatsAppBackupSchedule
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.SecureRandom
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "televault_prefs")

@Immutable
data class AppSettings(
    val setupCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: ThemeAccentPreset = ThemeAccentPreset.AZURE,
    val customAccentArgb: Long = 0xFF1A73E8,
    val dynamicColorEnabled: Boolean = false,
    val fontScale: Float = 1.0f,
    val compactUi: Boolean = false,
    val animationsEnabled: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val notificationsEnabled: Boolean = true,
    val soundHapticsEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val appLockBiometricPreferred: Boolean = true,
    val appLockPinHash: String = "",
    val appLockPinSalt: String = "",
    val hideSensitivePreviews: Boolean = false,
    val deviceName: String = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
    val deviceUniqueId: String = "DEV_${Build.MODEL.replace(Regex("[^a-zA-Z0-9]"), "_")}",
    val shizukuModeEnabled: Boolean = false,
    val parallelThreads: Int = 3,
    val autoVerifySha256: Boolean = true,
    val telegramBackendUrl: String = "DIRECT_ON_DEVICE",
    val telegramLinked: Boolean = false,
    val telegramSessionToken: String = "",
    val telegramUserId: String = "",
    val telegramChatLabel: String = "",
    val telegramPhoneMasked: String = "",
    val telegramBotUsername: String = "",
    val telegramStoragePeer: String = "Saved Messages",
    val cloudWifiOnly: Boolean = true,
    val cloudIncrementalEnabled: Boolean = true,
    val cloudScheduleMode: BackupScheduleMode = BackupScheduleMode.OFF,
    val cloudScheduleHour: Int = 2,
    val cloudScheduleMinute: Int = 0,
    val cloudChargingOnly: Boolean = false,
    val cloudBatteryNotLow: Boolean = true,
    val telegramChunkPreset: TelegramChunkPreset = TelegramChunkPreset.MTPROTO_MAX_1900MB,
    val backupNotificationsEnabled: Boolean = true,
    val sealedSchedulePassphrase: String = "",
    val backupPasswordSaltHex: String = "",
    val backupPasswordVerifierHex: String = "",
    val lastBackupTimestampMillis: Long = 0L,
    val lastBackupSummary: String = "",
    val cloudStorageUsedBytes: Long = 0L,
    val photoBackupSchedule: PhotoBackupSchedule = PhotoBackupSchedule.OFF,
    val photoBackupWifiOnly: Boolean = true,
    val photoBackupChargingOnly: Boolean = false,
    val photoBackupBatteryNotLow: Boolean = true,
    val photoBackupFoldersCsv: String = "Camera,Screenshots,Pictures,Movies",
    val lastPhotoSyncMillis: Long = 0L,
    val cacheLimitPreset: CacheLimitPreset = CacheLimitPreset.MB_500,
    val parallelDownloadStreams: Int = 3,
    val smooth120HzEnabled: Boolean = true,
    val silentAppRestoreEnabled: Boolean = true,
    val vaultRecoveryConfigured: Boolean = false,
    val vaultRecoveryType: String = "PASSWORD", // PASSWORD or PHRASE_12
    val sealedMasterRecoverySecret: String = "",
    val pinnedMasterIndexMessageId: Long = 0L,
    val whatsappSchedule: WhatsAppBackupSchedule = WhatsAppBackupSchedule.MANUAL_ONLY,
    val whatsappIncludeVideos: Boolean = false,
    val whatsappWifiOnly: Boolean = true,
    val whatsappLastBackupMillis: Long = 0L,
    val whatsappLastBackupBytes: Long = 0L,
    val whatsappLastBackupId: String = "",
    val appDataTargetsJson: String = "[]",
    val perAppBackupConfigsJson: String = "{}",
    val networkMode: NetworkPerformanceMode = NetworkPerformanceMode.AUTO,
    val lowDataMode: Boolean = false,
    val autoPinFavoritesOffline: Boolean = true
) {
    val hasEncryptionPasswordConfigured: Boolean
        get() = backupPasswordVerifierHex.isNotBlank()

    val hasPinConfigured: Boolean
        get() = appLockPinHash.isNotBlank() && appLockPinSalt.isNotBlank()
}

object PinCryptoHelper {
    private const val PBKDF2_PREFIX = "pbkdf2v1:"
    private const val PBKDF2_ITERATIONS = 120_000

    fun hashPinPbkdf2(pin: CharArray, explicitSaltHex: String? = null): Pair<String, String> {
        return try {
            val saltBytes = if (explicitSaltHex != null) {
                hexToBytes(explicitSaltHex)
            } else {
                ByteArray(16).also { SecureRandom().nextBytes(it) }
            }
            val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
            val derived = BackupCryptoEngine.deriveAesKey(pin, saltBytes, PBKDF2_ITERATIONS).encoded
            val hashHex = derived.joinToString("") { "%02x".format(it) }
            derived.fill(0)
            saltHex to "$PBKDF2_PREFIX$hashHex"
        } finally {
            pin.fill('\u0000')
        }
    }

    fun verifyPin(pin: CharArray, saltHex: String, storedHash: String): Boolean {
        return try {
            if (storedHash.isBlank() || saltHex.isBlank()) return false
            if (storedHash.startsWith(PBKDF2_PREFIX)) {
                val expectedHex = storedHash.removePrefix(PBKDF2_PREFIX)
                val (_, actualPrefixed) = hashPinPbkdf2(pin.copyOf(), saltHex)
                val actualHex = actualPrefixed.removePrefix(PBKDF2_PREFIX)
                java.security.MessageDigest.isEqual(
                    actualHex.toByteArray(Charsets.UTF_8),
                    expectedHex.toByteArray(Charsets.UTF_8)
                )
            } else {
                val legacyInput = "$saltHex:${String(pin)}".toByteArray(Charsets.UTF_8)
                val legacyExpected = Formatters.sha256Bytes(legacyInput)
                legacyInput.fill(0)
                java.security.MessageDigest.isEqual(
                    legacyExpected.toByteArray(Charsets.UTF_8),
                    storedHash.toByteArray(Charsets.UTF_8)
                )
            }
        } finally {
            pin.fill('\u0000')
        }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0) return ByteArray(16)
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val COMPACT_UI = booleanPreferencesKey("compact_ui")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val SOUND_HAPTICS_ENABLED = booleanPreferencesKey("sound_haptics_enabled")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_BIOMETRIC = booleanPreferencesKey("app_lock_biometric")
        val APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val APP_LOCK_PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
        val HIDE_SENSITIVE_PREVIEWS = booleanPreferencesKey("hide_sensitive_previews")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val DEVICE_UNIQUE_ID = stringPreferencesKey("device_unique_id")
        val SHIZUKU_MODE = booleanPreferencesKey("shizuku_mode")
        val PARALLEL_THREADS = intPreferencesKey("parallel_threads")
        val AUTO_VERIFY_SHA256 = booleanPreferencesKey("auto_verify_sha256")
        val TG_BACKEND_URL = stringPreferencesKey("tg_backend_url")
        val TG_LINKED = booleanPreferencesKey("tg_linked")
        val TG_SEALED_SESSION_TOKEN = stringPreferencesKey("tg_sealed_session_token")
        val TG_SESSION_TOKEN_LEGACY = stringPreferencesKey("tg_session_token")
        val TG_USER_ID = stringPreferencesKey("tg_user_id")
        val TG_CHAT_LABEL = stringPreferencesKey("tg_chat_label")
        val TG_PHONE_MASKED = stringPreferencesKey("tg_phone_masked")
        val TG_BOT_USERNAME = stringPreferencesKey("tg_bot_username")
        val TG_STORAGE_PEER = stringPreferencesKey("tg_storage_peer")
        val CLOUD_WIFI_ONLY = booleanPreferencesKey("cloud_wifi_only")
        val CLOUD_INCREMENTAL = booleanPreferencesKey("cloud_incremental")
        val CLOUD_SCHEDULE = stringPreferencesKey("cloud_schedule")
        val CLOUD_SCHEDULE_HOUR = intPreferencesKey("cloud_schedule_hour")
        val CLOUD_SCHEDULE_MINUTE = intPreferencesKey("cloud_schedule_minute")
        val CLOUD_CHARGING_ONLY = booleanPreferencesKey("cloud_charging_only")
        val CLOUD_BATTERY_NOT_LOW = booleanPreferencesKey("cloud_battery_not_low")
        val TG_CHUNK_PRESET = stringPreferencesKey("tg_chunk_preset")
        val BACKUP_NOTIFICATIONS = booleanPreferencesKey("backup_notifications")
        val SEALED_SCHEDULE_PASS = stringPreferencesKey("sealed_schedule_pass")
        val BACKUP_PW_SALT = stringPreferencesKey("backup_pw_salt")
        val BACKUP_PW_VERIFIER = stringPreferencesKey("backup_pw_verifier")
        val LAST_BACKUP_TS = longPreferencesKey("last_backup_ts")
        val LAST_BACKUP_SUMMARY = stringPreferencesKey("last_backup_summary")
        val CLOUD_STORAGE_USED_BYTES = longPreferencesKey("cloud_storage_used_bytes")
        val PHOTO_BACKUP_SCHEDULE = stringPreferencesKey("photo_backup_schedule")
        val PHOTO_BACKUP_WIFI_ONLY = booleanPreferencesKey("photo_backup_wifi_only")
        val PHOTO_BACKUP_CHARGING_ONLY = booleanPreferencesKey("photo_backup_charging_only")
        val PHOTO_BACKUP_BATTERY_NOT_LOW = booleanPreferencesKey("photo_backup_battery_not_low")
        val PHOTO_BACKUP_FOLDERS_CSV = stringPreferencesKey("photo_backup_folders_csv")
        val LAST_PHOTO_SYNC_MS = longPreferencesKey("last_photo_sync_ms")
        val CACHE_LIMIT_PRESET = stringPreferencesKey("cache_limit_preset")
        val PARALLEL_DOWNLOAD_STREAMS = intPreferencesKey("parallel_download_streams")
        val SMOOTH_120HZ = booleanPreferencesKey("smooth_120hz_enabled")
        val SILENT_APP_RESTORE = booleanPreferencesKey("silent_app_restore_enabled")
        val VAULT_RECOVERY_CONFIGURED = booleanPreferencesKey("vault_recovery_configured")
        val VAULT_RECOVERY_TYPE = stringPreferencesKey("vault_recovery_type")
        val SEALED_MASTER_RECOVERY = stringPreferencesKey("sealed_master_recovery_secret")
        val PINNED_MASTER_INDEX_MSG_ID = longPreferencesKey("pinned_master_index_msg_id")
        val WA_SCHEDULE = stringPreferencesKey("wa_schedule")
        val WA_INCLUDE_VIDEOS = booleanPreferencesKey("wa_include_videos")
        val WA_WIFI_ONLY = booleanPreferencesKey("wa_wifi_only")
        val WA_LAST_BACKUP_MS = longPreferencesKey("wa_last_backup_ms")
        val WA_LAST_BACKUP_BYTES = longPreferencesKey("wa_last_backup_bytes")
        val WA_LAST_BACKUP_ID = stringPreferencesKey("wa_last_backup_id")
        val APP_DATA_TARGETS_JSON = stringPreferencesKey("app_data_targets_json")
        val PER_APP_BACKUP_CONFIGS_JSON = stringPreferencesKey("per_app_backup_configs_json")
        val NETWORK_MODE = stringPreferencesKey("network_mode")
        val LOW_DATA_MODE = booleanPreferencesKey("low_data_mode")
        val AUTO_PIN_FAVORITES_OFFLINE = booleanPreferencesKey("auto_pin_favorites_offline")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
        val accentPreset = runCatching { ThemeAccentPreset.valueOf(prefs[Keys.ACCENT_PRESET] ?: ThemeAccentPreset.AZURE.name) }
            .getOrDefault(ThemeAccentPreset.AZURE)
        val language = runCatching { AppLanguage.valueOf(prefs[Keys.APP_LANGUAGE] ?: AppLanguage.SYSTEM.name) }
            .getOrDefault(AppLanguage.SYSTEM)
        val scheduleMode = runCatching { BackupScheduleMode.valueOf(prefs[Keys.CLOUD_SCHEDULE] ?: BackupScheduleMode.OFF.name) }
            .getOrDefault(BackupScheduleMode.OFF)
        val rawChunkName = prefs[Keys.TG_CHUNK_PRESET]
        val chunkPreset = if (rawChunkName.isNullOrBlank() || rawChunkName == TelegramChunkPreset.SAFE_16MB.name) {
            TelegramChunkPreset.MTPROTO_MAX_1900MB
        } else {
            runCatching { TelegramChunkPreset.valueOf(rawChunkName) }
                .getOrDefault(TelegramChunkPreset.MTPROTO_MAX_1900MB)
        }
        val photoSchedule = runCatching {
            PhotoBackupSchedule.valueOf(prefs[Keys.PHOTO_BACKUP_SCHEDULE] ?: PhotoBackupSchedule.OFF.name)
        }.getOrDefault(PhotoBackupSchedule.OFF)
        val cacheLimit = runCatching {
            CacheLimitPreset.valueOf(prefs[Keys.CACHE_LIMIT_PRESET] ?: CacheLimitPreset.MB_500.name)
        }.getOrDefault(CacheLimitPreset.MB_500)
        val waSchedule = runCatching {
            WhatsAppBackupSchedule.valueOf(prefs[Keys.WA_SCHEDULE] ?: WhatsAppBackupSchedule.MANUAL_ONLY.name)
        }.getOrDefault(WhatsAppBackupSchedule.MANUAL_ONLY)
        val netMode = runCatching {
            NetworkPerformanceMode.valueOf(prefs[Keys.NETWORK_MODE] ?: NetworkPerformanceMode.AUTO.name)
        }.getOrDefault(NetworkPerformanceMode.AUTO)

        val sealedToken = prefs[Keys.TG_SEALED_SESSION_TOKEN] ?: prefs[Keys.TG_SESSION_TOKEN_LEGACY] ?: ""
        val unsealedSessionToken = KeystorePassphraseVault.unsealSessionToken(sealedToken)
        val sanitizedModel = Build.MODEL.replace(Regex("[^a-zA-Z0-9]"), "_").ifBlank { "Android" }
        val deviceId = prefs[Keys.DEVICE_UNIQUE_ID] ?: "DEV_${sanitizedModel}"

        AppSettings(
            setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false,
            themeMode = themeMode,
            accentPreset = accentPreset,
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT_ARGB] ?: 0xFF1A73E8,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: false,
            fontScale = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
            compactUi = prefs[Keys.COMPACT_UI] ?: false,
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            appLanguage = language,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            soundHapticsEnabled = prefs[Keys.SOUND_HAPTICS_ENABLED] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            appLockBiometricPreferred = prefs[Keys.APP_LOCK_BIOMETRIC] ?: true,
            appLockPinHash = prefs[Keys.APP_LOCK_PIN_HASH] ?: "",
            appLockPinSalt = prefs[Keys.APP_LOCK_PIN_SALT] ?: "",
            hideSensitivePreviews = prefs[Keys.HIDE_SENSITIVE_PREVIEWS] ?: false,
            deviceName = prefs[Keys.DEVICE_NAME]
                ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            deviceUniqueId = deviceId,
            shizukuModeEnabled = prefs[Keys.SHIZUKU_MODE] ?: false,
            parallelThreads = prefs[Keys.PARALLEL_THREADS] ?: 3,
            autoVerifySha256 = prefs[Keys.AUTO_VERIFY_SHA256] ?: true,
            telegramBackendUrl = prefs[Keys.TG_BACKEND_URL]?.takeIf { it.isNotBlank() && !it.contains("10.0.2.2") } ?: "DIRECT_ON_DEVICE",
            telegramLinked = (prefs[Keys.TG_LINKED] ?: false) && unsealedSessionToken.isNotBlank(),
            telegramSessionToken = unsealedSessionToken,
            telegramUserId = prefs[Keys.TG_USER_ID] ?: "",
            telegramChatLabel = prefs[Keys.TG_CHAT_LABEL] ?: "",
            telegramPhoneMasked = prefs[Keys.TG_PHONE_MASKED] ?: "",
            telegramBotUsername = prefs[Keys.TG_BOT_USERNAME] ?: "",
            telegramStoragePeer = prefs[Keys.TG_STORAGE_PEER] ?: "Saved Messages",
            cloudWifiOnly = prefs[Keys.CLOUD_WIFI_ONLY] ?: true,
            cloudIncrementalEnabled = prefs[Keys.CLOUD_INCREMENTAL] ?: true,
            cloudScheduleMode = scheduleMode,
            cloudScheduleHour = (prefs[Keys.CLOUD_SCHEDULE_HOUR] ?: 2).coerceIn(0, 23),
            cloudScheduleMinute = (prefs[Keys.CLOUD_SCHEDULE_MINUTE] ?: 0).coerceIn(0, 59),
            cloudChargingOnly = prefs[Keys.CLOUD_CHARGING_ONLY] ?: false,
            cloudBatteryNotLow = prefs[Keys.CLOUD_BATTERY_NOT_LOW] ?: true,
            telegramChunkPreset = chunkPreset,
            backupNotificationsEnabled = prefs[Keys.BACKUP_NOTIFICATIONS] ?: true,
            sealedSchedulePassphrase = prefs[Keys.SEALED_SCHEDULE_PASS] ?: "",
            backupPasswordSaltHex = prefs[Keys.BACKUP_PW_SALT] ?: "",
            backupPasswordVerifierHex = prefs[Keys.BACKUP_PW_VERIFIER] ?: "",
            lastBackupTimestampMillis = prefs[Keys.LAST_BACKUP_TS] ?: 0L,
            lastBackupSummary = prefs[Keys.LAST_BACKUP_SUMMARY] ?: "",
            cloudStorageUsedBytes = prefs[Keys.CLOUD_STORAGE_USED_BYTES] ?: 0L,
            photoBackupSchedule = photoSchedule,
            photoBackupWifiOnly = prefs[Keys.PHOTO_BACKUP_WIFI_ONLY] ?: true,
            photoBackupChargingOnly = prefs[Keys.PHOTO_BACKUP_CHARGING_ONLY] ?: false,
            photoBackupBatteryNotLow = prefs[Keys.PHOTO_BACKUP_BATTERY_NOT_LOW] ?: true,
            photoBackupFoldersCsv = prefs[Keys.PHOTO_BACKUP_FOLDERS_CSV] ?: "Camera,Screenshots,Pictures,Movies",
            lastPhotoSyncMillis = prefs[Keys.LAST_PHOTO_SYNC_MS] ?: 0L,
            cacheLimitPreset = cacheLimit,
            parallelDownloadStreams = (prefs[Keys.PARALLEL_DOWNLOAD_STREAMS] ?: 3).coerceIn(1, 4),
            smooth120HzEnabled = prefs[Keys.SMOOTH_120HZ] ?: true,
            silentAppRestoreEnabled = prefs[Keys.SILENT_APP_RESTORE] ?: true,
            vaultRecoveryConfigured = prefs[Keys.VAULT_RECOVERY_CONFIGURED] ?: false,
            vaultRecoveryType = prefs[Keys.VAULT_RECOVERY_TYPE] ?: "PASSWORD",
            sealedMasterRecoverySecret = prefs[Keys.SEALED_MASTER_RECOVERY] ?: "",
            pinnedMasterIndexMessageId = prefs[Keys.PINNED_MASTER_INDEX_MSG_ID] ?: 0L,
            whatsappSchedule = waSchedule,
            whatsappIncludeVideos = prefs[Keys.WA_INCLUDE_VIDEOS] ?: false,
            whatsappWifiOnly = prefs[Keys.WA_WIFI_ONLY] ?: true,
            whatsappLastBackupMillis = prefs[Keys.WA_LAST_BACKUP_MS] ?: 0L,
            whatsappLastBackupBytes = prefs[Keys.WA_LAST_BACKUP_BYTES] ?: 0L,
            whatsappLastBackupId = prefs[Keys.WA_LAST_BACKUP_ID] ?: "",
            appDataTargetsJson = prefs[Keys.APP_DATA_TARGETS_JSON] ?: "[]",
            perAppBackupConfigsJson = prefs[Keys.PER_APP_BACKUP_CONFIGS_JSON] ?: "{}",
            networkMode = netMode,
            lowDataMode = prefs[Keys.LOW_DATA_MODE] ?: false,
            autoPinFavoritesOffline = prefs[Keys.AUTO_PIN_FAVORITES_OFFLINE] ?: true
        )
    }

    suspend fun setSetupCompleted(completed: Boolean) { context.dataStore.edit { it[Keys.SETUP_COMPLETED] = completed } }
    suspend fun setThemeMode(mode: ThemeMode) { context.dataStore.edit { it[Keys.THEME_MODE] = mode.name } }
    suspend fun setAccentPreset(preset: ThemeAccentPreset) { context.dataStore.edit { it[Keys.ACCENT_PRESET] = preset.name } }
    suspend fun setCustomAccentArgb(argb: Long) {
        context.dataStore.edit {
            it[Keys.ACCENT_PRESET] = ThemeAccentPreset.CUSTOM.name
            it[Keys.CUSTOM_ACCENT_ARGB] = argb
        }
    }
    suspend fun setDynamicColorEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled } }
    suspend fun setFontScale(scale: Float) { context.dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.25f) } }
    suspend fun setCompactUi(compact: Boolean) { context.dataStore.edit { it[Keys.COMPACT_UI] = compact } }
    suspend fun setAnimationsEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.ANIMATIONS_ENABLED] = enabled } }
    suspend fun setAppLanguage(lang: AppLanguage) { context.dataStore.edit { it[Keys.APP_LANGUAGE] = lang.name } }
    suspend fun setNotificationsEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setSoundHapticsEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.SOUND_HAPTICS_ENABLED] = enabled } }
    suspend fun setHideSensitivePreviews(hide: Boolean) { context.dataStore.edit { it[Keys.HIDE_SENSITIVE_PREVIEWS] = hide } }
    suspend fun setAppLockBiometricPreferred(enabled: Boolean) { context.dataStore.edit { it[Keys.APP_LOCK_BIOMETRIC] = enabled } }
    suspend fun setAppLockEnabled(enabled: Boolean) { context.dataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled } }

    suspend fun setAppLockPin(pin: String) {
        val (saltHex, hash) = PinCryptoHelper.hashPinPbkdf2(pin.toCharArray())
        context.dataStore.edit {
            it[Keys.APP_LOCK_PIN_SALT] = saltHex
            it[Keys.APP_LOCK_PIN_HASH] = hash
            it[Keys.APP_LOCK_ENABLED] = true
        }
    }

    fun verifyPin(settings: AppSettings, pin: String): Boolean {
        if (!settings.hasPinConfigured) return true
        return PinCryptoHelper.verifyPin(
            pin = pin.toCharArray(),
            saltHex = settings.appLockPinSalt,
            storedHash = settings.appLockPinHash
        )
    }

    suspend fun setDeviceName(name: String) {
        context.dataStore.edit { it[Keys.DEVICE_NAME] = name.trim().ifEmpty { Build.MODEL } }
    }
    suspend fun setShizukuMode(enabled: Boolean) { context.dataStore.edit { it[Keys.SHIZUKU_MODE] = enabled } }
    suspend fun setParallelThreads(count: Int) { context.dataStore.edit { it[Keys.PARALLEL_THREADS] = count.coerceIn(1, 6) } }
    suspend fun setAutoVerifySha256(enabled: Boolean) { context.dataStore.edit { it[Keys.AUTO_VERIFY_SHA256] = enabled } }

    /**
     * Encrypts [sessionToken] via AndroidKeyStore AES-256-GCM before writing to DataStore.
     */
    suspend fun saveTelegramConnection(
        backendUrl: String,
        linked: Boolean,
        sessionToken: String,
        chatLabel: String,
        botUsername: String,
        phoneMasked: String = "",
        storagePeer: String = "Saved Messages",
        userId: String = ""
    ) {
        val sealedToken = KeystorePassphraseVault.sealSessionToken(sessionToken)
        val modelTag = Build.MODEL.replace(Regex("[^a-zA-Z0-9]"), "_").ifBlank { "Android" }
        context.dataStore.edit {
            it[Keys.TG_BACKEND_URL] = backendUrl.trim()
            it[Keys.TG_LINKED] = linked
            it[Keys.TG_SEALED_SESSION_TOKEN] = sealedToken
            it.remove(Keys.TG_SESSION_TOKEN_LEGACY)
            it[Keys.TG_USER_ID] = userId
            it[Keys.TG_CHAT_LABEL] = chatLabel
            it[Keys.TG_PHONE_MASKED] = phoneMasked
            it[Keys.TG_BOT_USERNAME] = botUsername
            it[Keys.TG_STORAGE_PEER] = storagePeer
            if (it[Keys.DEVICE_UNIQUE_ID].isNullOrBlank()) {
                it[Keys.DEVICE_UNIQUE_ID] = "DEV_${UUID.randomUUID().toString().take(6).uppercase()}_$modelTag"
            }
        }
    }

    suspend fun clearTelegramConnection() {
        context.dataStore.edit {
            it[Keys.TG_LINKED] = false
            it[Keys.TG_SEALED_SESSION_TOKEN] = ""
            it.remove(Keys.TG_SESSION_TOKEN_LEGACY)
            it[Keys.TG_USER_ID] = ""
            it[Keys.TG_CHAT_LABEL] = ""
            it[Keys.TG_PHONE_MASKED] = ""
            it[Keys.TG_BOT_USERNAME] = ""
            it[Keys.VAULT_RECOVERY_CONFIGURED] = false
            it[Keys.SEALED_SCHEDULE_PASS] = ""
            it[Keys.SEALED_MASTER_RECOVERY] = ""
        }
    }

    suspend fun setTelegramBackendUrl(url: String) {
        context.dataStore.edit { it[Keys.TG_BACKEND_URL] = url.trim() }
    }

    suspend fun setCloudWifiOnly(wifiOnly: Boolean) { context.dataStore.edit { it[Keys.CLOUD_WIFI_ONLY] = wifiOnly } }
    suspend fun setCloudIncremental(enabled: Boolean) { context.dataStore.edit { it[Keys.CLOUD_INCREMENTAL] = enabled } }
    suspend fun setCloudSchedule(mode: BackupScheduleMode) { context.dataStore.edit { it[Keys.CLOUD_SCHEDULE] = mode.name } }
    suspend fun setCloudScheduleConfig(
        mode: BackupScheduleMode,
        hour: Int,
        minute: Int,
        wifiOnly: Boolean,
        chargingOnly: Boolean,
        batteryNotLow: Boolean
    ) {
        context.dataStore.edit {
            it[Keys.CLOUD_SCHEDULE] = mode.name
            it[Keys.CLOUD_SCHEDULE_HOUR] = hour.coerceIn(0, 23)
            it[Keys.CLOUD_SCHEDULE_MINUTE] = minute.coerceIn(0, 59)
            it[Keys.CLOUD_WIFI_ONLY] = wifiOnly
            it[Keys.CLOUD_CHARGING_ONLY] = chargingOnly
            it[Keys.CLOUD_BATTERY_NOT_LOW] = batteryNotLow
        }
    }
    suspend fun setTelegramChunkPreset(preset: TelegramChunkPreset) { context.dataStore.edit { it[Keys.TG_CHUNK_PRESET] = preset.name } }
    suspend fun setBackupNotifications(enabled: Boolean) { context.dataStore.edit { it[Keys.BACKUP_NOTIFICATIONS] = enabled } }
    suspend fun recordLastBackupTelemetry(timestampMillis: Long, summary: String, totalBytes: Long) {
        context.dataStore.edit {
            it[Keys.LAST_BACKUP_TS] = timestampMillis
            it[Keys.LAST_BACKUP_SUMMARY] = summary
            it[Keys.CLOUD_STORAGE_USED_BYTES] = totalBytes
        }
    }

    suspend fun setPhotoBackupSchedule(schedule: PhotoBackupSchedule) {
        context.dataStore.edit { it[Keys.PHOTO_BACKUP_SCHEDULE] = schedule.name }
    }

    suspend fun setPhotoBackupWifiOnly(wifiOnly: Boolean) {
        context.dataStore.edit { it[Keys.PHOTO_BACKUP_WIFI_ONLY] = wifiOnly }
    }

    suspend fun setPhotoBackupChargingOnly(chargingOnly: Boolean) {
        context.dataStore.edit { it[Keys.PHOTO_BACKUP_CHARGING_ONLY] = chargingOnly }
    }

    suspend fun setPhotoBackupBatteryNotLow(batteryNotLow: Boolean) {
        context.dataStore.edit { it[Keys.PHOTO_BACKUP_BATTERY_NOT_LOW] = batteryNotLow }
    }

    suspend fun setPhotoBackupFoldersCsv(csv: String) {
        context.dataStore.edit { it[Keys.PHOTO_BACKUP_FOLDERS_CSV] = csv }
    }

    suspend fun recordLastPhotoSync(timestampMillis: Long) {
        context.dataStore.edit { it[Keys.LAST_PHOTO_SYNC_MS] = timestampMillis }
    }

    suspend fun setCacheLimitPreset(preset: CacheLimitPreset) {
        context.dataStore.edit { it[Keys.CACHE_LIMIT_PRESET] = preset.name }
    }

    suspend fun setParallelDownloadStreams(streams: Int) {
        context.dataStore.edit { it[Keys.PARALLEL_DOWNLOAD_STREAMS] = streams.coerceIn(1, 4) }
    }

    suspend fun setSmooth120HzEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SMOOTH_120HZ] = enabled }
    }

    suspend fun setSilentAppRestoreEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SILENT_APP_RESTORE] = enabled }
    }

    suspend fun saveVaultRecoverySecret(secret: String, recoveryType: String) {
        val sealed = KeystorePassphraseVault.sealForSchedule(secret)
        context.dataStore.edit {
            it[Keys.VAULT_RECOVERY_CONFIGURED] = sealed.isNotBlank()
            it[Keys.VAULT_RECOVERY_TYPE] = recoveryType
            it[Keys.SEALED_MASTER_RECOVERY] = sealed
            it[Keys.SEALED_SCHEDULE_PASS] = sealed
        }
    }

    suspend fun setPinnedMasterIndexMessageId(messageId: Long) {
        context.dataStore.edit { it[Keys.PINNED_MASTER_INDEX_MSG_ID] = messageId }
    }

    suspend fun setWhatsAppSchedule(schedule: WhatsAppBackupSchedule) {
        context.dataStore.edit { it[Keys.WA_SCHEDULE] = schedule.name }
    }

    suspend fun setWhatsAppIncludeVideos(includeVideos: Boolean) {
        context.dataStore.edit { it[Keys.WA_INCLUDE_VIDEOS] = includeVideos }
    }

    suspend fun setWhatsAppWifiOnly(wifiOnly: Boolean) {
        context.dataStore.edit { it[Keys.WA_WIFI_ONLY] = wifiOnly }
    }

    suspend fun recordWhatsAppBackup(timestampMillis: Long, sizeBytes: Long, backupId: String) {
        context.dataStore.edit {
            it[Keys.WA_LAST_BACKUP_MS] = timestampMillis
            it[Keys.WA_LAST_BACKUP_BYTES] = sizeBytes
            it[Keys.WA_LAST_BACKUP_ID] = backupId
        }
    }

    suspend fun setAppDataTargetsJson(jsonText: String) {
        context.dataStore.edit { it[Keys.APP_DATA_TARGETS_JSON] = jsonText }
    }

    suspend fun setPerAppBackupConfigsJson(jsonText: String) {
        context.dataStore.edit { it[Keys.PER_APP_BACKUP_CONFIGS_JSON] = jsonText }
    }

    suspend fun setNetworkMode(mode: NetworkPerformanceMode) {
        context.dataStore.edit { it[Keys.NETWORK_MODE] = mode.name }
    }

    suspend fun setLowDataMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOW_DATA_MODE] = enabled }
    }

    suspend fun setAutoPinFavoritesOffline(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PIN_FAVORITES_OFFLINE] = enabled }
    }

    suspend fun saveBackupPasswordVerifier(password: CharArray, sealedSchedulePass: String = "") {
        val salt = BackupCryptoEngine.generateRandomSalt()
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        val verifier = BackupCryptoEngine.computeLocalPasswordVerifier(password, salt)
        context.dataStore.edit {
            it[Keys.BACKUP_PW_SALT] = saltHex
            it[Keys.BACKUP_PW_VERIFIER] = verifier
            if (sealedSchedulePass.isNotBlank()) {
                it[Keys.SEALED_SCHEDULE_PASS] = sealedSchedulePass
            }
        }
    }

    suspend fun setSealedSchedulePassphrase(sealed: String) {
        context.dataStore.edit { it[Keys.SEALED_SCHEDULE_PASS] = sealed }
    }

    fun verifyBackupPasswordLocal(settings: AppSettings, password: CharArray): Boolean {
        if (!settings.hasEncryptionPasswordConfigured) return true
        val salt = settings.backupPasswordSaltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return BackupCryptoEngine.computeLocalPasswordVerifier(password, salt) == settings.backupPasswordVerifierHex
    }

    suspend fun resetAllPreferencesToDefaults() {
        val keepSetup = true
        context.dataStore.edit { prefs ->
            prefs.clear()
            prefs[Keys.SETUP_COMPLETED] = keepSetup
        }
    }
}
