package com.sumizuri.app.ui.kit.scroll

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

// The slowest a let go drag still flings at, in pixels a second.
private const val FlingFrom = 50f

// Lets a list be moved by pressing the mouse on it and dragging, the way a finger does, and glide on when it is let go while moving. A mouse does not scroll a list that way by itself. The drag is watched before the rows see it, and once it goes more along the list than across it is the list's and the rows that were pressed are let go. A plain click is left to the rows, and a press stops a glide. A drag the page around took first is left to it. Pulling down at the top of the list is told to the page, for the refresh.
@Composable
fun Modifier.mouseDragScroll(state: ScrollableState, horizontal: Boolean = false, onDrag: () -> Unit = {}): Modifier {
    val pull = LocalDragPull.current
    val dragged by rememberUpdatedState(onDrag)
    val scope = rememberCoroutineScope()
    val decay = rememberSplineBasedDecay<Float>()
    val glide = remember { arrayOfNulls<Job>(1) }
    return pointerInput(state, horizontal, pull) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            glide[0]?.cancel()
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var moved = Offset.Zero
            var dragging = false
            var pulled = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                // A part of the page that keeps its own drag, such as a handle for putting rows in order, has the press.
                if (!dragging && MouseDragClaim.isClaimed(down.id)) return@awaitEachGesture
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) break
                if (!dragging && change.isConsumed) return@awaitEachGesture
                val delta = change.position - change.previousPosition
                val along = if (horizontal) delta.x else delta.y
                moved += delta
                val main = if (horizontal) moved.x else moved.y
                val cross = if (horizontal) moved.y else moved.x
                if (!dragging && abs(main) > viewConfiguration.touchSlop && abs(main) > abs(cross)) {
                    dragging = true
                    dragged()
                }
                if (!dragging) continue
                change.consume()
                // A pull down past the top is kept apart from the scroll, and is given back first when the mouse turns around.
                var rest = -along
                if (pull != null && !horizontal) {
                    if (rest > 0f && pulled > 0f) {
                        val back = min(pulled, rest)
                        pulled -= back
                        rest -= back
                    }
                    val used = if (rest != 0f) state.dispatchRawDelta(rest) else 0f
                    val left = rest - used
                    if (left < 0f) pulled += -left
                    pull.moved(pulled)
                } else {
                    state.dispatchRawDelta(rest)
                }
            }
            if (!dragging) return@awaitEachGesture
            pull?.released()
            // A pull for the refresh is not flung, so the list does not run off while it reloads.
            if (pulled > 0f) return@awaitEachGesture
            val speed = tracker.calculateVelocity().let { if (horizontal) it.x else it.y }
            if (abs(speed) < FlingFrom) return@awaitEachGesture
            glide[0] = scope.launch {
                state.scroll {
                    var last = 0f
                    // It stops at either end of the list instead of pushing on at nothing.
                    AnimationState(0f, -speed).animateDecay(decay) {
                        val step = value - last
                        last = value
                        if (abs(step - scrollBy(step)) > 0.5f) cancelAnimation()
                    }
                }
            }
        }
    }
}
