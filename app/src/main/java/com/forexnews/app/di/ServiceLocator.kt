package com.forexnews.app.di

import android.content.Context
import com.forexnews.app.data.remote.ForexFactoryApi
import com.forexnews.app.data.remote.FeedFetcher
import com.forexnews.app.data.remote.GitHubApi
import com.forexnews.app.data.remote.OkHttpProvider
import com.forexnews.app.data.remote.WebViewFetcher
import com.forexnews.app.data.repo.CalendarRepository
import com.forexnews.app.data.repo.FeedRepository
import com.forexnews.app.data.repo.NewsRepository
import com.forexnews.app.data.store.ContentStore
import com.forexnews.app.data.store.SettingsStore
import com.forexnews.app.notify.AlertScheduler
import com.forexnews.app.notify.Notifier

/**
 * Tiny hand-rolled service locator. Keeps the project free of annotation processors
 * so it builds with a plain Android Studio / Gradle setup.
 */
object ServiceLocator {

    private lateinit var appContext: Context

    val context: Context get() = appContext

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val okHttp by lazy { OkHttpProvider.client }
    val settings by lazy { SettingsStore(appContext) }
    val store by lazy { ContentStore(appContext) }

    val forexFactoryApi by lazy { ForexFactoryApi(okHttp) }
    val feedFetcher by lazy { FeedFetcher(okHttp) }
    val gitHub by lazy { GitHubApi(okHttp) }
    val calendar by lazy { CalendarRepository(forexFactoryApi, store) }
    val news by lazy { NewsRepository(forexFactoryApi, store) }
    val feeds by lazy { FeedRepository(feedFetcher, store) }

    val notifier by lazy { Notifier(appContext) }
    val scheduler by lazy { AlertScheduler(appContext, store) }
    val webView: WebViewFetcher get() = WebViewFetcher
}
