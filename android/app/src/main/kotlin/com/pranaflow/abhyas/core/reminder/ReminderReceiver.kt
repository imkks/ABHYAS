package com.pranaflow.abhyas.core.reminder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.pranaflow.abhyas.MainActivity
import com.pranaflow.abhyas.R
import com.pranaflow.abhyas.data.repositories.UserRepository
import com.pranaflow.abhyas.data.store.DataStoreKeyValueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Receives scheduled local practice reminders and posts a calm, non-urgent notification
 * opening [MainActivity], then schedules the next day's occurrence.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_PRACTICE_REMINDER) return
        val slot = intent.getStringExtra(EXTRA_SLOT) ?: "morning"

        postNotification(context, slot)

        // Reschedule the next day's reminder cleanly from persisted settings
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = UserRepository(DataStoreKeyValueStore(context.applicationContext))
                val settings = repo.loadReminderSettings()
                ReminderScheduler.syncAlarms(context.applicationContext, settings)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postNotification(context: Context, slot: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            ReminderScheduler.requestCodeForSlot(slot),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val isMorning = slot == "morning"
        val title = context.getString(
            if (isMorning) R.string.reminder_morning_title else R.string.reminder_night_title,
        )
        val body = context.getString(
            if (isMorning) R.string.reminder_morning_body else R.string.reminder_night_body,
        )

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(ReminderScheduler.requestCodeForSlot(slot), notification)
    }

    companion object {
        const val ACTION_PRACTICE_REMINDER = "com.pranaflow.abhyas.ACTION_PRACTICE_REMINDER"
        const val EXTRA_SLOT = "slot"
        private const val CHANNEL_ID = "practice_reminders"
    }
}
