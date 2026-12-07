package com.sumizuri.app.ui.kit.page

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// An iPhone keeps its status bar, so pages stop under it as before.
@Composable
actual fun hideableStatusBarRoom(): Dp = 0.dp

@Composable
actual fun keptNavigationBars(): WindowInsets = WindowInsets.navigationBars

@Composable
actual fun SystemBarsFollower() = Unit
