package com.sumizuri.app.source.browser.page

import dev.datlag.kcef.KCEFBrowser
import dev.datlag.kcef.KCEFClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.swing.JWindow
import javax.swing.SwingUtilities

// A hidden Chromium page, in a window that sits outside the screen.
class DesktopRenderPage internal constructor(
    private val client: KCEFClient,
    private val browser: KCEFBrowser,
    private val window: JWindow,
    private val state: DesktopLoadState,
    private val scripts: DesktopScripts,
) : RenderPage {
    override val waits: Boolean get() = true

    override suspend fun load(url: String) {
        val done = CompletableDeferred<Unit>()
        state.loading = done
        state.error = null
        state.sawChallenge = false
        withContext(Dispatchers.IO) { browser.loadURL(url) }
        try {
            done.await()
        } finally {
            if (state.loading === done) state.loading = null
        }
        val error = state.error
        if (error != null && !state.sawChallenge) {
            throw PageLoadException(
                "The page could not be loaded ($error) at ${url.substringAfter("://").substringBefore('/')}",
            )
        }
    }

    override suspend fun loadMarkup(html: String, baseUrl: String) {
        state.markup = html
        try {
            load(baseUrl)
        } finally {
            state.markup = null
        }
    }

    override suspend fun runFirst(script: String) {
        state.early = script
    }

    override suspend fun eval(script: String): String = scripts.eval(browser, script)

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            scripts.close()
            try {
                SwingUtilities.invokeAndWait { window.dispose() }
                browser.dispose()
            } finally {
                client.dispose()
            }
        }
    }
}
