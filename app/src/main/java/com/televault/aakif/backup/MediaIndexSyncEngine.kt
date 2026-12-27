package com.televault.aakif.backup

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.CloudBackupRunEntity
import com.televault.aakif.data.local.CloudVaultDao
import com.televault.aakif.data.local.CloudVaultEntryEntity
import com.televault.aakif.data.local.GalleryMediaDao
import com.televault.aakif.data.local.GalleryMediaEntity
import com.televault.aakif.data.model.MediaSyncState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Zero-loading local Room index synchronization engine.
 * - Syncs device [MediaStore] Photos & Videos incrementally into `gallery_media_index`.
 * - Syncs local/remote Telegram Saved Messages backup runs into `cloud_vault_entries`
 *   with unified seekable chunk descriptors (never exposing raw `.part001` clutter).
 */
object MediaIndexSyncEngine {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Populates/updates `cloud_vault_entries` from both local Room [CloudBackupRunEntity]
     * records and remote [TelegramRemoteBackupSummary] records.
     */
    suspend fun syncVaultEntries(
        db: AppDatabase,
        localRuns: List<CloudBackupRunEntity>,
        remoteBackups: List<TelegramRemoteBackupSummary>
    ): Int = withContext(Dispatchers.IO) {
        val vaultDao = db.cloudVaultDao()
        val backupDao = db.cloudBackupDao()
        vaultDao.deleteById(SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID)
        backupDao.deleteBackupRun(SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID)
        val entries = linkedMapOf<String, CloudVaultEntryEntity>()

        // 1. Index local completed runs first
        for (run in localRuns) {
            if (run.backupId == SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID) continue
            if (run.status != "COMPLETED" && run.status != "VERIFIED") continue
            val existing = vaultDao.getById(run.backupId)
            val parts = runCatching {
                json.decodeFromString<List<CloudPartDescriptor>>(run.partsJson)
            }.getOrDefault(emptyList())
            val seekChunks = SeekableChunkCrypto.buildFromParts(parts)
            val manifest = runCatching {
                json.decodeFromString<CloudBackupManifest>(run.manifestJson)
            }.getOrNull()
            val fileName = run.originalFileName.ifBlank {
                manifest?.originalFileName?.ifBlank { "${run.backupId}.zip" } ?: "${run.backupId}.zip"
            }
            val primaryCat = manifest?.libraryCategoryId
                ?: SavedMessagesLibraryCategory.resolveForBackup(emptySet(), if (manifest?.isRawSingleFile == true) fileName else null).id
            val mime = guessMimeType(fileName)
            val plainSize = run.plainSizeBytes.takeIf { it > 0L } ?: seekChunks.sumOf { it.plainLength }

            entries[run.backupId] = CloudVaultEntryEntity(
                backupId = run.backupId,
                originalFileName = existing?.originalFileName ?: fileName,
                virtualFolderPath = existing?.virtualFolderPath ?: "/",
                mimeType = mime,
                categoryId = primaryCat,
                totalPlainSizeBytes = plainSize,
                totalEncryptedSizeBytes = run.encryptedSizeBytes,
                sha256 = run.plainArchiveSha256,
                chunkCount = seekChunks.size.coerceAtLeast(1),
                chunkManifestJson = json.encodeToString(seekChunks),
                thumbnailLocalPath = existing?.thumbnailLocalPath.orEmpty(),
                thumbnailTelegramFileId = existing?.thumbnailTelegramFileId.orEmpty(),
                mediaDurationMs = existing?.mediaDurationMs ?: 0L,
                mediaWidth = existing?.mediaWidth ?: 0,
                mediaHeight = existing?.mediaHeight ?: 0,
                isFavorite = existing?.isFavorite ?: false,
                createdAtMillis = run.createdAtMillis,
                dateModifiedMillis = existing?.dateModifiedMillis ?: run.createdAtMillis,
                deviceId = manifest?.deviceId.orEmpty(),
                verificationStatus = run.verificationStatus
            )
        }

        // 2. Overlay remote summaries from Telegram Saved Messages
        for (remote in remoteBackups) {
            if (remote.backupId == SavedMessagesCaptionFormatter.MASTER_INDEX_BACKUP_ID) continue
            val existing = entries[remote.backupId] ?: vaultDao.getById(remote.backupId)
            val seekChunks = SeekableChunkCrypto.buildFromParts(remote.parts)
            val fileName = remote.originalFileName.ifBlank {
                existing?.originalFileName ?: "${remote.backupId}.zip"
            }
            val mime = guessMimeType(fileName)
            val plainSize = remote.plainArchiveSizeBytes.takeIf { it > 0L }
                ?: existing?.totalPlainSizeBytes?.takeIf { it > 0L }
                ?: seekChunks.sumOf { it.plainLength }

            entries[remote.backupId] = CloudVaultEntryEntity(
                backupId = remote.backupId,
                originalFileName = existing?.originalFileName ?: fileName,
                virtualFolderPath = existing?.virtualFolderPath ?: "/",
                mimeType = mime,
                categoryId = remote.libraryCategoryId.ifBlank { SavedMessagesLibraryCategory.FULL_DEVICE_BACKUP.id },
                totalPlainSizeBytes = plainSize,
                totalEncryptedSizeBytes = remote.totalEncryptedBytes,
                sha256 = remote.plainArchiveSha256.ifBlank { existing?.sha256.orEmpty() },
                chunkCount = seekChunks.size.coerceAtLeast(1),
                chunkManifestJson = if (seekChunks.isNotEmpty()) json.encodeToString(seekChunks) else existing?.chunkManifestJson ?: "[]",
                thumbnailLocalPath = existing?.thumbnailLocalPath.orEmpty(),
                thumbnailTelegramFileId = existing?.thumbnailTelegramFileId.orEmpty(),
                mediaDurationMs = existing?.mediaDurationMs ?: 0L,
                mediaWidth = existing?.mediaWidth ?: 0,
                mediaHeight = existing?.mediaHeight ?: 0,
                isFavorite = existing?.isFavorite ?: false,
                createdAtMillis = remote.createdAtMillis,
                dateModifiedMillis = existing?.dateModifiedMillis ?: remote.createdAtMillis,
                deviceId = remote.deviceId.ifBlank { existing?.deviceId.orEmpty() },
                verificationStatus = remote.verificationStatus
            )

            // Ensure cloud_backup_runs has an entry only if completely absent? Skip to avoid overwriting full local manifests.
            if (backupDao.getBackupRun(remote.backupId) == null) {
                backupDao.upsertBackupRun(
                    CloudBackupRunEntity(
                        backupId = remote.backupId,
                        originalFileName = fileName,
                        createdAtMillis = remote.createdAtMillis,
                        backupMode = remote.backupMode,
                        categoriesCsv = remote.categories.joinToString(","),
                        itemCount = remote.itemCount,
                        skippedUnchangedCount = 0,
                        deduplicatedCount = 0,
                        plainSizeBytes = plainSize,
                        encryptedSizeBytes = remote.totalEncryptedBytes,
                        plainArchiveSha256 = remote.plainArchiveSha256,
                        manifestFileId = remote.manifestFileId,
                        manifestMessageId = remote.manifestMessageId,
                        partsJson = json.encodeToString(remote.parts),
                        manifestJson = "",
                        status = "COMPLETED",
                        verificationStatus = remote.verificationStatus,
                        uploadedPartsCount = remote.parts.size,
                        totalPartsCount = remote.parts.size
                    )
                )
            }
        }

        if (entries.isNotEmpty()) {
            vaultDao.upsertAll(entries.values.toList())
        }
        entries.size
    }

