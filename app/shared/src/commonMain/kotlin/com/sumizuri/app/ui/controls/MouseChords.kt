package com.sumizuri.app.ui.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isForwardPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.sumizuri.app.playback.touchPlayer
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.mouse_back
import com.sumizuri.app.shared.resources.mouse_forward
import com.sumizuri.app.shared.resources.mouse_middle
import com.sumizuri.app.shared.resources.mouse_scroll_left
import com.sumizuri.app.shared.resources.mouse_scroll_right
import com.sumizuri.app.shared.resources.mouse_wheel_down
import com.sumizuri.app.shared.resources.mouse_wheel_up
import org.jetbrains.compose.resources.StringResource
import kotlin.concurrent.Volatile
import kotlin.math.abs

// The side buttons, the wheel button and the turns of the wheel of a mouse are bound like keys, by names of their own, so they are saved, listed and checked for clashes the same way.
private const val Back = "Mouse4"
private const val Forward = "Mouse5"
private const val Middle = "MouseMiddle"
private const val WheelUp = "WheelUp"
private const val WheelDown = "WheelDown"
const val ScrollLeft = "ScrollLeft"
const val ScrollRight = "ScrollRight"

// How far a sideways scroll goes before it counts, which is one step of a tilting wheel, and how long it must rest before the next one counts. A swipe on a touchpad sends many small steps and then slows down, so it is one turn however long it goes on.
private const val SwipeStep = 1f
private const val SwipeRestMs = 250L

// How soon after a sideways swipe that was used a press of the back button is taken as part of it. Some touchpads send one at the end of the swipe.
private const val SwipeBackMs = 700L

private val MouseLabels = mapOf(
    Back to Res.string.mouse_back,
    Forward to Res.string.mouse_forward,
    Middle to Res.string.mouse_middle,
    WheelUp to Res.string.mouse_wheel_up,
    WheelDown to Res.string.mouse_wheel_down,
    ScrollLeft to Res.string.mouse_scroll_left,
    ScrollRight to Res.string.mouse_scroll_right,
)

// The words for a mouse button name, or null when the name is not one.
internal fun labelOfMouse(name: String): StringResource? = MouseLabels[name]

internal fun isMouseKey(name: String): Boolean = name in MouseLabels

// A turn of the wheel or a sideways scroll, which move the pages when nothing is bound to them, so binding one needs a key held.
internal fun isWheelKey(name: String): Boolean =
    name == WheelUp || name == WheelDown || name == ScrollLeft || name == ScrollRight

// When a sideways swipe was last used, shared by every place that listens, as the back button that may follow it goes to another one.
private object SwipeUsed {
    @Volatile
    var at = -SwipeBackMs
}

// Which of the bindable buttons were down.
private class Held(val back: Boolean, val forward: Boolean, val middle: Boolean)

private fun PointerEvent.held() = Held(buttons.isBackPressed, buttons.isForwardPressed, buttons.isTertiaryPressed)

// The chord of a bindable button that this event pressed or of a turn of the wheel, or null for any other event and for the buttons that click and open menus.
private fun PointerEvent.pressed(before: Held): KeyChord? {
    val turn = if (type == PointerEventType.Scroll) changes.firstOrNull()?.scrollDelta?.y ?: 0f else 0f
    // A back press that ends a swipe is part of the swipe.
    if (buttons.isBackPressed && !before.back && uptime() - SwipeUsed.at < SwipeBackMs) return null
    if (type != PointerEventType.Press && turn == 0f) return null
    val name = when {
        turn < 0f -> WheelUp
        turn > 0f -> WheelDown
        buttons.isBackPressed && !before.back -> Back
        buttons.isForwardPressed && !before.forward -> Forward
        buttons.isTertiaryPressed && !before.middle -> Middle
        else -> return null
    }
    return chordOf(name)
}

private fun PointerEvent.uptime() = changes.firstOrNull()?.uptimeMillis ?: 0L

private fun PointerEvent.chordOf(name: String) = KeyChord(
    name,
    ctrl = keyboardModifiers.isCtrlPressed,
    // A Mac says Shift is held on every sideways scroll, so it is left out of those.
    shift = keyboardModifiers.isShiftPressed && name != ScrollLeft && name != ScrollRight,
    alt = keyboardModifiers.isAltPressed,
    meta = keyboardModifiers.isMetaPressed,
)

// How far a scroll goes sideways, or 0 when it goes more up and down.
private fun PointerEvent.sideways(): Float {
    if (type != PointerEventType.Scroll) return 0f
    val delta = changes.firstOrNull()?.scrollDelta ?: return 0f
    return if (abs(delta.x) > abs(delta.y)) delta.x else 0f
}

// One sideways swipe: how far it went, whether it already counted, and whether the place took it.
private class Swipe {
    var lastAt = 0L
    var gone = 0f
    var counted = false
    var taken = false

    fun restart() {
        gone = 0f
        counted = false
        taken = false
    }
}

// Listens for the mouse buttons that can be bound, over everything under it and before it. The callback says whether it did something, and a press it did not use goes on to what is under. A sideways swipe counts once, and a place that holds swipes keeps the whole of one from what is under, so the pages do not also slide a little.
@Composable
fun Modifier.mouseChords(holdsSwipe: (KeyChord) -> Boolean = { false }, onChord: (KeyChord) -> Boolean): Modifier {
    val act by rememberUpdatedState(onChord)
    val holds by rememberUpdatedState(holdsSwipe)
    // A phone has no side buttons to listen for, so it listens to nothing and leaves every touch alone.
    if (touchPlayer) return this
    return pointerInput(Unit) {
        awaitPointerEventScope {
            var before = Held(false, false, false)
            val swipe = Swipe()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val sideways = event.sideways()
                if (sideways != 0f) {
                    val now = event.uptime()
                    if (now - swipe.lastAt > SwipeRestMs) swipe.restart()
                    swipe.lastAt = now
                    swipe.gone += sideways
                    val chord = event.chordOf(if (swipe.gone > 0f) ScrollRight else ScrollLeft)
                    if (!swipe.counted && abs(swipe.gone) >= SwipeStep) {
                        swipe.counted = true
                        if (act(chord)) swipe.taken = true
                    }
                    if (swipe.taken || holds(chord)) {
                        if (swipe.taken) SwipeUsed.at = now
                        event.changes.forEach { it.consume() }
                    }
                    continue
                }
                val chord = event.pressed(before)
                before = event.held()
                if (chord != null && act(chord)) event.changes.forEach { it.consume() }
            }
        }
    }
}
