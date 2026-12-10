package com.sumizuri.app.ui.kit.input

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow

// The texts handed out that the caller has not given back yet are kept up to this many.
private const val WaitingMost = 64

// The typing state of a field whose caller keeps its text as a plain String. Each key typed goes out at once. The caller gives each text back a moment later, so a value that is one of those handed out is the field's own coming back and never undoes the keys typed since. Any other value was set from outside, such as a cleared field, and replaces the text.
@Composable
fun rememberTypedState(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = rememberTextFieldState(value)
    val given by rememberUpdatedState(value)
    val latest by rememberUpdatedState(onValueChange)
    val waiting = remember { ArrayDeque<String>() }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { typed ->
            if (typed != given) {
                waiting.addLast(typed)
                if (waiting.size > WaitingMost) waiting.removeFirst()
                latest(typed)
            }
        }
    }
    LaunchedEffect(value) {
        val own = waiting.indexOf(value)
        if (own >= 0) {
            repeat(own + 1) { waiting.removeFirst() }
        } else if (value != state.text.toString()) {
            state.setTextAndPlaceCursorAtEnd(value)
            waiting.clear()
        }
    }
    return state
}
