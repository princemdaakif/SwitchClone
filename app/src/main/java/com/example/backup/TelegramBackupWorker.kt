package com.example.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.SettingsRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class TelegramBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val settingsRepo = SettingsRepository(applicationContext)
        val settings = settingsRepo.settingsFlow.first()

        if (!settings.telegramLinked || settings.telegramBackendUrl.isBlank() || settings.telegramSessionToken.isBlank()) {
            return Result.success()
        }
        val passwordChars = KeystorePassphraseVault.unsealForSchedule(settings.sealedSchedulePassphrase)
            ?: return Result.success()

        ensureChannel()
        setForeground(createForegroundInfo("Starting scheduled encrypted backup..."))

        val engine = CloudBackupEngine(applicationContext)
        val accessMode = BackupEngine.detectAccessMode(applicationContext)
        val categories = setOf(
            CloudBackupCategory.SYSTEM_SETTINGS,
            CloudBackupCategory.DISPLAY_SETTINGS,
            CloudBackupCategory.SOUND_SETTINGS,
            CloudBackupCategory.CONTACTS,
            CloudBackupCategory.CALL_LOGS,
            CloudBackupCategory.DOCUMENTS,
            CloudBackupCategory.PDFS,
            CloudBackupCategory.PHOTOS,
            CloudBackupCategory.SAF_FOLDERS
        )

        val res = try {
            engine.performCloudBackup(
                backendUrl = settings.telegramBackendUrl,
                sessionToken = settings.telegramSessionToken,
                deviceName = settings.deviceName,
                password = passwordChars,
                selectedCategories = categories,
                incrementalOnly = settings.cloudIncrementalEnabled,
                wifiOnly = settings.cloudWifiOnly,
                pickedFileUris = emptyList(),
                accessMode = accessMode,
                requestedChunkBytes = settings.telegramChunkPreset.sizeBytes
            ) { state ->
                if (settings.backupNotificationsEnabled) {
                    val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification(state.phaseLabel))
                }
            }
        } finally {
            passwordChars.fill('\u0000')
        }

        return if (res.isSuccess) Result.success() else Result.retry()
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val notification = buildNotification(text)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(text: String) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("SwitchClone Telegram Backup")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Cloud Backup Sync",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    companion object {
        private const val WORK_NAME = "switchclone_telegram_periodic_backup"
        private const val CHANNEL_ID = "switchclone_cloud_backup"
        private const val NOTIF_ID = 4409

        fun schedule(context: Context, mode: BackupScheduleMode, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (mode == BackupScheduleMode.OFF || mode.intervalHours <= 0L) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<TelegramBackupWorker>(mode.intervalHours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
