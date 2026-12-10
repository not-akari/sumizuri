package com.sumizuri.app.ui.kit.cover

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import coil3.compose.AsyncImage
import com.sumizuri.app.ui.kit.cover.focus.CoverWindow
import com.sumizuri.app.ui.kit.image.imageRequest
import kotlin.math.roundToInt

// A cover drawn sharp with only a part of it in view, the part stretched to fill the view. The whole cover is laid out bigger than the view and slid so that part lands in it, so the picture is loaded at the size it is shown and stays crisp.
@Composable
fun WindowCover(url: String, sourceId: String?, window: CoverWindow, modifier: Modifier = Modifier) {
    AsyncImage(
        model = imageRequest(url, sourceId = sourceId),
        contentDescription = null,
        modifier = modifier
            .clipToBounds()
            .layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val fullWidth = (width / window.width).roundToInt().coerceAtLeast(1)
                val fullHeight = (height / window.height).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(fullWidth, fullHeight))
                layout(width, height) {
                    placeable.place(-(window.left * fullWidth).roundToInt(), -(window.top * fullHeight).roundToInt())
                }
            },
        contentScale = ContentScale.FillBounds,
        filterQuality = FilterQuality.High,
    )
}
