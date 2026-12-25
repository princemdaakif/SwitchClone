package com.televault.aakif.backup

import com.github.junrar.Archive
import com.github.junrar.rarfile.FileHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

data class ArchiveEntryItem(
    val path: String,
    val displayName: String,
    val isDirectory: Boolean,
    val uncompressedSizeBytes: Long,
    val compressedSizeBytes: Long
)

/**
 * Lightweight zero-bloat archive inspector and single-file extractor.
 * Uses built-in java.util.zip for ZIP and pure-Java junrar for RAR (no native .so libs).
 * Includes strict path traversal (Zip Slip) validation on every extraction.
 */
object ArchiveInspectorHelper {

    fun isSupportedArchive(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext == "zip" || ext == "rar" || ext == "apk" || ext == "cbz" || ext == "jar"
    }

    suspend fun listEntries(file: File): Result<List<ArchiveEntryItem>> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists()) { "Archive file not found." }
            val ext = file.name.substringAfterLast('.', "").lowercase()
            if (ext == "rar") {
                listRarEntries(file)
            } else {
                listZipEntries(file)
            }
        }
    }

    suspend fun extractSingleEntry(
        archiveFile: File,
        entryPath: String,
        outputDir: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            outputDir.mkdirs()
            val canonicalBase = outputDir.canonicalFile
            val ext = archiveFile.name.substringAfterLast('.', "").lowercase()
            val safeName = entryPath.replace('\\', '/').substringAfterLast('/').ifBlank { "extracted_file" }
            val target = File(canonicalBase, safeName).canonicalFile
            require(target.path.startsWith(canonicalBase.path + File.separator)) {
                "Unsafe archive entry path blocked."
            }

            if (ext == "rar") {
                Archive(archiveFile).use { rar ->
                    val header = rar.fileHeaders.firstOrNull { normalizePath(it.fileName) == normalizePath(entryPath) }
                        ?: error("Entry not found in RAR archive.")
                    FileOutputStream(target).use { out ->
                        rar.extractFile(header, out)
                    }
                }
            } else {
                ZipFile(archiveFile).use { zip ->
                    val entry = zip.getEntry(entryPath)
                        ?: zip.entries().toList().firstOrNull { normalizePath(it.name) == normalizePath(entryPath) }
                        ?: error("Entry not found in ZIP archive.")
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(target).use { out ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    }
                }
            }
            target
        }
    }

    private fun listZipEntries(file: File): List<ArchiveEntryItem> {
        ZipFile(file).use { zip ->
            val list = mutableListOf<ArchiveEntryItem>()
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                val normalized = normalizePath(e.name)
                list += ArchiveEntryItem(
                    path = e.name,
                    displayName = normalized.trimEnd('/').substringAfterLast('/').ifBlank { normalized },
                    isDirectory = e.isDirectory,
                    uncompressedSizeBytes = e.size.coerceAtLeast(0L),
                    compressedSizeBytes = e.compressedSize.coerceAtLeast(0L)
                )
            }
            return list.sortedWith(compareByDescending<ArchiveEntryItem> { it.isDirectory }.thenBy { it.path.lowercase() })
        }
    }

    private fun listRarEntries(file: File): List<ArchiveEntryItem> {
        Archive(file).use { rar ->
            return rar.fileHeaders
                .filter { !it.isEncrypted }
                .map { h: FileHeader ->
                    val raw = h.fileName ?: ""
                    val normalized = normalizePath(raw)
                    ArchiveEntryItem(
                        path = raw,
                        displayName = normalized.trimEnd('/').substringAfterLast('/').ifBlank { normalized },
                        isDirectory = h.isDirectory,
                        uncompressedSizeBytes = h.fullUnpackSize.coerceAtLeast(0L),
                        compressedSizeBytes = h.fullPackSize.coerceAtLeast(0L)
                    )
                }
                .sortedWith(compareByDescending<ArchiveEntryItem> { it.isDirectory }.thenBy { it.path.lowercase() })
        }
    }

    private fun normalizePath(raw: String): String =
        raw.replace('\\', '/').trimStart('/')
}
