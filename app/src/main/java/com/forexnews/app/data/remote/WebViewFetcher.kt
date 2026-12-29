package com.forexnews.app.data.remote

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.forexnews.app.ForexNewsApp
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Fallback fetcher that uses a real Chromium WebView, so pages protected by
 * bot checks (like Forex Factory) load exactly as they do in Chrome.
 *
 * The WebView is invisible, attached to the current activity's decor view and
 * destroyed as soon as the HTML is captured.
 */
object WebViewFetcher {

    /** A WebView that never consumes touches, so it can overlay the UI invisibly. */
    @SuppressLint("ViewConstructor")
    private class NonInteractiveWebView(context: Context) : WebView(context) {
        override fun onTouchEvent(event: MotionEvent?): Boolean = false
    }

    suspend fun fetch(
        url: String,
        waitMs: Long = 1800,
        timeoutMs: Long = 30000
    ): String? = suspendCancellableCoroutine { cont ->

        val handler = Handler(Looper.getMainLooper())
        val finished = AtomicBoolean(false)

        fun finish(html: String?) {
            if (finished.compareAndSet(false, true)) cont.resume(html)
        }

        val activity = ForexNewsApp.currentActivity
        if (activity == null || activity.isFinishing) {
            finish(null)
            return@suspendCancellableCoroutine
        }

        handler.post {
            val root = activity.window?.decorView as? ViewGroup
            if (root == null) {
                finish(null)
                return@post
            }

            val webView = NonInteractiveWebView(activity)
            webView.setBackgroundColor(Color.TRANSPARENT)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.loadsImagesAutomatically = false
            webView.alpha = 0f
            root.addView(
                webView,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )

            val cleanup = {
                runCatching { root.removeView(webView) }
                runCatching { webView.destroy() }
            }

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, finishedUrl: String) {
                    handler.postDelayed({
                        view.evaluateJavascript(
                            "(function(){return document.documentElement.outerHTML;})()"
                        ) { value ->
                            cleanup()
                            finish(parseJsResult(value))
                        }
                    }, waitMs)
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    if (request.isForMainFrame) {
                        cleanup()
                        finish(null)
                    }
                }
            }

            handler.postDelayed({
                cleanup()
                finish(null)
            }, timeoutMs)

            cont.invokeOnCancellation {
                handler.post {
                    cleanup()
                    finish(null)
                }
            }

            webView.loadUrl(url)
        }
    }

    private fun parseJsResult(value: String?): String? {
        if (value.isNullOrEmpty() || value == "null") return null
        return runCatching { Json.decodeFromString<String>(value) }.getOrNull()
    }
}
