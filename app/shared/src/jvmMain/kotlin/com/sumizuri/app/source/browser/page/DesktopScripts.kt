package com.sumizuri.app.source.browser.page

import dev.datlag.kcef.KCEFBrowser
import dev.datlag.kcef.KCEFClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.browser.CefMessageRouter
import org.cef.callback.CefQueryCallback
import org.cef.handler.CefMessageRouterHandlerAdapter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.seconds

// The longest a script may take to answer, a page that went away included.
private val LongestAnswer = 90.seconds

// Runs scripts in a hidden page and takes their answers through a bridge of its own. The bridge of the library kept every call it ever made and never answered a script that threw, and each answer makes Chromium lend a thread to Java, so a script that waits in the page answers once instead of being asked again and again.
internal class DesktopScripts(client: KCEFClient) {
    private val waiting = ConcurrentHashMap<Long, CompletableDeferred<String>>()
    private val next = AtomicLong()

    init {
        val router = CefMessageRouter.create(CefMessageRouter.CefMessageRouterConfig(QUERY, "${QUERY}Cancel"))
        router.addHandler(
            object : CefMessageRouterHandlerAdapter() {
                override fun onQuery(
                    browser: CefBrowser?,
                    frame: CefFrame?,
                    queryId: Long,
                    request: String?,
                    persistent: Boolean,
                    callback: CefQueryCallback?,
                ): Boolean {
                    val text = request ?: return false
                    val id = text.substringBefore('|').toLongOrNull() ?: return false
                    waiting.remove(id)?.complete(text.substringAfter('|'))
                    callback?.success("")
                    return true
                }
            },
            true,
        )
        client.addMessageRouter(router)
    }

    // A script that gives a promise is answered once the promise settles. One that throws or is rejected answers null.
    suspend fun eval(browser: KCEFBrowser, script: String): String {
        val id = next.incrementAndGet()
        val answer = CompletableDeferred<String>()
        waiting[id] = answer
        try {
            browser.executeJavaScript(wrap(id, script), "", 0)
            return withTimeoutOrNull(LongestAnswer) { answer.await() } ?: "null"
        } finally {
            waiting.remove(id)
        }
    }

    // Answers every script still waiting, as the page is going away.
    fun close() {
        waiting.values.forEach { it.complete("null") }
        waiting.clear()
    }

    private fun wrap(id: Long, script: String): String = """
        (function () {
          var send = function (text) {
            window.$QUERY({ request: $id + '|' + text, onSuccess: function () {}, onFailure: function () {} });
          };
          var fail = function (error) {
            try { console.warn('sumizuri script failed: ' + ((error && error.message) || error)); } catch (e) {}
            send('null');
          };
          try {
            var value = (function () {
              return ${script.trim()}
            })();
            Promise.resolve(value).then(function (v) { send(v === undefined || v === null ? 'null' : String(v)); }, fail);
          } catch (error) {
            fail(error);
          }
        })();
    """.trimIndent()

    private companion object {
        // The name of the bridge in the page, unlike any a site would use.
        const val QUERY = "__sumizuriQuery"
    }
}
