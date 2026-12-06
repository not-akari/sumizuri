package com.sumizuri.app.source.browser.page

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.log.withoutQuery
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.browser.CefRendering
import org.cef.handler.CefLifeSpanHandlerAdapter
import org.cef.handler.CefLoadHandler
import org.cef.handler.CefLoadHandlerAdapter
import org.cef.network.CefRequest
import java.awt.BorderLayout
import java.awt.GraphicsEnvironment
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import javax.swing.JWindow
import javax.swing.SwingUtilities
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

// Window managers that pull a parked window back on screen are a Linux matter.
private val OnLinux = System
    .getProperty("os.name")
    .orEmpty()
    .lowercase()
    .contains("linux")

// Creates a hidden Chromium page in a real window parked outside the screen, since bot checks refuse a page drawn off screen.
internal object DesktopPageBuilder {
    private const val VIEW_WIDTH = 1280
    private const val VIEW_HEIGHT = 800
    private const val START_TIMEOUT_MS = 30_000L
    private const val TAG = "desktop-browser"
    private const val PARKED = -32_000

    suspend fun create(runtime: DesktopBrowserRuntime): DesktopRenderPage {
        if (GraphicsEnvironment.isHeadless()) {
            throw BrowserUnavailableException(
                "This computer has no screen for the embedded browser.",
            )
        }
        val started = TimeSource.Monotonic.markNow()
        val client = runtime.client().quietDialogs()
        AppLog.debug(TAG, "browser client ready after ${started.elapsedNow().inWholeMilliseconds} ms")
        val state = DesktopLoadState()
        client.addLoadHandler(loadHandler(state))
        val scripts = DesktopScripts(client)
        val created = CompletableDeferred<Unit>()
        client.addLifeSpanHandler(
            object : CefLifeSpanHandlerAdapter() {
                override fun onAfterCreated(browser: CefBrowser) {
                    created.complete(Unit)
                }
            },
        )
        val browser = try {
            client.createBrowser("about:blank", CefRendering.DEFAULT)
        } catch (error: Throwable) {
            AppLog.error(TAG, "the hidden page could not be created", error)
            throw BrowserUnavailableException("The hidden page could not be created, ${error.message}")
        }
        // The window has no frame, no taskbar entry and never takes focus, and it sits where no screen reaches.
        val window = try {
            onSwing {
                JWindow().apply {
                    layout = BorderLayout()
                    add(browser.uiComponent, BorderLayout.CENTER)
                    focusableWindowState = false
                    setBounds(PARKED, PARKED, VIEW_WIDTH, VIEW_HEIGHT)
                    if (OnLinux) keepOffScreen()
                    isVisible = true
                }
            }
        } catch (error: Throwable) {
            AppLog.error(TAG, "the hidden window could not be opened", error)
            browser.dispose()
            client.dispose()
            throw BrowserUnavailableException("The hidden window could not be opened, ${error.message}")
        }
        try {
            withTimeout(START_TIMEOUT_MS.milliseconds) { created.await() }
            AppLog.debug(TAG, "hidden page created after ${started.elapsedNow().inWholeMilliseconds} ms")
        } catch (error: TimeoutCancellationException) {
            AppLog.error(TAG, "the hidden page was not created within ${START_TIMEOUT_MS / 1000} seconds")
            onSwing { window.dispose() }
            browser.dispose()
            client.dispose()
            throw BrowserUnavailableException("The embedded browser did not start.")
        }
        return DesktopRenderPage(client, browser, window, state, scripts)
    }

    // Some Linux window managers, such as KWin, pull a window parked off screen back into view on top of the app. A popup is left alone by the window manager on X11, a moved window goes straight back, and it is made see through where the system can draw that. Only on Linux, as Chromium may slow down a page it thinks nobody can see, which other systems need for bot checks.
    private fun JWindow.keepOffScreen() {
        type = Window.Type.POPUP
        addComponentListener(
            object : ComponentAdapter() {
                override fun componentMoved(e: ComponentEvent) {
                    if (x != PARKED || y != PARKED) setLocation(PARKED, PARKED)
                }
            },
        )
        val device = graphicsConfiguration?.device ?: return
        if (device.isWindowTranslucencySupported(java.awt.GraphicsDevice.WindowTranslucency.TRANSLUCENT)) {
            opacity = 0f
        }
    }

    private suspend fun <T> onSwing(work: () -> T): T = withContext(Dispatchers.IO) {
        var result: Result<T>? = null
        SwingUtilities.invokeAndWait { result = runCatching(work) }
        result!!.getOrThrow()
    }

    private fun writeOver(html: String): String =
        "window.stop(); document.open(); document.write(${Json.encodeToString(html)}); document.close();"

    private fun loadHandler(state: DesktopLoadState) = object : CefLoadHandlerAdapter() {
        override fun onLoadStart(browser: CefBrowser, frame: CefFrame, transitionType: CefRequest.TransitionType?) {
            frame.guardClipboard()
            // The blank page the browser starts on is not the page asked for, and a script sent to it is lost when the real page comes.
            if (!frame.isMain || frame.url.startsWith("about:")) return
            if (frame.url.contains("__cf_chl_")) state.sawChallenge = true
            // Markup an extension gave takes the place of the page as it starts, so it runs at the address of the site with its cookies. This browser cannot answer a page from the app, so the page is stopped and written over.
            state.markup?.let { html ->
                state.markup = null
                frame.executeJavaScript(writeOver(html), frame.url, 0)
                // A stopped page never tells that it finished, and the page is read only once it says it is complete.
                state.loading?.complete(Unit)
            }
            // Sent as the document starts, which reaches the page before its own scripts run.
            state.early?.let { frame.executeJavaScript(it, frame.url, 0) }
        }

        override fun onLoadEnd(browser: CefBrowser, frame: CefFrame, httpStatusCode: Int) {
            // The browser starts on a blank page, and its end must not count as the end of the real page.
            if (frame.isMain && !frame.url.startsWith("about:")) {
                if (frame.url.contains("__cf_chl_")) state.sawChallenge = true
                state.loading?.complete(Unit)
            }
        }

        override fun onLoadError(
            browser: CefBrowser,
            frame: CefFrame,
            errorCode: CefLoadHandler.ErrorCode?,
            errorText: String?,
            failedUrl: String?,
        ) {
            if (!frame.isMain) return
            // A navigation replaced by the next one, such as a redirect, is not a failure.
            if (errorCode == CefLoadHandler.ErrorCode.ERR_ABORTED) return
            AppLog.warn(
                TAG,
                "the page failed to load, $errorText ($errorCode) for ${failedUrl.orEmpty().withoutQuery()}",
            )
            state.error = "$errorText ($errorCode)"
            state.loading?.complete(Unit)
        }
    }
}
