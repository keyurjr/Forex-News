package com.forexnews.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Raw shape of Forex Factory's weekly export (nfs.faireconomy.media). */
@Serializable
data class FfWeekEvent(
    val title: String = "",
    val country: String = "",
    val date: String = "",
    val impact: String = "",
    val forecast: String = "",
    val previous: String = ""
)

/**
 * Forex Factory access.
 *
 * The calendar is read from the official weekly JSON export, which is served from
 * a Cloudflare-free host and is therefore reliable for background scheduling.
 * News and day pages are HTML and may be behind a bot check; callers should use
 * [WebViewFetcher] as a fallback when this returns null.
 */
class ForexFactoryApi(private val client: OkHttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun fetchWeekJson(): List<FfWeekEvent> = withContext(Dispatchers.IO) {
        val body = executeString(WEEK_URL)
        json.decodeFromString(body)
    }

    /** Returns null when the request is blocked (403 / challenge page). */
    suspend fun fetchHtml(url: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).headersBrowser().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank() || body.length < 400) return@use null
                val lower = body.lowercase()
                if (lower.contains("just a moment") ||
                    lower.contains("cf-challenge") ||
                    lower.contains("attention required") ||
                    lower.contains("enable javascript and cookies to continue")
                ) {
                    null
                } else {
                    body
                }
            }
        }.getOrNull()
    }

    private fun executeString(url: String): String {
        val req = Request.Builder().url(url).headersBrowser().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for $url")
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        const val WEEK_URL = "https://nfs.faireconomy.media/ff_calendar_thisweek.json"
        const val NEWS_URL = "https://www.forexfactory.com/news"
        const val CALENDAR_DAY_URL = "https://www.forexfactory.com/calendar?day="
        const val BASE_URL = "https://www.forexfactory.com"
    }
}

fun Request.Builder.headersBrowser(): Request.Builder = apply {
    header(
        "User-Agent",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36"
    )
    header(
        "Accept",
        "text/html,application/xhtml+xml,application/xml;q=0.9,application/json,*/*;q=0.8"
    )
    header("Accept-Language", "en-US,en;q=0.9")
    header("Upgrade-Insecure-Requests", "1")
}
