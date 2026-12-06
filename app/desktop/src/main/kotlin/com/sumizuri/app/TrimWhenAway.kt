package com.sumizuri.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.WindowState
import com.sumizuri.app.core.perf.trimWorkingSet
import com.sumizuri.app.ui.kit.image.forgetCoversInMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Graphics
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import kotlin.time.Duration.Companion.milliseconds

// How long the app waits after it was put away, and after it was left in the back, before it gives memory back.
private const val MinimizedMs = 2_000L
private const val AwayMs = 5 * 60_000L

// The collector of Java gives the heap it freed back only once its pass is done.
private const val CollectorMs = 1_500L

// Gives memory back while nobody uses the app: soon after the window is put away, and after a while in the back. Skia lets go of its drawing work, Java of the heap it does not use, and Windows takes back the pages the app does not touch, which come back quickly once it is used. A window put away lets go of the covers kept in memory too, since they come back from the disk.
@Composable
internal fun TrimWhenAway(window: ComposeWindow, state: WindowState) {
    var focused by remember { mutableStateOf(window.isFocused) }
    DisposableEffect(window) {
        val listener = object : WindowFocusListener {
            override fun windowGainedFocus(event: WindowEvent) {
                focused = true
            }

            override fun windowLostFocus(event: WindowEvent) {
                focused = false
            }
        }
        window.addWindowFocusListener(listener)
        onDispose { window.removeWindowFocusListener(listener) }
    }
    LaunchedEffect(state.isMinimized, focused) {
        val away = when {
            state.isMinimized -> MinimizedMs
            !focused -> AwayMs
            else -> return@LaunchedEffect
        }
        delay(away.milliseconds)
        Graphics.purgeAllCaches()
        val covers = state.isMinimized
        withContext(Dispatchers.Default) {
            if (covers) forgetCoversInMemory()
            System.gc()
            delay(CollectorMs.milliseconds)
            trimWorkingSet()
        }
    }
}
