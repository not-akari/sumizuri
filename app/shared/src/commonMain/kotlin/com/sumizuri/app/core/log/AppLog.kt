package com.sumizuri.app.core.log

import com.sumizuri.app.core.Lock
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.text.nowMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

private const val MaxLines = 2000

// Debug lines have a ring of their own, so the many a check of the library writes never push out the lines worth reading.
private const val MaxDebugLines = 1000

// The pages that show the log get its lines at most this often, however fast lines are written.
private const val PublishEveryMs = 250L

// The one log of the app. It keeps the latest lines for the Logs page and hands each line to the sinks. The lines are kept in rings that drop the oldest, one for debug lines and one for the rest, and the pages that show them get a copy now and then, so writing a line costs the same whether the log is long or short.
object AppLog {
    val startedAt: Long = nowMillis()

    private val ring = ArrayDeque<LogEntry>(MaxLines)
    private val debugRing = ArrayDeque<LogEntry>(MaxDebugLines)
    private val lock = Lock()

    // The number the next line gets, only touched under the lock.
    private var nextNumber = 1L

    private val mutableEntries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = mutableEntries

    // Set when lines came in since the pages last got a copy.
    @Volatile
    private var dirty = false

    @Volatile
    private var publishing = false
    private val publisher = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Prints by default. Each platform swaps it for one that also writes a file.
    @Volatile
    var sink: LogSink = LogSink { _, line -> println("Sumizuri $line") }

    // Sinks added next to the main one, such as the one that saves lines in the database.
    private val extraSinks = MutableStateFlow<List<LogSink>>(emptyList())

    fun addSink(sink: LogSink) = extraSinks.update { it + sink }

    fun removeSink(sink: LogSink) = extraSinks.update { it - sink }

    fun debug(tag: String, message: String) = add(LogLevel.Debug, tag, message)
    fun info(tag: String, message: String) = add(LogLevel.Info, tag, message)
    fun warn(tag: String, message: String) = add(LogLevel.Warn, tag, message)
    fun error(tag: String, message: String, cause: Throwable? = null) = add(
        LogLevel.Error,
        tag,
        if (cause ==
            null
        ) {
            message
        } else {
            "$message, ${cause.briefTrace()}"
        },
    )

    // Puts the lines of earlier runs in front of the ones written since this run began.
    fun restore(earlier: List<LogEntry>) {
        withRing {
            val now = ring.toList()
            ring.clear()
            // A line already here, or kept twice by an earlier run, is left out, and all of them go in the order they were written.
            val seen = now.mapTo(HashSet()) { Triple(it.time, it.tag, it.message) }
            val fresh = earlier
                .filter { seen.add(Triple(it.time, it.tag, it.message)) }
                .map { it.copy(number = nextNumber++) }
            (fresh + now).sortedBy { it.time }.takeLast(MaxLines).forEach { ring.addLast(it) }
        }
        publishNow()
    }

    fun clear() {
        withRing {
            ring.clear()
            debugRing.clear()
        }
        publishNow()
        (listOf(sink) + extraSinks.value).forEach { quietly { it.clear() } }
    }

    // Takes the lines out of the memory of this run and leaves what is saved, as when a profile with a PIN is left.
    fun forget() {
        withRing {
            ring.clear()
            debugRing.clear()
        }
        publishNow()
    }

    // The lines as text, only the last ones when a number is given. Each starts with the date and time it was written, as lines of earlier runs can be days apart.
    fun text(last: Int = MaxLines + MaxDebugLines): String = withRing { merged().takeLast(last) }.joinToString("\n") {
        "${Instant.fromEpochMilliseconds(it.time)} ${it.level.letter} ${it.tag} ${it.message}"
    }

    private fun add(level: LogLevel, tag: String, message: String) {
        val text = message.redacted()
        val entry = withRing {
            val made = LogEntry(nowMillis(), level, tag, text, nextNumber++)
            val debug = level == LogLevel.Debug
            val into = if (debug) debugRing else ring
            if (into.size >= if (debug) MaxDebugLines else MaxLines) into.removeFirst()
            into.addLast(made)
            made
        }
        schedulePublish()
        val line = entry.line(startedAt)
        // A sink that fails must never break the work that was being logged.
        quietly { sink.write(entry, line) }
        for (extra in extraSinks.value) quietly { extra.write(entry, line) }
    }

    // The ring is only touched under the lock, since lines come from many threads. A thread that waits sleeps instead of spinning, and the thread that holds the lock may take it again, as a crash report does.
    private fun <T> withRing(block: () -> T): T = lock.withLock(block)

    private fun publishNow() {
        mutableEntries.value = withRing { merged() }
    }

    // Both rings as one list in the order the lines were written. Each ring is in order already, so they are woven together in one pass.
    private fun merged(): List<LogEntry> {
        val out = ArrayList<LogEntry>(ring.size + debugRing.size)
        var a = 0
        var b = 0
        while (a < ring.size || b < debugRing.size) {
            val fromRing = b >= debugRing.size || (a < ring.size && ring[a].time <= debugRing[b].time)
            out += if (fromRing) ring[a++] else debugRing[b++]
        }
        return out
    }

    // Gives the pages a copy soon, once for all the lines written meanwhile.
    private fun schedulePublish() {
        dirty = true
        if (publishing) return
        publishing = true
        publisher.launch {
            delay(PublishEveryMs.milliseconds)
            publishing = false
            if (dirty) {
                dirty = false
                publishNow()
            }
        }
    }
}
