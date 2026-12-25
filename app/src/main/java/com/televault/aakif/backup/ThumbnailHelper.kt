package com.televault.aakif.backup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates ultra-lightweight WebP thumbnails (max 360px, ~15-30 KB) stored in
 * [VaultCacheManager]'s bounded LRU cache for instant Google Photos-style scrolling.
 */
object ThumbnailHelper {
    const val MAX_DIM_PX = 360
    const val WEBP_QUALITY = 64
    const val TARGET_MAX_THUMB_BYTES = 16 * 1024L

    private val pathLruCache = android.util.LruCache<String, String>(256)

    suspend fun getOrGenerateMediaThumbnail(
        context: Context,
        mediaKey: String,
        localUriString: String,
        isVideo: Boolean,
        maxTotalCacheBytes: Long = 500L * 1024L * 1024L
    ): File? = withContext(Dispatchers.IO) {
        pathLruCache.get(mediaKey)?.let { cachedPath ->
            val cachedFile = File(cachedPath)
            if (cachedFile.exists() && cachedFile.length() > 200L) {
                return@withContext cachedFile
            } else {
                pathLruCache.remove(mediaKey)
            }
        }
        val outFile = VaultCacheManager.getThumbnailFile(context, mediaKey)
        if (outFile.exists() && outFile.length() > 200L) {
            outFile.setLastModified(System.currentTimeMillis())
            pathLruCache.put(mediaKey, outFile.absolutePath)
            return@withContext outFile
        }
        if (localUriString.isBlank()) return@withContext null
        val uri = runCatching { Uri.parse(localUriString) }.getOrNull() ?: return@withContext null

        val bitmap = if (isVideo) {
            decodeVideoFrameThumbnail(context, uri)
        } else {
            decodeImageThumbnail(context, uri)
        } ?: return@withContext null

        val scaled = scaleDownKeepingAspect(bitmap, MAX_DIM_PX)
        if (scaled !== bitmap) bitmap.recycle()

        val saved = runCatching {
            outFile.parentFile?.mkdirs()
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            var quality = WEBP_QUALITY
            do {
                val tmpOut = File(outFile.parentFile, "${outFile.name}.tmp")
                FileOutputStream(tmpOut).use { fos ->
                    scaled.compress(format, quality, fos)
                    fos.flush()
                }
                if (tmpOut.length() <= TARGET_MAX_THUMB_BYTES || quality <= 36) {
                    if (outFile.exists()) outFile.delete()
                    tmpOut.renameTo(outFile)
                    break
                }
                tmpOut.delete()
                quality -= 10
            } while (quality >= 36)
            true
        }.getOrDefault(false)
        scaled.recycle()

        if (saved && outFile.exists()) {
            pathLruCache.put(mediaKey, outFile.absolutePath)
            VaultCacheManager.trimCachesToLimit(context, maxTotalCacheBytes)
            outFile
        } else {
            null
        }
    }

    suspend fun generateThumbnailFromFile(
        context: Context,
        cacheKey: String,
        sourceFile: File,
        isVideo: Boolean,
        maxTotalCacheBytes: Long = 500L * 1024L * 1024L
    ): File? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return@withContext null
        getOrGenerateMediaThumbnail(
            context = context,
            mediaKey = cacheKey,
            localUriString = Uri.fromFile(sourceFile).toString(),
            isVideo = isVideo,
            maxTotalCacheBytes = maxTotalCacheBytes
        )
    }

    private fun decodeImageThumbnail(context: Context, uri: Uri): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxSide / (sample * 2) >= MAX_DIM_PX) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }.getOrNull()

    private fun decodeVideoFrameThumbnail(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    MAX_DIM_PX,
                    MAX_DIM_PX
                ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleDownKeepingAspect(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / max(w, h).toFloat()
        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetW, targetH, true)
    }

    fun createBoundedImageLoader(context: Context, maxCacheBytes: Long): ImageLoader {
        val thumbBudget = (maxCacheBytes * 0.25).toLong().coerceAtLeast(32L * 1024L * 1024L)
        return ImageLoader.Builder(context.applicationContext)
            .memoryCache {
                MemoryCache.Builder(context.applicationContext)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "coil_media_cache"))
                    .maxSizeBytes(thumbBudget)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
