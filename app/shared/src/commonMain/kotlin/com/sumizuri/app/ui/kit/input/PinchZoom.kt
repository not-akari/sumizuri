package com.sumizuri.app.ui.kit.input

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.exp

// Under this the content counts as not zoomed, so it snaps back and a single finger scrolls it again.
private const val Snap = 1.02f

// How much one notch of the mouse wheel zooms with the control key held.
private const val WheelStep = 0.1f

// Two taps within this many milliseconds, and this many dp of each other, are a double tap, which zooms in to the scale below or back out.
private const val DoubleTapGap = 300L
private const val DoubleTapReach = 48
private const val DoubleTapScale = 2.5f

// How much of the window one step across a zoomed page moves, so a strip of what was seen stays in sight.
private const val StepShare = 0.85f

// The zoom of what is under the fingers, kept outside of it so the content can ask how far it is zoomed, find where a tap lands on the window, and step across it.
class PinchZoomState internal constructor(private val scope: CoroutineScope, private val maxScale: Float) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    internal var size by mutableStateOf(IntSize.Zero)
    internal var glideMs = 0
    private var glide: Job? = null

    val zoomed: Boolean get() = scale > Snap

    // Where a point of the content is drawn on the window, which is where a finger has to go to reach it.
    fun onWindow(point: Offset): Offset {
        val middle = Offset(size.width / 2f, size.height / 2f)
        return (point - middle) * scale + middle + offset
    }

    // How far the offset can go each way before the content leaves the window.
    private fun limits(at: Float = scale) = Offset(size.width * (at - 1f) / 2f, size.height * (at - 1f) / 2f)

    // Where a zoom by the factor around the focus ends: the point under it stays where it is, and the content never leaves the window.
    internal fun zoomed(focus: Offset, factor: Float, pan: Offset): Pair<Float, Offset>? {
        // A gesture with no finger that was already down gives no centroid, and one NaN in the scale or offset leaves the content drawn nowhere.
        if (!focus.isSpecified || !pan.isSpecified || !factor.isFinite() || !focus.x.isFinite() || !focus.y.isFinite() || !pan.x.isFinite() || !pan.y.isFinite()) return null
        val next = (scale * factor).coerceIn(1f, maxScale)
        if (next < Snap) return 1f to Offset.Zero
        val from = focus - Offset(size.width / 2f, size.height / 2f)
        val moved = from - (from - offset) * (next / scale) + pan
        val limit = limits(next)
        return next to Offset(moved.x.coerceIn(-limit.x, limit.x), moved.y.coerceIn(-limit.y, limit.y))
    }

    // Fingers and the wheel move the zoom at once, and take over from a glide that is still going.
    internal fun zoomAt(focus: Offset, factor: Float, pan: Offset) {
        val (next, moved) = zoomed(focus, factor, pan) ?: return
        glide?.cancel()
        scale = next
        offset = moved
    }

    // A double tap and a step glide to where they go, unless the person asked for less motion.
    internal fun glideTo(target: Float, to: Offset) {
        glide?.cancel()
        if (glideMs <= 0) {
            scale = target
            offset = to
            return
        }
        val fromScale = scale
        val fromOffset = offset
        glide = scope.launch {
            animate(0f, 1f, animationSpec = tween(glideMs, easing = AppMotion.Entrance)) { t, _ ->
                scale = fromScale + (target - fromScale) * t
                offset = lerp(fromOffset, to, t)
            }
        }
    }

    // Moves a zoomed view one step on in reading order: across the row the way the page reads, then down a row starting again at its first side. Back goes the other way. Says false when the view is already at the end that way, or not zoomed, so the page can turn instead.
    fun step(forward: Boolean, rightToLeft: Boolean): Boolean {
        if (!zoomed) return false
        val limit = limits()
        val across = size.width * StepShare
        val down = size.height * StepShare
        // A larger offset shows more of the left of the content, so reading right to left moves it up.
        val onward = if (rightToLeft == forward) 1f else -1f
        val rowStart = if (rightToLeft == forward) -limit.x else limit.x
        val x = offset.x
        val y = offset.y
        val edge = 0.5f
        val target = when {
            if (onward > 0) x < limit.x - edge else x > -limit.x + edge ->
                Offset((x + onward * across).coerceIn(-limit.x, limit.x), y)

            if (forward) y > -limit.y + edge else y < limit.y - edge ->
                Offset(rowStart, (y + if (forward) -down else down).coerceIn(-limit.y, limit.y))

            else -> return false
        }
        glideTo(scale, target)
        return true
    }

    // Puts a zoomed view at the start of a page, or at its end when going back, for the page a step turned to.
    fun toPageEdge(start: Boolean, rightToLeft: Boolean) {
        if (!zoomed) return
        val limit = limits()
        val x = if (rightToLeft == start) -limit.x else limit.x
        glide?.cancel()
        offset = Offset(x, if (start) limit.y else -limit.y)
    }
}

// The zoom of the reader around its pages, for the pages to step across while zoomed. Null where nothing is zoomed.
val LocalPinchZoom = staticCompositionLocalOf<PinchZoomState?> { null }

@Composable
fun rememberPinchZoomState(maxScale: Float = 5f): PinchZoomState {
    val scope = rememberCoroutineScope()
    return remember(maxScale) { PinchZoomState(scope, maxScale) }
}

// Two fingers zoom and move what is under them, and with the control key the mouse wheel zooms. While zoomed one finger moves it too. Fingers are taken before the content under them, and only while zoomed or with two fingers down.
@Composable
fun Modifier.pinchZoom(state: PinchZoomState = rememberPinchZoomState()): Modifier {
    val glideMs by rememberUpdatedState(motionMs(AppMotion.Page))
    state.glideMs = glideMs
    return this
        .onSizeChanged { state.size = it }
        .pointerInput(state) {
            var lastTapAt = -DoubleTapGap
            var lastTapPosition = Offset.Zero
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var tap = true
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2 || state.zoomed) {
                        state.zoomAt(event.calculateCentroid(useCurrent = false), event.calculateZoom(), event.calculatePan())
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                    if (event.changes.size > 1 || event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) tap = false
                    if (tap && event.changes.none { it.pressed }) {
                        val up = event.changes.first()
                        if (up.uptimeMillis - lastTapAt <= DoubleTapGap && (up.position - lastTapPosition).getDistance() <= DoubleTapReach.dp.toPx()) {
                            // The second tap is taken here, so what is under it does not act on it too.
                            up.consume()
                            lastTapAt = -DoubleTapGap
                            if (state.zoomed) {
                                state.glideTo(1f, Offset.Zero)
                            } else {
                                state.zoomed(up.position, DoubleTapScale, Offset.Zero)?.let { (next, moved) -> state.glideTo(next, moved) }
                            }
                        } else {
                            lastTapAt = up.uptimeMillis
                            lastTapPosition = up.position
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }.pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Scroll && event.keyboardModifiers.isCtrlPressed) {
                        val change = event.changes.first()
                        state.zoomAt(change.position, exp(-change.scrollDelta.y * WheelStep), Offset.Zero)
                        change.consume()
                    }
                }
            }
        }.graphicsLayer {
            scaleX = state.scale
            scaleY = state.scale
            translationX = state.offset.x
            translationY = state.offset.y
        }
}
