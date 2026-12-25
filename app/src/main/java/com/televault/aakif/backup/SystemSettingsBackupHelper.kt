package com.televault.aakif.backup

import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.televault.aakif.permissions.PermissionManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.TimeZone

@Serializable
data class SystemSettingsSnapshot(
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidRelease: String,
    val sdkInt: Int,
    val supportedAbis: List<String>,
    val screenTimeoutMs: Int? = null,
    val brightnessMode: Int? = null,
    val brightnessValue: Int? = null,
    val autoRotate: Int? = null,
    val fontScale: Float? = null,
    val uiNightMode: Int? = null,
    val hapticFeedbackEnabled: Int? = null,
    val soundEffectsEnabled: Int? = null,
    val dtmfToneEnabled: Int? = null,
    val ringerMode: Int? = null,
    val volumeRing: Int? = null,
    val volumeMedia: Int? = null,
    val volumeAlarm: Int? = null,
    val volumeNotification: Int? = null,
    val primaryLocaleTag: String = "",
    val availableLocaleTags: List<String> = emptyList(),
    val timeZoneId: String = "",
    val accessibilityEnabled: Boolean = false,
    val accessibilityServiceIds: List<String> = emptyList(),
    val touchExplorationEnabled: Boolean = false,
    val time12Or24: String? = null,
    val systemTable: Map<String, String> = emptyMap(),
    val secureTable: Map<String, String> = emptyMap(),
    val globalTable: Map<String, String> = emptyMap(),
    val capturedViaPrivilegedShell: Boolean = false
)

@Serializable
data class SystemSettingsRestoreSelection(
    val restoreDisplay: Boolean = true,
    val restoreSoundAndVibration: Boolean = true,
    val restoreSystemTable: Boolean = true,
    val restoreSecureGlobalSafe: Boolean = false,
    val restoreAccessibilityHint: Boolean = true
) {
    companion object {
        val DISPLAY_ONLY = SystemSettingsRestoreSelection(
            restoreDisplay = true,
            restoreSoundAndVibration = false,
            restoreSystemTable = false,
            restoreSecureGlobalSafe = false,
            restoreAccessibilityHint = false
        )
        val SOUND_ONLY = SystemSettingsRestoreSelection(
            restoreDisplay = false,
            restoreSoundAndVibration = true,
            restoreSystemTable = false,
            restoreSecureGlobalSafe = false,
            restoreAccessibilityHint = false
        )
        val FULL_SAFE = SystemSettingsRestoreSelection(
            restoreDisplay = true,
            restoreSoundAndVibration = true,
            restoreSystemTable = true,
            restoreSecureGlobalSafe = true,
            restoreAccessibilityHint = true
        )
    }
}

data class SettingsRestoreDetail(
    val restored: List<String>,
    val unchanged: List<String> = emptyList(),
    val skippedPermissions: List<String>,
    val unsupportedOrReadOnly: List<String>,
    val rolledBack: Boolean = false
) {
    val skippedCount: Int get() = skippedPermissions.size + unsupportedOrReadOnly.size
}

data class SettingRollbackMutation(
    val namespace: String,
    val key: String,
    val previousValue: String?
)

/**
 * Records original device settings prior to mutation so partial failures can automatically revert
 * every modified key or audio stream volume in reverse order.
 */
class SettingsRollbackTracker {
    private val keyMutations = mutableListOf<SettingRollbackMutation>()
    private val audioMutations = mutableListOf<Pair<Int, Int>>()

    fun recordSettingBeforeWrite(namespace: String, key: String, previousValue: String?) {
        if (keyMutations.none { it.namespace == namespace && it.key == key }) {
            keyMutations += SettingRollbackMutation(namespace, key, previousValue)
        }
    }

    fun recordAudioBeforeWrite(stream: Int, previousVolume: Int) {
        if (audioMutations.none { it.first == stream }) {
            audioMutations += stream to previousVolume
        }
    }

    fun rollback(
        applySetting: (namespace: String, key: String, value: String) -> Boolean,
        applyVolume: (stream: Int, volume: Int) -> Unit
    ): Int {
        var reverted = 0
        for (entry in keyMutations.asReversed()) {
            val prev = entry.previousValue ?: continue
            if (runCatching { applySetting(entry.namespace, entry.key, prev) }.getOrDefault(false)) {
                reverted++
            }
        }
        for ((stream, vol) in audioMutations.asReversed()) {
            if (runCatching { applyVolume(stream, vol) }.isSuccess) {
                reverted++
            }
        }
        return reverted
    }

