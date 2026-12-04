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

// Lets a pager be dragged with the mouse, the way a finger does, and settle on a page when it is let go: the next or the one before when the drag was quick, else the one nearest. Once the drag goes more along the pager than across it is the pager's, so the card pressed is not opened, and one the page around took first is left to it. A plain click is left to the cards. A reversed pager has its next page on the left.
@Composable
fun Modifier.mouseDragPager(
    pager: PagerState,
    vertical: Boolean = false,
    reversed: Boolean = false,
    onDrag: () -> Unit = {},
): Modifier {
    val scope = rememberCoroutineScope()
    val dragged by rememberUpdatedState(onDrag)
    return pointerInput(pager, vertical, reversed) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Mouse) return@awaitEachGesture
            // A press stops a card that is still sliding into place, so the drag does not pull against it.
            if (pager.isScrollInProgress) scope.launch { pager.stopScroll(MutatePriority.UserInput) }
            val start = pager.currentPage
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var movedAlong = 0f
            var movedAcross = 0f
            var dragging = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!dragging && MouseDragClaim.isClaimed(down.id)) return@awaitEachGesture
                tracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) break
                // The page around took the drag first, as one that goes across the pager, so the cards stay where they are.
                if (!dragging && change.isConsumed) return@awaitEachGesture
                val delta = change.position - change.previousPosition
                val along = if (vertical) delta.y else delta.x
                movedAlong += along
                movedAcross += if (vertical) delta.x else delta.y
                if (!dragging && abs(movedAlong) > viewConfiguration.touchSlop && abs(movedAlong) > abs(movedAcross)) {
                    dragging = true
                    dragged()
                }
                if (!dragging) continue
                change.consume()
                pager.dispatchRawDelta(if (reversed) along else -along)
            }
            if (!dragging) return@awaitEachGesture
            val velocity = tracker.calculateVelocity()
            val speed = (if (vertical) velocity.y else velocity.x) * if (reversed) -1f else 1f
            val target = when {
                speed < -TurnSpeed -> start + 1
                speed > TurnSpeed -> start - 1
                else -> pager.currentPage
            }.coerceIn(0, (pager.pageCount - 1).coerceAtLeast(0))
            scope.launch { pager.animateScrollToPage(target) }
        }
    }
}
