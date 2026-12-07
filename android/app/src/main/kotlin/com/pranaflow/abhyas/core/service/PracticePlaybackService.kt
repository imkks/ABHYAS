package com.pranaflow.abhyas.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.pranaflow.abhyas.MainActivity
import com.pranaflow.abhyas.R

/**
 * Foreground media-playback service holding a partial wake lock while a practice or Dhyan session
 * is active, keeping timers and audio cues accurate even with the screen off (NFR-02).
 */
class PracticePlaybackService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PranaFlow:PracticePlayback",
        ).apply { setReferenceCounted(false) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isPaused = intent?.getBooleanExtra(EXTRA_IS_PAUSED, false) ?: false
        val sessionTitle = intent?.getStringExtra(EXTRA_SESSION_TITLE)
        startForeground(NOTIFICATION_ID, createNotification(sessionTitle, isPaused))
        if (isPaused) {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } else if (wakeLock?.isHeld != true) {
            wakeLock?.acquire(60 * 60 * 1000L) // Safety 60-min max timeout
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        wakeLock = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.practice_playback_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun createNotification(sessionTitle: String?, isPaused: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PLAYER, true)
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = sessionTitle?.takeIf { it.isNotBlank() } ?: getString(R.string.app_name)
        val text = if (isPaused) {
            getString(R.string.practice_playback_paused)
        } else {
            getString(R.string.practice_playback_notification)
        }
        val builder = Notification.Builder(this, CHANNEL_ID)
        return builder
            .setSmallIcon(if (isPaused) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "practice_playback"
        private const val NOTIFICATION_ID = 4102
        const val EXTRA_OPEN_PLAYER = "com.pranaflow.abhyas.EXTRA_OPEN_PLAYER"
        private const val EXTRA_SESSION_TITLE = "com.pranaflow.abhyas.EXTRA_SESSION_TITLE"
        private const val EXTRA_IS_PAUSED = "com.pranaflow.abhyas.EXTRA_IS_PAUSED"

        fun start(context: Context, sessionTitle: String? = null, isPaused: Boolean = false) {
            val intent = Intent(context, PracticePlaybackService::class.java).apply {
                putExtra(EXTRA_SESSION_TITLE, sessionTitle)
                putExtra(EXTRA_IS_PAUSED, isPaused)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PracticePlaybackService::class.java))
        }
    }
}
