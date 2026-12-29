package com.forexnews.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.CalEvent
import com.forexnews.app.domain.Impact
import com.forexnews.app.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Fires the actual notification for a scheduled event. */
class AlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val id = intent.getStringExtra(EXTRA_EVENT_ID) ?: return
        val lead = intent.getIntExtra(EXTRA_LEAD, 0)
        val key = "$id|$lead"
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = ServiceLocator.store
                if (key in store.loadNotified()) return@launch

                val settings = ServiceLocator.settings.current()
                if (!settings.notificationsEnabled) return@launch

                val event = CalEvent(
                    id = id,
                    title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                    country = intent.getStringExtra(EXTRA_COUNTRY).orEmpty(),
                    epochMillis = intent.getLongExtra(EXTRA_TIME, 0L),
                    impact = intent.getStringExtra(EXTRA_IMPACT) ?: "LOW",
                    forecast = intent.getStringExtra(EXTRA_FORECAST).orEmpty(),
                    previous = intent.getStringExtra(EXTRA_PREVIOUS).orEmpty(),
                    actual = intent.getStringExtra(EXTRA_ACTUAL).orEmpty()
                )
                if (event.title.isBlank()) return@launch

                ServiceLocator.notifier.notifyEvent(event, lead, settings.zone)
                store.saveNotified(store.loadNotified() + key)
            } catch (_: Throwable) {
                // Never crash the receiver; the safety net will retry.
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.forexnews.app.action.ALERT"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_COUNTRY = "country"
        const val EXTRA_TIME = "time"
        const val EXTRA_IMPACT = "impact"
        const val EXTRA_FORECAST = "forecast"
        const val EXTRA_PREVIOUS = "previous"
        const val EXTRA_ACTUAL = "actual"
        const val EXTRA_LEAD = "lead"
    }
}

/** Posts the scheduled morning summary, then rolls the alarm to tomorrow. */
class DailyBriefReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = ServiceLocator.settings.current()
                if (settings.notificationsEnabled && settings.dailyBriefEnabled) {
                    val zone = settings.zone
                    val today = TimeUtils.startOfDay(System.currentTimeMillis(), zone)
                    val end = today + 24 * 60 * 60_000L
                    val highImpact = ServiceLocator.store.loadEvents()
                        .filter {
                            it.impactType == Impact.HIGH && it.epochMillis in today until end
                        }
                        .sortedBy { it.epochMillis }
                    ServiceLocator.notifier.notifyDailyBriefing(highImpact, zone)
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { ServiceLocator.scheduler.rescheduleAll() }
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.forexnews.app.action.DAILY_BRIEF"
    }
}

/** Restores every alarm after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Re-arm from the cached calendar immediately; the safety-net worker
                // performs the network refresh (goAsync() has a short time budget).
                NotificationWorker.enqueue(context)
                runCatching { ServiceLocator.scheduler.rescheduleAll() }
            } catch (_: Throwable) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
