package com.forexnews.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.forexnews.app.MainActivity
import com.forexnews.app.R
import com.forexnews.app.domain.CalEvent
import com.forexnews.app.ui.components.flagEmoji
import com.forexnews.app.util.TimeUtils
import java.time.ZoneId

class Notifier(private val context: Context) {

    fun notifyEvent(
        event: CalEvent,
        leadMinutes: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val title = "${flagEmoji(event.country)} ${event.country} · ${event.title}"
        val time = TimeUtils.formatTime(event.epochMillis, zone)
        val whenText = when {
            leadMinutes >= 60 && leadMinutes % 60 == 0 -> "in ${leadMinutes / 60} h · $time"
            leadMinutes >= 60 -> "in ${leadMinutes / 60} h ${leadMinutes % 60} m · $time"
            else -> "in $leadMinutes min · $time"
        }
        val details = listOfNotNull(
            event.actual.takeIf { it.isNotBlank() }?.let { "Actual $it" },
            event.forecast.takeIf { it.isNotBlank() }?.let { "Forecast $it" },
            event.previous.takeIf { it.isNotBlank() }?.let { "Previous $it" }
        ).joinToString("  ·  ")

        val tapIntent = PendingIntent.getActivity(
            context,
            (event.id + "|" + leadMinutes).hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val text = if (details.isBlank()) whenText else "$whenText\n$details"
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_forex)
            .setContentTitle(title)
            .setContentText(whenText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(tapIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(notificationId(event.id, leadMinutes), notification)
        }
    }

    fun notifyDailyBriefing(events: List<CalEvent>, zone: ZoneId) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val title = when {
            events.isEmpty() -> "No red-folder events today"
            events.size == 1 -> "1 red-folder event today"
            else -> "${events.size} red-folder events today"
        }
        val style = NotificationCompat.InboxStyle()
        events.take(6).forEach {
            style.addLine(
                "${TimeUtils.formatTime(it.epochMillis, zone)}  ${it.country}  ${it.title}"
            )
        }
        if (events.size > 6) style.addLine("…and ${events.size - 6} more")
        val summary = when {
            events.isEmpty() -> "Enjoy the quiet day."
            else -> "${events.first().country} · ${events.first().title}"
        }

        val tapIntent = PendingIntent.getActivity(
            context,
            DAILY_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_stat_forex)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(tapIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(DAILY_NOTIFICATION_ID, notification)
        }
    }

    fun testNotification() {
        val sample = CalEvent(
            id = "TEST",
            title = "Test alert — settings are working",
            country = "USD",
            epochMillis = System.currentTimeMillis() + 10 * 60_000L,
            impact = "HIGH",
            forecast = "0.3%",
            previous = "0.2%"
        )
        notifyEvent(sample, 10)
    }

    companion object {
        const val CHANNEL_ALERTS = "impact_alerts"
        const val CHANNEL_DAILY = "daily_briefing"
        const val DAILY_NOTIFICATION_ID = 1001

        fun notificationId(eventId: String, leadMinutes: Int): Int =
            eventId.hashCode() * 31 + leadMinutes

        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALERTS,
                    "Impact alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "High-impact events before they release"
                    enableVibration(true)
                }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_DAILY,
                    "Daily briefing",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Your scheduled summary of today's red-folder events"
                }
            )
        }
    }
}
