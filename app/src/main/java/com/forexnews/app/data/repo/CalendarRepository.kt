package com.forexnews.app.data.repo

import com.forexnews.app.data.remote.CalendarHtmlParser
import com.forexnews.app.data.remote.FfWeekEvent
import com.forexnews.app.data.remote.ForexFactoryApi
import com.forexnews.app.data.store.ContentStore
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.CalEvent
import com.forexnews.app.domain.Impact
import com.forexnews.app.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

class CalendarRepository(
    private val api: ForexFactoryApi,
    private val store: ContentStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _events = MutableStateFlow<List<CalEvent>>(emptyList())
    val events: StateFlow<List<CalEvent>> = _events.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _lastUpdated = MutableStateFlow(0L)
    val lastUpdated: StateFlow<Long> = _lastUpdated.asStateFlow()

    init {
        scope.launch {
            _events.value = store.loadEvents()
            _lastUpdated.value = store.loadLastUpdated()
        }
    }

    /** Pulls the official weekly export and rebuilds the alert schedule. */
    suspend fun refresh(): Result<Int> = withContext(Dispatchers.IO) {
        _loading.value = true
        _error.value = null
        try {
            val raw = api.fetchWeekJson()
            val parsed = raw.mapNotNull { it.toEvent() }
            if (parsed.isEmpty()) throw IllegalStateException("No events in the calendar export")

            _events.value = parsed.sortedBy { it.epochMillis }
            store.saveEvents(_events.value)
            _lastUpdated.value = System.currentTimeMillis()
            store.saveLastUpdated(_lastUpdated.value)
            reschedule()
            Result.success(parsed.size)
        } catch (t: Throwable) {
            _error.value = t.message ?: "Could not refresh the calendar"
            Result.failure(t)
        } finally {
            _loading.value = false
        }
    }

    /** Loads a specific day from the HTML day page (for days outside this week). */
    suspend fun loadDay(dayStartMillis: Long, zone: ZoneId): Result<Int> = withContext(Dispatchers.IO) {
        val param = TimeUtils.ffDayParam(dayStartMillis, zone)
        val url = ForexFactoryApi.CALENDAR_DAY_URL + param
        val html = api.fetchHtml(url) ?: ServiceLocator.webView.fetch(url)
        if (html == null) {
            return@withContext Result.failure(
                IllegalStateException("That day is blocked by the site; showing the cached week")
            )
        }
        val parsed = CalendarHtmlParser.parse(html, param)
        if (parsed.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No events found for that day"))
        }
        val merged = _events.value.associateBy { it.id }.toMutableMap()
        for (event in parsed) merged[event.id] = event
        _events.value = merged.values.sortedBy { it.epochMillis }
        store.saveEvents(_events.value)
        reschedule()
        Result.success(parsed.size)
    }

    private suspend fun reschedule() {
        runCatching { ServiceLocator.scheduler.rescheduleAll() }
    }

    private fun FfWeekEvent.toEvent(): CalEvent? {
        val millis = TimeUtils.parseIsoOffset(date) ?: return null
        val title = title.trim()
        val country = country.trim().uppercase()
        if (title.isEmpty() || country.isEmpty()) return null
        return CalEvent(
            id = "$country|$millis|${title.hashCode()}",
            title = title,
            country = country,
            epochMillis = millis,
            impact = Impact.fromFf(impact).name,
            forecast = forecast,
            previous = previous
        )
    }
}
