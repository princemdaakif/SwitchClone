package com.televault.aakif.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Multi-token smart search matcher across file names, human-readable dates
 * (e.g. "2026", "dec", "december", "25 dec", "2026-12"), and friendly file types
 * (e.g. "video", "photo", "pdf", "doc", "apk", "audio", "zip", "whatsapp", "screenshot").
 */
object SearchQueryMatcher {

    private val shortDateFmt = ThreadLocal.withInitial { SimpleDateFormat("dd MMM yyyy MMMM yyyy-MM-dd", Locale.US) }

    fun matches(
        query: String,
        fileName: String,
        mimeType: String = "",
        timestampMillis: Long = 0L,
        extraText: String = ""
    ): Boolean {
        val clean = query.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return true
        val tokens = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true

        val nameLower = fileName.lowercase(Locale.US)
        val mimeLower = mimeType.lowercase(Locale.US)
        val ext = nameLower.substringAfterLast('.', "")
        val dateText = if (timestampMillis > 0L) {
            runCatching { shortDateFmt.get()?.format(Date(timestampMillis))?.lowercase(Locale.US).orEmpty() }
                .getOrDefault("")
        } else ""
        val typeAliases = buildTypeAliases(nameLower, mimeLower, ext, extraText.lowercase(Locale.US))
        val haystack = "$nameLower $mimeLower $dateText $typeAliases ${extraText.lowercase(Locale.US)}"

        return tokens.all { token -> haystack.contains(token) }
    }

    private fun buildTypeAliases(
        nameLower: String,
        mimeLower: String,
        ext: String,
        extraLower: String
    ): String = buildString {
        if (mimeLower.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")) {
            append(" photo image pic picture ")
        }
        if (mimeLower.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "avi", "webm", "3gp")) {
            append(" video movie clip vid ")
        }
        if (mimeLower.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus")) {
            append(" audio music song voice sound ")
        }
        if (ext == "pdf" || mimeLower == "application/pdf") {
            append(" pdf doc document ")
        }
        if (ext in setOf("doc", "docx", "txt", "md", "rtf", "xls", "xlsx", "ppt", "pptx", "csv")) {
            append(" doc document file office text ")
        }
        if (ext == "apk" || mimeLower.contains("android.package")) {
            append(" apk app installer backup ")
        }
        if (ext in setOf("zip", "rar", "7z", "tar", "gz", "scbak")) {
            append(" zip archive compressed backup ")
        }
        if (nameLower.contains("screenshot") || nameLower.contains("screen_recording") || extraLower.contains("screenshot")) {
            append(" screenshot screen ")
        }
        if (nameLower.contains("-wa") || nameLower.contains("whatsapp") || extraLower.contains("whatsapp")) {
            append(" whatsapp wa ")
        }
    }
}
