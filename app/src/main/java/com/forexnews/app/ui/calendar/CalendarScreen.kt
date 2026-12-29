package com.forexnews.app.ui.calendar

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forexnews.app.data.remote.ForexFactoryApi
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.CalEvent
import com.forexnews.app.domain.Impact
import com.forexnews.app.domain.Settings
import com.forexnews.app.ui.components.EmptyState
import com.forexnews.app.ui.components.ErrorBanner
import com.forexnews.app.ui.components.FlagBadge
import com.forexnews.app.ui.components.ImpactBar
import com.forexnews.app.ui.components.ValueChip
import com.forexnews.app.ui.components.VolatilityBars
import com.forexnews.app.util.TimeUtils
import com.forexnews.app.util.openInBrowser
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

private sealed interface Item {
    val key: String
    data class Header(val day: Long, val count: Int) : Item {
        override val key: String get() = "header_$day"
    }
    data class EventRow(val event: CalEvent) : Item {
        override val key: String get() = event.id
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen() {
    val repository = ServiceLocator.calendar
    val events by repository.events.collectAsStateWithLifecycle(initialValue = emptyList())
    val loading by repository.loading.collectAsStateWithLifecycle(initialValue = false)
    val error by repository.error.collectAsStateWithLifecycle(initialValue = null)
    val lastUpdated by repository.lastUpdated.collectAsStateWithLifecycle(initialValue = 0L)
    val settings by ServiceLocator.settings.settings
        .collectAsStateWithLifecycle(initialValue = Settings())

    val zone = settings.zone
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedDay by remember {
        mutableStateOf(TimeUtils.startOfDay(System.currentTimeMillis(), zone))
    }
    var impactFilter by remember { mutableStateOf("ALL") }
    var currencyFilter by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selectedEvent by remember { mutableStateOf<CalEvent?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val week = remember(zone) { TimeUtils.weekDates(zone) }
    val currencies = remember(events) {
        listOf("ALL") + events.map { it.country }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val dayCounts = remember(events, zone) {
        events.groupBy { TimeUtils.startOfDay(it.epochMillis, zone) }.mapValues { it.value.size }
    }

    val groups = remember(events, week, impactFilter, currencyFilter, query, zone) {
        week.map { day ->
            day to events.filter { event ->
                TimeUtils.isSameDay(event.epochMillis, day, zone) &&
                    (impactFilter == "ALL" || event.impact == impactFilter) &&
                    (currencyFilter == "ALL" || event.country == currencyFilter) &&
                    (query.isBlank() ||
                        event.title.contains(query, ignoreCase = true) ||
                        event.country.contains(query, ignoreCase = true))
            }.sortedBy { it.epochMillis }
        }
    }

    val flat = remember(groups) {
        groups.flatMap { (day, dayEvents) ->
            listOf<Item>(Item.Header(day, dayEvents.size)) + dayEvents.map { Item.EventRow(it) }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(selectedDay, flat.size) {
        val index = flat.indexOfFirst {
            it is Item.Header && TimeUtils.isSameDay((it as Item.Header).day, selectedDay, zone)
        }
        if (index >= 0) listState.animateScrollToItem(index)
    }

    PullToRefreshBox(
        isRefreshing = loading,
        onRefresh = { scope.launch { repository.refresh() } },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CalendarHeader(
                lastUpdated = lastUpdated,
                onRefresh = { scope.launch { repository.refresh() } },
                onSearch = { showSearch = !showSearch },
                onFilter = { showDatePicker = true }
            )

            if (showSearch) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search events or currencies") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            WeekStrip(
                week = week,
                selectedDay = selectedDay,
                dayCounts = dayCounts,
                zone = zone,
                onSelect = { day ->
                    selectedDay = day
                    if (day !in week) {
                        scope.launch { repository.loadDay(day, zone) }
                    }
                }
            )

            ImpactFilterRow(
                selected = impactFilter,
                onSelect = { impactFilter = it }
            )

            CurrencyFilterRow(
                currencies = currencies,
                selected = currencyFilter,
                onSelect = { currencyFilter = it }
            )

            if (error != null) {
                ErrorBanner(error!!)
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (events.isEmpty() && !loading) {
                    EmptyState(
                        icon = Icons.Filled.CalendarMonth,
                        title = "No events cached",
                        subtitle = "Pull down to refresh the economic calendar."
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(flat, key = { it.key }) { item ->
                            when (item) {
                                is Item.Header -> DayHeader(item.day, item.count, zone)
                                is Item.EventRow -> EventRow(item.event, zone) { selectedEvent = item.event }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedEvent?.let { event ->
        EventDetailSheet(event = event, zone = zone, onDismiss = { selectedEvent = null })
    }

    if (showDatePicker) {
        val init = Instant.ofEpochMilli(selectedDay).atZone(zone)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                showDatePicker = false
                val chosen = java.time.LocalDate.of(year, month + 1, dayOfMonth)
                    .atStartOfDay(zone).toInstant().toEpochMilli()
                selectedDay = chosen
                if (chosen !in week) {
                    scope.launch { repository.loadDay(chosen, zone) }
                }
            },
            init.year, init.monthValue - 1, init.dayOfMonth
        ).apply {
            setOnDismissListener { showDatePicker = false }
            show()
        }
    }
}

@Composable
private fun CalendarHeader(
    lastUpdated: Long,
    onRefresh: () -> Unit,
    onSearch: () -> Unit,
    onFilter: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Economic Calendar",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            if (lastUpdated > 0) {
                Text(
                    text = "Updated ${TimeUtils.relative(lastUpdated)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onSearch) {
            Icon(Icons.Filled.Search, contentDescription = "Search")
        }
        IconButton(onClick = onFilter) {
            Icon(Icons.Filled.CalendarMonth, contentDescription = "Go to date")
        }
        IconButton(onClick = onRefresh) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
        }
    }
}

@Composable
private fun WeekStrip(
    week: List<Long>,
    selectedDay: Long,
    dayCounts: Map<Long, Int>,
    zone: ZoneId,
    onSelect: (Long) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(week, key = { it }) { day ->
            val selected = TimeUtils.isSameDay(day, selectedDay, zone)
            val count = dayCounts[day] ?: 0
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .clickable { onSelect(day) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = TimeUtils.dayOfWeekShort(day, zone),
                    fontSize = 11.sp,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = TimeUtils.dayOfMonth(day, zone),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (count > 0) "$count" else "–",
                    fontSize = 10.sp,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ImpactFilterRow(selected: String, onSelect: (String) -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val options = listOf("ALL", "HIGH", "MEDIUM", "LOW", "HOLIDAY")
        items(options) { option ->
            val isSelected = option == selected
            val color = if (option == "ALL") MaterialTheme.colorScheme.primary
            else Color(Impact.valueOf(option).argb)
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isSelected) color else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable { onSelect(option) }
            ) {
                Text(
                    text = if (option == "ALL") "All impacts" else Impact.valueOf(option).label,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) Color(0xFF0E1116) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CurrencyFilterRow(
    currencies: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(currencies) { currency ->
            val isSelected = currency == selected
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.clickable { onSelect(currency) }
            ) {
                Text(
                    text = currency,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DayHeader(day: Long, count: Int, zone: ZoneId) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = TimeUtils.formatDateFull(day, zone),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "$count event" + if (count == 1) "" else "s",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EventRow(event: CalEvent, zone: ZoneId, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = TimeUtils.formatTime(event.epochMillis, zone),
            modifier = Modifier.width(48.dp),
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ImpactBar(event.impactType)
        Spacer(modifier = Modifier.width(10.dp))
        FlagBadge(event.country)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ValueChip("F", event.forecast)
                ValueChip("P", event.previous)
                ValueChip("A", event.actual)
            }
        }
        VolatilityBars(event.volatility)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventDetailSheet(event: CalEvent, zone: ZoneId, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlagBadge(event.country)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "${event.country} · ${event.impactType.label} impact",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(event.impactType.argb)
                    )
                    Text(
                        text = TimeUtils.formatDateTime(event.epochMillis, zone),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(text = event.title, style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(14.dp))
            DetailRow("Actual", event.actual)
            DetailRow("Forecast", event.forecast)
            DetailRow("Previous", event.previous)
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    val et = ZoneId.of("America/New_York")
                    val url = ForexFactoryApi.CALENDAR_DAY_URL +
                        TimeUtils.ffDayParam(event.epochMillis, et)
                    openInBrowser(context, url)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open on Forex Factory")
            }
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(90.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = FontFamily.Monospace
        )
    }
}
