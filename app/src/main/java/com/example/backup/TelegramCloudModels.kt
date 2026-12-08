package com.example.backup

import kotlinx.serialization.Serializable

enum class CloudBackupCategoryGroup(val title: String) {
    SYSTEM_DEVICE("System & Device"),
    COMMUNICATION("Communication"),
    MEDIA("Media"),
    FILES("Files & Folders"),
    APPLICATIONS("Applications")
}

enum class CloudBackupCategory(
    val id: String,
    val title: String,
    val group: CloudBackupCategoryGroup,
    val zipPrefix: String,
    val note: String
) {
    SYSTEM_SETTINGS("system_settings", "System Settings", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/settings", "Accessible system preferences & configuration"),
    DISPLAY_SETTINGS("display_settings", "Display Settings", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/display", "Brightness, timeout, auto-rotate & font scale"),
    SOUND_SETTINGS("sound_settings", "Sound Settings", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/sound", "Ringer mode, media/ring/alarm volumes & touch tones"),
    LANGUAGE_REGION("language_region", "Language & Region", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/locale", "System locales & timezone snapshot"),
    ACCESSIBILITY("accessibility", "Accessibility", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/accessibility", "Enabled accessibility services & font settings"),
    WALLPAPER("wallpaper", "Wallpaper", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/wallpaper", "Home/lock wallpaper where OS allows read"),
    WIFI_CONFIG("wifi_config", "Wi-Fi Configs", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/wifi", "Saved SSIDs (Root exports WifiConfigStore.xml)"),
    DEVICE_INFO("device_info", "Device Info & Manifest", CloudBackupCategoryGroup.SYSTEM_DEVICE, "system/device", "Hardware model, SDK, ABI & backup config"),

    CONTACTS("contacts", "Contacts", CloudBackupCategoryGroup.COMMUNICATION, "comm/contacts", "Phone numbers, names & emails"),
    SMS("sms", "SMS Messages", CloudBackupCategoryGroup.COMMUNICATION, "comm/sms", "Text messages (restore needs default SMS role)"),
    CALL_LOGS("call_logs", "Call Logs", CloudBackupCategoryGroup.COMMUNICATION, "comm/call_logs", "Incoming, outgoing & missed call history"),

    PHOTOS("photos", "Photos", CloudBackupCategoryGroup.MEDIA, "media/photos", "Camera & gallery images"),
    VIDEOS("videos", "Videos", CloudBackupCategoryGroup.MEDIA, "media/videos", "Recorded & saved videos"),
    MUSIC("music", "Music", CloudBackupCategoryGroup.MEDIA, "media/music", "Audio tracks & albums"),
    AUDIO_RECORDINGS("audio_recordings", "Audio Recordings", CloudBackupCategoryGroup.MEDIA, "media/recordings", "Voice memos & recorder clips"),
    DOWNLOADS("downloads", "Downloads", CloudBackupCategoryGroup.MEDIA, "media/downloads", "Files in Downloads directory"),

    DOCUMENTS("documents", "Documents", CloudBackupCategoryGroup.FILES, "files/documents", "Office docs & text files"),
    PDFS("pdfs", "PDFs", CloudBackupCategoryGroup.FILES, "files/pdfs", "PDF documents"),
    ARCHIVES("archives", "ZIP & RAR Archives", CloudBackupCategoryGroup.FILES, "files/archives", "Compressed .zip and .rar archives"),
    CUSTOM_FILES("custom_files", "Selected Files", CloudBackupCategoryGroup.FILES, "files/picked", "Individual files picked via file picker"),
    SAF_FOLDERS("saf_folders", "Custom SAF Folders", CloudBackupCategoryGroup.FILES, "files/saf", "User-authorized Storage Access Framework folders"),

    APPS_LIST("apps_list", "App List & Versions", CloudBackupCategoryGroup.APPLICATIONS, "apps/inventory", "Installed app names, package IDs & versions"),
    APPS_APK("apps_apk", "App APKs", CloudBackupCategoryGroup.APPLICATIONS, "apps/apks", "Extractable APKs (installed via official PackageInstaller)"),
    APPS_DATA("apps_data", "App Data (Permitted)", CloudBackupCategoryGroup.APPLICATIONS, "apps/data", "Shared Android/data & obb, plus Root /data/user/0")
}

enum class BackupScheduleMode(val label: String, val intervalHours: Long) {
    OFF("Manual Only", 0L),
    DAILY("Daily", 24L),
    EVERY_3_DAYS("Every 3 Days", 72L),
    WEEKLY("Weekly", 168L)
}

enum class TelegramChunkPreset(val label: String, val sizeBytes: Long, val note: String) {
    SAFE_16MB("16 MB (Bot API Safe)", 16L * 1024L * 1024L, "Works with Telegram hosted Bot API 20 MB download cap"),
    BOT_MAX_19MB("19 MB (Bot API Max)", 19L * 1024L * 1024L, "Maximum safe part size for hosted Bot API getFile"),
    LOCAL_128MB("128 MB (Local Server)", 128L * 1024L * 1024L, "Requires self-hosted Local Telegram Bot API server"),
    LOCAL_512MB("512 MB (Local Server)", 512L * 1024L * 1024L, "Requires self-hosted Local Telegram Bot API server")
}

enum class CloudTransferStage(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning & Deduplicating"),
    ARCHIVING("Building Backup Archive"),
    SPLITTING_ENCRYPTING("Splitting & Encrypting Parts"),
    UPLOADING_PARTS("Uploading Parts"),
    UPLOADING_MANIFEST("Uploading Encrypted Manifest"),
    FINDING_BACKUP("Finding Backup"),
    DOWNLOADING_PARTS("Downloading Parts"),
    VERIFYING_PARTS("Verifying Part Checksums"),
    MERGING_FILES("Merging Parts"),
    VERIFYING_COMPLETE_FILE("Verifying Complete File"),
    EXTRACTING_ARCHIVE("Extracting Archive"),
    RESTORING_DATA("Restoring Data"),
    COMPLETED("Completed"),
    PAUSED("Paused"),
    FAILED("Failed")
}

@Serializable
data class CloudPartDescriptor(
    val partIndex: Int,
    val totalParts: Int,
    val fileId: String = "FILE_001",
    val originalFileName: String = "",
    val fileName: String,
    val telegramFileId: String,
    val telegramMessageId: Long = 0L,
    val plainSizeBytes: Long = 0L,
    val encryptedSizeBytes: Long,
    val encryptedSha256: String,
    val status: String = "UPLOADED"
)

@Serializable
data class CloudManifestEntry(
    val zipEntryPath: String,
    val displayName: String,
    val categoryId: String,
    val sourceUriOrPath: String,
    val sizeBytes: Long,
    val sha256: String,
    val isDuplicateSkipped: Boolean = false
)

@Serializable
data class CloudBackupManifest(
    val backupId: String,
    val originalFileName: String = "",
    val isRawSingleFile: Boolean = false,
    val createdAtMillis: Long,
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val backupMode: String, // FULL_BACKUP, SELECTIVE, INCREMENTAL, LARGE_FILE
    val categoriesIncluded: List<String>,
    val itemCount: Int,
    val skippedUnchangedCount: Int,
    val deduplicatedCount: Int,
    val savedDuplicateBytes: Long,
    val plainArchiveSizeBytes: Long,
    val plainArchiveSha256: String,
    val totalEncryptedBytes: Long,
    val chunkSizeBytes: Long = BackupCryptoEngine.DEFAULT_MAX_PART_BYTES,
    val parts: List<CloudPartDescriptor>,
    val manifestTelegramFileId: String = "",
    val manifestTelegramMessageId: Long = 0L,
    val entries: List<CloudManifestEntry> = emptyList(),
    val warnings: List<String> = emptyList()
)

data class CloudBackupProgressState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val backupId: String = "",
    val originalFileName: String = "",
    val stage: CloudTransferStage = CloudTransferStage.IDLE,
    val operationLabel: String = "",
    val phaseLabel: String = "",
    val processedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val currentPart: Int = 0,
    val totalParts: Int = 0,
    val completedParts: Int = 0,
    val mergeProgress: Float = 0f,
    val extractProgress: Float = 0f,
    val checksumStatus: String = "",
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = 0L,
    val progressFraction: Float = 0f,
    val errorMessage: String? = null
) {
    val remainingParts: Int get() = (totalParts - completedParts).coerceAtLeast(0)
    val remainingBytes: Long get() = (totalBytes - processedBytes).coerceAtLeast(0L)
}

data class RestoreReportSummary(
    val backupId: String,
    val originalFileName: String = "",
    val mergedFileVerified: Boolean = true,
    val totalRequested: Int,
    val restoredItems: List<String>,
    val partialItems: List<String>,
    val skippedPermissions: List<String>,
    val failedItems: List<String>,
    val pendingApkPaths: List<String>
)
