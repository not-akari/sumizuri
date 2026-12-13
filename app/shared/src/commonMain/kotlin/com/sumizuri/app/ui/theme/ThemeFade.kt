package com.sumizuri.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import com.sumizuri.app.data.text.nowMillis
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds

// How long a press is taken as the place a change of look starts from.
private const val OriginMs = 4000L

// Where the last press on the screen landed, so a change of look spreads out from what was pressed. A TV, which has no presses, gives the middle of the card that was chosen.
object ThemeReveal {
    internal var origin: Offset? = null
    internal var at = 0L

    fun from(point: Offset) {
        origin = point
        at = nowMillis()
    }
}

// How long a change of look waits for its picture of the old look before it changes without one, as a window out of sight draws nothing.
private const val CaptureWaitMs = 250L

// The change of look under way: the look shown now, the one held back while the old look is taken, and the picture of the old look while it is drawn over the new one.
private class FadeState<T>(first: T, key: Any) {
    var shownKey by mutableStateOf(key)
    var held: T = first
    var capture = false
    var captured = false
    var covering by mutableStateOf(false)
    var release = false
    var center: Offset? = null
    val redraw = mutableIntStateOf(0)
    val hole = Path()
}

// A change of look, such as another theme or light and dark, spreads out from where it was asked for, as ink soaks into paper, or with spread off simply fades. When the key changes, the new value is held back for one frame while the screen is taken as a picture in the old look. Then the screen is built once in the new look, and that picture is drawn around a growing circle and dropped at the end. The rest of the time the screen is drawn as it is, with no picture taken, which matters where taking one costs a pass over the whole screen, as on an iPhone or a computer. A change of the value that keeps the key shows at once.
@Composable
internal fun <T> ThemeFade(key: Any, value: T, spread: Boolean = true, content: @Composable (T) -> Unit) {
    val picture = rememberGraphicsLayer()
    val state = remember { FadeState(value, key) }
    val progress = remember { Animatable(0f) }
    val ms = motionMs(AppMotion.Page + 260)
    val holding = key != state.shownKey && ms > 0
    val shown = if (holding) state.held else value.also { state.held = it }
    LaunchedEffect(key) {
        if (key == state.shownKey) return@LaunchedEffect
        if (ms <= 0) {
            state.shownKey = key
            return@LaunchedEffect
        }
        try {
            // The next draw takes the screen as it is, still in the old look.
            state.captured = false
            state.capture = true
            state.redraw.intValue++
            val taken = withTimeoutOrNull(CaptureWaitMs.milliseconds) {
                while (!state.captured) withFrameNanos { }
            } != null
            state.capture = false
            if (!taken) {
                state.shownKey = key
                return@LaunchedEffect
            }
            state.center = ThemeReveal.origin?.takeIf { nowMillis() - ThemeReveal.at < OriginMs }
            progress.snapTo(0f)
            // The picture covers the screen fully before the new look is built under it, so the change never flashes.
            state.covering = true
            state.shownKey = key
            progress.animateTo(1f, tween(ms, easing = FastOutSlowInEasing))
        } finally {
            state.capture = false
            state.covering = false
            state.release = true
            state.redraw.intValue++
        }
    }
    Box(
        Modifier
            .then(if (spread) Modifier.trackPresses() else Modifier)
            .drawWithContent {
                state.redraw.intValue
                if (state.capture) {
                    picture.record { this@drawWithContent.drawContent() }
                    state.captured = true
                    drawLayer(picture)
                    return@drawWithContent
                }
                drawContent()
                if (!state.covering) {
                    // The picture of the old look is let go once the change is over.
                    if (state.release) {
                        state.release = false
                        picture.record(size = IntSize.Zero) { }
                    }
                    return@drawWithContent
                }
                if (!spread) {
                    picture.alpha = 1f - progress.value
                    drawLayer(picture)
                    picture.alpha = 1f
                    return@drawWithContent
                }
                val center = state.center ?: Offset(size.width / 2f, size.height / 2f)
                // The circle reaches the farthest corner at the end, so nothing of the old look is left.
                val far = max(
                    max(hypot(center.x, center.y), hypot(size.width - center.x, center.y)),
                    max(hypot(center.x, size.height - center.y), hypot(size.width - center.x, size.height - center.y)),
                )
                val radius = far * progress.value
                state.hole.rewind()
                state.hole.addOval(Rect(center, radius))
                clipPath(state.hole, ClipOp.Difference) { drawLayer(picture) }
            },
        propagateMinConstraints = true,
    ) { content(shown) }
}

// Keeps where each press lands for the change of look to start from. It only listens, so every press still reaches what is under it.
private fun Modifier.trackPresses(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Press) event.changes.firstOrNull()?.let { ThemeReveal.from(it.position) }
        }
    }
}