    fun mutationCount(): Int = keyMutations.size + audioMutations.size
}

object SystemSettingsBackupHelper {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    /**
     * Strict safety denylist: hardware-bound, security-critical, boot/setup-state, and OEM-locked
     * keys that must NEVER be overwritten during cross-device or same-device restore.
     */
    private val DENYLIST_EXACT = setOf(
        "android_id",
        "bluetooth_address",
        "bluetooth_name",
        "device_provisioned",
        "user_setup_complete",
        "adb_enabled",
        "adb_wifi_enabled",
        "development_settings_enabled",
        "mock_location",
        "install_non_market_apps",
        "wifi_on",
        "airplane_mode_on",
        "mobile_data",
        "mobile_data0",
        "mobile_data1",
        "data_roaming",
        "network_preference",
        "preferred_network_mode",
        "preferred_network_mode1",
        "preferred_network_mode2",
        "multi_sim_voice_call",
        "multi_sim_data_call",
        "multi_sim_sms",
        "enabled_input_methods",
        "default_input_method",
        "enabled_accessibility_services",
        "accessibility_enabled",
        "verified_boot_state",
        "secure_frp_mode",
        "device_name",
        "usb_mass_storage_enabled",
        "stay_on_while_plugged_in",
        "backup_enabled",
        "backup_transport"
    )

    private val DENYLIST_PREFIXES = listOf(
        "lockscreen.",
        "lock_screen_",
        "imei",
        "serial",
        "ro.",
        "sys.",
        "persist.",
        "oem_",
        "vendor_",
        "fcm_",
        "gcm_",
        "phenotype_",
        "autofill_",
        "credential_service",
        "biometric_",
        "face_",
        "fingerprint_"
    )

    fun isKeyDenylisted(key: String): Boolean {
        val k = key.trim().lowercase(Locale.US)
        if (k.isEmpty()) return true
        if (k in DENYLIST_EXACT) return true
        return DENYLIST_PREFIXES.any { k.startsWith(it) }
    }

    fun captureSnapshot(
        context: Context,
        accessMode: BackupAccessMode = BackupAccessMode.STANDARD_NON_ROOT
    ): SystemSettingsSnapshot {
        val cr = context.contentResolver
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val a11y = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val config = context.resources.configuration

        val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val ll = config.locales
            List(ll.size()) { idx -> ll[idx].toLanguageTag() }
        } else {
            listOf(Locale.getDefault().toLanguageTag())
        }

