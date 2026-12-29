package com.forexnews.app.notify

import com.forexnews.app.domain.CalEvent
import com.forexnews.app.domain.Impact
import com.forexnews.app.domain.Settings
import java.time.ZoneId

object NotifyRules {

    fun matches(event: CalEvent, settings: Settings): Boolean {
        val allowedImpacts = settings.notifyImpacts.mapNotNull {
            runCatching { Impact.valueOf(it) }.getOrNull()
        }.toSet()
        if (allowedImpacts.isNotEmpty() && event.impactType !in allowedImpacts) return false
        if (settings.notifyCurrencies.isNotEmpty() && event.country !in settings.notifyCurrencies) {
            return false
        }
        return true
    }

    fun zone(settings: Settings): ZoneId = settings.zone
}
