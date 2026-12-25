package com.televault.aakif.backup

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

enum class DiagLevel {
    INFO,
    WARN,
    ERROR
}

data class DiagnosticLogEntry(
    val timestampUtc: String,
    val level: DiagLevel,
    val module: String,
    val errorCode: String,
    val message: String
) {
    fun formatLine(): String = "$timestampUtc | ${level.name} | $module | $errorCode | $message"
}

/**
 * Thread-safe bounded rolling diagnostic log ring-buffer.
 * Strictly strips phone numbers, bearer/session tokens, passwords, and file names/paths
 * so sensitive user data never enters exported logs.
 */
object DiagnosticLogBuffer {
    private const val MAX_ENTRIES = 300
    private val lock = ReentrantLock()
    private val entries = ArrayDeque<DiagnosticLogEntry>(MAX_ENTRIES)

    private val bearerRegex = Regex("(?i)(bearer\\s+)[a-z0-9._~+/=-]+")
    private val secretKeyValRegex = Regex("(?i)(token|session|password|passphrase|otp|secret|api_?hash|authorization)\\s*[:=]\\s*[^\\s,;\"'}]+")
    private val phoneRegex = Regex("(?<!\\w)\\+?\\d[\\d\\s().-]{6,}\\d(?!\\w)")
    private val unixPathRegex = Regex("(?:/[A-Za-z0-9._-]+){2,}")
    private val windowsPathRegex = Regex("[A-Za-z]:\\\\[^\\s,;\"']+")
    private val fileNameRegex = Regex("\\b[A-Za-z0-9_-]{1,64}\\.(?:jpg|jpeg|png|webp|heic|gif|mp4|mkv|mov|avi|mp3|m4a|wav|pdf|doc|docx|zip|rar|7z|apk|apks|scbak|tvidx|db|crypt\\d*)\\b", RegexOption.IGNORE_CASE)

    fun sanitize(raw: String): String {
        if (raw.isBlank()) return ""
        var out = raw.trim().replace('\n', ' ').replace('\r', ' ')
        out = bearerRegex.replace(out, "$1[REDACTED]")
        out = secretKeyValRegex.replace(out) { m -> "${m.groupValues[1]}=[REDACTED]" }
        out = unixPathRegex.replace(out, "[PATH]")
        out = windowsPathRegex.replace(out, "[PATH]")
        out = fileNameRegex.replace(out, "[FILE]")
        out = phoneRegex.replace(out, "[PHONE]")
        return out.take(240)
    }

    fun log(
        level: DiagLevel,
        module: String,
        errorCode: String,
        safeMessage: String
    ) {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val entry = DiagnosticLogEntry(
            timestampUtc = fmt.format(Date()),
            level = level,
            module = module.uppercase(Locale.US).take(24),
            errorCode = errorCode.uppercase(Locale.US).take(32),
            message = sanitize(safeMessage)
        )
        lock.withLock {
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast(entry)
        }
    }

    fun info(module: String, code: String, message: String) = log(DiagLevel.INFO, module, code, message)
    fun warn(module: String, code: String, message: String) = log(DiagLevel.WARN, module, code, message)
    fun error(module: String, code: String, message: String) = log(DiagLevel.ERROR, module, code, message)

    fun recordInfo(module: String, code: String, message: String) = info(module, code, message)
    fun recordWarn(module: String, code: String, message: String) = warn(module, code, message)
    fun recordError(module: String, code: String, message: String) = error(module, code, message)

    fun snapshot(): List<DiagnosticLogEntry> = lock.withLock { entries.toList() }

    fun exportText(): String = lock.withLock {
        if (entries.isEmpty()) {
            "No diagnostic events recorded yet."
        } else {
            entries.joinToString("\n") { it.formatLine() }
        }
    }

    fun clear() {
        lock.withLock { entries.clear() }
    }
}
