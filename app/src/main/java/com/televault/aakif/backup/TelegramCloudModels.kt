package com.televault.aakif.backup

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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

/**
 * 10 Official TeleVault Saved Messages Virtual Library Categories.
 * Note: Telegram Saved Messages is a single chat, not a native folder filesystem.
 * TeleVault organizes Saved Messages using searchable message captions, category tags, and manifests.
 */
enum class SavedMessagesLibraryCategory(
    val id: String,
    val displayTitle: String,
    val shortTitle: String,
    val hashTag: String,
    val description: String
) {
    TELEVAULT_BACKUPS("TELEVAULT_BACKUPS", "📦 TeleVault Backups", "All Backups", "#TeleVault_Backups", "Main backup identification & manifests"),
    FULL_DEVICE_BACKUP("FULL_DEVICE_BACKUP", "📱 Full Device Backup", "Full Device", "#Full_Device_Backup", "Complete supported device backup archives"),
    PHOTOS("PHOTOS", "🖼 Photos", "Photos", "#Photos", "Photo backup files"),
    VIDEOS("VIDEOS", "🎬 Videos", "Videos", "#Videos", "Video backup files"),
    MUSIC_AUDIO("MUSIC_AUDIO", "🎵 Music & Audio", "Music & Audio", "#Music_Audio", "Music and recordings"),
    DOCUMENTS("DOCUMENTS", "📁 Documents", "Documents", "#Documents", "PDFs, documents and other files"),
    CONTACTS("CONTACTS", "👥 Contacts", "Contacts", "#Contacts", "Contact backup archives"),
    SMS_CALL_LOGS("SMS_CALL_LOGS", "💬 SMS & Call Logs", "SMS & Calls", "#SMS_Call_Logs", "Supported communication backups"),
    APK_APPLICATIONS("APK_APPLICATIONS", "📲 APK Applications", "APK Apps", "#APK_Applications", "APK files and application information"),
    SYSTEM_SETTINGS("SYSTEM_SETTINGS", "⚙️ System Settings", "System Settings", "#System_Settings", "Supported settings backups");

    companion object {
        fun fromId(id: String?): SavedMessagesLibraryCategory {
            if (id.isNullOrBlank()) return FULL_DEVICE_BACKUP
            return entries.firstOrNull {
                it.id.equals(id, ignoreCase = true) || it.displayTitle.equals(id, ignoreCase = true)
            } ?: FULL_DEVICE_BACKUP
        }

        fun resolveForBackup(
            selectedCategories: Set<CloudBackupCategory>,
            rawFileName: String? = null
        ): SavedMessagesLibraryCategory {
            if (!rawFileName.isNullOrBlank()) {
                val ext = rawFileName.substringAfterLast('.', "").lowercase()
                return when (ext) {
                    "jpg", "jpeg", "png", "webp", "heic", "gif", "bmp" -> PHOTOS
                    "mp4", "mkv", "mov", "avi", "webm", "3gp" -> VIDEOS
                    "mp3", "m4a", "wav", "flac", "ogg", "aac", "opus" -> MUSIC_AUDIO
                    "apk", "apks", "xapk" -> APK_APPLICATIONS
                    "vcf" -> CONTACTS
                    else -> DOCUMENTS
                }
            }
            if (selectedCategories.isEmpty()) return FULL_DEVICE_BACKUP

            val onlyPhotos = selectedCategories == setOf(CloudBackupCategory.PHOTOS)
            if (onlyPhotos) return PHOTOS

            val onlyVideos = selectedCategories == setOf(CloudBackupCategory.VIDEOS)
            if (onlyVideos) return VIDEOS

            val musicSet = setOf(CloudBackupCategory.MUSIC, CloudBackupCategory.AUDIO_RECORDINGS)
            if (selectedCategories.all { it in musicSet }) return MUSIC_AUDIO

            val docSet = setOf(
                CloudBackupCategory.DOCUMENTS,
                CloudBackupCategory.PDFS,
                CloudBackupCategory.ARCHIVES,
                CloudBackupCategory.DOWNLOADS,
                CloudBackupCategory.CUSTOM_FILES,
                CloudBackupCategory.SAF_FOLDERS
            )
            if (selectedCategories.all { it in docSet }) return DOCUMENTS

            if (selectedCategories == setOf(CloudBackupCategory.CONTACTS)) return CONTACTS

            val smsCallSet = setOf(CloudBackupCategory.SMS, CloudBackupCategory.CALL_LOGS)
            if (selectedCategories.all { it in smsCallSet }) return SMS_CALL_LOGS

            if (selectedCategories.all { it.group == CloudBackupCategoryGroup.APPLICATIONS }) return APK_APPLICATIONS

            if (selectedCategories.all { it.group == CloudBackupCategoryGroup.SYSTEM_DEVICE }) return SYSTEM_SETTINGS

            return FULL_DEVICE_BACKUP
        }

        fun resolveIncludedLibraryCategories(
            selectedCategories: Set<CloudBackupCategory>,
            primaryCategory: SavedMessagesLibraryCategory
        ): List<String> {
            val result = linkedSetOf(TELEVAULT_BACKUPS.id, primaryCategory.id)
            if (CloudBackupCategory.PHOTOS in selectedCategories) result += PHOTOS.id
            if (CloudBackupCategory.VIDEOS in selectedCategories) result += VIDEOS.id
            if (CloudBackupCategory.MUSIC in selectedCategories || CloudBackupCategory.AUDIO_RECORDINGS in selectedCategories) result += MUSIC_AUDIO.id
            if (selectedCategories.any { it.group == CloudBackupCategoryGroup.FILES } || CloudBackupCategory.DOWNLOADS in selectedCategories) result += DOCUMENTS.id
            if (CloudBackupCategory.CONTACTS in selectedCategories) result += CONTACTS.id
            if (CloudBackupCategory.SMS in selectedCategories || CloudBackupCategory.CALL_LOGS in selectedCategories) result += SMS_CALL_LOGS.id
            if (selectedCategories.any { it.group == CloudBackupCategoryGroup.APPLICATIONS }) result += APK_APPLICATIONS.id
            if (selectedCategories.any { it.group == CloudBackupCategoryGroup.SYSTEM_DEVICE }) result += SYSTEM_SETTINGS.id
            return result.toList()
        }
    }
}

