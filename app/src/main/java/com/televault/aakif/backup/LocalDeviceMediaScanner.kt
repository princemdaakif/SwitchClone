package com.televault.aakif.backup

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.televault.aakif.data.model.FileCategoryFilter
import com.televault.aakif.ui.screens.LocalStorageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LocalMediaPageResult(
    val items: List<LocalStorageItem>,
    val hasMore: Boolean
)

/**
 * Fast, paginated native MediaStore + Device Storage scanner running strictly on [Dispatchers.IO].
 * Ensures Images, Videos, Audio, Documents, and APKs across DCIM, Download, Movies, and WhatsApp
 * appear in <200ms without needing manual directory walks.
 */
object LocalDeviceMediaScanner {

    suspend fun loadMediaStoreCategoryPage(
        context: Context,
        category: FileCategoryFilter,
        query: String = "",
        offset: Int = 0,
        limit: Int = 50
    ): LocalMediaPageResult = withContext(Dispatchers.IO) {
        val collection = when (category) {
            FileCategoryFilter.IMAGES -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            FileCategoryFilter.VIDEOS -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            FileCategoryFilter.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            FileCategoryFilter.DOCUMENTS,
            FileCategoryFilter.APKS,
            FileCategoryFilter.ARCHIVES,
            FileCategoryFilter.BACKUPS,
            FileCategoryFilter.ALL -> MediaStore.Files.getContentUri("external")
        }

        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.MediaColumns.DATA)
        }.toTypedArray()

        val selectionParts = mutableListOf<String>()
        val selectionArgs = mutableListOf<String>()

        selectionParts += "${MediaStore.MediaColumns.SIZE} > 0"

        when (category) {
            FileCategoryFilter.IMAGES,
            FileCategoryFilter.VIDEOS,
            FileCategoryFilter.AUDIO -> Unit
            FileCategoryFilter.DOCUMENTS -> {
                val exts = listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml", "log")
                val likes = exts.joinToString(" OR ") {
                    "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
                }
                selectionParts += "($likes OR ${MediaStore.MediaColumns.MIME_TYPE} LIKE 'text/%' OR ${MediaStore.MediaColumns.MIME_TYPE} = 'application/pdf')"
                exts.forEach { selectionArgs += "%.$it" }
            }
            FileCategoryFilter.APKS -> {
                selectionParts += "(${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.apk' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.apks' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.xapk' OR ${MediaStore.MediaColumns.MIME_TYPE} = 'application/vnd.android.package-archive')"
            }
            FileCategoryFilter.ARCHIVES -> {
                selectionParts += "(${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.zip' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.rar' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.7z' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.tar' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.gz')"
            }
            FileCategoryFilter.BACKUPS -> {
                selectionParts += "(${MediaStore.MediaColumns.DISPLAY_NAME} LIKE 'BKP_%' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE '%.crypt%' OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE 'TeleVault%')"
            }
            FileCategoryFilter.ALL -> {
                selectionParts += "${MediaStore.MediaColumns.DISPLAY_NAME} IS NOT NULL"
            }
        }

        val trimmedQuery = query.trim()
        if (trimmedQuery.isNotEmpty()) {
            selectionParts += "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            selectionArgs += "%$trimmedQuery%"
        }

        val selectionSql = selectionParts.joinToString(" AND ")
        val argsArray = selectionArgs.toTypedArray()

        val items = mutableListOf<LocalStorageItem>()
        var hasMore = false

        runCatching {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val queryArgs = Bundle().apply {
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, selectionSql)
                    putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, argsArray)
                    putString(
                        android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        MediaStore.MediaColumns.DATE_MODIFIED
                    )
                    putInt(
                        android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                    putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, limit + 1)
                    putInt(android.content.ContentResolver.QUERY_ARG_OFFSET, offset)
                }
                context.contentResolver.query(collection, projection, queryArgs, null)
            } else {
                context.contentResolver.query(
                    collection,
                    projection,
                    selectionSql,
                    argsArray,
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                )
            }

            cursor?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val bucketCol = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val dataCol = c.getColumnIndex(MediaStore.MediaColumns.DATA)

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && offset > 0) {
                    if (!c.moveToPosition(offset - 1)) {
                        return@use
                    }
                }

                while (c.moveToNext()) {
                    if (items.size >= limit) {
                        hasMore = true
                        break
                    }
                    val id = if (idCol >= 0) c.getLong(idCol) else continue
                    val name = if (nameCol >= 0) c.getString(nameCol) else null
                    if (name.isNullOrBlank() || name.startsWith(".")) continue
                    val size = if (sizeCol >= 0) c.getLong(sizeCol) else 0L
                    if (size <= 0L) continue
                    val mime = if (mimeCol >= 0) c.getString(mimeCol).orEmpty().ifBlank {
                        MediaIndexSyncEngine.guessMimeType(name)
                    } else MediaIndexSyncEngine.guessMimeType(name)
                    val modifiedSec = if (modCol >= 0) c.getLong(modCol) else 0L
                    val modifiedMs = if (modifiedSec > 10_000_000_000L) modifiedSec else modifiedSec * 1000L
                    val dataPath = if (dataCol >= 0) c.getString(dataCol).orEmpty() else ""
                    val bucket = if (bucketCol >= 0) c.getString(bucketCol).orEmpty() else ""
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()

                    items += LocalStorageItem(
                        path = dataPath.ifBlank { contentUri },
                        name = name,
                        isDirectory = false,
                        sizeBytes = size,
                        lastModifiedMillis = modifiedMs,
                        mimeType = mime,
                        contentUri = contentUri,
                        folderTag = bucket
                    )
                }
            }
        }

        LocalMediaPageResult(items = items, hasMore = hasMore)
    }

    suspend fun loadDeviceDirectoryItems(dirPath: String): List<LocalStorageItem> = withContext(Dispatchers.IO) {
        val dir = File(dirPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return@withContext emptyList()
        val children = dir.listFiles().orEmpty()
        children
            .filter { !it.name.startsWith(".") }
            .map { f ->
                val isDir = f.isDirectory
                var childCount = 0
                var dirBytes = 0L
                if (isDir && f.canRead()) {
                    val sub = f.listFiles().orEmpty().filter { !it.name.startsWith(".") }
                    childCount = sub.size
                    dirBytes = sub.filter { it.isFile }.take(200).sumOf { it.length() }
                }
                LocalStorageItem(
                    path = f.absolutePath,
                    name = f.name,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) dirBytes else f.length(),
                    lastModifiedMillis = f.lastModified(),
                    mimeType = if (isDir) "inode/directory" else MediaIndexSyncEngine.guessMimeType(f.name),
                    contentUri = "",
                    folderItemCount = childCount
                )
            }
            .sortedWith(compareByDescending<LocalStorageItem> { it.isDirectory }.thenBy { it.name.lowercase() })
    }
}
