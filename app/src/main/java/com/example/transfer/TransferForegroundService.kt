package com.example.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.TransferHistoryRepository
import com.example.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Process-scoped holder so TransferForegroundService and MainViewModel share
 * the exact same Wi-Fi Direct and TCP Transfer instances while the screen is off or locked.
 */
object TransferCoordinator {
    @Volatile
    private var wifiDirectManager: WifiDirectManager? = null

    @Volatile
    private var transferEngine: TcpTransferEngine? = null

    fun getWifiDirectManager(context: Context): WifiDirectManager {
        return wifiDirectManager ?: synchronized(this) {
            wifiDirectManager ?: WifiDirectManager(context.applicationContext).also {
                wifiDirectManager = it
            }
        }
    }

    fun getTransferEngine(context: Context): TcpTransferEngine {
        return transferEngine ?: synchronized(this) {
            transferEngine ?: run {
                val appCtx = context.applicationContext
                val repo = TransferHistoryRepository(AppDatabase.getInstance(appCtx).transferHistoryDao())
                TcpTransferEngine(appCtx, repo).also { transferEngine = it }
            }
        }
    }
}

/**
 * Foreground Service holding PARTIAL_WAKE_LOCK + high-performance WifiLock so transfers
 * and Phone Clone continue uninterrupted even when the device screen is off and locked.
 */
class TransferForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "switchclone_lockscreen_transfer"
        private const val NOTIFICATION_ID = 4092
        private const val ACTION_START = "com.example.action.START_TRANSFER_SERVICE"
        private const val ACTION_STOP = "com.example.action.STOP_TRANSFER_SERVICE"
        private const val ACTION_CANCEL = "com.example.action.CANCEL_TRANSFER"
        private const val EXTRA_TITLE = "extra_title"

        fun start(context: Context, title: String) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statsJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var currentTitle: String = "Offline transfer active"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                releaseLocks()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                TransferCoordinator.getTransferEngine(this).cancelAll()
                TransferCoordinator.getWifiDirectManager(this).stopAll()
                releaseLocks()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                currentTitle = intent?.getStringExtra(EXTRA_TITLE) ?: currentTitle
                ensureChannel()
                val initialNotification = buildNotification(
                    title = currentTitle,
                    subtitle = "Running safely with screen-off lock active",
                    progress = 0,
                    indeterminate = true
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        initialNotification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, initialNotification)
                }
                acquireLocks()
                observeStats()
            }
        }
        return START_STICKY
    }

    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "SwitchClone::TransferWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(60 * 60 * 1000L) // Up to 60 minutes per active session
            }
        }
        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "SwitchClone::HighSpeedWifiLock").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun observeStats() {
        if (statsJob != null) return
        val engine = TransferCoordinator.getTransferEngine(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        statsJob = serviceScope.launch {
            engine.sessionStats.collectLatest { stats ->
                val pct = (stats.overallProgress * 100).toInt().coerceIn(0, 100)
                val subtitle = if (stats.isActive) {
                    "${Formatters.formatSpeed(stats.speedBytesPerSec)} · ${Formatters.formatBytes(stats.transferredBytes)} / ${Formatters.formatBytes(stats.totalBytes)}"
                } else {
                    stats.statusMessage
                }
                val notification = buildNotification(
                    title = if (stats.isActive) stats.statusMessage else currentTitle,
                    subtitle = subtitle,
                    progress = pct,
                    indeterminate = stats.isActive && stats.totalBytes == 0L
                )
                nm.notify(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun buildNotification(
        title: String,
        subtitle: String,
        progress: Int,
        indeterminate: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, TransferForegroundService::class.java).apply {
                action = ACTION_CANCEL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress, indeterminate)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", cancelIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Background & Lock-Screen Transfers",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps offline Wi-Fi Direct file & Phone Clone transfers running when the screen is off."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        statsJob?.cancel()
        serviceScope.cancel()
        releaseLocks()
        super.onDestroy()
    }
}
