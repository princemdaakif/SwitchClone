package com.televault.aakif.backup

import android.content.Context
import java.io.File

/**
 * Bounded LRU disk cache manager for TeleVault WebP thumbnails and decrypted stream chunks.
 * Strictly local — clearing caches never touches Telegram Saved Messages cloud data.
 */
enum class CacheCategory(val label: String) {
    THUMBNAILS("Thumbnails & Grid Previews"),
    STREAM_PREVIEWS("Streamed HD Previews"),
    WORK_FILES("Pending Upload & Restore Temp"),
    UPDATES_TEMP("Downloaded Update APKs"),
    ALL("All Local Cache")
}

object VaultCacheManager {
    private const val THUMBS_DIR_NAME = "televault_thumbs"
    private const val COIL_DIR_NAME = "coil_media_cache"
    private const val STREAM_DIR_NAME = "televault_stream"
    private const val WORK_DIR_NAME = "cloud_work"
    private const val RESTORE_WORK_DIR_NAME = "cloud_restore"
    private const val UPDATES_DIR_NAME = "updates"

    fun getThumbsDir(context: Context): File = File(context.cacheDir, THUMBS_DIR_NAME).apply { mkdirs() }
    fun getCoilDir(context: Context): File = File(context.cacheDir, COIL_DIR_NAME).apply { mkdirs() }
    fun getStreamDir(context: Context): File = File(context.cacheDir, STREAM_DIR_NAME).apply { mkdirs() }
    fun getWorkDir(context: Context): File = File(context.cacheDir, WORK_DIR_NAME)
    fun getRestoreWorkDir(context: Context): File = File(context.cacheDir, RESTORE_WORK_DIR_NAME)
    fun getUpdatesDir(context: Context): File = File(context.cacheDir, UPDATES_DIR_NAME)

    fun getThumbnailFile(context: Context, key: String): File {
        val safe = key.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(getThumbsDir(context), "$safe.webp")
    }

    fun getDecryptedChunkFile(context: Context, backupId: String, chunkIndex: Int): File {
        val safe = backupId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(getStreamDir(context), "${safe}_c${chunkIndex.toString().padStart(4, '0')}.bin")
    }

    fun getEncryptedChunkTempFile(context: Context, backupId: String, chunkIndex: Int): File {
        val safe = backupId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(getStreamDir(context), "${safe}_c${chunkIndex.toString().padStart(4, '0')}.enc")
    }

    private fun isPreviewTempFile(file: File): Boolean = file.name.startsWith("preview_")

    private fun isWorkTempEntry(file: File): Boolean {
        val n = file.name
        return n == WORK_DIR_NAME ||
            n == RESTORE_WORK_DIR_NAME ||
            n == "count_probe" ||
            n.startsWith("restore_apks_") ||
            n.startsWith("shizuku_stage_") ||
            n.startsWith("app_restore_") ||
            n.startsWith("wa_restore_") ||
            n.startsWith("manifest_dl_") ||
            n.startsWith("detected_master_index_")
    }

    fun thumbnailCacheBytes(context: Context): Long =
        dirSize(getThumbsDir(context)) + dirSize(getCoilDir(context))

    fun streamCacheBytes(context: Context): Long {
        val streamSize = dirSize(getStreamDir(context))
        val previewFiles = context.cacheDir.listFiles()?.filter { it.isFile && isPreviewTempFile(it) }?.sumOf { it.length() } ?: 0L
        return streamSize + previewFiles
    }

    fun workCacheBytes(context: Context): Long {
        val entries = context.cacheDir.listFiles()?.filter { isWorkTempEntry(it) } ?: return 0L
        return entries.sumOf { if (it.isDirectory) dirSize(it) else it.length() }
    }

    fun updatesCacheBytes(context: Context): Long = dirSize(getUpdatesDir(context))

    fun trimCachesToLimit(context: Context, totalMaxBytes: Long) {
        val thumbBudget = (totalMaxBytes * 0.25).toLong().coerceAtLeast(32L * 1024L * 1024L)
        val streamBudget = (totalMaxBytes - thumbBudget).coerceAtLeast(64L * 1024L * 1024L)
        trimDirLru(getThumbsDir(context), thumbBudget)
        trimDirLru(getStreamDir(context), streamBudget)
    }

    fun clearThumbnailCache(context: Context) {
        runCatching { getThumbsDir(context).deleteRecursively() }
        runCatching { getCoilDir(context).deleteRecursively() }
        getThumbsDir(context).mkdirs()
    }

    fun clearStreamCache(context: Context) {
        runCatching { getStreamDir(context).deleteRecursively() }
        context.cacheDir.listFiles()?.filter { it.isFile && isPreviewTempFile(it) }?.forEach {
            runCatching { it.delete() }
        }
        getStreamDir(context).mkdirs()
    }

    fun clearWorkCache(context: Context) {
        context.cacheDir.listFiles()?.filter { isWorkTempEntry(it) }?.forEach {
            runCatching { it.deleteRecursively() }
        }
    }

    fun clearUpdatesCache(context: Context) {
        runCatching { getUpdatesDir(context).deleteRecursively() }
    }

    fun clearCategory(context: Context, category: CacheCategory) {
        when (category) {
            CacheCategory.THUMBNAILS -> clearThumbnailCache(context)
            CacheCategory.STREAM_PREVIEWS -> clearStreamCache(context)
            CacheCategory.WORK_FILES -> clearWorkCache(context)
            CacheCategory.UPDATES_TEMP -> clearUpdatesCache(context)
            CacheCategory.ALL -> {
                clearAllCaches(context)
                context.cacheDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
            }
        }
    }

    fun clearAllCaches(context: Context) {
        clearThumbnailCache(context)
        clearStreamCache(context)
        clearWorkCache(context)
        clearUpdatesCache(context)
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun trimDirLru(dir: File, maxBytes: Long) {
        if (!dir.exists()) return
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        var idx = 0
        while (total > maxBytes && idx < files.size) {
            val f = files[idx++]
            total -= f.length()
            runCatching { f.delete() }
        }
    }

    fun getOfflineDir(context: Context): File = File(context.filesDir, "offline_vault").apply { mkdirs() }

    fun offlinePinnedBytes(context: Context): Long = dirSize(getOfflineDir(context))

    /**
     * Evaluates whether a Favorite item of [entrySizeBytes] fits inside the smart offline cache cap
     * ([maxBudgetBytes]), reserving at most 40% of the cap for any single file so one giant video
     * cannot evict all other pinned Favorites.
     */
    fun canAutoPinWithinCap(
        entrySizeBytes: Long,
        currentPinnedBytes: Long,
        maxBudgetBytes: Long
    ): Boolean {
        if (entrySizeBytes <= 0L || maxBudgetBytes <= 0L) return false
        val maxSingleFileBytes = (maxBudgetBytes * 0.40).toLong().coerceAtLeast(16L * 1024L * 1024L)
        if (entrySizeBytes > maxSingleFileBytes) return false
        return (currentPinnedBytes + entrySizeBytes) <= maxBudgetBytes
    }
}