    /**
     * Scans device [MediaStore] Photos & Videos incrementally into `gallery_media_index`,
     * and merges cloud-only photo/video entries from `cloud_vault_entries`.
     */
    suspend fun syncGalleryMediaIndex(
        context: Context,
        vaultDao: CloudVaultDao,
        galleryDao: GalleryMediaDao
    ): Int = withContext(Dispatchers.IO) {
        val upserts = mutableListOf<GalleryMediaEntity>()
        val seenKeys = hashSetOf<String>()

        // Index cloud media first by name+size for fast matching
        val cloudEntries = vaultDao.observeAllOnceFallback()
        val cloudByNameSize = cloudEntries.associateBy { "${it.originalFileName.lowercase()}:${it.totalPlainSizeBytes}" }

        // 1. Scan local Images
        queryMediaStore(
            context = context,
            galleryDao = galleryDao,
            isVideo = false,
            cloudByNameSize = cloudByNameSize,
            outList = upserts,
            seenKeys = seenKeys
        )
        // 2. Scan local Videos
        queryMediaStore(
            context = context,
            galleryDao = galleryDao,
            isVideo = true,
            cloudByNameSize = cloudByNameSize,
            outList = upserts,
            seenKeys = seenKeys
        )

        // 3. Add Cloud-Only media items from Vault (no matching local copy)
        for (entry in cloudEntries) {
            val isPhoto = entry.mimeType.startsWith("image/") || entry.categoryId == SavedMessagesLibraryCategory.PHOTOS.id
            val isVideo = entry.mimeType.startsWith("video/") || entry.categoryId == SavedMessagesLibraryCategory.VIDEOS.id
            if (!isPhoto && !isVideo) continue
            // Skip zip archives inside Photos/Videos library category
            if (entry.originalFileName.endsWith(".zip", ignoreCase = true)) continue

            val alreadyMatchedLocal = upserts.any { it.cloudBackupId == entry.backupId }
            if (alreadyMatchedLocal) continue

            val cloudKey = "cloud_${entry.backupId}"
            if (seenKeys.contains(cloudKey)) continue
            val existing = galleryDao.getByKey(cloudKey)
            upserts += GalleryMediaEntity(
                mediaKey = cloudKey,
                displayName = entry.originalFileName,
                bucketName = "Cloud Vault",
                localUri = "",
                localPath = "",
                cloudBackupId = entry.backupId,
                mimeType = entry.mimeType,
                isVideo = isVideo,
                sizeBytes = entry.totalPlainSizeBytes,
                durationMs = entry.mediaDurationMs,
                width = entry.mediaWidth,
                height = entry.mediaHeight,
                dateTakenMillis = entry.createdAtMillis,
                sha256 = entry.sha256,
                syncState = MediaSyncState.CLOUD_ONLY,
                thumbnailPath = entry.thumbnailLocalPath.ifBlank { existing?.thumbnailPath.orEmpty() },
                isFavorite = existing?.isFavorite ?: entry.isFavorite
            )
            seenKeys += cloudKey
        }

        if (upserts.isNotEmpty()) {
            galleryDao.upsertAll(upserts)
        }
        upserts.size
    }

