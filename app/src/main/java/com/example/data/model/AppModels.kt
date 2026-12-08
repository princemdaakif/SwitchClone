package com.example.data.model

import kotlinx.serialization.Serializable

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light Mode"),
    DARK("Dark Mode"),
    AMOLED("AMOLED Black")
}

enum class ThemeAccentPreset(val label: String, val colorArgb: Long) {
    AZURE("Swift Blue", 0xFF0B84FE),
    INDIGO("Indigo Royal", 0xFF4F46E5),
    EMERALD("Mint Emerald", 0xFF10B981),
    CORAL("Coral Sunset", 0xFFF97316),
    VIOLET("Electric Violet", 0xFF8B5CF6),
    ROSE("Crimson Rose", 0xFFE11D48),
    CUSTOM("Custom Color", 0xFF0B84FE)
}

enum class AppLanguage(val label: String, val code: String) {
    SYSTEM("System Default", "sys"),
    ENGLISH("English", "en"),
    HINDI("हिन्दी (Hindi)", "hi")
}

enum class CloneRole {
    OLD_PHONE_SENDER,
    NEW_PHONE_RECEIVER
}

enum class CloneCategoryType(
    val displayName: String,
    val description: String,
    val isRestrictedWriteOnModernAndroid: Boolean = false
) {
    CONTACTS("Contacts", "Names, phone numbers & emails"),
    SMS("SMS Messages", "Text conversations & backups", isRestrictedWriteOnModernAndroid = true),
    CALL_LOGS("Call Logs", "Recent incoming, outgoing & missed calls"),
    PHOTOS("Photos", "Camera roll, screenshots & albums"),
    VIDEOS("Videos", "Recorded clips & downloaded movies"),
    MUSIC("Music & Audio", "Songs, voice notes & recordings"),
    DOCUMENTS("Documents", "PDFs, Word docs, archives & downloads"),
    APPS("Installed Apps", "Extract and send installable .apk files"),
    APP_DATA("App Data (Shared)", "Accessible Android/data & media folders")
}

enum class CategoryTransferState {
    PENDING,
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    SKIPPED
}

data class CloneCategorySummary(
    val type: CloneCategoryType,
    val itemCount: Int = 0,
    val totalBytes: Long = 0L,
    val isSelected: Boolean = true,
    val transferState: CategoryTransferState = CategoryTransferState.PENDING,
    val completedItems: Int = 0,
    val isLoading: Boolean = false
)

enum class FileCategoryTab(val title: String) {
    APPS("Apps"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    FILES("Files")
}

data class DeviceFileItem(
    val id: String,
    val name: String,
    val pathOrUri: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: FileCategoryTab,
    val dateModified: Long = 0L,
    val packageName: String? = null,
    val versionName: String? = null,
    val isDirectory: Boolean = false,
    val subtitle: String = ""
)

enum class TransferDirection {
    SEND,
    RECEIVE
}

enum class TransferStatus {
    QUEUED,
    TRANSFERRING,
    VERIFYING_SHA256,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class TransferQueueItem(
    val id: String,
    val fileName: String,
    val categoryLabel: String,
    val totalBytes: Long,
    val bytesTransferred: Long = 0L,
    val status: TransferStatus = TransferStatus.QUEUED,
    val sha256Checksum: String = "",
    val checksumVerified: Boolean = false,
    val savedPath: String = "",
    val isApk: Boolean = false,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class PeerDevice(
    val id: String,
    val name: String,
    val address: String,
    val port: Int = 8988,
    val signalStrength: Int = 90,
    val distanceHint: String = "Nearby",
    val isWifiDirect: Boolean = true,
    val hotspotSsid: String? = null,
    val hotspotPassphrase: String? = null
)

@Serializable
data class PairingPayload(
    val app: String = "SwitchClone",
    val deviceName: String,
    val hostIp: String,
    val port: Int = 8988,
    val ssid: String? = null,
    val passphrase: String? = null,
    val sessionPin: String = "",
    val mode: String = "P2P"
)

data class TransferSessionStats(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val isReconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val totalBytes: Long = 0L,
    val transferredBytes: Long = 0L,
    val etaSeconds: Long = 0L,
    val connectedPeerName: String = "",
    val connectionModeLabel: String = "Wi-Fi Direct",
    val statusMessage: String = "Ready"
) {
    val overallProgress: Float
        get() = if (totalBytes > 0L) (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}
