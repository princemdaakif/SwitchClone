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
