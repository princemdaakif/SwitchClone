package com.televault.aakif.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class PermissionCategory(val title: String, val subtitle: String) {
    MEDIA_FILES("Storage & Media", "Photos, videos, music, documents & archives"),
    BACKUP_DATA("Backup Data & Apps", "Contacts, SMS, call logs & APK restore"),
    SYSTEM_CONTROL("System Settings", "Display, brightness, sound & wallpaper restore"),
    BACKGROUND("Background Reliability", "Keep cloud syncs alive when screen is off")
}

enum class PermissionGroupId {
    STORAGE_MEDIA,
    ALL_FILES_ACCESS,
    BACKUP_COMM_DATA,
    WRITE_SYSTEM_SETTINGS,
    INSTALL_PACKAGES,
    NOTIFICATIONS,
    BATTERY_OPTIMIZATION
}

data class PermissionItemUi(
    val id: PermissionGroupId,
    val category: PermissionCategory,
    val title: String,
    val plainEnglishReason: String,
    val isGranted: Boolean,
    val isRequiredForCore: Boolean,
    val isSpecialSystemScreen: Boolean = false
)

object PermissionManager {

    fun runtimePermissionsForDevice(): List<String> {
        val list = mutableListOf<String>()
        list += runtimeMediaPermissionsForDevice()
        list += notificationPermissionsForDevice()
        list += Manifest.permission.READ_CONTACTS
        list += Manifest.permission.WRITE_CONTACTS
        list += Manifest.permission.READ_CALL_LOG
        list += Manifest.permission.WRITE_CALL_LOG
        return list.distinct()
    }

    fun runtimeMediaPermissionsForDevice(): List<String> {
        val list = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += Manifest.permission.READ_MEDIA_IMAGES
            list += Manifest.permission.READ_MEDIA_VIDEO
            list += Manifest.permission.READ_MEDIA_AUDIO
        } else {
            list += Manifest.permission.READ_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                list += Manifest.permission.WRITE_EXTERNAL_STORAGE
            }
        }
        return list
    }

    fun notificationPermissionsForDevice(): List<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyList()
        }
    }

    fun hasRuntimePermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun isMediaStorageGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            return true
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val fullMedia = hasRuntimePermission(context, Manifest.permission.READ_MEDIA_IMAGES) &&
                hasRuntimePermission(context, Manifest.permission.READ_MEDIA_VIDEO) &&
                hasRuntimePermission(context, Manifest.permission.READ_MEDIA_AUDIO)
            val userSelected = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                hasRuntimePermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            fullMedia || userSelected
        } else {
            hasRuntimePermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun isAllFilesAccessGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            isMediaStorageGranted(context)
        }
    }

    fun isBackupCommDataGranted(context: Context): Boolean {
        return hasRuntimePermission(context, Manifest.permission.READ_CONTACTS) &&
            hasRuntimePermission(context, Manifest.permission.WRITE_CONTACTS) &&
            hasRuntimePermission(context, Manifest.permission.READ_CALL_LOG) &&
            hasRuntimePermission(context, Manifest.permission.WRITE_CALL_LOG)
    }

    fun isInstallUnknownAppsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun isNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasRuntimePermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isWriteSettingsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }
    }

    fun evaluateAllPermissions(context: Context): List<PermissionItemUi> {
        val items = mutableListOf(
            PermissionItemUi(
                id = PermissionGroupId.STORAGE_MEDIA,
                category = PermissionCategory.MEDIA_FILES,
                title = "Photos, Videos & Audio",
                plainEnglishReason = "Back up and restore your gallery photos, videos, and audio files.",
                isGranted = isMediaStorageGranted(context),
                isRequiredForCore = true
            ),
            PermissionItemUi(
                id = PermissionGroupId.BACKUP_COMM_DATA,
                category = PermissionCategory.BACKUP_DATA,
                title = "Contacts & Call Logs",
                plainEnglishReason = "Back up and restore contacts (VCF + JSON) and call history. SMS backup uses Shizuku/ADB.",
                isGranted = isBackupCommDataGranted(context),
                isRequiredForCore = true
            ),
            PermissionItemUi(
                id = PermissionGroupId.WRITE_SYSTEM_SETTINGS,
                category = PermissionCategory.SYSTEM_CONTROL,
                title = "Modify System Settings",
                plainEnglishReason = "Restore screen brightness, timeout, auto-rotate, font scale & sound tones.",
                isGranted = isWriteSettingsGranted(context),
                isRequiredForCore = false,
                isSpecialSystemScreen = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
            ),
            PermissionItemUi(
                id = PermissionGroupId.INSTALL_PACKAGES,
                category = PermissionCategory.BACKUP_DATA,
                title = "Install Restored Apps (APK)",
                plainEnglishReason = "Restore backed-up APK & split APK apps when Shizuku/Root isn't active.",
                isGranted = isInstallUnknownAppsGranted(context),
                isRequiredForCore = false,
                isSpecialSystemScreen = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ),
            PermissionItemUi(
                id = PermissionGroupId.BATTERY_OPTIMIZATION,
                category = PermissionCategory.BACKGROUND,
                title = "Unrestricted Background Sync",
                plainEnglishReason = "Prevents Android from pausing Telegram cloud uploads while the screen is off.",
                isGranted = isBatteryOptimizationIgnored(context),
                isRequiredForCore = false,
                isSpecialSystemScreen = true
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            items.add(
                1,
                PermissionItemUi(
                    id = PermissionGroupId.ALL_FILES_ACCESS,
                    category = PermissionCategory.MEDIA_FILES,
                    title = "All Files & Documents",
                    plainEnglishReason = "Full backup access for PDFs, ZIPs, Downloads, custom folders & Android/data.",
                    isGranted = isAllFilesAccessGranted(context),
                    isRequiredForCore = false,
                    isSpecialSystemScreen = true
                )
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            items += PermissionItemUi(
                id = PermissionGroupId.NOTIFICATIONS,
                category = PermissionCategory.BACKGROUND,
                title = "Backup Progress Notifications",
                plainEnglishReason = "Displays live upload speed, part count & retry alerts during cloud sync.",
                isGranted = isNotificationsGranted(context),
                isRequiredForCore = false
            )
        }

        return items
    }

    fun buildAllFilesAccessIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            buildAppDetailsIntent(context)
        }
    }

    fun buildInstallUnknownAppsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            buildAppDetailsIntent(context)
        }
    }

    @SuppressLint("BatteryLife")
    fun buildBatteryOptimizationIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun buildAppDetailsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun buildWriteSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }
}
