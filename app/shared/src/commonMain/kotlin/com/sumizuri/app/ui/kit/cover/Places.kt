package com.sumizuri.app.ui.kit.cover

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.theme.LocalReduceMotion
import com.sumizuri.app.ui.theme.LocalThemeSpec

// The soft breathing of the places of things still on their way. It is read while drawing, so it never builds the places again, and it rests when motion is turned down.
@Composable
fun rememberPlaceGlow(): State<Float> = if (LocalReduceMotion.current) {
    remember { mutableFloatStateOf(0.6f) }
} else {
    rememberInfiniteTransition(label = "waiting").animateFloat(
        0.35f,
        0.75f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "waiting glow",
    )
}

// Places that breathe together under one glow, so a page of them runs one motion and not one for each.
@Composable
fun PlaceGroup(
    modifier: Modifier = Modifier,
    glow: State<Float> = rememberPlaceGlow(),
    content: @Composable () -> Unit,
) {
    Box(
        modifier.graphicsLayer {
            alpha = glow.value
            // The fade is put on each shape, so the group needs no picture of its own.
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
    ) { content() }
}

// One quiet shape of a place, to sit inside a group.
@Composable
fun PlaceBlock(modifier: Modifier, shape: Shape = MaterialTheme.shapes.medium) {
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
}

// A place for a line of words: a thin bar of part of the width.
@Composable
fun PlaceLine(fraction: Float, height: Dp = 12.dp, modifier: Modifier = Modifier) {
    PlaceBlock(modifier.fillMaxWidth(fraction).height(height), RoundedCornerShape(height / 2))
}

// The place of a cover in the shape the theme gives covers.
@Composable
fun CoverBlock(modifier: Modifier = Modifier) {
    val aspect = LocalThemeSpec.current.options.covers.aspect.ratio
    // The small corners of a cover, so a narrow one does not turn into a pill.
    PlaceBlock(
        modifier.fillMaxWidth().then(if (aspect != null) Modifier.aspectRatio(aspect) else Modifier),
        MaterialTheme.shapes.small,
    )
}

// The place of a cover still on its way, breathing by itself. Without a shape asked for it has the shape of a cover.
@Composable
fun CoverPlace(modifier: Modifier = Modifier, aspect: Float? = LocalThemeSpec.current.options.covers.aspect.ratio) {
    PlaceGroup(modifier) {
        PlaceBlock(if (aspect != null) Modifier.fillMaxWidth().aspectRatio(aspect) else Modifier.fillMaxSize())
    }
}

// The place of a cover with its name under it, as a tile of covers has, to sit inside a group.
@Composable
fun TilePlace(modifier: Modifier = Modifier) {
    Column(modifier) {
        CoverBlock()
        PlaceLine(0.8f, 11.dp, Modifier.padding(top = 8.dp))
    }
}
