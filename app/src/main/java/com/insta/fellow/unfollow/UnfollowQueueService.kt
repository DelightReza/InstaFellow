package com.insta.fellow.unfollow

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.insta.fellow.MainActivity
import com.insta.fellow.R
import com.insta.fellow.debug.DebugLogger
import com.insta.fellow.debug.DebugTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service displaying live unfollow queue progress with Pause/Resume/Stop actions.
 * Keeps the app process prioritized during multitasking and PiP without requiring overlay permissions.
 */
class UnfollowQueueService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null
    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                DebugLogger.log(DebugTag.QUEUE, "Notification action: PAUSE")
                UnfollowQueueController.emitCommand(QueueCommand.PAUSE)
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                DebugLogger.log(DebugTag.QUEUE, "Notification action: RESUME")
                UnfollowQueueController.emitCommand(QueueCommand.RESUME)
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                DebugLogger.log(DebugTag.QUEUE, "Notification action: STOP")
                UnfollowQueueController.emitCommand(QueueCommand.STOP)
                stopSelfGracefully()
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopSelfGracefully()
                return START_NOT_STICKY
            }
        }

        val initial = UnfollowQueueController.snapshot.value
        val notification = buildNotification(initial)
        if (!isForegroundStarted) {
            startForegroundCompat(notification)
            isForegroundStarted = true
        } else {
            notifySafely(notification)
        }

        if (collectorJob == null) {
            collectorJob = serviceScope.launch {
                UnfollowQueueController.snapshot.collectLatest { snap ->
                    if (!snap.active) {
                        stopSelfGracefully()
                    } else {
                        notifySafely(buildNotification(snap))
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        DebugLogger.log(DebugTag.QUEUE, "Foreground service timeout reached — pausing queue")
        UnfollowQueueController.emitCommand(QueueCommand.PAUSE)
        stopSelfGracefully()
    }

    override fun onDestroy() {
        collectorJob?.cancel()
        collectorJob = null
        serviceScope.cancel()
        isForegroundStarted = false
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        }.onFailure { err ->
            DebugLogger.log(DebugTag.ERROR, "Unable to start foreground service: ${err.message}")
            stopSelf()
        }
    }

    private fun stopSelfGracefully() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        isForegroundStarted = false
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
            enableVibration(false)
            enableLights(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun notifySafely(notification: Notification) {
        runCatching {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(snap: QueueNotificationSnapshot): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when {
            snap.isActionBlocked -> getString(R.string.notif_title_blocked)
            snap.isPaused -> getString(R.string.notif_title_paused)
            !snap.currentUsername.isNullOrBlank() -> getString(R.string.notif_title_user, snap.currentUsername)
            else -> getString(R.string.notif_title_running)
        }

        val detailLine = buildString {
            if (snap.statusText.isNotBlank()) {
                append(snap.statusText)
                append(" • ")
            }
            append(
                getString(
                    R.string.notif_stats_short,
                    snap.unfollowedCount,
                    UnfollowConfig.formatSessionLimit(snap.maxPerSession),
                    snap.skippedCount,
                    snap.remainingCount,
                ),
            )
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_queue)
            .setContentTitle(title)
            .setContentText(detailLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detailLine))
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (snap.cooldownSecondsLeft > 0 && snap.cooldownTotalSeconds > 0) {
            val done = (snap.cooldownTotalSeconds - snap.cooldownSecondsLeft).coerceIn(0, snap.cooldownTotalSeconds)
            builder.setProgress(snap.cooldownTotalSeconds, done, false)
        } else if (snap.isRunning) {
            if (UnfollowConfig.isUnlimitedSession(snap.maxPerSession)) {
                val total = snap.unfollowedCount + snap.remainingCount
                if (total > 0) {
                    builder.setProgress(total, snap.unfollowedCount.coerceIn(0, total), false)
                } else {
                    builder.setProgress(0, 0, false)
                }
            } else {
                builder.setProgress(snap.maxPerSession, snap.unfollowedCount.coerceIn(0, snap.maxPerSession), false)
            }
        } else {
            builder.setProgress(0, 0, false)
        }

        if (snap.isRunning) {
            builder.addAction(
                0,
                getString(R.string.action_pause),
                serviceActionIntent(ACTION_PAUSE, REQ_PAUSE),
            )
        } else {
            builder.addAction(
                0,
                getString(R.string.action_resume),
                serviceActionIntent(ACTION_RESUME, REQ_RESUME),
            )
        }

        builder.addAction(
            0,
            getString(R.string.action_stop),
            serviceActionIntent(ACTION_STOP, REQ_STOP),
        )

        return builder.build()
    }

    private fun serviceActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, UnfollowQueueService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val CHANNEL_ID = "unfollow_queue_channel"
        private const val NOTIFICATION_ID = 4102

        private const val REQ_OPEN_APP = 100
        private const val REQ_PAUSE = 101
        private const val REQ_RESUME = 102
        private const val REQ_STOP = 103

        const val ACTION_START = "com.insta.fellow.action.START_QUEUE_SERVICE"
        const val ACTION_PAUSE = "com.insta.fellow.action.PAUSE_QUEUE"
        const val ACTION_RESUME = "com.insta.fellow.action.RESUME_QUEUE"
        const val ACTION_STOP = "com.insta.fellow.action.STOP_QUEUE"
        const val ACTION_STOP_SERVICE = "com.insta.fellow.action.STOP_QUEUE_SERVICE"

        fun start(context: Context) {
            val intent = Intent(context, UnfollowQueueService::class.java).setAction(ACTION_START)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                DebugLogger.log(DebugTag.ERROR, "Failed to start queue service: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, UnfollowQueueService::class.java).setAction(ACTION_STOP_SERVICE)
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