/**
 * Formats and parses standardized searchable captions for Telegram Saved Messages.
 */
object SavedMessagesCaptionFormatter {

    fun formatUtcDate(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    fun formatPartCaption(
        backupId: String,
        libraryCategory: SavedMessagesLibraryCategory,
        originalFileName: String,
        partNumber: Int,
        totalParts: Int,
        fileSizeBytes: Long,
        backupDateUtc: String,
        sha256Checksum: String,
        deviceId: String,
        backupMode: String
    ): String {
        val width = maxOf(3, totalParts.toString().length)
        val partStr = partNumber.toString().padStart(width, '0')
        val totalStr = totalParts.toString().padStart(width, '0')
        return buildString {
            appendLine("${SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.displayTitle} | ${libraryCategory.displayTitle}")
            appendLine("#TeleVault ${SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.hashTag} ${libraryCategory.hashTag} #$backupId")
            appendLine("BACKUP_ID: $backupId")
            appendLine("CATEGORY: ${libraryCategory.displayTitle} (${libraryCategory.id})")
            appendLine("ORIGINAL_FILENAME: $originalFileName")
            appendLine("FILE_NAME: $originalFileName")
            appendLine("FILE_ID: FILE_$partStr")
            appendLine("PART_NUMBER: $partStr")
            appendLine("TOTAL_PARTS: $totalStr")
            appendLine("PART: $partStr/$totalStr")
            appendLine("FILE_SIZE: $fileSizeBytes")
            appendLine("SIZE: $fileSizeBytes")
            appendLine("BACKUP_DATE: $backupDateUtc")
            appendLine("SHA256_CHECKSUM: $sha256Checksum")
            appendLine("CHECKSUM: $sha256Checksum")
            appendLine("DEVICE_ID: $deviceId")
            appendLine("TYPE: $backupMode")
            append("STATUS: UPLOADED")
        }
    }

    fun formatManifestCaption(
        backupId: String,
        libraryCategory: SavedMessagesLibraryCategory,
        originalFileName: String,
        totalParts: Int,
        totalSizeBytes: Long,
        backupDateUtc: String,
        sha256Checksum: String,
        deviceId: String,
        backupMode: String
    ): String {
        val width = maxOf(3, totalParts.toString().length)
        val totalStr = totalParts.toString().padStart(width, '0')
        return buildString {
            appendLine("${SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.displayTitle} | ${libraryCategory.displayTitle}")
            appendLine("#TeleVault ${SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.hashTag} ${libraryCategory.hashTag} #$backupId #MANIFEST")
            appendLine("BACKUP_ID: $backupId")
            appendLine("CATEGORY: ${libraryCategory.displayTitle} (${libraryCategory.id})")
            appendLine("ORIGINAL_FILENAME: $originalFileName")
            appendLine("FILE_NAME: $originalFileName")
            appendLine("FILE_ID: MANIFEST")
            appendLine("PART_NUMBER: 000")
            appendLine("TOTAL_PARTS: $totalStr")
            appendLine("PART: MANIFEST/$totalStr")
            appendLine("FILE_SIZE: $totalSizeBytes")
            appendLine("BACKUP_DATE: $backupDateUtc")
            appendLine("SHA256_CHECKSUM: $sha256Checksum")
            appendLine("CHECKSUM: $sha256Checksum")
            appendLine("DEVICE_ID: $deviceId")
            appendLine("TYPE: $backupMode")
            append("STATUS: VERIFIED")
        }
    }

    fun formatMasterIndexCaption(
        deviceId: String,
        totalEntries: Int,
        fileSizeBytes: Long,
        backupDateUtc: String = formatUtcDate(System.currentTimeMillis())
    ): String = buildString {
        appendLine("${SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.displayTitle} | 📌 Pinned Master Index")
        appendLine("#TeleVault #TeleVault_Master_Index #TV_MASTER_INDEX")
        appendLine("BACKUP_ID: $MASTER_INDEX_BACKUP_ID")
        appendLine("CATEGORY: TELEVAULT_MASTER_INDEX")
        appendLine("ORIGINAL_FILENAME: televault_master_index.tvidx")
        appendLine("FILE_NAME: televault_master_index.tvidx")
        appendLine("FILE_ID: MASTER_INDEX")
        appendLine("ENTRY_COUNT: $totalEntries")
        appendLine("FILE_SIZE: $fileSizeBytes")
        appendLine("BACKUP_DATE: $backupDateUtc")
        appendLine("DEVICE_ID: $deviceId")
        append("STATUS: PINNED_INDEX")
    }

    const val MASTER_INDEX_BACKUP_ID = "TV_MASTER_INDEX"

    fun parseCaptionMetadata(caption: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        caption.lineSequence().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().uppercase(Locale.US)
                val value = line.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    map[key] = value
                }
            }
        }
        return map
    }
}

