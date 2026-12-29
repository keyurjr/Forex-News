package com.forexnews.app.data.repo

import com.forexnews.app.data.remote.ForexFactoryApi
import com.forexnews.app.data.remote.NewsParser
import com.forexnews.app.data.store.ContentStore
import com.forexnews.app.di.ServiceLocator
import com.forexnews.app.domain.NewsItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

class NewsRepository(
    private val api: ForexFactoryApi,
    private val store: ContentStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _items = MutableStateFlow<List<NewsItem>>(emptyList())
    val items: StateFlow<List<NewsItem>> = _items.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _lastUpdated = MutableStateFlow(0L)
    val lastUpdated: StateFlow<Long> = _lastUpdated.asStateFlow()

    init {
        scope.launch {
            _items.value = store.loadNews()
            _lastUpdated.value = store.loadLastUpdated()
        }
    }

    suspend fun refresh(): Result<Int> = withContext(Dispatchers.IO) {
        _loading.value = true
        _error.value = null
        try {
            val html = api.fetchHtml(ForexFactoryApi.NEWS_URL)
                ?: ServiceLocator.webView.fetch(ForexFactoryApi.NEWS_URL)
            if (html == null) throw IOException("News page is blocked; pull again in a moment")
            val items = NewsParser.parse(html)
            if (items.isEmpty()) throw IOException("No news stories could be read")
            _items.value = items
            store.saveNews(items)
            _lastUpdated.value = System.currentTimeMillis()
            Result.success(items.size)
        } catch (t: Throwable) {
            _error.value = t.message ?: "Could not refresh the news"
            Result.failure(t)
        } finally {
            _loading.value = false
        }
    }
}
