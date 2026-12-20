package com.sumizuri.app.feature.reader.view

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import com.sumizuri.app.data.model.controls.KeyBind
import com.sumizuri.app.data.model.controls.KeyPlace
import com.sumizuri.app.data.model.controls.ReaderAction
import com.sumizuri.app.data.model.controls.TapLayout
import com.sumizuri.app.data.model.controls.readerActionOf
import com.sumizuri.app.feature.reader.at
import com.sumizuri.app.ui.controls.KeyChord
import com.sumizuri.app.ui.controls.LocalKeyBinds
import com.sumizuri.app.ui.controls.LocalReaderControls
import com.sumizuri.app.ui.controls.ScrollLeft
import com.sumizuri.app.ui.controls.ScrollRight
import com.sumizuri.app.ui.controls.mouseChords
import com.sumizuri.app.ui.controls.toChord
import com.sumizuri.app.ui.kit.input.LocalPinchZoom
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

// Turns the keys and the taps into the actions the person bound to them. A key runs every step of its binding in turn. A tap is looked up in the grid of the layout by how far across and down it landed. The callback says whether it did the action, and is told whether it came from a tap, since a tap and a key may move by different steps, and the value a key set for the action, such as the share of the screen for a scroll.
@Composable
fun Modifier.readerInput(
    layout: TapLayout,
    onAction: (action: ReaderAction, tap: Boolean, value: Float?) -> Boolean,
): Modifier {
    val focus = remember { FocusRequester() }
    val controls by rememberUpdatedState(LocalReaderControls.current)
    val binds by rememberUpdatedState(LocalKeyBinds.current)
    val act by rememberUpdatedState(onAction)
    val zoom by rememberUpdatedState(LocalPinchZoom.current)

    // Runs an action where it does not matter whether the reader did it.
    fun perform(action: ReaderAction, tap: Boolean) {
        val _ = act(action, tap, null)
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    return this
        .mouseChords(
            holdsSwipe = { binds.find(KeyPlace.Reader, it) != null || turnsBySwipe(layout, it) != null },
        ) { chord ->
            val bind = binds.find(KeyPlace.Reader, chord)
            // A sideways swipe with nothing bound to it turns the pages that lie side by side, the way it moves them.
            val turn = if (bind == null) turnsBySwipe(layout, chord) else null
            if (turn != null) act(turn, false, null) else runBind(bind, act)
        }.focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { event ->
            // The volume keys are taken whole while they turn pages, so the phone does not change its volume as well.
            if (controls.volumeKeys && (event.key == Key.VolumeDown || event.key == Key.VolumeUp)) {
                if (event.type == KeyEventType.KeyDown) {
                    val forward = (event.key == Key.VolumeDown) != controls.volumeInverted
                    perform(if (forward) ReaderAction.NextPage else ReaderAction.PreviousPage, false)
                }
                return@onPreviewKeyEvent true
            }
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val bind = event.toChord()?.let { binds.find(KeyPlace.Reader, it) } ?: return@onPreviewKeyEvent false
            runBind(bind, act)
        }.pointerInput(Unit) {
            // A tap that shows or hides the controls waits a moment for a second tap, since two taps zoom the page and should not bring the controls up as well.
            coroutineScope {
                var pending: Job? = null
                detectTapGestures(
                    onPress = { pending?.cancel() },
                    onLongPress = { if (controls.longTapMenu) perform(ReaderAction.PageMenu, true) },
                    onTap = { tapped ->
                        // A zoomed page is drawn larger than the window, so the zone of a tap is found by where it lands on the window.
                        val at = zoom?.onWindow(tapped) ?: tapped
                        val action = controls.actionForTap(
                            layout,
                            (at.x / size.width).coerceIn(0f, 1f),
                            (at.y / size.height).coerceIn(0f, 1f),
                        )
                        if (action == ReaderAction.ToggleControls) {
                            pending = launch {
                                delay(viewConfiguration.doubleTapTimeoutMillis.milliseconds)
                                perform(action, true)
                            }
                        } else if (action != null) {
                            perform(action, true)
                        }
                    },
                )
            }
        }
}

// The turn a sideways swipe makes when nothing is bound to it: to the page on the side it goes to, only where pages are turned and with no key held.
private fun turnsBySwipe(layout: TapLayout, chord: KeyChord): ReaderAction? {
    if (layout != TapLayout.Paged || chord.ctrl || chord.alt || chord.meta || chord.shift) return null
    return when (chord.key) {
        ScrollRight -> ReaderAction.PageRight
        ScrollLeft -> ReaderAction.PageLeft
        else -> null
    }
}

// Runs the steps of a binding of the reader in turn, and says whether any of them was done.
private fun runBind(bind: KeyBind?, act: (ReaderAction, Boolean, Float?) -> Boolean): Boolean {
    var done = false
    for (step in bind?.steps.orEmpty()) {
        val action = readerActionOf(step.action) ?: continue
        if (act(action, false, step.value)) done = true
    }
    return done
}
