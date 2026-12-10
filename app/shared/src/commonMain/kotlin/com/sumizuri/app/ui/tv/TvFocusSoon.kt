package com.sumizuri.app.ui.tv

import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

// Asks for the focus until it is taken, one try after each pause, since a screen on a slow TV may still be coming in. Says whether it was taken.
suspend fun FocusRequester.takeFocusSoon(tries: Int = 10, pause: Duration = 80.milliseconds): Boolean {
    repeat(tries) {
        delay(pause)
        if (runCatching { requestFocus() }.getOrDefault(false)) return true
    }
    return false
}
