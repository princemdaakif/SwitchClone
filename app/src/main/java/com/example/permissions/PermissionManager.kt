package com.example.permissions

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
    MEDIA_FILES("Storage & Media", "Photos, videos, music & documents"),
    CONNECTIVITY("Pairing & Discovery", "Wi-Fi Direct, radar & QR camera"),
    CLONE_DATA("Phone Clone & Apps", "Contacts, SMS, call logs & APK install"),
    BACKGROUND("Screen-Off Reliability", "Keep transfers alive when locked")
}

enum class PermissionGroupId {
    STORAGE_MEDIA,
    ALL_FILES_ACCESS,
    NEARBY_WIFI_LOCATION,
    CAMERA,
    PHONE_CLONE_DATA,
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += Manifest.permission.READ_MEDIA_IMAGES
            list += Manifest.permission.READ_MEDIA_VIDEO
            list += Manifest.permission.READ_MEDIA_AUDIO
            list += Manifest.permission.NEARBY_WIFI_DEVICES
            list += Manifest.permission.POST_NOTIFICATIONS
        } else {
            list += Manifest.permission.READ_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                list += Manifest.permission.WRITE_EXTERNAL_STORAGE
            }
        }
        list += Manifest.permission.ACCESS_FINE_LOCATION
        list += Manifest.permission.ACCESS_COARSE_LOCATION
        list += Manifest.permission.CAMERA
        list += Manifest.permission.READ_CONTACTS
        list += Manifest.permission.WRITE_CONTACTS
        list += Manifest.permission.READ_CALL_LOG
        list += Manifest.permission.WRITE_CALL_LOG
        list += Manifest.permission.READ_SMS
        return list.distinct()
    }

    fun hasRuntimePermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun isMediaStorageGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasRuntimePermission(context, Manifest.permission.READ_MEDIA_IMAGES) &&
                hasRuntimePermission(context, Manifest.permission.READ_MEDIA_VIDEO) &&
                hasRuntimePermission(context, Manifest.permission.READ_MEDIA_AUDIO)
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

    fun isNearbyWifiLocationGranted(context: Context): Boolean {
        val locationOk = hasRuntimePermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasRuntimePermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasRuntimePermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) && locationOk
        } else {
            locationOk
        }
    }

    fun isCameraGranted(context: Context): Boolean =
        hasRuntimePermission(context, Manifest.permission.CAMERA)

    fun isPhoneCloneDataGranted(context: Context): Boolean {
        return hasRuntimePermission(context, Manifest.permission.READ_CONTACTS) &&
            hasRuntimePermission(context, Manifest.permission.WRITE_CONTACTS) &&
            hasRuntimePermission(context, Manifest.permission.READ_CALL_LOG) &&
            hasRuntimePermission(context, Manifest.permission.WRITE_CALL_LOG) &&
            hasRuntimePermission(context, Manifest.permission.READ_SMS)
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

    fun evaluateAllPermissions(context: Context): List<PermissionItemUi> {
        val items = mutableListOf(
            PermissionItemUi(
                id = PermissionGroupId.STORAGE_MEDIA,
                category = PermissionCategory.MEDIA_FILES,
                title = "Photos, Videos & Music",
                plainEnglishReason = "Read and transfer your pictures, videos, and audio files.",
                isGranted = isMediaStorageGranted(context),
                isRequiredForCore = true
            ),
            PermissionItemUi(
                id = PermissionGroupId.NEARBY_WIFI_LOCATION,
                category = PermissionCategory.CONNECTIVITY,
                title = "Nearby Wi-Fi & Discovery",
                plainEnglishReason = "Required by Android to discover nearby phones via Wi-Fi Direct.",
                isGranted = isNearbyWifiLocationGranted(context),
                isRequiredForCore = true
            ),
            PermissionItemUi(
                id = PermissionGroupId.CAMERA,
                category = PermissionCategory.CONNECTIVITY,
                title = "Camera (QR Pairing)",
                plainEnglishReason = "Scan the pairing QR code on the receiving device.",
                isGranted = isCameraGranted(context),
                isRequiredForCore = true
            ),
            PermissionItemUi(
                id = PermissionGroupId.PHONE_CLONE_DATA,
                category = PermissionCategory.CLONE_DATA,
                title = "Contacts, Call Logs & SMS",
                plainEnglishReason = "Export and restore contacts, messages, and call history during Clone.",
                isGranted = isPhoneCloneDataGranted(context),
                isRequiredForCore = false
            ),
            PermissionItemUi(
                id = PermissionGroupId.INSTALL_PACKAGES,
                category = PermissionCategory.CLONE_DATA,
                title = "Install Transferred Apps (APK)",
                plainEnglishReason = "Allow installing .apk apps copied from your old phone.",
                isGranted = isInstallUnknownAppsGranted(context),
                isRequiredForCore = false,
                isSpecialSystemScreen = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ),
            PermissionItemUi(
                id = PermissionGroupId.BATTERY_OPTIMIZATION,
                category = PermissionCategory.BACKGROUND,
                title = "Unrestricted Background Mode",
                plainEnglishReason = "Prevents Android from pausing Wi-Fi Direct transfers when screen is off or locked.",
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
                    plainEnglishReason = "Optional access for PDFs, ZIPs, Downloads, and shared Android/data.",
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
                title = "Lock-Screen Progress Alerts",
                plainEnglishReason = "Shows live transfer speed and controls while the phone is locked.",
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

    fun isWriteSettingsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }
    }

    fun buildWriteSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }
}