        val enabledA11y = runCatching {
            a11y?.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
            )?.mapNotNull { it.id }.orEmpty()
        }.getOrDefault(emptyList())

        val nightMode = runCatching {
            Settings.Secure.getInt(cr, "ui_night_mode")
        }.getOrElse {
            when (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_YES -> 2
                Configuration.UI_MODE_NIGHT_NO -> 1
                else -> 0
            }
        }

        val canUsePrivileged = accessMode == BackupAccessMode.ROOT || accessMode == BackupAccessMode.SHIZUKU
        val sysMap = if (canUsePrivileged) dumpSettingsNamespace("system", accessMode) else emptyMap()
        val secMap = if (canUsePrivileged) dumpSettingsNamespace("secure", accessMode) else emptyMap()
        val glbMap = if (canUsePrivileged) dumpSettingsNamespace("global", accessMode) else emptyMap()
        val capturedPrivileged = sysMap.isNotEmpty() || secMap.isNotEmpty() || glbMap.isNotEmpty()

        val fallbackSystemMap = if (sysMap.isEmpty()) readSafePublicSystemMap(cr) else sysMap

        return SystemSettingsSnapshot(
            deviceManufacturer = Build.MANUFACTURER,
            deviceModel = Build.MODEL,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            screenTimeoutMs = readIntSetting(cr, Settings.System.SCREEN_OFF_TIMEOUT),
            brightnessMode = readIntSetting(cr, Settings.System.SCREEN_BRIGHTNESS_MODE),
            brightnessValue = readIntSetting(cr, Settings.System.SCREEN_BRIGHTNESS),
            autoRotate = readIntSetting(cr, Settings.System.ACCELEROMETER_ROTATION),
            fontScale = runCatching { Settings.System.getFloat(cr, Settings.System.FONT_SCALE) }.getOrNull(),
            uiNightMode = nightMode,
            hapticFeedbackEnabled = readIntSetting(cr, Settings.System.HAPTIC_FEEDBACK_ENABLED),
            soundEffectsEnabled = readIntSetting(cr, Settings.System.SOUND_EFFECTS_ENABLED),
            dtmfToneEnabled = readIntSetting(cr, Settings.System.DTMF_TONE_WHEN_DIALING),
            ringerMode = runCatching { audio?.ringerMode }.getOrNull(),
            volumeRing = runCatching { audio?.getStreamVolume(AudioManager.STREAM_RING) }.getOrNull(),
            volumeMedia = runCatching { audio?.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull(),
            volumeAlarm = runCatching { audio?.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrNull(),
            volumeNotification = runCatching { audio?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) }.getOrNull(),
            primaryLocaleTag = locales.firstOrNull().orEmpty(),
            availableLocaleTags = locales,
            timeZoneId = TimeZone.getDefault().id,
            accessibilityEnabled = a11y?.isEnabled ?: false,
            accessibilityServiceIds = enabledA11y,
            touchExplorationEnabled = a11y?.isTouchExplorationEnabled ?: false,
            time12Or24 = runCatching { Settings.System.getString(cr, Settings.System.TIME_12_24) }.getOrNull(),
            systemTable = fallbackSystemMap,
            secureTable = secMap,
            globalTable = glbMap,
            capturedViaPrivilegedShell = capturedPrivileged
        )
    }

    fun encodeSnapshot(snapshot: SystemSettingsSnapshot): String = json.encodeToString(snapshot)

    fun decodeSnapshot(rawJson: String): SystemSettingsSnapshot = json.decodeFromString(rawJson)

    fun restoreSnapshot(
        context: Context,
        snapshot: SystemSettingsSnapshot,
        selectedCategories: Set<CloudBackupCategory>,
        accessMode: BackupAccessMode = BackupAccessMode.STANDARD_NON_ROOT,
        selection: SystemSettingsRestoreSelection? = null
    ): SettingsRestoreDetail {
        val restored = mutableListOf<String>()
        val unchanged = mutableListOf<String>()
        val skippedPerms = mutableListOf<String>()
        val skippedSafeOrReadOnly = mutableListOf<String>()
        val cr = context.contentResolver
        val canWriteSystem = PermissionManager.isWriteSettingsGranted(context)
        val canUsePrivileged = accessMode == BackupAccessMode.ROOT || accessMode == BackupAccessMode.SHIZUKU

        val effectiveSelection = selection ?: SystemSettingsRestoreSelection(
            restoreDisplay = CloudBackupCategory.DISPLAY_SETTINGS in selectedCategories ||
                CloudBackupCategory.SYSTEM_SETTINGS in selectedCategories,
            restoreSoundAndVibration = CloudBackupCategory.SOUND_SETTINGS in selectedCategories ||
                CloudBackupCategory.SYSTEM_SETTINGS in selectedCategories,
            restoreSystemTable = CloudBackupCategory.SYSTEM_SETTINGS in selectedCategories,
            restoreSecureGlobalSafe = CloudBackupCategory.SYSTEM_SETTINGS in selectedCategories && canUsePrivileged,
            restoreAccessibilityHint = CloudBackupCategory.ACCESSIBILITY in selectedCategories
        )

        val rollbackTracker = SettingsRollbackTracker()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        try {
            if (effectiveSelection.restoreDisplay) {
                if (!canWriteSystem && !canUsePrivileged) {
                    skippedPerms += "Display settings (grant 'Modify System Settings' or start Shizuku/ADB)"
                } else {
                    applyIntSystemSetting(cr, Settings.System.SCREEN_OFF_TIMEOUT, snapshot.screenTimeoutMs, "Screen timeout", accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                    applyIntSystemSetting(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, snapshot.brightnessMode, "Adaptive brightness mode", accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                    applyIntSystemSetting(cr, Settings.System.SCREEN_BRIGHTNESS, snapshot.brightnessValue, "Screen brightness level", accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                    applyIntSystemSetting(cr, Settings.System.ACCELEROMETER_ROTATION, snapshot.autoRotate, "Auto-rotate preference", accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                    snapshot.fontScale?.let { target ->
                        val current = runCatching { Settings.System.getFloat(cr, Settings.System.FONT_SCALE) }.getOrNull()
                        if (current != null && kotlin.math.abs(current - target) < 0.01f) {
                            unchanged += "System font scale (${target}x)"
                        } else {
                            rollbackTracker.recordSettingBeforeWrite("system", Settings.System.FONT_SCALE, current?.toString())
                            if (canWriteSystem && runCatching { Settings.System.putFloat(cr, Settings.System.FONT_SCALE, target) }.getOrDefault(false)) {
                                restored += "System font scale (${target}x)"
                            } else if (canUsePrivileged && putSettingViaShell("system", Settings.System.FONT_SCALE, target.toString(), accessMode)) {
                                restored += "System font scale (${target}x)"
                            } else {
                                skippedSafeOrReadOnly += "System font scale blocked by OEM policy"
                            }
                        }
                    }
                    snapshot.uiNightMode?.let { mode ->
                        if (canUsePrivileged) {
                            val current = runCatching { Settings.Secure.getInt(cr, "ui_night_mode") }.getOrNull()
                            if (current == mode) {
                                unchanged += "Dark mode preference"
                            } else {
                                rollbackTracker.recordSettingBeforeWrite("secure", "ui_night_mode", current?.toString())
                                if (putSettingViaShell("secure", "ui_night_mode", mode.toString(), accessMode)) {
                                    restored += "Dark mode preference"
                                } else {
                                    skippedSafeOrReadOnly += "Dark mode (requires Shizuku/ADB write secure permission)"
                                }
                            }
                        } else {
                            skippedPerms += "Dark mode preference (requires Shizuku / ADB)"
                        }
                    }
                    snapshot.hapticFeedbackEnabled?.let {
                        applyIntSystemSetting(cr, Settings.System.HAPTIC_FEEDBACK_ENABLED, it, "Haptic feedback", accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                    }
                }
            }

            if (effectiveSelection.restoreSoundAndVibration) {
                if (audioManager != null) {
                    applyVolume(audioManager, AudioManager.STREAM_MUSIC, snapshot.volumeMedia, "Media volume", restored, unchanged, skippedPerms, rollbackTracker)
                    applyVolume(audioManager, AudioManager.STREAM_ALARM, snapshot.volumeAlarm, "Alarm volume", restored, unchanged, skippedPerms, rollbackTracker)
                    applyVolume(audioManager, AudioManager.STREAM_RING, snapshot.volumeRing, "Ring volume", restored, unchanged, skippedPerms, rollbackTracker)
                    applyVolume(audioManager, AudioManager.STREAM_NOTIFICATION, snapshot.volumeNotification, "Notification volume", restored, unchanged, skippedPerms, rollbackTracker)
                }
                if (canWriteSystem || canUsePrivileged) {
                    applyIntSystemSetting(cr, Settings.System.SOUND_EFFECTS_ENABLED, snapshot.soundEffectsEnabled, "Touch sound effects", accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                    applyIntSystemSetting(cr, Settings.System.DTMF_TONE_WHEN_DIALING, snapshot.dtmfToneEnabled, "Dial pad tones", accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                }
            }

            if (effectiveSelection.restoreSystemTable && snapshot.systemTable.isNotEmpty() && canUsePrivileged) {
                var appliedCount = 0
                var unchangedCount = 0
                var deniedCount = 0
                val alreadyHandled = setOf(
                    Settings.System.SCREEN_OFF_TIMEOUT,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS,
                    Settings.System.ACCELEROMETER_ROTATION,
                    Settings.System.FONT_SCALE,
                    Settings.System.HAPTIC_FEEDBACK_ENABLED,
                    Settings.System.SOUND_EFFECTS_ENABLED,
                    Settings.System.DTMF_TONE_WHEN_DIALING
                )
                snapshot.systemTable.forEach { (key, value) ->
                    if (key in alreadyHandled) return@forEach
                    if (isKeyDenylisted(key)) {
                        deniedCount++
                        return@forEach
                    }
                    val current = runCatching { Settings.System.getString(cr, key) }.getOrNull()
                    if (current == value) {
                        unchangedCount++
                    } else {
                        rollbackTracker.recordSettingBeforeWrite("system", key, current)
                        if (putSettingViaShell("system", key, value, accessMode)) {
                            appliedCount++
                        } else {
                            deniedCount++
                        }
                    }
                }
                if (appliedCount > 0) restored += "System table ($appliedCount key(s) applied)"
                if (unchangedCount > 0) unchanged += "System table ($unchangedCount key(s) unchanged)"
                if (deniedCount > 0) skippedSafeOrReadOnly += "System table ($deniedCount key(s) skipped by safety denylist or OEM lock)"
            }

            if (effectiveSelection.restoreSecureGlobalSafe && canUsePrivileged) {
                applyShellNamespaceTable("secure", snapshot.secureTable, cr, accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
                applyShellNamespaceTable("global", snapshot.globalTable, cr, accessMode, restored, unchanged, skippedSafeOrReadOnly, rollbackTracker)
            } else if (effectiveSelection.restoreSecureGlobalSafe && !canUsePrivileged) {
                skippedPerms += "Secure & Global settings require Shizuku/ADB or Root mode"
            }

            if (CloudBackupCategory.LANGUAGE_REGION in selectedCategories) {
                skippedSafeOrReadOnly += "Locale (${snapshot.primaryLocaleTag}) & Timezone (${snapshot.timeZoneId}) stored as reference"
            }
            if (effectiveSelection.restoreAccessibilityHint && snapshot.accessibilityServiceIds.isNotEmpty()) {
                skippedSafeOrReadOnly += "Accessibility services (${snapshot.accessibilityServiceIds.size} saved) kept read-only for OS security"
            }

            DiagnosticLogBuffer.recordInfo("RESTORE", "SETTINGS_OK", "Applied ${restored.size} setting group(s)")
            return SettingsRestoreDetail(
                restored = restored,
                unchanged = unchanged,
                skippedPermissions = skippedPerms,
                unsupportedOrReadOnly = skippedSafeOrReadOnly,
                rolledBack = false
            )
        } catch (err: Throwable) {
            val reverted = rollbackTracker.rollback(
                applySetting = { ns, k, v ->
                    when (ns) {
                        "system" -> {
                            runCatching { Settings.System.putString(cr, k, v) }.getOrDefault(false) ||
                                (canUsePrivileged && putSettingViaShell("system", k, v, accessMode))
                        }
                        else -> canUsePrivileged && putSettingViaShell(ns, k, v, accessMode)
                    }
                },
                applyVolume = { stream, vol ->
                    audioManager?.setStreamVolume(stream, vol, 0)
                }
            )
            DiagnosticLogBuffer.recordError("RESTORE", "SETTINGS_ROLLBACK", "Settings restore aborted; reverted $reverted key(s)")
            return SettingsRestoreDetail(
                restored = emptyList(),
                unchanged = unchanged,
                skippedPermissions = skippedPerms,
                unsupportedOrReadOnly = skippedSafeOrReadOnly + "Settings restore aborted and automatically rolled back ($reverted item(s) restored to pre-restore state): ${err.message}",
                rolledBack = true
            )
        }
    }

    private fun applyShellNamespaceTable(
        namespace: String,
        table: Map<String, String>,
        cr: android.content.ContentResolver,
        accessMode: BackupAccessMode,
        restored: MutableList<String>,
        unchanged: MutableList<String>,
        skipped: MutableList<String>,
        rollbackTracker: SettingsRollbackTracker? = null
    ) {
        if (table.isEmpty()) return
        var applied = 0
        var same = 0
        var blocked = 0
        table.forEach { (key, value) ->
            if (isKeyDenylisted(key)) {
                blocked++
                return@forEach
            }
            val current = runCatching {
                when (namespace) {
                    "secure" -> Settings.Secure.getString(cr, key)
                    "global" -> Settings.Global.getString(cr, key)
                    else -> Settings.System.getString(cr, key)
                }
            }.getOrNull()
            if (current == value) {
                same++
            } else {
                rollbackTracker?.recordSettingBeforeWrite(namespace, key, current)
                if (putSettingViaShell(namespace, key, value, accessMode)) {
                    applied++
                } else {
                    blocked++
                }
            }
        }
        val label = namespace.replaceFirstChar { it.uppercase() }
        if (applied > 0) restored += "$label settings ($applied key(s) applied)"
        if (same > 0) unchanged += "$label settings ($same key(s) unchanged)"
        if (blocked > 0) skipped += "$label settings ($blocked key(s) skipped by safety denylist or OEM lock)"
    }

    private fun applyIntSystemSetting(
        cr: android.content.ContentResolver,
        key: String,
        value: Int?,
        label: String,
        accessMode: BackupAccessMode,
        restored: MutableList<String>,
        unchanged: MutableList<String>,
        skipped: MutableList<String>,
        rollbackTracker: SettingsRollbackTracker? = null
    ) {
        value ?: return
        val current = readIntSetting(cr, key)
        if (current == value) {
            unchanged += label
            return
        }
        rollbackTracker?.recordSettingBeforeWrite("system", key, current?.toString())
        val ok = runCatching { Settings.System.putInt(cr, key, value) }.getOrDefault(false) ||
            ((accessMode == BackupAccessMode.ROOT || accessMode == BackupAccessMode.SHIZUKU) &&
                putSettingViaShell("system", key, value.toString(), accessMode))
        if (ok) restored += label else skipped += "$label (blocked by OEM policy)"
    }

    private fun applyVolume(
        audio: AudioManager,
        stream: Int,
        target: Int?,
        label: String,
        restored: MutableList<String>,
        unchanged: MutableList<String>,
        skippedPerms: MutableList<String>,
        rollbackTracker: SettingsRollbackTracker? = null
    ) {
        target ?: return
        runCatching {
            val clamped = target.coerceIn(0, audio.getStreamMaxVolume(stream))
            val current = audio.getStreamVolume(stream)
            if (current == clamped) {
                unchanged += label
            } else {
                rollbackTracker?.recordAudioBeforeWrite(stream, current)
                audio.setStreamVolume(stream, clamped, 0)
                restored += label
            }
        }.onFailure {
            skippedPerms += "$label (Do Not Disturb / Ringer policy restricted)"
        }
    }

    private fun dumpSettingsNamespace(namespace: String, accessMode: BackupAccessMode): Map<String, String> {
        val (ok, output) = BackupEngine.executePrivilegedCommand("settings list $namespace", accessMode, timeoutSec = 15L)
        if (!ok || output.isBlank()) return emptyMap()
        val map = linkedMapOf<String, String>()
        output.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val value = line.substring(idx + 1)
                if (key.isNotEmpty() && !isKeyDenylisted(key) && value != "null") {
                    map[key] = value
                }
            }
        }
        return map
    }

    private fun putSettingViaShell(
        namespace: String,
        key: String,
        value: String,
        accessMode: BackupAccessMode
    ): Boolean {
        if (isKeyDenylisted(key)) return false
        val safeKey = key.replace("'", "")
        val safeValue = value.replace("'", "'\\''")
        val (ok, _) = BackupEngine.executePrivilegedCommand(
            "settings put $namespace '$safeKey' '$safeValue'",
            accessMode,
            timeoutSec = 10L
        )
        return ok
    }

    private fun readSafePublicSystemMap(cr: android.content.ContentResolver): Map<String, String> {
        val keys = listOf(
            Settings.System.SCREEN_OFF_TIMEOUT,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS,
            Settings.System.ACCELEROMETER_ROTATION,
            Settings.System.FONT_SCALE,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            Settings.System.SOUND_EFFECTS_ENABLED,
            Settings.System.DTMF_TONE_WHEN_DIALING,
            Settings.System.TIME_12_24
        )
        val map = linkedMapOf<String, String>()
        keys.forEach { k ->
            runCatching { Settings.System.getString(cr, k) }.getOrNull()?.let { v ->
                map[k] = v
            }
        }
        return map
    }

    private fun readIntSetting(cr: android.content.ContentResolver, key: String): Int? =
        runCatching { Settings.System.getInt(cr, key) }.getOrNull()
}
