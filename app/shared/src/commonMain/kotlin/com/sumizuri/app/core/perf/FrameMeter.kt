package com.sumizuri.app.core.perf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.sumizuri.app.data.text.nowMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

// A frame that takes longer than this is slow, about two frames at 60 a second.
private const val SlowFrameMs = 33f

// How often the numbers are passed on, so showing them does not itself cost a frame each time.
private const val ReportEveryMs = 500L

// The frames are counted for this long after the last touch, move of the mouse or scroll, and the meter rests after it.
private const val ActiveForMs = 2_000L

// The watch that writes to the log counts for a shorter time after each press or scroll, as counting makes the app draw every frame.
private const val WatchForMs = 1_000L

// The frames drawn while the meter is on: how many a second, how long they took on average, the slowest, and how many were slow since it began. Idle says the meter is resting while nothing is used.
data class FrameStats(
    val fps: Float = 0f,
    val averageMs: Float = 0f,
    val worstMs: Float = 0f,
    val slow: Int = 0,
    val total: Int = 0,
    val idle: Boolean = true,
)

// When the app was last used, which the root of the app passes on for every touch, move of the mouse and scroll, and when it was last acted on, by a press or a scroll, which a move of the mouse alone is not.
object FrameActivity {
    internal val last = MutableStateFlow(0L)
    internal val lastAction = MutableStateFlow(0L)

    fun poke(action: Boolean = true) {
        val now = nowMillis()
        last.value = now
        if (action) lastAction.value = now
    }
}

// Counts the frames while the app is in use for the overlay and the performance page. Waiting for a frame asks for the next one, so a meter that counted all the time would keep the whole window drawing on every frame of the screen. It counts only from a use of the app until a moment after the last one, and rests between, when the app draws nothing of its own anyway.
@Composable
fun rememberFrameStats(): State<FrameStats> {
    val stats = remember { mutableStateOf(FrameStats()) }
    LaunchedEffect(Unit) {
        countFrames(
            FrameActivity.last,
            ActiveForMs,
            onRest = { stats.value = stats.value.copy(idle = true) },
        ) { all, _ ->
            stats.value = all
        }
    }
    return stats
}

// Watches the frames after every press and scroll for as long as the app runs, open overlay or not, and tells the watch of slow frames, drops and stutters so they reach the log.
suspend fun watchFrames() {
    try {
        countFrames(
            FrameActivity.lastAction,
            WatchForMs,
            onFrame = PerfWatch::slowFrame,
            onBurst = PerfWatch::stutter,
            onRest = PerfWatch::framesStopped,
        ) { _, now -> PerfWatch.frames(now) }
    } finally {
        PerfWatch.framesStopped()
    }
}

// Counts frames from each use until a while after the last one, and passes on two sets of numbers every half second: those since counting began, and those of the last half second, by which a drop is judged.
private suspend fun countFrames(
    used: StateFlow<Long>,
    activeMs: Long,
    onFrame: (Float) -> Unit = {},
    onBurst: (frames: Int, slow: Int, worstMs: Float) -> Unit = { _, _, _ -> },
    onRest: () -> Unit,
    onReport: (all: FrameStats, now: FrameStats) -> Unit,
) {
    var slow = 0
    var total = 0
    var worst = 0f
    while (true) {
        used.first { nowMillis() - it < activeMs }
        var last = withFrameNanos { it }
        var windowStart = last
        var frames = 0
        var sumMs = 0f
        var worstNow = 0f
        // The frames of this stretch of use alone, for a stutter that never lasts long enough to be a drop.
        var burstFrames = 0
        var burstSlow = 0
        var burstWorst = 0f
        while (nowMillis() - used.value < activeMs) {
            val now = withFrameNanos { it }
            val ms = (now - last) / 1_000_000f
            last = now
            frames++
            total++
            burstFrames++
            sumMs += ms
            if (ms > worst) worst = ms
            if (ms > worstNow) worstNow = ms
            if (ms > burstWorst) burstWorst = ms
            if (ms > SlowFrameMs) {
                slow++
                burstSlow++
            }
            onFrame(ms)
            val windowMs = (now - windowStart) / 1_000_000f
            if (windowMs >= ReportEveryMs) {
                val fps = frames * 1000f / windowMs
                onReport(
                    FrameStats(fps, sumMs / frames, worst, slow, total, idle = false),
                    FrameStats(fps, sumMs / frames, worstNow, slow, total, idle = false),
                )
                windowStart = now
                frames = 0
                sumMs = 0f
                worstNow = 0f
            }
        }
        onBurst(burstFrames, burstSlow, burstWorst)
        onRest()
    }
}

// Tells the frame meter the app is in use on every touch, move of the mouse and scroll anywhere under this piece. A move counts as acting only while something is held down, as a finger that scrolls a list does. It only looks at the events and leaves them to the pieces they are for.
fun Modifier.reportActivity(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            FrameActivity.poke(
                when (event.type) {
                    PointerEventType.Move -> event.changes.any { it.pressed }
                    PointerEventType.Enter, PointerEventType.Exit -> false
                    else -> true
                },
            )
        }
    }
}
