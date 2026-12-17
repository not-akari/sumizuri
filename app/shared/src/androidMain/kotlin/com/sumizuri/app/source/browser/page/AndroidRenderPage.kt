package com.sumizuri.app.source.browser.page

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// What is said when the system ended the page.
private const val PageEnded = "The system closed the hidden page"

// A hidden WebView. Every call to it runs on the main thread, which is where a WebView lives.
class AndroidRenderPage private constructor(private val webView: WebView) : RenderPage {
    private var loading: CompletableDeferred<Unit>? = null
    private var loadError: String? = null
    private var sawChallenge = false

    // The scripts whose answer is still waited for, and whether the system ended the page. Both are only touched on the main thread.
    private val asked = mutableSetOf<CompletableDeferred<String>>()
    private var ended = false

    // Kept for a WebView too old to add a script at the start of each document, which then gets it as the page starts.
    private var lateEarly: String? = null

    private val client = object : WebViewClient() {
        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (url.contains("__cf_chl_")) sawChallenge = true
            lateEarly?.let { view.evaluateJavascript(it, null) }
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (url.contains("__cf_chl_")) sawChallenge = true
            loading?.complete(Unit)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            // Only the page itself matters, and a blocked picture or tracker is not a failed load.
            if (request.isForMainFrame) loadError = "${error.description} (${error.errorCode})"
        }

        // The system ends the part that draws pages when memory runs short. Without an answer here it ends the whole app, and whoever waits for the page would wait for ever.
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            ended = true
            loading?.completeExceptionally(PageLoadException(PageEnded))
            asked.forEach { it.completeExceptionally(PageLoadException(PageEnded)) }
            asked.clear()
            return true
        }
    }

    init {
        webView.webViewClient = client
    }

    override suspend fun load(url: String) = loadWith(url) { webView.loadUrl(url) }

    override suspend fun loadMarkup(html: String, baseUrl: String) =
        loadWith(baseUrl) { webView.loadDataWithBaseURL(baseUrl, html, "text/html", "utf-8", baseUrl) }

    private suspend fun loadWith(url: String, start: () -> Unit) {
        val done = CompletableDeferred<Unit>()
        withContext(Dispatchers.Main) {
            if (ended) throw PageLoadException(PageEnded)
            loading = done
            loadError = null
            sawChallenge = false
            start()
        }
        try {
            done.await()
        } finally {
            withContext(Dispatchers.Main) { if (loading === done) loading = null }
        }
        // Cloudflare answers the first load with a redirect that may look like a failure, and the caller waits it out.
        val error = loadError
        if (error != null && !sawChallenge) {
            throw PageLoadException(
                "The page could not be loaded ($error) at ${url.substringAfter("://").substringBefore('/')}",
            )
        }
    }

    override suspend fun runFirst(script: String) {
        withContext(Dispatchers.Main) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(webView, script, setOf("*"))
            } else {
                lateEarly = script
            }
        }
    }

    override suspend fun eval(script: String): String {
        val answer = CompletableDeferred<String>()
        withContext(Dispatchers.Main) {
            if (ended) throw PageLoadException(PageEnded)
            asked += answer
            webView.evaluateJavascript(script) { result ->
                asked -= answer
                answer.complete(result ?: "null")
            }
        }
        return answer.await()
    }

    override suspend fun close() {
        withContext(Dispatchers.Main) {
            asked.forEach { it.completeExceptionally(PageLoadException(PageEnded)) }
            asked.clear()
            webView.stopLoading()
            webView.destroy()
        }
    }

    companion object {
        @SuppressLint("SetJavaScriptEnabled")
        suspend fun open(context: Context, userAgent: String?): AndroidRenderPage = withContext(Dispatchers.Main) {
            val webView = try {
                WebView(context.applicationContext)
            } catch (error: Exception) {
                throw BrowserUnavailableException(
                    "Could not start the embedded browser: ${error.message}. It needs the Android System WebView.",
                )
            }
            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                // The page is never shown, so a popup could never be dismissed.
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                if (userAgent != null) userAgentString = userAgent
            }
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webView, true)
            }
            AndroidRenderPage(webView)
        }
    }
}
