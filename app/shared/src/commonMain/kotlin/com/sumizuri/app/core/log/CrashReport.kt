package com.sumizuri.app.core.log

import com.sumizuri.app.core.quietly
import com.sumizuri.app.BuildInfo
import com.sumizuri.app.data.text.nowMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okio.FileSystem
import okio.Path
import kotlin.time.Instant

// How many of the last lines of the log go into a report.
private const val ReportLines = 200

// The report written as the app stops, and the one kept after the next start until it is dismissed.
private const val FreshName = "crash.txt"
private const val KeptName = "crash-last.txt"

// Kept while the app is on screen, so a run that ended without leaving the screen is known on the next start.
private const val InUseName = "in-use.txt"

// The line of a report that names the error, which the log shows on the next start.
private const val ErrorLine = "Error: "

// Keeps what made the app stop. The report is written at once while the app stops, since nothing that waits would still run. On the next start it goes into the log, and the Logs page shows it until it is dismissed.
object CrashReport {
    private var folder: Path? = null

    private val mutableLast = MutableStateFlow<String?>(null)
    val last: StateFlow<String?> = mutableLast

    // Called once by each platform as it starts, with the folder of the app and the log file of the run before, where one is kept.
    fun install(folder: Path, earlierLog: Path? = null) {
        if (this.folder != null) return
        this.folder = folder
        val fs = FileSystem.SYSTEM
        runCatching {
            val fresh = folder / FreshName
            val kept = folder / KeptName
            val inUse = folder / InUseName
            val crashed = fs.exists(fresh)
            if (!crashed && fs.exists(inUse)) suddenEnd(kept, earlierLog)
            fs.delete(inUse)
            if (crashed) {
                fs.atomicMove(fresh, kept)
                val error = fs.read(kept) { readUtf8() }.lineSequence().firstOrNull { it.startsWith(ErrorLine) }
                AppLog.error(
                    "crash",
                    "the app stopped on its last run, ${error?.removePrefix(ErrorLine) ?: "no error was named"}",
                )
            }
            if (fs.exists(kept)) mutableLast.value = fs.read(kept) { readUtf8() }
        }.onFailure { AppLog.warn("crash", "the report of the last run could not be read, ${it.message}") }
        installCrashHook(::write)
    }

    // Told by the platform as the app comes on screen and as it leaves it. A run that ends while this is on ended on its own, so the next start reports it.
    fun inUse(on: Boolean) {
        // Leaving the app on purpose shows its start went well.
        if (!on) StartGuard.settled()
        val at = (folder ?: return) / InUseName
        quietly {
            if (on) FileSystem.SYSTEM.write(at) { writeUtf8(nowMillis().toString()) } else FileSystem.SYSTEM.delete(at)
        }
    }

    // The app ended while in use with no error it could catch. The report holds the last lines of that run's log file.
    private fun suddenEnd(kept: Path, earlierLog: Path?) {
        val fs = FileSystem.SYSTEM
        val lines = earlierLog
            ?.takeIf { fs.exists(it) }
            ?.let { file -> fs.read(file) { readUtf8() }.lines().filter { it.isNotBlank() }.takeLast(ReportLines) }
        val report = buildString {
            appendLine("Sumizuri ${BuildInfo.Version}, ${Instant.fromEpochMilliseconds(nowMillis())}")
            appendLine("${ErrorLine}the app ended while in use, with no error it could catch")
            appendLine()
            appendLine(
                "The system may have closed it for using too much memory or for hanging, native code may have failed, " +
                    "or it was stopped from a computer or by an install.",
            )
            appendLine()
            if (lines == null) {
                appendLine("No log file of that run was kept.")
            } else {
                appendLine("The last lines of the log of that run:")
                append(lines.joinToString("\n"))
            }
        }.redacted()
        fs.write(kept) { writeUtf8(report) }
        AppLog.error("crash", "the app ended on its last run while in use, with no error it could catch")
    }

    fun dismiss() {
        mutableLast.value = null
        folder?.let { quietly { FileSystem.SYSTEM.delete(it / KeptName) } }
    }

    private fun write(error: Throwable) {
        val folder = folder ?: return
        AppLog.error("crash", "the app hit an error it could not handle", error)
        val report = buildString {
            appendLine("Sumizuri ${BuildInfo.Version}, ${Instant.fromEpochMilliseconds(nowMillis())}")
            appendLine("$ErrorLine${error::class.simpleName}: ${error.message}")
            appendLine()
            appendLine(error.stackTraceToString())
            appendLine("The last lines of the log:")
            append(AppLog.text(ReportLines))
        }.redacted()
        quietly { FileSystem.SYSTEM.write(folder / FreshName) { writeUtf8(report) } }
    }
}

// Calls back with an error nothing caught, before the app stops as it would have.
internal expect fun installCrashHook(onCrash: (Throwable) -> Unit)

// Closes the app as a real crash would, used only by the test of safe mode in builds for testing.
internal expect fun crashForTest(message: String)
