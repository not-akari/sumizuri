package com.sumizuri.app.feature.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.ui.kit.card.softFill
import com.sumizuri.app.ui.kit.cover.WindowCover
import com.sumizuri.app.ui.kit.cover.focus.rememberCoverFrame
import com.sumizuri.app.ui.kit.cover.focus.window
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.bleed
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs

// How tall the banner is.
internal val BannerHeight = 150.dp

// The extra height the banner takes when the bar of the page sits on its top.
internal val BarRoom = 56.dp

// How far each cover reaches under the one before it, as a share of its place.
private const val Overlap = 0.6f

// The room each cover needs to show a face, and the most covers the banner holds.
private val CoverRoom = 120.dp
private const val MostCovers = 6

// The covers read lately behind the top of the profile, or a soft wash before anything was read. It has no edges of its own: it turns see-through toward the bottom and the sides, so it melts into whatever background the theme draws.
@Composable
internal fun Banner(covers: List<Title>, bar: (@Composable () -> Unit)?) {
    val height = BannerHeight + if (bar != null) BarRoom else 0.dp
    // Put in a new order each time the page opens, so the banner shows other titles from time to time.
    val mixed = remember(covers.map { it.id }) { covers.shuffled() }
    // It reaches past the side room of the page, so it runs edge to edge with the bar on it.
    Box(Modifier.bleed(PageGutter).fillMaxWidth().height(height)) {
        Covers(mixed, height)
        bar?.invoke()
    }
}

// The covers side by side, sharp, each showing the part with its face and the fewest letters. Each reaches under the one before it, so they melt into one band.
@Composable
private fun Covers(covers: List<Title>, height: Dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .meltIntoPage()
            .background(softFill(strong = true)),
    ) {
        val candidates = covers
            .filter { !it.coverUrl.isNullOrBlank() }
            .distinctBy { it.coverUrl }
            .take(MostCovers * 2)
        if (candidates.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
                // Each cover gets room enough to show a face, so a phone shows a few and a wide window more.
                val count = (maxWidth / CoverRoom).toInt().coerceIn(2, MostCovers)
                // Every cover read lately is looked at for a face and for its letters. Covers with a face go first, so the banner shows people more than logos.
                val frames = candidates.map { rememberCoverFrame(it.coverUrl).value }
                val ready = frames.all { it != null }
                val picked = if (ready) {
                    candidates.indices
                        .sortedBy {
                            if (frames[it]!!.face >
                                0f
                            ) {
                                0
                            } else {
                                1
                            }
                        }.take(count)
                } else {
                    emptyList()
                }
                val shown by animateFloatAsState(
                    if (ready) 1f else 0f,
                    tween(motionMs(AppMotion.Medium)),
                    label = "banner",
                )
                if (picked.isNotEmpty()) {
                    // Each cover after the first reaches under the one before it and fades in from its left, so they melt into one band with no seams.
                    val slot = maxWidth / picked.size
                    val reach = slot * Overlap
                    picked.forEachIndexed { index, at ->
                        val title = candidates[at]
                        val first = index == 0
                        val width = if (first) slot else slot + reach
                        // Sharp, showing the part with the face whole and as few of the title letters as can be.
                        WindowCover(
                            title.coverUrl.orEmpty(),
                            title.sourceId,
                            frames[at]!!.window(width.value / height.value),
                            Modifier
                                .offset(x = slot * index - if (first) 0.dp else reach)
                                .width(width)
                                .fillMaxHeight()
                                .graphicsLayer { alpha = shown }
                                .then(if (first) Modifier else Modifier.fadeIn(Overlap / (1f + Overlap))),
                        )
                    }
                }
            }
        }
    }
}

// Lets what is drawn fade out to nothing at the bottom, and a little at the top and at each side.
private fun Modifier.meltIntoPage(): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.18f to Color.Black,
                0.45f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Transparent,
                0.08f to Color.Black,
                0.92f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

// Fades a part in from its left edge over the given share of its width.
private fun Modifier.fadeIn(share: Float): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent()
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, share to Color.Black), blendMode = BlendMode.DstIn)
    }
