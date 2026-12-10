package com.sumizuri.app.core.log

import com.sumizuri.app.BuildInfo
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.backup.copyLibrary
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path

// How many starts in a row may end before the app was open a while, after which the next start opens safe mode first.
private const val TriesBeforeRescue = 3

// Holds the count of starts that have not yet stayed open long enough, and the version they were made with.
private const val TriesName = "start-tries.txt"

// Asks the next start to open safe mode, left by the app or by a shortcut that could not open it at once.
private const val AskName = "safe-next.txt"

// The copy the app makes on its own when its starts first keep failing, replaced by the next one so only one is kept.
internal const val AutoCopyName = "sumizuri_rescue_auto"

// How many starts the test of safe mode still closes.
private const val CrashTestName = "crash-test.txt"

// How long the app stays on screen before its start counts as good. It covers the checks that run a little after the app opens.
const val StartSettleMs = 60_000L

// Why safe mode opened: the starts before kept failing, or the person asked for it.
enum class RescueReason { Crashes, Asked }

// Counts the starts that ended before the app was open a while, such as ones that close at once or hang. After a few in a row the app holds back its library, copies it once on its own, and opens safe mode, which asks first whether to copy it and how to start.
object StartGuard {
    // The folder of the app, which safe mode copies the library from.
    var folder: Path? = null
        private set

    // The file of the first library where it lives outside the folder of the app, as on Android, so a copy takes it too.
    var library: Path? = null
        private set

    private val mutableHolding = MutableStateFlow(false)

    // True while safe mode is shown in place of the app, which then has not opened the library yet.
    val holding: StateFlow<Boolean> = mutableHolding

    var reason = RescueReason.Crashes
        private set

    // How many starts in a row ended early before this one.
    var failedStarts = 0
        private set

    private val mutableAutoCopy = MutableStateFlow<Path?>(null)

    // Where the copy the app made on its own on this start went, once it is whole.
    val autoCopy: StateFlow<Path?> = mutableAutoCopy

    // Whether this run was started from safe mode, which leaves out what the app does on its own as it opens.
    var safe = false
        private set

    private val mutableAskNext = MutableStateFlow(false)

    // Whether the next start was asked to open safe mode.
    val askNext: StateFlow<Boolean> = mutableAskNext

    // Called once as the screen of the app opens, before the library does, with the folder of the app. A start that asks for safe mode opens it whatever the count.
    fun begin(folder: Path, asked: Boolean = false, library: Path? = null) {
        if (this.folder != null) return
        this.folder = folder
        this.library = library
        val fs = FileSystem.SYSTEM
        runCatching {
            val askFile = folder / AskName
            val askedBefore = fs.exists(askFile)
            if (askedBefore) fs.delete(askFile)
            mutableAskNext.value = false
            val tries = folder / TriesName
            val saved = if (fs.exists(tries)) fs.read(tries) { readUtf8() }.trim().split(' ') else emptyList()
            // A new version may have fixed what closed the app, so its first start begins the count again.
            val earlier = if (saved.getOrNull(1) == BuildInfo.Version) saved.firstOrNull()?.toIntOrNull() ?: 0 else 0
            failedStarts = earlier
            fs.write(tries) { writeUtf8("${earlier + 1} ${BuildInfo.Version}") }
            when {
                asked || askedBefore -> hold(RescueReason.Asked)

                earlier >= TriesBeforeRescue -> {
                    hold(RescueReason.Crashes)
                    // The first time the count is reached the library is copied as it is, in case safe mode itself cannot show. It is copied away from the screen, so a big library does not hold up the start.
                    if (earlier == TriesBeforeRescue) copyOnItsOwn(folder)
                }
            }
        }.onFailure { AppLog.warn("crash", "the count of starts could not be kept, ${it.message}") }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun copyOnItsOwn(folder: Path) {
        GlobalScope.launch(Dispatchers.IO) {
            runCatching { copyLibrary(folder, AutoCopyName, library, replace = true) }
                .onSuccess { mutableAutoCopy.value = it }
                .onFailure { AppLog.warn("crash", "the library could not be copied on its own, ${it.message}") }
        }
    }

    private fun hold(why: RescueReason) {
        reason = why
        mutableHolding.value = true
        val said = if (why ==
            RescueReason.Asked
        ) {
            "it was asked for"
        } else {
            "the app ended early on its last $failedStarts starts"
        }
        AppLog.warn("crash", "safe mode opens first, since $said")
    }

    // The app was open long enough, or the person left it, so the starts before no longer count. Safe mode itself never counts as a good start.
    fun settled() {
        if (mutableHolding.value) return
        val at = (folder ?: return) / TriesName
        quietly { FileSystem.SYSTEM.delete(at) }
    }

    // The person chose how to start from safe mode. The count stays until this start goes well, so one more early end brings safe mode back.
    fun release(safe: Boolean) {
        this.safe = safe
        if (safe) AppLog.info("crash", "the app starts in safe mode, without what it does on its own as it opens")
        mutableHolding.value = false
    }

    // The test of safe mode in builds for testing: the app closes now and on the next starts, so the start after them opens safe mode.
    fun crashTest(starts: Int) {
        val at = (folder ?: return) / CrashTestName
        quietly { FileSystem.SYSTEM.write(at) { writeUtf8(starts.toString()) } }
        crashForTest("the test of safe mode closed the app")
    }

    // Whether this start is one the test of safe mode closes, which counts it down.
    fun takeCrashTest(): Boolean {
        val at = (folder ?: return false) / CrashTestName
        return runCatching {
            val fs = FileSystem.SYSTEM
            if (!fs.exists(at)) return false
            val left = fs.read(at) { readUtf8() }.trim().toIntOrNull() ?: 0
            if (left <= 1) fs.delete(at) else fs.write(at) { writeUtf8((left - 1).toString()) }
            left > 0
        }.getOrDefault(false)
    }

    // Asks the next start to open safe mode, or takes that back. The folder of the app is given where this start has not begun yet.
    fun askNextStart(on: Boolean, app: Path? = folder) {
        val at = (app ?: return) / AskName
        quietly {
            if (on) FileSystem.SYSTEM.write(at) { writeUtf8(BuildInfo.Version) } else FileSystem.SYSTEM.delete(at)
            mutableAskNext.value = on
        }
    }
}
