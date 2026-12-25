package com.televault.aakif.backup

import android.content.Context
import java.io.File

/**
 * Bounded LRU disk cache manager for TeleVault WebP thumbnails and decrypted stream chunks.
 * Strictly local — clearing caches never touches Telegram Saved Messages cloud data.
 */
object VaultCacheManager {
    private const val THUMBS_DIR_NAME = "televault_thumbs"
    private const val STREAM_DIR_NAME = "televault_stream"

    fun getThumbsDir(context: Context): File = File(context.cacheDir, THUMBS_DIR_NAME).apply { mkdirs() }
    fun getStreamDir(context: Context): File = File(context.cacheDir, STREAM_DIR_NAME).apply { mkdirs() }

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

    fun thumbnailCacheBytes(context: Context): Long = dirSize(getThumbsDir(context))
    fun streamCacheBytes(context: Context): Long = dirSize(getStreamDir(context))

    fun trimCachesToLimit(context: Context, totalMaxBytes: Long) {
        val thumbBudget = (totalMaxBytes * 0.25).toLong().coerceAtLeast(32L * 1024L * 1024L)
        val streamBudget = (totalMaxBytes - thumbBudget).coerceAtLeast(64L * 1024L * 1024L)
        trimDirLru(getThumbsDir(context), thumbBudget)
        trimDirLru(getStreamDir(context), streamBudget)
    }

    fun clearThumbnailCache(context: Context) {
        runCatching { getThumbsDir(context).deleteRecursively() }
        getThumbsDir(context).mkdirs()
    }

    fun clearStreamCache(context: Context) {
        runCatching { getStreamDir(context).deleteRecursively() }
        getStreamDir(context).mkdirs()
    }

    fun clearAllCaches(context: Context) {
        clearThumbnailCache(context)
        clearStreamCache(context)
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