    private suspend fun queryMediaStore(
        context: Context,
        galleryDao: GalleryMediaDao,
        isVideo: Boolean,
        cloudByNameSize: Map<String, CloudVaultEntryEntity>,
        outList: MutableList<GalleryMediaEntity>,
        seenKeys: MutableSet<String>
    ) {
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            if (isVideo) add(MediaStore.Video.Media.DURATION)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                add(MediaStore.MediaColumns.DATA)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val takenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val addedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val durCol = if (isVideo) cursor.getColumnIndex(MediaStore.Video.Media.DURATION) else -1
                val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                } else -1

                var count = 0
                while (cursor.moveToNext() && count < 1500) {
                    val id = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol) ?: continue
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (size <= 0L) continue
                    val mediaKey = if (isVideo) "vid_$id" else "img_$id"
                    if (seenKeys.contains(mediaKey)) continue

                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "Other" else "Other"
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: guessMimeType(displayName) else guessMimeType(displayName)
                    val dateTakenRaw = if (takenCol >= 0) cursor.getLong(takenCol) else 0L
                    val dateAddedRaw = if (addedCol >= 0) cursor.getLong(addedCol) * 1000L else 0L
                    val dateTaken = if (dateTakenRaw > 0L) dateTakenRaw else dateAddedRaw
                    val w = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val h = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val dur = if (durCol >= 0) cursor.getLong(durCol) else 0L
                    val localPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val contentUri = ContentUris.withAppendedId(collection, id).toString()

                    val existing = galleryDao.getByKey(mediaKey)
                    val matchedCloud = cloudByNameSize["${displayName.lowercase()}:$size"]
                    val cloudId = matchedCloud?.backupId ?: existing?.cloudBackupId.orEmpty()
                    val syncState = when {
                        cloudId.isNotBlank() -> MediaSyncState.BACKED_UP
                        existing?.syncState == MediaSyncState.UPLOADING -> MediaSyncState.UPLOADING
                        else -> MediaSyncState.LOCAL_ONLY
                    }

                    outList += GalleryMediaEntity(
                        mediaKey = mediaKey,
                        displayName = displayName,
                        bucketName = bucket,
                        localUri = contentUri,
                        localPath = localPath,
                        cloudBackupId = cloudId,
                        mimeType = mime,
                        isVideo = isVideo,
                        sizeBytes = size,
                        durationMs = dur,
                        width = w,
                        height = h,
                        dateTakenMillis = dateTaken,
                        sha256 = matchedCloud?.sha256 ?: existing?.sha256.orEmpty(),
                        syncState = syncState,
                        thumbnailPath = existing?.thumbnailPath.orEmpty(),
                        isFavorite = existing?.isFavorite ?: false
                    )
                    seenKeys += mediaKey
                    count++
                }
            }
        }
    }

    fun decodeSeekableChunks(chunkManifestJson: String): List<SeekableChunkDescriptor> {
        if (chunkManifestJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SeekableChunkDescriptor>>(chunkManifestJson)
        }.getOrDefault(emptyList())
    }

    fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic", "heif" -> "image/heic"
            "bmp" -> "image/bmp"
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "3gp" -> "video/3gpp"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "ogg", "opus" -> "audio/ogg"
            "pdf" -> "application/pdf"
            "txt", "md", "log", "csv" -> "text/plain"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "kt", "java", "py", "js", "ts", "html", "css", "yml", "yaml", "sh", "gradle" -> "text/plain"
            "apk", "apks", "xapk" -> "application/vnd.android.package-archive"
            "zip", "rar", "7z", "tar", "gz" -> "application/zip"
            "vcf" -> "text/vcard"
            else -> "application/octet-stream"
        }
    }

    private suspend fun CloudVaultDao.observeAllOnceFallback(): List<CloudVaultEntryEntity> {
        return observeAll().firstOrNull().orEmpty()
    }
}
