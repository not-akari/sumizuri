package com.sumizuri.app.ui.kit.page

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow

// The part of the window the fade behind a bar may spread over sideways, in window pixels. A page that stands beside another, as the two columns of settings do, gives its own column, so its fade never falls over its neighbour. Without one, a fade spreads to the edges of the window.
@Stable
class FadeBounds {
    var left by mutableFloatStateOf(Float.NaN)
        internal set
    var right by mutableFloatStateOf(Float.NaN)
        internal set

    val known: Boolean get() = !left.isNaN() && !right.isNaN()
}

val LocalFadeBounds = staticCompositionLocalOf<FadeBounds?> { null }

// Marks this box as the part of the window its bars may fade over.
fun Modifier.fadeBounds(bounds: FadeBounds): Modifier = onGloballyPositioned {
    val x = it.positionInWindow().x
    bounds.left = x
    bounds.right = x + it.size.width
}
