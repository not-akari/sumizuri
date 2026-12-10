package com.sumizuri.app.feature.rescue

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.core.log.StartGuard
import com.sumizuri.app.core.log.StartSettleMs
import com.sumizuri.app.core.log.crashForTest
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.safe_running
import com.sumizuri.app.shared.resources.safe_window_title
import com.sumizuri.app.ui.text.appName
import com.sumizuri.app.ui.theme.SumizuriTheme
import com.sumizuri.app.ui.theme.ThemeMode
import com.sumizuri.app.ui.theme.spec.AppThemeSpec
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

// How long after the app shows the test of safe mode closes it.
private const val CrashTestAfterMs = 1_500L

// How long the mark of safe mode stays over the app.
private const val MarkShowsMs = 10_000L

// The plain look of safe mode, since the look of the person lives in the library it keeps closed.
@Composable
internal fun PlainTheme(content: @Composable () -> Unit) {
    SumizuriTheme(
        ThemeMode.System,
        AppThemeSpec(id = AppThemeSpec.DefaultId, name = "Ink"),
        fade = false,
        content = content,
    )
}

// Shows the app, or safe mode first when the app closed on its last starts or safe mode was asked for. The app, and with it the library, opens only after safe mode lets it. The bar of the window is given on a computer whose window has none of its own.
@Composable
fun StartGate(windowBar: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val holding by StartGuard.holding.collectAsState()
    if (holding) {
        SafeModePage(windowBar)
        return
    }
    Box(Modifier.fillMaxSize()) {
        content()
        if (StartGuard.safe) SafeModeMark()
    }
    LaunchedEffect(Unit) {
        delay(StartSettleMs)
        StartGuard.settled()
    }
    // A start the test of safe mode closes, a moment after the app shows, as a real crash on start would.
    LaunchedEffect(Unit) {
        if (StartGuard.takeCrashTest()) {
            delay(CrashTestAfterMs)
            crashForTest("the test of safe mode closed the app")
        }
    }
}

// A small mark over the app for a while, so the person knows it runs in safe mode. A tap hides it.
// The title of the window of the computer, which says so while the app runs in safe mode.
@Composable
fun windowTitle(): String {
    val holding by StartGuard.holding.collectAsState()
    return if (!holding && StartGuard.safe) stringResource(Res.string.safe_window_title, appName()) else appName()
}

@Composable
private fun SafeModeMark() {
    var shown by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(MarkShowsMs)
        shown = false
    }
    PlainTheme {
        Box(
            Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = 96.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    stringResource(Res.string.safe_running),
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
                        .clickable { shown = false }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
