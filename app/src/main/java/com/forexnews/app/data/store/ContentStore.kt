package com.forexnews.app.data.store

import android.content.Context
import com.forexnews.app.domain.CalEvent
import com.forexnews.app.domain.Feed
import com.forexnews.app.domain.FeedItem
import com.forexnews.app.domain.NewsItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import java.io.File

/**
 * File-backed JSON cache. Small, dependency-free and survives process death,
 * which is what the notification scheduler relies on.
 */
class ContentStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val dir = File(context.filesDir, "cache").apply { mkdirs() }

    private suspend inline fun <reified T> readList(name: String): List<T> =
        withContext(Dispatchers.IO) {
            runCatching {
                val f = File(dir, "$name.json")
                if (f.exists()) {
                    val serializer = ListSerializer(serializer<T>())
                    json.decodeFromString(serializer, f.readText())
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
        }

    private suspend inline fun <reified T> writeList(name: String, value: List<T>) =
        withContext(Dispatchers.IO) {
            runCatching {
                val serializer = ListSerializer(serializer<T>())
                File(dir, "$name.json").writeText(json.encodeToString(serializer, value))
            }
            Unit
        }

    private suspend fun readLong(name: String): Long = withContext(Dispatchers.IO) {
        runCatching { File(dir, "$name.txt").readText().toLongOrNull() }.getOrNull() ?: 0L
    }

    private suspend fun writeLong(name: String, value: Long) = withContext(Dispatchers.IO) {
        runCatching { File(dir, "$name.txt").writeText(value.toString()) }
        Unit
    }

    suspend fun loadEvents(): List<CalEvent> = readList("events")
    suspend fun saveEvents(value: List<CalEvent>) = writeList("events", value)

    suspend fun loadNews(): List<NewsItem> = readList("news")
    suspend fun saveNews(value: List<NewsItem>) = writeList("news", value)

    suspend fun loadFeeds(): List<Feed> = readList("feeds")
    suspend fun saveFeeds(value: List<Feed>) = writeList("feeds", value)

    suspend fun loadFeedItems(): List<FeedItem> = readList("feed_items")
    suspend fun saveFeedItems(value: List<FeedItem>) = writeList("feed_items", value)

    suspend fun loadNotified(): Set<String> = readList<String>("notified").toSet()
    suspend fun saveNotified(value: Set<String>) = writeList("notified", value.toList())

    suspend fun loadScheduled(): Set<String> = readList<String>("scheduled").toSet()
    suspend fun saveScheduled(value: Set<String>) = writeList("scheduled", value.toList())

    suspend fun loadLastUpdated(): Long = readLong("last_updated")
    suspend fun saveLastUpdated(value: Long) = writeLong("last_updated", value)

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
    }
}
