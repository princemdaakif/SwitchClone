package com.televault.aakif.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.televault.aakif.MainActivity
import com.televault.aakif.R
import com.televault.aakif.data.local.SettingsRepository
import com.televault.aakif.util.Formatters
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

class TelegramBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        DirectTelegramMtprotoManager.attachContext(applicationContext)
        val settingsRepo = SettingsRepository(applicationContext)
        val settings = settingsRepo.settingsFlow.first()

        if (!settings.telegramLinked || settings.telegramSessionToken.isBlank()) {
            return Result.success()
        }
        val passwordChars = KeystorePassphraseVault.unsealForSchedule(settings.sealedSchedulePassphrase)
            ?: return Result.success()

        ensureChannel()
        setForeground(createForegroundInfo("Starting encrypted Telegram backup...", 0, true))

        val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "TeleVault::CloudBackupWorkerWakeLock"
        )?.apply {
            setReferenceCounted(false)
            acquire(60 * 60 * 1000L)
        }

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
                backendUrl = settings.telegramBackendUrl.ifBlank { DirectTelegramMtprotoManager.DIRECT_MODE_MARKER },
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
                    val pct = (state.progressFraction * 100f).toInt().coerceIn(0, 100)
                    val speedText = if (state.speedBytesPerSec > 0) {
                        " • ${Formatters.formatSpeed(state.speedBytesPerSec)}"
                    } else ""
                    val subtitle = "${state.phaseLabel}$speedText"
                    val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification(state.operationLabel.ifBlank { "Syncing backup..." }, subtitle, pct, false))
                }
            }
        } finally {
            passwordChars.fill('\u0000')
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }

        return if (res.isSuccess) {
            if (settings.backupNotificationsEnabled) {
                val manifest = res.getOrNull()
                val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(
                    NOTIF_ID + 1,
                    NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_stat_televault)
                        .setContentTitle("TeleVault Backup Complete")
                        .setContentText(
                            if (manifest != null) {
                                "${manifest.parts.size} encrypted part(s) saved to Saved Messages"
                            } else {
                                "Saved Messages cloud backup verified."
                            }
                        )
                        .setAutoCancel(true)
                        .build()
                )
            }
            Result.success()
        } else {
            if (runAttemptCount < 4) Result.retry() else Result.failure()
        }
    }

    private fun createForegroundInfo(text: String, progress: Int, indeterminate: Boolean): ForegroundInfo {
        val notification = buildNotification("TeleVault Cloud Backup", text, progress, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(title: String, subtitle: String, progress: Int, indeterminate: Boolean) =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_televault)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress, indeterminate)
            .setContentIntent(
                PendingIntent.getActivity(
                    applicationContext,
                    11,
                    Intent(applicationContext, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "TeleVault Cloud Backup Sync",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows live progress and speed for encrypted Telegram Saved Messages backups."
                }
            )
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "televault_telegram_periodic_backup"
        private const val ONETIME_WORK_NAME = "televault_telegram_onetime_backup"
        private const val CHANNEL_ID = "televault_cloud_backup"
        private const val NOTIF_ID = 4409

        fun computeInitialDelayMillis(targetHour: Int, targetMinute: Int = 0): Long {
            val safeHour = targetHour.coerceIn(0, 23)
            val safeMinute = targetMinute.coerceIn(0, 59)
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, safeHour)
                set(Calendar.MINUTE, safeMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (!next.after(now)) {
                next.add(Calendar.DAY_OF_YEAR, 1)
            }
            return (next.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
        }

        fun schedule(
            context: Context,
            mode: BackupScheduleMode,
            wifiOnly: Boolean,
            targetHour: Int = 2,
            targetMinute: Int = 0,
            chargingOnly: Boolean = false,
            batteryNotLow: Boolean = true
        ) {
            val wm = WorkManager.getInstance(context)
            if (mode == BackupScheduleMode.OFF || mode.intervalHours <= 0L) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(chargingOnly)
                .setRequiresBatteryNotLow(batteryNotLow)
                .build()

            val initialDelayMs = computeInitialDelayMillis(targetHour, targetMinute)
            val request = PeriodicWorkRequestBuilder<TelegramBackupWorker>(mode.intervalHours, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .build()

            wm.enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun enqueueImmediate(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<TelegramBackupWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(ONETIME_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
