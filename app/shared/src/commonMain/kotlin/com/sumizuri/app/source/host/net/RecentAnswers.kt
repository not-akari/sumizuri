package com.sumizuri.app.source.host.net

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// How long an answer to a plain read is given again, as the format does.
private val KeepFor = 90.seconds

// How many answers are kept, and how long one may be to be kept.
private const val MostAnswers = 64
private const val LongestBody = 2_000_000

// Answers the same plain read, with the same address and headers, from the last 90 seconds, since extensions often ask for one page several times in a row. Only answers that went well are kept.
internal class RecentAnswers {
    private val lock = Mutex()
    private val kept = LinkedHashMap<String, Pair<JsonElement, TimeSource.Monotonic.ValueTimeMark>>()

    suspend fun get(arguments: JsonObject): JsonElement? {
        val key = keyOf(arguments) ?: return null
        return lock.withLock {
            val found = kept[key] ?: return@withLock null
            if (found.second.elapsedNow() < KeepFor) found.first else null.also { kept.remove(key) }
        }
    }

    suspend fun put(arguments: JsonObject, answer: JsonElement) {
        val key = keyOf(arguments) ?: return
        val reply = answer as? JsonObject ?: return
        val status = (reply["statusCode"] as? JsonPrimitive)?.int ?: return
        if (status !in 200..299) return
        val size = ((reply["body"] ?: reply["bodyBase64"]) as? JsonPrimitive)?.content?.length ?: 0
        if (size > LongestBody) return
        lock.withLock {
            kept.remove(key)
            kept[key] = answer to TimeSource.Monotonic.markNow()
            while (kept.size > MostAnswers) kept.remove(kept.keys.first())
        }
    }

    // Only a GET with no body is a plain read.
    private fun keyOf(arguments: JsonObject): String? {
        val options = arguments["options"] as? JsonObject
        val method = (options?.get("method") as? JsonPrimitive)?.content?.uppercase() ?: "GET"
        if (method != "GET" || options?.get("body") != null) return null
        return arguments.toString()
    }
}
