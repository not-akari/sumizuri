package com.sumizuri.app.feature.updates.row

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs

// How a row of the feed answers the pointer: its mark grows by the swell, and a faint fill lies behind it.
internal data class FeedHover(val swell: Float, val glow: Color)

// The swell and the fill of a row, springing up to the given size while the pointer is over it and back once it leaves.
@Composable
internal fun rememberFeedHover(hovered: Boolean, most: Float): FeedHover {
    val swell by animateFloatAsState(
        if (hovered) most else 1f,
        if (motionMs(AppMotion.Fast) == 0) snap() else spring(0.45f, Spring.StiffnessMedium),
        label = "swell",
    )
    val glow by animateColorAsState(
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (hovered) 0.05f else 0f),
        tween(motionMs(AppMotion.Fast)),
        label = "glow",
    )
    return FeedHover(swell, glow)
}
