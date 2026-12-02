package com.sumizuri.app.ui.kit.scroll

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.launch
import kotlin.math.abs

// How fast a let go drag must be, in pixels a second, to turn to the next page even when it moved less than half of one.
private const val TurnSpeed = 400f

// Lets a sideways pager be dragged with the mouse, the way a finger does, and settle on a page when it is let go: the next or the one before when the drag was quick, else the one nearest. Once the drag goes more sideways than up and down it is the pager's, so the card pressed is not opened, and one the page around took first is left to it. A plain click is left to the cards.
@Composable
fun Modifier.mouseDragPager(pager: PagerState, onDrag: () -> Unit = {}): Modifier {
    val scope = rememberCoroutineScope()
    val dragged by rememberUpdatedState(onDrag)
    return pointerInput(pager) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            // A press stops a card that is still sliding into place, so the drag does not pull against it.
            if (pager.isScrollInProgress) scope.launch { pager.stopScroll(MutatePriority.UserInput) }
            val start = pager.currentPage
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var movedX = 0f
            var movedY = 0f
            var dragging = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!dragging && MouseDragClaim.isClaimed(down.id)) return@awaitEachGesture
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) break
                // The page around took the drag first, as one that goes more up and down than sideways, so the cards stay where they are.
                if (!dragging && change.isConsumed) return@awaitEachGesture
                val delta = change.position - change.previousPosition
                movedX += delta.x
                movedY += delta.y
                if (!dragging && abs(movedX) > viewConfiguration.touchSlop && abs(movedX) > abs(movedY)) {
                    dragging = true
                    dragged()
                }
                if (!dragging) continue
                change.consume()
                pager.dispatchRawDelta(-delta.x)
            }
            if (!dragging) return@awaitEachGesture
            val speed = tracker.calculateVelocity().x
            val target = when {
                speed < -TurnSpeed -> start + 1
                speed > TurnSpeed -> start - 1
                else -> pager.currentPage
            }.coerceIn(0, (pager.pageCount - 1).coerceAtLeast(0))
            scope.launch { pager.animateScrollToPage(target) }
        }
    }
}
