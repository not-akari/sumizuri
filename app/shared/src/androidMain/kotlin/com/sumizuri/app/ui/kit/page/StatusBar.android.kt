package com.sumizuri.app.ui.kit.page

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.sumizuri.app.AndroidApp

@OptIn(ExperimentalLayoutApi::class)
@Composable
actual fun hideableStatusBarRoom(): Dp {
    if (AndroidApp.tvApp) return 0.dp
    val bars = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cut = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    return maxOf(bars, cut)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
actual fun keptNavigationBars(): WindowInsets =
    if (AndroidApp.tvApp) WindowInsets.navigationBars else WindowInsets.navigationBarsIgnoringVisibility

@Composable
actual fun SystemBarsFollower() {
    val view = LocalView.current
    val hidden = SystemBarsWish.hidden
    LaunchedEffect(view, hidden) {
        val window = view.context.activity()?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        // A swipe in from the top or the bottom shows them for a moment, and they go again by themselves.
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

// The activity that holds a view, which sits under any number of wrappers.
private fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
