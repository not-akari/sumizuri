package com.sumizuri.app.ui.kit.input

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager

// Gives a step that closes the keyboard of a phone by taking the cursor out of its field. It does nothing while no keyboard is on screen, so the cursor stays where it is on a computer.
@Composable
fun rememberCloseKeyboard(): () -> Unit {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    return remember(ime, density, focus) { { if (ime.getBottom(density) > 0) focus.clearFocus() } }
}

// Closes the keyboard when an empty place is tapped, and when the results of a search are scrolled. Other fields keep it while the page is scrolled, as the next field is often further down.
@Composable
fun Modifier.closesKeyboard(): Modifier {
    val close = rememberCloseKeyboard()
    val scroll = remember(close) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f && SearchFocus.typing) close()
                return Offset.Zero
            }
        }
    }
    return nestedScroll(scroll).pointerInput(close) { detectTapGestures { close() } }
}
