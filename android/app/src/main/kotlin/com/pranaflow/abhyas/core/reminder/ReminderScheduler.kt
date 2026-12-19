package com.pranaflow.abhyas.core.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.pranaflow.abhyas.data.models.ReminderSettings
import java.time.ZoneId
import java.time.ZonedDateTime

data class ScheduledReminder(
    val slot: String,
    val hour: Int,
    val minute: Int,
    val triggerAtEpochMillis: Long,
)

/**
 * Offline-first practice reminder scheduler (without Panchang/location dependencies).
 */
object ReminderScheduler {

    private val ALL_SLOTS = listOf("morning", "evening", "bedtime")

    fun computeEnabledReminders(
        settings: ReminderSettings,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
    ): List<ScheduledReminder> = buildList {
        if (settings.morningEnabled) {
            add(
                ScheduledReminder(
                    slot = "morning",
                    hour = settings.morningHour,
                    minute = settings.morningMinute,
                    triggerAtEpochMillis = nextTriggerMillis(settings.morningHour, settings.morningMinute, now),
                ),
            )
        }
        if (settings.eveningEnabled) {
            add(
                ScheduledReminder(
                    slot = "evening",
                    hour = settings.eveningHour,
                    minute = settings.eveningMinute,
                    triggerAtEpochMillis = nextTriggerMillis(settings.eveningHour, settings.eveningMinute, now),
                ),
            )
        }
        if (settings.bedtimeEnabled) {
            add(
                ScheduledReminder(
                    slot = "bedtime",
                    hour = settings.bedtimeHour,
                    minute = settings.bedtimeMinute,
                    triggerAtEpochMillis = nextTriggerMillis(settings.bedtimeHour, settings.bedtimeMinute, now),
                ),
            )
        }
    }

    fun nextTriggerMillis(
        hour: Int,
        minute: Int,
        now: ZonedDateTime,
    ): Long {
        var candidate = now.withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!candidate.isAfter(now)) {
            candidate = candidate.plusDays(1)
        }
        return candidate.toInstant().toEpochMilli()
    }

    /**
     * Synchronizes enabled/disabled local practice reminders with Android [AlarmManager].
     * Uses inexact [AlarmManager.setAndAllowWhileIdle] to stay battery-friendly and avoid
     * privileged exact-alarm permissions.
     */
    fun syncAlarms(
        context: Context,
        settings: ReminderSettings,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val enabledBySlot = computeEnabledReminders(settings, now).associateBy { it.slot }

        for (slot in ALL_SLOTS) {
            val pending = buildPendingIntent(context, slot)
            val scheduled = enabledBySlot[slot]
            if (scheduled != null) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    scheduled.triggerAtEpochMillis,
                    pending,
                )
            } else {
                alarmManager.cancel(pending)
            }
        }
    }

    internal fun requestCodeForSlot(slot: String): Int = when (slot) {
        "morning" -> 5101
        "evening" -> 5102
        "bedtime" -> 5103
        else -> 5199
    }

    private fun buildPendingIntent(context: Context, slot: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_PRACTICE_REMINDER
            putExtra(ReminderReceiver.EXTRA_SLOT, slot)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeForSlot(slot),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
