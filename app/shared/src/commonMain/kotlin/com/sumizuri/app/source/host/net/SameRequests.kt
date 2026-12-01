package com.sumizuri.app.source.host.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Lets requests of a source that ask for the same page at the same time share one answer. Browse asks a source for several lists at once, and a script that reads a few pages for each asks for the same pages over again. Only plain reads are shared, never a request that sends something.
internal class SameRequests {
    private val lock = Mutex()
    private val running = HashMap<String, CompletableDeferred<JsonElement>>()

    suspend fun run(arguments: JsonObject, fetch: suspend () -> JsonElement): JsonElement {
        val key = keyOf(arguments) ?: return fetch()
        val (answer, mine) = lock.withLock {
            running[key]?.let { it to false } ?: (CompletableDeferred<JsonElement>().also { running[key] = it } to true)
        }
        if (!mine) {
            return try {
                answer.await()
            } catch (error: CancellationException) {
                // The request that was shared was called off, so this one asks again by itself.
                currentCoroutineContext().ensureActive()
                fetch()
            }
        }
        return try {
            fetch().also { answer.complete(it) }
        } catch (error: Throwable) {
            answer.completeExceptionally(error)
            throw error
        } finally {
            lock.withLock { running.remove(key) }
        }
    }

    // The same address, headers and kind of answer make the same request. A request with a body or another method than GET is never shared.
    private fun keyOf(arguments: JsonObject): String? {
        val options = arguments["options"] as? JsonObject
        val method = (options?.get("method") as? JsonPrimitive)?.content?.uppercase() ?: "GET"
        if (method != "GET" || options?.get("body") != null) return null
        return arguments.toString()
    }
}
