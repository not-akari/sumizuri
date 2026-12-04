package com.sumizuri.app.source.host

import com.sumizuri.app.source.browser.request.RenderRequest
import com.sumizuri.app.source.browser.request.RenderResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// How long a run of a script in a page is kept, as the format says, and how many are kept.
private val KeepFor = 45.seconds
private const val MostRuns = 16

// The last runs that worked, so the same page and script asked again within 45 seconds is answered without loading the page.
internal class RecentRuns {
    private val lock = Mutex()
    private val kept = LinkedHashMap<String, Pair<JsonObject, TimeSource.Monotonic.ValueTimeMark>>()

    private fun keyOf(request: RenderRequest) =
        listOf(request.url, request.html, request.script, request.early).toString()

    suspend fun get(request: RenderRequest): JsonObject? {
        val key = keyOf(request)
        return lock.withLock {
            val found = kept[key] ?: return@withLock null
            if (found.second.elapsedNow() < KeepFor) found.first else null.also { kept.remove(key) }
        }
    }

    // Only a run whose script reported a value is kept, never one that timed out or reported an error.
    suspend fun put(request: RenderRequest, result: RenderResult, answer: JsonObject) {
        val value = result.result ?: return
        if (result.timedOut || value.startsWith("ERROR: ")) return
        lock.withLock {
            val key = keyOf(request)
            kept.remove(key)
            kept[key] = answer to TimeSource.Monotonic.markNow()
            while (kept.size > MostRuns) kept.remove(kept.keys.first())
        }
    }
}
