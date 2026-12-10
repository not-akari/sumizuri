package com.sumizuri.app.ui.kit.cover

import com.sumizuri.app.core.quietly
import com.sumizuri.app.ui.kit.cover.focus.keepFocus
import com.sumizuri.app.ui.kit.cover.focus.keepFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds

// Answers about covers that took work to find, such as where the face is and the main color, kept between runs where the app gives a place for them. Without one they last until the app closes.
object CoverMemo {
    var read: suspend (String) -> String? = { null }
    var write: suspend (Map<String, String>) -> Unit = { }

    // Answers wait here a few seconds and are written together, since each write makes the database read every watched setting again, and a page of new covers gives dozens of answers at once.
    private val waiting = HashMap<String, String>()
    private val lock = Mutex()
    private var flushing: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // What is written for a cover that was looked at and gave no answer, so it is not looked at again.
    const val Nothing = "-"

    // Takes in everything kept from earlier runs at once, when the app opens, so the pages that use it never wait for it.
    fun preload(all: Map<String, String>) {
        for ((key, saved) in all) {
            when {
                key.startsWith("palette:") -> keepPalette(key.removePrefix("palette:"), saved)
                key.startsWith("color:") -> keepColor(key.removePrefix("color:"), saved)
                key.startsWith("focus:") -> keepFocus(key.removePrefix("focus:"), saved)
                key.startsWith("frame:") -> keepFrame(key.removePrefix("frame:"), saved)
            }
        }
    }

    suspend fun get(key: String): String? = lock.withLock { waiting[key] } ?: runCatching { read(key) }.getOrNull()

    suspend fun put(key: String, value: String) {
        lock.withLock {
            waiting[key] = value
            if (flushing?.isActive != true) flushing = scope.launch { flushSoon() }
        }
    }

    private suspend fun flushSoon() {
        delay(FlushAfterMs.milliseconds)
        val batch = lock.withLock { HashMap(waiting).also { waiting.clear() } }
        if (batch.isNotEmpty()) quietly { write(batch) }
    }

    private const val FlushAfterMs = 3_000L
}
