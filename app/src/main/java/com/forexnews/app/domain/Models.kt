package com.forexnews.app.domain

import kotlinx.serialization.Serializable
import java.time.ZoneId

/** Forex Factory impact levels. The site calls high-impact events "red folder" news. */
enum class Impact {
    HIGH, MEDIUM, LOW, HOLIDAY;

    companion object {
        fun fromFf(raw: String?): Impact = when (raw?.trim()?.lowercase()) {
            "high", "red" -> HIGH
            "medium", "orange" -> MEDIUM
            "low", "yellow" -> LOW
            "holiday", "gray", "grey" -> HOLIDAY
            else -> LOW
        }
    }

    val label: String
        get() = when (this) {
            HIGH -> "High"
            MEDIUM -> "Medium"
            LOW -> "Low"
            HOLIDAY -> "Holiday"
        }

    /** ARGB colour used across the UI. */
    val argb: Long
        get() = when (this) {
            HIGH -> 0xFFFF5252
            MEDIUM -> 0xFFFF9800
            LOW -> 0xFFFFD600
            HOLIDAY -> 0xFF9E9E9E
        }
}

@Serializable
data class CalEvent(
    val id: String,
    val title: String,
    val country: String,
    val epochMillis: Long,
    val impact: String,
    val forecast: String = "",
    val previous: String = "",
    val actual: String = "",
    val detailUrl: String = "",
    val volatility: Int = 0
) {
    val impactType: Impact
        get() = runCatching { Impact.valueOf(impact) }.getOrDefault(Impact.LOW)
}

@Serializable
data class NewsItem(
    val id: String,
    val title: String,
    val url: String,
    val source: String = "",
    val impact: String = "LOW",
    val publishedMillis: Long = 0L,
    val summary: String = "",
    val imageUrl: String = ""
) {
    val impactType: Impact
        get() = runCatching { Impact.valueOf(impact) }.getOrDefault(Impact.LOW)
}

enum class FeedType {
    RSS, ATOM, TELEGRAM, INSTAGRAM, WEBSITE
}

@Serializable
data class Feed(
    val id: Long,
    val title: String,
    val url: String,
    val siteUrl: String = "",
    val type: String = "RSS",
    val enabled: Boolean = true,
    val lastUpdated: Long = 0L
) {
    val feedType: FeedType
        get() = runCatching { FeedType.valueOf(type) }.getOrDefault(FeedType.RSS)
}

@Serializable
data class FeedItem(
    val id: Long = 0L,
    val feedId: Long,
    val key: String,
    val title: String,
    val url: String,
    val publishedMillis: Long = 0L,
    val summary: String = ""
)

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
data class Settings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val pureBlack: Boolean = false,
    val defaultTab: String = "calendar",
    val timeZoneId: String = "",
    val notificationsEnabled: Boolean = false,
    val notifyImpacts: List<String> = listOf("HIGH"),
    val notifyCurrencies: List<String> = emptyList(),
    val leadMinutes: List<Int> = listOf(60, 5),
    val dailyBriefEnabled: Boolean = false,
    val dailyBriefHour: Int = 7,
    val dailyBriefMinute: Int = 0,
    val refreshOnOpen: Boolean = true,
    val githubRepo: String = ""
) {
    val zone: ZoneId
        get() = if (timeZoneId.isBlank()) ZoneId.systemDefault() else ZoneId.of(timeZoneId)
}
