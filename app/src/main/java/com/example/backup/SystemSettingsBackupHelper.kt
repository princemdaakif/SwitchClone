package com.example.backup

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.example.permissions.PermissionManager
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
    val time12Or24: String? = null
)

data class SettingsRestoreDetail(
    val restored: List<String>,
    val skippedPermissions: List<String>,
    val unsupportedOrReadOnly: List<String>
)

object SystemSettingsBackupHelper {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun captureSnapshot(context: Context): SystemSettingsSnapshot {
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
            time12Or24 = runCatching { Settings.System.getString(cr, Settings.System.TIME_12_24) }.getOrNull()
        )
    }

    fun encodeSnapshot(snapshot: SystemSettingsSnapshot): String = json.encodeToString(snapshot)

    fun decodeSnapshot(rawJson: String): SystemSettingsSnapshot = json.decodeFromString(rawJson)

    fun restoreSnapshot(
        context: Context,
        snapshot: SystemSettingsSnapshot,
        selectedCategories: Set<CloudBackupCategory>
    ): SettingsRestoreDetail {
        val restored = mutableListOf<String>()
        val skippedPerms = mutableListOf<String>()
        val readOnly = mutableListOf<String>()
        val cr = context.contentResolver
        val canWriteSystem = PermissionManager.isWriteSettingsGranted(context)

        val wantsDisplayOrSystem = CloudBackupCategory.DISPLAY_SETTINGS in selectedCategories ||
            CloudBackupCategory.SYSTEM_SETTINGS in selectedCategories

        if (wantsDisplayOrSystem) {
            if (!canWriteSystem) {
                skippedPerms += "System/Display Settings (grant 'Modify System Settings' permission to restore brightness, timeout & rotation)"
            } else {
                snapshot.screenTimeoutMs?.let {
                    if (runCatching { Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, it) }.getOrDefault(false)) {
                        restored += "Screen timeout (${it / 1000}s)"
                    }
                }
                snapshot.brightnessMode?.let {
                    if (runCatching { Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, it) }.getOrDefault(false)) {
                        restored += "Adaptive brightness mode"
                    }
                }
                snapshot.brightnessValue?.let {
                    if (runCatching { Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, it) }.getOrDefault(false)) {
                        restored += "Screen brightness level"
                    }
                }
                snapshot.autoRotate?.let {
                    if (runCatching { Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, it) }.getOrDefault(false)) {
                        restored += "Auto-rotate preference"
                    }
                }
                snapshot.fontScale?.let {
                    if (runCatching { Settings.System.putFloat(cr, Settings.System.FONT_SCALE, it) }.getOrDefault(false)) {
                        restored += "System font scale (${it}x)"
                    } else {
                        readOnly += "System font scale blocked by OEM policy"
                    }
                }
                snapshot.hapticFeedbackEnabled?.let {
                    runCatching { Settings.System.putInt(cr, Settings.System.HAPTIC_FEEDBACK_ENABLED, it) }
                }
            }
        }

        if (CloudBackupCategory.SOUND_SETTINGS in selectedCategories ||
            CloudBackupCategory.SYSTEM_SETTINGS in selectedCategories
        ) {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audio != null) {
                snapshot.volumeMedia?.let { v ->
                    runCatching {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.coerceAtMost(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0)
                        restored += "Media volume"
                    }
                }
                snapshot.volumeAlarm?.let { v ->
                    runCatching {
                        audio.setStreamVolume(AudioManager.STREAM_ALARM, v.coerceAtMost(audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)), 0)
                        restored += "Alarm volume"
                    }
                }
                snapshot.volumeRing?.let { v ->
                    runCatching {
                        audio.setStreamVolume(AudioManager.STREAM_RING, v.coerceAtMost(audio.getStreamMaxVolume(AudioManager.STREAM_RING)), 0)
                        restored += "Ring volume"
                    }.onFailure {
                        skippedPerms += "Ring volume (Do Not Disturb / Ringer policy restricted)"
                    }
                }
            }
            if (canWriteSystem) {
                snapshot.soundEffectsEnabled?.let {
                    if (runCatching { Settings.System.putInt(cr, Settings.System.SOUND_EFFECTS_ENABLED, it) }.getOrDefault(false)) {
                        restored += "Touch sound effects"
                    }
                }
            }
        }

        if (CloudBackupCategory.LANGUAGE_REGION in selectedCategories) {
            readOnly += "System language (${snapshot.primaryLocaleTag}) & Timezone (${snapshot.timeZoneId}) saved as reference; Android requires System Settings to change OS locale globally"
        }
        if (CloudBackupCategory.ACCESSIBILITY in selectedCategories) {
            readOnly += "Accessibility services (${snapshot.accessibilityServiceIds.size} saved) cannot be auto-enabled by third-party apps for security; enable manually in Android Accessibility"
        }

        return SettingsRestoreDetail(
            restored = restored,
            skippedPermissions = skippedPerms,
            unsupportedOrReadOnly = readOnly
        )
    }

    private fun readIntSetting(cr: android.content.ContentResolver, key: String): Int? =
        runCatching { Settings.System.getInt(cr, key) }.getOrNull()
}
