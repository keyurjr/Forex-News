package com.forexnews.app.ui.settings

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forexnews.app.BuildConfig
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.Settings
import com.forexnews.app.domain.ThemeMode
import com.forexnews.app.ui.components.SectionHeader
import com.forexnews.app.ui.components.flagEmoji
import kotlinx.coroutines.launch

private val IMPACT_OPTIONS = listOf("HIGH", "MEDIUM", "LOW")
private val CURRENCY_OPTIONS = listOf("USD", "EUR", "JPY", "GBP", "CHF", "CAD", "AUD", "NZD", "CNY")

private val TIME_ZONES = listOf(
    "" to "Device default",
    "UTC" to "UTC",
    "America/New_York" to "New York (ET)",
    "America/Chicago" to "Chicago (CT)",
    "America/Los_Angeles" to "Los Angeles (PT)",
    "Europe/London" to "London",
    "Europe/Berlin" to "Berlin / Frankfurt",
    "Asia/Kolkata" to "India (IST)",
    "Asia/Dubai" to "Dubai",
    "Asia/Tokyo" to "Tokyo",
    "Australia/Sydney" to "Sydney"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val settings by ServiceLocator.settings.settings
        .collectAsStateWithLifecycle(initialValue = Settings())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val alarmManager = context.getSystemService(AlarmManager::class.java)

    var showTimeZoneDialog by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var repoInput by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }

    fun update(transform: (Settings) -> Settings) {
        scope.launch { ServiceLocator.settings.update(transform(settings)) }
    }

    val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // ---------------------------------------------------------- Appearance
        SectionHeader("Appearance")
        Text(
            text = "Theme",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThemeMode.entries.forEach { mode ->
                val selected = settings.themeMode == mode
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { update { it.copy(themeMode = mode) } }
                ) {
                    Text(
                        text = when (mode) {
                            ThemeMode.SYSTEM -> "System"
                            ThemeMode.LIGHT -> "Light"
                            ThemeMode.DARK -> "Dark"
                        },
                        modifier = Modifier.padding(vertical = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        SwitchRow(
            title = "Pure black (AMOLED)",
            subtitle = "Deep black surfaces in dark theme",
            checked = settings.pureBlack,
            onChange = { value -> update { it.copy(pureBlack = value) } }
        )

        // ------------------------------------------------------- Notifications
        SectionHeader("Notifications")
        SwitchRow(
            title = "Enable alerts",
            subtitle = "Master switch for all event notifications",
            checked = settings.notificationsEnabled,
            onChange = { value -> update { it.copy(notificationsEnabled = value) } }
        )

        if (settings.notificationsEnabled) {
            if (!exactAllowed) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Exact alarms are blocked. Alerts may be delayed.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        }) {
                            Text("Allow exact alarms")
                        }
                    }
                }
            }

            Text(
                text = "Notify me for these impacts",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IMPACT_OPTIONS.forEach { impact ->
                    val selected = impact in settings.notifyImpacts
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            update {
                                val next = it.notifyImpacts.toMutableSet()
                                if (selected) next.remove(impact) else next.add(impact)
                                it.copy(notifyImpacts = next.toList())
                            }
                        }
                    ) {
                        Text(
                            text = impact.lowercase().replaceFirstChar { c -> c.uppercase() },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = "Currencies (empty = all)",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CURRENCY_OPTIONS.take(5).forEach { currency ->
                    CurrencyFilterChip(
                        currency = currency,
                        selected = currency in settings.notifyCurrencies,
                        onClick = {
                            update {
                                val next = it.notifyCurrencies.toMutableSet()
                                if (currency in next) next.remove(currency) else next.add(currency)
                                it.copy(notifyCurrencies = next.toList())
                            }
                        }
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CURRENCY_OPTIONS.drop(5).forEach { currency ->
                    CurrencyFilterChip(
                        currency = currency,
                        selected = currency in settings.notifyCurrencies,
                        onClick = {
                            update {
                                val next = it.notifyCurrencies.toMutableSet()
                                if (currency in next) next.remove(currency) else next.add(currency)
                                it.copy(notifyCurrencies = next.toList())
                            }
                        }
                    )
                }
            }

            Text(
                text = "Remind me before each event",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp)
            )
            LeadTimesEditor(
                leads = settings.leadMinutes,
                onRemove = { lead ->
                    update { it.copy(leadMinutes = it.leadMinutes - lead) }
                },
                onAdd = { lead ->
                    update {
                        if (lead in it.leadMinutes) it else it.copy(leadMinutes = (it.leadMinutes + lead).sortedDescending())
                    }
                }
            )

            SwitchRow(
                title = "Daily red-folder briefing",
                subtitle = "A morning summary of today's high-impact events",
                checked = settings.dailyBriefEnabled,
                onChange = { value -> update { it.copy(dailyBriefEnabled = value) } }
            )
            SettingRow(
                title = "Briefing time",
                subtitle = String.format(
                    java.util.Locale.US,
                    "%02d:%02d",
                    settings.dailyBriefHour,
                    settings.dailyBriefMinute
                ),
                onClick = { showTimePicker = true }
            )

            OutlinedButton(
                onClick = { ServiceLocator.notifier.testNotification() },
                modifier = Modifier
                    .padding(start = 16.dp, top = 8.dp)
            ) {
                Text("Send test notification")
            }

            SettingRow(
                title = "Battery optimisation",
                subtitle = "Exempt the app so alerts are never delayed",
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                SystemSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }.onFailure {
                        Toast.makeText(context, "Not supported on this device", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        // ------------------------------------------------------------- General
        SectionHeader("General")
        Text(
            text = "Default tab",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("calendar", "news", "feeds", "settings").forEach { tab ->
                val selected = settings.defaultTab == tab
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { update { it.copy(defaultTab = tab) } }
                ) {
                    Text(
                        text = tab.replaceFirstChar { c -> c.uppercase() },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        fontSize = 12.sp,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        SettingRow(
            title = "Display timezone",
            subtitle = TIME_ZONES.firstOrNull { it.first == settings.timeZoneId }?.second
                ?: settings.timeZoneId.ifBlank { "Device default" },
            onClick = { showTimeZoneDialog = true }
        )
        SwitchRow(
            title = "Refresh on open",
            subtitle = "Fetch the latest calendar and news when the app opens",
            checked = settings.refreshOnOpen,
            onChange = { value -> update { it.copy(refreshOnOpen = value) } }
        )
        SettingRow(
            title = "Clear cache",
            subtitle = "Delete cached calendar, news and feeds",
            onClick = { showClearConfirm = true }
        )

        // --------------------------------------------------------------- About
        SectionHeader("About")
        Text(
            text = "Forex News · version ${BuildConfig.APP_VERSION}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        OutlinedTextField(
            value = repoInput,
            onValueChange = { repoInput = it },
            label = { Text("GitHub owner/repo") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
        Button(
            onClick = { update { it.copy(githubRepo = repoInput.trim()) } },
            modifier = Modifier.padding(start = 16.dp)
        ) {
            Text("Save repo")
        }
        OutlinedButton(
            onClick = {
                checkingUpdate = true
                updateMessage = null
                scope.launch {
                    val repo = settings.githubRepo.ifBlank { BuildConfig.GITHUB_REPO }
                    val release = ServiceLocator.gitHub.latestRelease(repo)
                    checkingUpdate = false
                    updateMessage = if (release == null) {
                        "Could not check. Set your GitHub owner/repo first."
                    } else {
                        val current = BuildConfig.APP_VERSION
                        val latest = release.tagName.removePrefix("v")
                        if (latest.equals(current, ignoreCase = true)) {
                            "You are on the latest version ($current)."
                        } else {
                            "New version available: ${release.tagName}\n${release.htmlUrl}"
                        }
                    }
                }
            },
            enabled = !checkingUpdate,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp)
        ) {
            Text(if (checkingUpdate) "Checking…" else "Check for updates")
        }
        updateMessage?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
    }

    if (showTimeZoneDialog) {
        AlertDialog(
            onDismissRequest = { showTimeZoneDialog = false },
            title = { Text("Display timezone") },
            text = {
                Column {
                    TIME_ZONES.forEach { (id, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    update { it.copy(timeZoneId = id) }
                                    showTimeZoneDialog = false
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (settings.timeZoneId == id) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeZoneDialog = false }) { Text("Close") }
            }
        )
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = settings.dailyBriefHour,
            initialMinute = settings.dailyBriefMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Briefing time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    update { it.copy(dailyBriefHour = state.hour, dailyBriefMinute = state.minute) }
                    showTimePicker = false
                }) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear cache?") },
            text = { Text("Cached calendar, news and feed items will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    scope.launch {
                        ServiceLocator.store.clearAll()
                        Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CurrencyFilterChip(currency: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = flagEmoji(currency), fontSize = 12.sp)
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = currency,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LeadTimesEditor(
    leads: List<Int>,
    onRemove: (Int) -> Unit,
    onAdd: (Int) -> Unit
) {
    var newLead by remember { mutableStateOf("") }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leads.forEach { lead ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (lead >= 60 && lead % 60 == 0) "${lead / 60}h"
                            else if (lead >= 60) "${lead / 60}h ${lead % 60}m"
                            else "${lead}m",
                            fontSize = 12.sp
                        )
                        TextButton(onClick = { onRemove(lead) }) {
                            Text("✕", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newLead,
                onValueChange = { value -> newLead = value.filter { it.isDigit() }.take(4) },
                label = { Text("Minutes before") },
                singleLine = true,
                modifier = Modifier.width(160.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    newLead.toIntOrNull()?.let { value ->
                        if (value in 1..1440) {
                            onAdd(value)
                            newLead = ""
                        }
                    }
                },
                enabled = newLead.toIntOrNull()?.let { it in 1..1440 } == true
            ) {
                Text("Add")
            }
        }
    }
}
