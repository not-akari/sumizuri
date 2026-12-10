package com.sumizuri.app.core.log

import com.sumizuri.app.core.quietly
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okio.BufferedSink
import okio.FileSystem
import okio.Path
import okio.buffer
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

// The file of this run, the one of the run before, and the first part of this run once it grew too big.
private const val FileName = "log.txt"
private const val EarlierName = "log-last-run.txt"
private const val OldName = "log-old.txt"

// How big the file may grow before it is begun again.
private const val MaxBytes = 1_000_000L

// How long lines wait so they are written together.
private const val BatchWaitMs = 300L

// Keeps every line of the log in a file of the app's folder on a phone, next to the log of the system, so what happened can be read even when no computer was there to watch. Each run begins a new file and keeps the one before, which the report of a sudden end reads. The lines are written in batches away from the thread that logged them.
class LogFile(folder: Path, private val inner: LogSink) : LogSink {
    private val fs = FileSystem.SYSTEM
    private val file = folder / FileName
    private val old = folder / OldName
    private val queue = Channel<String>(Channel.UNLIMITED)

    // The file of the run before this one.
    val earlier: Path = folder / EarlierName

    init {
        quietly { if (fs.exists(file)) fs.atomicMove(file, earlier) }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { quietly { drain() } }
    }

    override fun write(entry: LogEntry, line: String) {
        inner.write(entry, line)
        queue.trySend("${Instant.fromEpochMilliseconds(entry.time)} $line")
    }

    override fun clear() = inner.clear()

    // Waits for a line, gives the next few a moment to come, then writes them together and pushes them to the disk.
    private suspend fun drain() {
        var out: BufferedSink = fs.appendingSink(file).buffer()
        var size = 0L
        while (true) {
            val batch = mutableListOf(queue.receive())
            delay(BatchWaitMs.milliseconds)
            while (true) batch += queue.tryReceive().getOrNull() ?: break
            quietly {
                if (size > MaxBytes) {
                    out.close()
                    fs.atomicMove(file, old)
                    out = fs.appendingSink(file).buffer()
                    size = 0
                }
                for (text in batch) {
                    out.writeUtf8(text).writeUtf8("\n")
                    size += text.length + 1
                }
                out.flush()
            }
        }
    }
}
