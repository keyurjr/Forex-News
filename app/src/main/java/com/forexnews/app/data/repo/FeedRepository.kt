package com.forexnews.app.data.repo

import com.forexnews.app.data.remote.FeedFetcher
import com.forexnews.app.data.remote.ParsedFeed
import com.forexnews.app.data.store.ContentStore
import com.forexnews.app.domain.Feed
import com.forexnews.app.domain.FeedItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FeedRepository(
    private val fetcher: FeedFetcher,
    private val store: ContentStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _feeds = MutableStateFlow<List<Feed>>(emptyList())
    val feeds: StateFlow<List<Feed>> = _feeds.asStateFlow()

    private val _items = MutableStateFlow<List<FeedItem>>(emptyList())
    val items: StateFlow<List<FeedItem>> = _items.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        scope.launch {
            _feeds.value = store.loadFeeds()
            _items.value = store.loadFeedItems()
        }
    }

    val latest: List<FeedItem>
        get() = _items.value.sortedByDescending { it.publishedMillis }

    suspend fun addFeed(rawUrl: String): Result<Feed> = withContext(Dispatchers.IO) {
        _error.value = null
        try {
            val parsed = fetcher.detectAndParse(rawUrl)
            val id = System.currentTimeMillis()
            val feed = Feed(
                id = id,
                title = parsed.title,
                url = rawUrl.trim(),
                siteUrl = parsed.siteUrl,
                type = parsed.type.name
            )
            val items = parsed.items.map { it.copy(feedId = id) }
            _feeds.value = _feeds.value.filterNot { it.url.equals(rawUrl.trim(), ignoreCase = true) } + feed
            _items.value = _items.value.filterNot { it.feedId == id } + items
            persist()
            Result.success(feed)
        } catch (t: Throwable) {
            _error.value = t.message ?: "Could not add that source"
            Result.failure(t)
        }
    }

    suspend fun refreshAll(): Result<Int> = withContext(Dispatchers.IO) {
        _loading.value = true
        try {
            var total = 0
            for (feed in _feeds.value.filter { it.enabled }) {
                try {
                    val parsed = fetcher.detectAndParse(feed.url)
                    total += replaceItems(feed, parsed)
                } catch (_: Throwable) {
                    // One bad source must not break the whole refresh.
                }
            }
            persist()
            Result.success(total)
        } catch (t: Throwable) {
            _error.value = t.message ?: "Could not refresh sources"
            Result.failure(t)
        } finally {
            _loading.value = false
        }
    }

    private suspend fun replaceItems(feed: Feed, parsed: ParsedFeed): Int {
        val items = parsed.items.map { it.copy(feedId = feed.id) }
        _items.value = _items.value.filterNot { it.feedId == feed.id } + items
        _feeds.value = _feeds.value.map {
            if (it.id == feed.id) {
                it.copy(title = parsed.title, lastUpdated = System.currentTimeMillis())
            } else {
                it
            }
        }
        return items.size
    }

    suspend fun setEnabled(feedId: Long, enabled: Boolean) {
        _feeds.value = _feeds.value.map { if (it.id == feedId) it.copy(enabled = enabled) else it }
        persist()
    }

    suspend fun delete(feedId: Long) {
        _feeds.value = _feeds.value.filterNot { it.id == feedId }
        _items.value = _items.value.filterNot { it.feedId == feedId }
        persist()
    }

    suspend fun clearAll() {
        _feeds.value = emptyList()
        _items.value = emptyList()
        persist()
    }

    private suspend fun persist() {
        store.saveFeeds(_feeds.value)
        store.saveFeedItems(_items.value)
    }
}
