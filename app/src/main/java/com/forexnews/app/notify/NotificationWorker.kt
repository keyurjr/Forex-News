package com.forexnews.app.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.forexnews.app.di.ServiceLocator
import java.util.concurrent.TimeUnit

/**
 * Safety net for notifications.
 *
 * Exact alarms are the primary delivery mechanism. This worker runs every 15
 * minutes, refreshes the calendar, re-arms any missing alarms and posts any
 * alert whose window has arrived but which has not been shown yet. It is what
 * makes "never miss a notification" realistic even when an OEM kills an alarm.
 */
class NotificationWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repository = ServiceLocator.calendar
        runCatching { repository.refresh() }

        val settings = ServiceLocator.settings.current()
        if (!settings.notificationsEnabled) {
            runCatching { ServiceLocator.scheduler.rescheduleAll() }
            return Result.success()
        }

        val events = repository.events.value
        val store = ServiceLocator.store
        val notified = HashSet(store.loadNotified())
        val now = System.currentTimeMillis()
        var changed = false

        for (event in events) {
            if (!NotifyRules.matches(event, settings)) continue
            for (lead in settings.leadMinutes) {
                val at = event.epochMillis - lead * 60_000L
                val key = "${event.id}|$lead"
                if (key in notified) continue
                val windowEnd = event.epochMillis + 10 * 60_000L
                if (now >= at && now <= windowEnd) {
                    runCatching {
                        ServiceLocator.notifier.notifyEvent(event, lead, settings.zone)
                    }
                    notified += key
                    changed = true
                }
            }
        }

        if (changed) store.saveNotified(notified)
        runCatching { ServiceLocator.scheduler.rescheduleAll() }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "forex_news_safety_net"

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<NotificationWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
