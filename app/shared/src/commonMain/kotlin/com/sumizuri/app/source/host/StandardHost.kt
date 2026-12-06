package com.sumizuri.app.source.host

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.log.LogLevel
import com.sumizuri.app.source.browser.BrowserBroker
import com.sumizuri.app.source.browser.ChallengeSolver
import com.sumizuri.app.source.browser.ChallengeStillShowing
import com.sumizuri.app.source.browser.OnScreen
import com.sumizuri.app.source.browser.page.BrowserUnavailableException
import com.sumizuri.app.source.browser.page.PageLoadException
import com.sumizuri.app.source.browser.request.RenderRequest
import com.sumizuri.app.source.host.BridgeException
import com.sumizuri.app.source.host.BridgeHandler
import com.sumizuri.app.source.host.ChallengeException
import com.sumizuri.app.source.host.HostBridge
import com.sumizuri.app.source.host.int
import com.sumizuri.app.source.host.net.HttpHost
import com.sumizuri.app.source.host.store.BrowserFirstFlag
import com.sumizuri.app.source.host.store.InMemoryValueStore
import com.sumizuri.app.source.host.store.StorageHost
import com.sumizuri.app.source.host.string
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

// The host an extension runs against: its own HTTP client, its stored state and settings, and the hidden browser. App is made from these calls.
class StandardHost(
    val http: HttpHost = HttpHost(),
    val storage: StorageHost = StorageHost("source", InMemoryValueStore()),
    // The hidden browser, shared with the HTTP host. Without one, executeInWebView is refused.
    val browser: BrowserBroker? = null,
    // The name the source goes by in the log.
    val label: String = "source",
    // Shows a page to the person, for a check only a person can pass. Without one, requestBrowserVerification is refused.
    private val solver: ChallengeSolver? = null,
    // Set once a person passed a check, so the requests of the source go through the browser that has it.
    private val browserFirst: BrowserFirstFlag? = null,
) {
    // How many checks are shown to a person now. A call's clock stops meanwhile.
    private val asking = MutableStateFlow(0)
    private val recentRuns = RecentRuns()
    val askingPerson: Boolean get() = asking.value > 0

    val bridge: HostBridge = HostBridge(
        mapOf<String, BridgeHandler>(
            "fetchUrl" to { http.fetch(it) },
            "storageGet" to { storage.get(it) },
            "storageSet" to { storage.set(it) },
            "render" to { render(it) },
            "verify" to { verify(it) },
            "log" to { scriptLog(it) },
            "sleep" to {
                // Bounded, so a source cannot park a call for ever.
                delay((it.int("ms") ?: 0).coerceIn(0, 10_000).milliseconds)
                ok()
            },
        ),
    )

    // A line the extension wrote with console.log and its relatives.
    private fun scriptLog(arguments: JsonObject): JsonElement {
        val level = when (arguments.string("level")) {
            "error" -> LogLevel.Error
            "warn" -> LogLevel.Warn
            "debug" -> LogLevel.Debug
            else -> LogLevel.Info
        }
        val text = arguments.string("text").orEmpty().take(2000)
        when (level) {
            LogLevel.Error -> AppLog.error(label, text)
            LogLevel.Warn -> AppLog.warn(label, text)
            LogLevel.Debug -> AppLog.debug(label, text)
            LogLevel.Info -> AppLog.info(label, text)
        }
        return ok()
    }

    // The page must be on the hosts of the source, also when the source gives the markup, and the same run that worked a moment ago is given again.
    private suspend fun render(arguments: JsonObject): JsonElement {
        val broker = browser ?: throw BridgeException("Rendering pages is not available on this device.")
        val given = RenderRequest.fromJson(arguments)
        http.checked(given.url)
        recentRuns.get(given)?.let { return it }
        return try {
            broker.render(given).let { result -> result.toJson().also { recentRuns.put(given, result, it) } }
        } catch (error: ChallengeStillShowing) {
            throw ChallengeException(error.url, "the hidden browser could not get past it")
        } catch (error: PageLoadException) {
            throw BridgeException(error.message ?: "The page could not be loaded")
        } catch (error: BrowserUnavailableException) {
            throw BridgeException(error.message ?: "The browser could not be started")
        }
    }

    // Shows the page to the person and waits until they close it, or for three minutes, as the format says. The page must be on the hosts of the source. The cookies stay in the browser, and the requests of the source go through it from then on.
    private suspend fun verify(arguments: JsonObject): JsonElement {
        val person = solver ?: throw BridgeException("Showing a page to pass a check is not available here.")
        val url = arguments.string("url") ?: throw BridgeException("requestBrowserVerification needs a url.")
        val address = http.checked(url)
        if (!OnScreen.shown) {
            throw BridgeException(
                "The site wants a check passed, which needs the app on the screen. Open it again with the app in front.",
            )
        }
        AppLog.info(
            label,
            "showing ${address.substringAfter("://").substringBefore('/')} for a person to pass its check",
        )
        asking.update { it + 1 }
        try {
            withTimeoutOrNull(VerifyWait) { person.solve(address) }
        } finally {
            asking.update { it - 1 }
        }
        browserFirst?.set()
        return ok()
    }

    fun close() = http.close()

    private fun ok(): JsonElement = buildJsonObject { put("ok", true) }

    private companion object {
        val VerifyWait = 3.minutes
    }
}
