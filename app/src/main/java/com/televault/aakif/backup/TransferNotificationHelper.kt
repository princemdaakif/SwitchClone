package com.televault.aakif.backup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.televault.aakif.MainActivity
import com.televault.aakif.R
import com.televault.aakif.util.Formatters
import java.util.concurrent.atomic.AtomicLong

/**
 * Quiet, unobtrusive Android background progress notification manager for active
 * cloud backups, restores, and scheduled photo syncs.
 */
object TransferNotificationHelper {
    const val CHANNEL_ID = "televault_cloud_backup"
    const val LIVE_NOTIFICATION_ID = 4412
    const val RESULT_NOTIFICATION_ID = 4413

    private val lastNotifyMs = AtomicLong(0L)
    private var lastPausedState: Boolean? = null
    private var lastStage: CloudTransferStage? = null
    private var lastPercent: Int = -1

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return true
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "TeleVault Cloud Transfers",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows quiet background progress for encrypted backups and restores."
                    setShowBadge(false)
                }
            )
        }
    }

    fun showLiveProgress(
        context: Context,
        state: CloudBackupProgressState,
        isRestore: Boolean = false,
        enabledByUser: Boolean = true
    ) {
        if (!enabledByUser || !canPostNotifications(context)) return
        if (!state.isRunning) {
            lastPercent = -1
            cancelLive(context)
            return
        }

        val pct = (state.progressFraction * 100f).toInt().coerceIn(0, 100)
        val now = System.currentTimeMillis()
        val stateChanged = lastPausedState != state.isPaused || lastStage != state.stage
        val significantJump = lastPercent < 0 || pct == 100 || kotlin.math.abs(pct - lastPercent) >= 5
        val prev = lastNotifyMs.get()
        if (!stateChanged && !significantJump && now - prev < 350L) return
        lastNotifyMs.set(now)
        lastPausedState = state.isPaused
        lastStage = state.stage
        lastPercent = pct

        ensureChannel(context)
        val titlePrefix = if (isRestore) "TeleVault Restore" else "TeleVault Backup"
        val title = when {
            state.isPaused -> "$titlePrefix Paused ($pct%)"
            state.originalFileName.isNotBlank() -> "$titlePrefix • ${state.originalFileName}"
            else -> state.operationLabel.ifBlank { titlePrefix }
        }
        val subtitle = buildString {
            append("$pct%")
            if (state.totalParts > 0) append(" • Part ${state.currentPart}/${state.totalParts}")
            if (state.speedBytesPerSec > 0L && !state.isPaused) {
                append(" • ${Formatters.formatSpeed(state.speedBytesPerSec)}")
            }
            if (state.etaSeconds > 0L && !state.isPaused) {
                append(" • ETA ${Formatters.formatEta(state.etaSeconds)}")
            }
            if (isEmpty() && state.phaseLabel.isNotBlank()) append(state.phaseLabel)
        }

        val indeterminate = pct <= 0 && (state.stage == CloudTransferStage.SCANNING ||
            state.stage == CloudTransferStage.ARCHIVING ||
            state.stage == CloudTransferStage.FINDING_BACKUP)

        val directionName = if (isRestore) TransferDirection.RESTORE.name else TransferDirection.BACKUP.name
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_televault)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(!state.isPaused)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, pct, indeterminate)
            .setContentIntent(buildOpenAppIntent(context))

        if (state.isPaused) {
            builder.addAction(
                android.R.drawable.ic_media_play,
                "Resume",
                buildActionIntent(context, CloudTransferManager.ACTION_RESUME, 442, state.backupId, directionName)
            )
        } else {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                "Pause",
                buildActionIntent(context, CloudTransferManager.ACTION_PAUSE, 443, state.backupId, directionName)
            )
        }
        builder.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Cancel",
            buildActionIntent(context, CloudTransferManager.ACTION_CANCEL, 444, state.backupId, directionName)
        )

        val notification = builder.build()

        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(LIVE_NOTIFICATION_ID, notification)
        }
    }

    fun showCompletion(
        context: Context,
        title: String,
        message: String,
        enabledByUser: Boolean = true
    ) {
        cancelLive(context)
        if (!enabledByUser || !canPostNotifications(context)) return
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_televault)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(buildOpenAppIntent(context))
            .build()
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(RESULT_NOTIFICATION_ID, notification)
        }
    }

    fun showRetryableFailure(
        context: Context,
        transferId: String,
        isRestore: Boolean,
        title: String,
        message: String,
        enabledByUser: Boolean = true
    ) {
        cancelLive(context)
        if (!enabledByUser || !canPostNotifications(context)) return
        ensureChannel(context)
        val directionName = if (isRestore) TransferDirection.RESTORE.name else TransferDirection.BACKUP.name
        val retryIntent = buildActionIntent(
            context = context,
            action = CloudTransferManager.ACTION_RETRY,
            requestCode = 445 + (transferId.hashCode() and 0xFF),
            transferId = transferId,
            directionName = directionName
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_televault)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(buildOpenAppIntent(context))
            .addAction(android.R.drawable.ic_popup_sync, "Retry", retryIntent)
            .build()
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(RESULT_NOTIFICATION_ID, notification)
        }
    }

    fun cancelLive(context: Context) {
        lastPausedState = null
        lastStage = null
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(LIVE_NOTIFICATION_ID)
        }
    }

    private fun buildActionIntent(
        context: Context,
        action: String,
        requestCode: Int,
        transferId: String,
        directionName: String
    ): PendingIntent {
        val intent = Intent(context, TransferActionReceiver::class.java).apply {
            this.action = action
            putExtra(CloudTransferManager.EXTRA_TRANSFER_ID, transferId)
            putExtra(CloudTransferManager.EXTRA_TRANSFER_DIRECTION, directionName)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildOpenAppIntent(context: Context): PendingIntent {
        return PendingIntent.getActivity(
            context,
            441,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
