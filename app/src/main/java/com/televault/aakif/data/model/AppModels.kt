package com.televault.aakif.data.model

enum class ThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light Mode"),
    DARK("Dark Mode"),
    AMOLED("AMOLED Black")
}

enum class ThemeAccentPreset(val label: String, val colorArgb: Long) {
    AZURE("Drive Blue", 0xFF0B84FE),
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

enum class DriveSortOrder(val label: String) {
    DATE_DESC("Newest first"),
    DATE_ASC("Oldest first"),
    SIZE_DESC("Largest first"),
    NAME_ASC("Name A–Z")
}

enum class DriveViewMode {
    LIST,
    GRID
}

enum class FileManagerSource(val label: String) {
    CLOUD("Cloud"),
    DEVICE("Phone")
}

enum class FileCategoryFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCUMENTS("Documents"),
    APKS("APKs"),
    ARCHIVES("Archives"),
    BACKUPS("Backups")
}

enum class FileSortField(val label: String) {
    DATE("Date Modified"),
    NAME("Name"),
    SIZE("Size"),
    TYPE("Type")
}

enum class PhotoAlbumFilter(val label: String) {
    ALL("All"),
    CAMERA("Camera"),
    VIDEOS("Videos"),
    SCREENSHOTS("Screenshots"),
    WHATSAPP("WhatsApp"),
    FAVORITES("Favorites"),
    CLOUD_ONLY("Cloud-Only")
}

enum class PhotoBackupSchedule(val label: String, val intervalHours: Long) {
    OFF("Off", 0L),
    DAILY("Daily", 24L),
    EVERY_6_HOURS("Every 6 Hours", 6L),
    INSTANT_WIFI("Instant on Wi-Fi", 1L)
}

enum class CacheLimitPreset(val label: String, val maxBytes: Long) {
    MB_250("250 MB", 250L * 1024L * 1024L),
    MB_500("500 MB", 500L * 1024L * 1024L),
    GB_1("1 GB", 1024L * 1024L * 1024L)
}

enum class WhatsAppBackupSchedule(val label: String, val intervalHours: Long) {
    DAILY("Daily", 24L),
    WEEKLY("Weekly", 24L * 7L),
    MANUAL_ONLY("Manual Only", 0L)
}

enum class NetworkPerformanceMode(val label: String, val subtitle: String) {
    AUTO("Auto (Smart Speed)", "4–32 MB chunks & adaptive streams"),
    LOW_SPEED_FRIENDLY("Low-Speed Friendly", "2–4 MB tiny chunks & 1 steady stream")
}

object MediaSyncState {
    const val LOCAL_ONLY = "LOCAL_ONLY"
    const val UPLOADING = "UPLOADING"
    const val BACKED_UP = "BACKED_UP"
    const val CLOUD_ONLY = "CLOUD_ONLY"
}