@Serializable
data class DetectedMasterIndexInfo(
    val messageId: Long,
    val fileId: String,
    val fileName: String,
    val fileSize: Long,
    val timestampMillis: Long,
    val entryCount: Int = 0,
    val deviceId: String = ""
)

enum class TelegramMtprotoAuthStage {
    PHONE_ENTRY,
    SENDING_CODE,
    OTP_ENTRY,
    VERIFYING_OTP,
    PASSWORD_2FA_ENTRY,
    VERIFYING_2FA,
    AUTHENTICATED
}

data class TelegramMtprotoAuthUiState(
    val stage: TelegramMtprotoAuthStage = TelegramMtprotoAuthStage.PHONE_ENTRY,
    val backendUrl: String = "",
    val authAttemptId: String = "",
    val phoneMasked: String = "",
    val codeDeliveryType: String = "",
    val passwordHint: String = "",
    val serverHasApiCredentials: Boolean = true,
    val progressMessage: String = "",
    val errorMessage: String? = null
)

enum class BackupScheduleMode(val label: String, val intervalHours: Long) {
    OFF("Manual Only", 0L),
    EVERY_12_HOURS("Every 12 Hours", 12L),
    DAILY("Daily", 24L),
    EVERY_3_DAYS("Every 3 Days", 72L),
    WEEKLY("Weekly", 168L)
}

enum class TelegramChunkPreset(val label: String, val sizeBytes: Long, val note: String) {
    MTPROTO_MAX_1900MB("1.9 GB (Telegram Max)", 1900L * 1024L * 1024L, "Maximum Telegram file size per part — splits only files larger than 1.9 GB"),
    LOCAL_512MB("512 MB (Large Chunk)", 512L * 1024L * 1024L, "Large MTProto chunks for multi-gigabyte 4K videos & full backups"),
    LOCAL_128MB("128 MB (High-Speed Wi-Fi)", 128L * 1024L * 1024L, "Fast large-archive streaming to Telegram Saved Messages"),
    BOT_MAX_19MB("32 MB (Balanced)", 32L * 1024L * 1024L, "Balanced multipart chunk size for everyday Saved Messages backups"),
    SAFE_16MB("16 MB (Mobile Safe)", 16L * 1024L * 1024L, "Smaller parts for frequent resume over unstable mobile data")
}

enum class CloudTransferStage(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning & Deduplicating"),
    ARCHIVING("Building Backup Archive"),
    SPLITTING_ENCRYPTING("Splitting & Encrypting Parts"),
    UPLOADING_PARTS("Uploading to Saved Messages"),
    UPLOADING_MANIFEST("Uploading Encrypted Manifest"),
    FINDING_BACKUP("Searching Saved Messages by BACKUP_ID"),
    DOWNLOADING_PARTS("Downloading Parts from Saved Messages"),
    VERIFYING_PARTS("Verifying Part Checksums"),
    MERGING_FILES("Auto-Merging Parts"),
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
    val categoryId: String = SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP.id,
    val backupDateUtc: String = "",
    val deviceId: String = "",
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
    val libraryCategoryId: String = SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP.id,
    val libraryCategories: List<String> = listOf(
        SavedMessagesLibraryCategory.TELEVAULT_BACKUPS.id,
        SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP.id
    ),
    val deviceId: String = "",
    val backupDateUtc: String = "",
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
    val libraryCategoryLabel: String = "",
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
    val libraryCategoryTitle: String = "",
    val mergedFileVerified: Boolean = true,
    val totalRequested: Int,
    val restoredItems: List<String>,
    val partialItems: List<String>,
    val skippedPermissions: List<String>,
    val failedItems: List<String>,
    val pendingApkPaths: List<String>
)
