package com.televault.aakif.backup

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.televault.aakif.data.local.AppDatabase
import com.televault.aakif.data.local.SettingsRepository
import com.televault.aakif.data.model.MediaSyncState
import com.televault.aakif.data.model.PhotoBackupSchedule
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Automated Google Photos-style background worker that backs up newly added photos & videos
 * from selected folders into Telegram Saved Messages with SHA-256 deduplication and lightweight
 * WebP thumbnail generation.
 */
class DailyPhotosBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settingsRepo = SettingsRepository(applicationContext)
        val settings = settingsRepo.settingsFlow.first()

        if (!settings.telegramLinked || settings.telegramSessionToken.isBlank()) {
            return Result.success()
        }
        val passphrase = KeystorePassphraseVault.unsealForSchedule(settings.sealedSchedulePassphrase)
            ?: return Result.success()

        val db = AppDatabase.getInstance(applicationContext)
        val galleryDao = db.galleryMediaDao()
        val vaultDao = db.cloudVaultDao()
        val backupEngine = CloudBackupEngine(applicationContext)

        try {
            // 1. Refresh MediaStore index incrementally
            MediaIndexSyncEngine.syncGalleryMediaIndex(applicationContext, vaultDao, galleryDao)

            val allowedFolders = settings.photoBackupFoldersCsv
                .split(',')
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toSet()

            val pending = galleryDao.getPendingUploadItems().filter { item ->
                if (allowedFolders.isEmpty()) true
                else allowedFolders.any { folder -> item.bucketName.lowercase().contains(folder) }
            }.take(25) // Cap batch per worker wake-up to remain battery & RAM friendly

            if (pending.isEmpty()) {
                settingsRepo.recordLastPhotoSync(System.currentTimeMillis())
                return Result.success()
            }

            var uploaded = 0
            for (item in pending) {
                if (isStopped) break
                val uri = runCatching { Uri.parse(item.localUri) }.getOrNull() ?: continue

                // Compute SHA-256 for deduplication
                val sha = runCatching {
                    applicationContext.contentResolver.openInputStream(uri)?.use { Formatters.sha256(it) }.orEmpty()
                }.getOrDefault("")
                if (sha.isNotBlank()) {
                    val existingCloud = vaultDao.findBySha256(sha)
                    if (existingCloud != null) {
                        galleryDao.updateSyncStatus(item.mediaKey, MediaSyncState.BACKED_UP, existingCloud.backupId, sha)
                        continue
                    }
                }

                // Generate lightweight WebP thumbnail ahead of upload
                val thumbFile = ThumbnailHelper.getOrGenerateMediaThumbnail(
                    context = applicationContext,
                    mediaKey = item.mediaKey,
                    localUriString = item.localUri,
                    isVideo = item.isVideo,
                    maxTotalCacheBytes = settings.cacheLimitPreset.maxBytes
                )
                if (thumbFile != null) {
                    galleryDao.updateThumbnail(item.mediaKey, thumbFile.absolutePath)
                }

                galleryDao.updateSyncStatus(item.mediaKey, MediaSyncState.UPLOADING, "", sha)

                val res = backupEngine.performCloudBackup(
                    backendUrl = settings.telegramBackendUrl,
                    sessionToken = settings.telegramSessionToken,
                    deviceName = settings.deviceName,
                    password = passphrase.copyOf(),
                    selectedCategories = emptySet(),
                    incrementalOnly = false,
                    wifiOnly = settings.photoBackupWifiOnly,
                    pickedFileUris = emptyList(),
                    accessMode = BackupAccessMode.STANDARD_NON_ROOT,
                    requestedChunkBytes = settings.telegramChunkPreset.sizeBytes,
                    rawLargeFileUri = uri,
                    onProgress = { state ->
                        TransferNotificationHelper.showLiveProgress(
                            context = applicationContext,
                            state = state.copy(
                                operationLabel = "Auto-Backing Up Photos (${uploaded + 1}/${pending.size})",
                                originalFileName = item.displayName
                            ),
                            isRestore = false,
                            enabledByUser = settings.backupNotificationsEnabled
                        )
                    }
                )

                val manifest = res.getOrNull()
                if (manifest != null) {
                    galleryDao.updateSyncStatus(item.mediaKey, MediaSyncState.BACKED_UP, manifest.backupId, sha.ifBlank { manifest.plainArchiveSha256 })
                    thumbFile?.let { vaultDao.updateThumbnailPath(manifest.backupId, it.absolutePath) }
                    uploaded++
                } else {
                    galleryDao.updateSyncStatus(item.mediaKey, MediaSyncState.LOCAL_ONLY, "", sha)
                }
            }

            // Re-sync Room Vault index so Photos & Files tabs reflect newly backed up media instantly
            val runs = db.cloudBackupDao().getBackupRunsList()
            MediaIndexSyncEngine.syncVaultEntries(db, runs, emptyList())
            settingsRepo.recordLastPhotoSync(System.currentTimeMillis())

            if (uploaded > 0) {
                TransferNotificationHelper.showCompletion(
                    context = applicationContext,
                    title = "Photo Auto-Backup Complete",
                    message = "$uploaded new photo(s)/video(s) saved to Saved Messages",
                    enabledByUser = settings.backupNotificationsEnabled
                )
            } else {
                TransferNotificationHelper.cancelLive(applicationContext)
            }

            return if (uploaded > 0 || pending.isNotEmpty()) Result.success() else Result.success()
        } catch (_: Throwable) {
            return Result.retry()
        } finally {
            passphrase.fill('\u0000')
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "televault_daily_photos_backup"
        private const val IMMEDIATE_WORK_NAME = "televault_photos_backup_now"

        fun schedule(
            context: Context,
            schedule: PhotoBackupSchedule,
            wifiOnly: Boolean,
            chargingOnly: Boolean,
            batteryNotLow: Boolean,
            targetHour: Int = 2,
            targetMinute: Int = 0
        ) {
            val wm = WorkManager.getInstance(context)
            if (schedule == PhotoBackupSchedule.OFF) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(chargingOnly)
                .setRequiresBatteryNotLow(batteryNotLow)
                .build()

            val intervalHours = schedule.intervalHours.coerceAtLeast(1L)
            val initialDelayMs = TelegramBackupWorker.computeInitialDelayMillis(targetHour, targetMinute)
            val request = PeriodicWorkRequestBuilder<DailyPhotosBackupWorker>(intervalHours, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun enqueueImmediate(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<DailyPhotosBackupWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                req
            )
        }
    }
}
