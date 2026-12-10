package com.sumizuri.app.source.browser.page

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.net.Network
import com.sumizuri.app.source.host.string
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val Tag = "desktop-browser"

// How long the helper stays with no page open before it ends, which frees all of its memory.
private const val IdleMs = 60_000L

// The longest one answer may take, a slow page included.
private val LongestAnswer = 120.seconds

// The browser of the Windows app in the WebView2 the system has, run as a helper program. It starts when a page is wanted and ends when none was for a while, so the browser holds no memory the rest of the time, and none of it ever runs inside the app.
class EdgeHelper(private val program: File, private val profile: File) {
    // The helper cannot run here, such as on a computer without WebView2, so the app keeps its own browser.
    class Unavailable(message: String) : Exception(message)

    private class Run(val process: Process, val writer: BufferedWriter, val proxy: String?)

    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val waiting = ConcurrentHashMap<Long, CompletableDeferred<JsonObject>>()
    private val closed = ConcurrentHashMap<Long, CompletableDeferred<Unit>>()
    private val next = AtomicLong()
    private val pages = AtomicInteger()
    private var run: Run? = null
    private var idle: Job? = null

    // Set once the helper said it cannot work here, so it is not started again and again.
    @Volatile
    private var broken: String? = null

    val usable: Boolean get() = broken == null && program.isFile

    // Asks the helper and returns its answer, starting it first when it is not running.
    suspend fun ask(op: String, fields: Map<String, JsonElement> = emptyMap()): JsonObject {
        val running = running()
        val id = next.incrementAndGet()
        val answer = CompletableDeferred<JsonObject>()
        waiting[id] = answer
        try {
            val line = JsonObject(fields + mapOf("id" to JsonPrimitive(id), "op" to JsonPrimitive(op))).toString()
            withContext(Dispatchers.IO) {
                synchronized(running) {
                    running.writer.write(line)
                    running.writer.newLine()
                    running.writer.flush()
                }
            }
            val reply =
                withTimeoutOrNull(LongestAnswer) { answer.await() }
                    ?: throw PageLoadException("The browser did not answer")
            reply.string("error")?.let { throw PageLoadException(it) }
            return reply
        } finally {
            waiting.remove(id)
        }
    }

    // A page was opened or closed. With none left open the helper ends after a while.
    fun pageOpened() {
        pages.incrementAndGet()
        idle?.cancel()
    }

    fun pageClosed() {
        if (pages.decrementAndGet() > 0) return
        idle?.cancel()
        idle = scope.launch {
            delay(IdleMs.milliseconds)
            lock.withLock { if (pages.get() <= 0) run?.let { stop(it) }.also { run = null } }
        }
    }

    // Waits until the person closes the window of this page.
    suspend fun awaitClosed(page: Long) = closed.getOrPut(page) { CompletableDeferred() }.await()

    private suspend fun running(): Run = lock.withLock {
        broken?.let { throw Unavailable(it) }
        val proxy = Network.routerPort?.let { "socks5://127.0.0.1:$it" }
        run?.takeIf { it.process.isAlive && it.proxy == proxy }?.let { return it }
        // A new route for the network needs the engine started again with it.
        run?.let { stop(it) }
        start(proxy).also { run = it }
    }

    private suspend fun start(proxy: String?): Run = withContext(Dispatchers.IO) {
        if (!program.isFile) throw Unavailable("The browser helper is not there").also { broken = it.message }
        val command = listOf(program.path, "--profile", profile.path) + listOfNotNull(proxy?.let { "--proxy" }, proxy)
        val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        val hello = CompletableDeferred<JsonObject?>()
        val reader = process.inputStream.bufferedReader()
        thread(isDaemon = true, name = "browser-helper") { listen(reader, hello) }
        val said = withTimeoutOrNull(20.seconds) { hello.await() }
        if (said?.get("ready") != JsonPrimitive(true)) {
            process.destroy()
            val why = said?.string("error")
            // WebView2 missing is not passing, so the app's own browser is used from now on.
            if (why != null) broken = why
            AppLog.warn(Tag, "the browser helper did not start, ${why ?: "it gave no answer"}")
            throw Unavailable(why ?: "The browser helper did not start")
        }
        AppLog.info(Tag, "the browser helper started on WebView2 ${said.string("engine").orEmpty()}")
        Run(process, process.outputStream.bufferedWriter(), proxy)
    }

    private fun listen(reader: BufferedReader, hello: CompletableDeferred<JsonObject?>) {
        try {
            while (true) {
                val line = reader.readLine() ?: break
                val said = runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull() ?: continue
                val id = (said["id"] as? JsonPrimitive)?.longOrNull
                when {
                    id != null -> waiting[id]?.complete(said)

                    said.string("event") == "closed" -> (said["page"] as? JsonPrimitive)?.longOrNull?.let { page ->
                        closed.getOrPut(page) { CompletableDeferred() }.complete(Unit)
                    }

                    else -> hello.complete(said)
                }
            }
        } catch (_: Exception) {
        }
        // The helper ended, so nothing it was asked will be answered.
        hello.complete(null)
        val gone = PageLoadException("The browser helper ended")
        waiting.values.forEach { it.completeExceptionally(gone) }
        closed.values.forEach { it.complete(Unit) }
    }

    private suspend fun stop(old: Run) = withContext(Dispatchers.IO) {
        quietly {
            synchronized(old) {
                old.writer.write("{\"op\":\"quit\"}")
                old.writer.newLine()
                old.writer.flush()
            }
        }
        if (!old.process.waitFor(3, TimeUnit.SECONDS)) old.process.destroy()
        AppLog.debug(Tag, "the browser helper ended, no page was open")
    }
}

// The helper of this computer: on Windows, from the folder of the app's files, with its own profile beside the app's other data. Elsewhere, or when -Dsumizuri.browser=kcef asks for the app's own browser, there is none.
fun edgeHelperFor(dataFolder: File): EdgeHelper? {
    if (!System
            .getProperty("os.name")
            .orEmpty()
            .lowercase()
            .contains("win")
    ) {
        return null
    }
    if (System.getProperty("sumizuri.browser") == "kcef") return null
    val files =
        System.getProperty("compose.application.resources.dir") ?: System.getProperty("sumizuri.mpv.dir") ?: return null
    return EdgeHelper(File(files, "sumizuri-web.exe"), File(dataFolder, "browser-edge"))
}
