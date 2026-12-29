package com.forexnews.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.forexnews.app.data.store.ContentStore
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.CalEvent
import com.forexnews.app.domain.Settings
import java.util.Calendar

/**
 * Schedules exact, wake-up alarms for every matching event and lead time, and
 * keeps the daily briefing alarm on a rolling 24-hour cycle.
 *
 * The WorkManager safety net re-runs this and catches anything an exact alarm
 * missed, so a single notification should not be lost.
 */
class AlertScheduler(
    private val context: Context,
    private val store: ContentStore
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    suspend fun rescheduleAll() {
        val settings = ServiceLocator.settings.current()
        if (!settings.notificationsEnabled) {
            cancelAll()
            return
        }

        val now = System.currentTimeMillis()
        val events = store.loadEvents()
        val fresh = HashSet<String>()

        for (event in events) {
            if (!NotifyRules.matches(event, settings)) continue
            for (lead in settings.leadMinutes) {
                val at = event.epochMillis - lead * 60_000L
                if (at <= now) continue
                fresh.add("${event.id}|$lead")
                scheduleEventAlarm(event, lead, at)
            }
        }

        cancelStaleAlarms(fresh)
        store.saveScheduled(fresh)
        scheduleDailyBriefing(settings, now)
    }

    private fun scheduleEventAlarm(event: CalEvent, leadMinutes: Int, at: Long) {
        val intent = Intent(context, AlertReceiver::class.java).apply {
            action = AlertReceiver.ACTION
            data = android.net.Uri.parse("forexnews://alert/${event.id}/$leadMinutes")
            putExtra(AlertReceiver.EXTRA_EVENT_ID, event.id)
            putExtra(AlertReceiver.EXTRA_TITLE, event.title)
            putExtra(AlertReceiver.EXTRA_COUNTRY, event.country)
            putExtra(AlertReceiver.EXTRA_TIME, event.epochMillis)
            putExtra(AlertReceiver.EXTRA_IMPACT, event.impact)
            putExtra(AlertReceiver.EXTRA_FORECAST, event.forecast)
            putExtra(AlertReceiver.EXTRA_PREVIOUS, event.previous)
            putExtra(AlertReceiver.EXTRA_ACTUAL, event.actual)
            putExtra(AlertReceiver.EXTRA_LEAD, leadMinutes)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode(event.id, leadMinutes),
            intent,
            pendingFlags()
        )
        if (canUseExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    private fun scheduleDailyBriefing(settings: Settings, now: Long) {
        val intent = Intent(context, DailyBriefReceiver::class.java).apply {
            action = DailyBriefReceiver.ACTION
        }
        val pending = PendingIntent.getBroadcast(
            context,
            DAILY_REQUEST_CODE,
            intent,
            pendingFlags()
        )
        if (!settings.dailyBriefEnabled) {
            alarmManager.cancel(pending)
            return
        }
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, settings.dailyBriefHour)
            set(Calendar.MINUTE, settings.dailyBriefMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= now) calendar.add(Calendar.DAY_OF_YEAR, 1)

        if (canUseExact()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pending
            )
        }
    }

    private suspend fun cancelStaleAlarms(fresh: Set<String>) {
        val previous = store.loadScheduled()
        for (key in previous - fresh) {
            val parts = key.split("|", limit = 2)
            val id = parts.getOrNull(0) ?: continue
            val lead = parts.getOrNull(1)?.toIntOrNull() ?: continue
            cancelAlarm(id, lead)
        }
    }

    private suspend fun cancelAll() {
        val previous = store.loadScheduled()
        for (key in previous) {
            val parts = key.split("|", limit = 2)
            val id = parts.getOrNull(0) ?: continue
            val lead = parts.getOrNull(1)?.toIntOrNull() ?: continue
            cancelAlarm(id, lead)
        }
        store.saveScheduled(emptySet())

        val daily = PendingIntent.getBroadcast(
            context,
            DAILY_REQUEST_CODE,
            Intent(context, DailyBriefReceiver::class.java).apply { action = DailyBriefReceiver.ACTION },
            pendingFlags()
        )
        alarmManager.cancel(daily)
    }

    private fun cancelAlarm(eventId: String, leadMinutes: Int) {
        val intent = Intent(context, AlertReceiver::class.java).apply {
            action = AlertReceiver.ACTION
            data = android.net.Uri.parse("forexnews://alert/$eventId/$leadMinutes")
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode(eventId, leadMinutes),
            intent,
            pendingFlags()
        )
        alarmManager.cancel(pending)
    }

    private fun canUseExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun pendingFlags(): Int =
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun requestCode(eventId: String, leadMinutes: Int): Int =
        (eventId + "|" + leadMinutes).hashCode()

    companion object {
        const val DAILY_REQUEST_CODE = 4001
    }
}
