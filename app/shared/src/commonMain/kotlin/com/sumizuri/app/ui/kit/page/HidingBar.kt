package com.sumizuri.app.ui.kit.page

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs
import com.sumizuri.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

// How long the page must rest before a half hidden bar settles, and how far the soft fade behind the bar reaches below it.
private const val RestMs = 140L
private val FadeReach = 28.dp
private val FadeSide = 2000.dp

// How far the bar may draw past its sides and bottom, which only its top edge cuts.
private const val OpenEdge = 4000f

// Where the bar on top of a page is: how tall it is, how much of it has slid away, and the list under it that moved it last.
@Stable
class HidingBarState internal constructor() {
    var height by mutableIntStateOf(0)
        internal set
    var hidden by mutableFloatStateOf(0f)
        internal set
    internal var covering by mutableStateOf(false)
    internal var moves by mutableIntStateOf(0)
    internal var active by mutableStateOf<ScrollableState?>(null)
    internal var fromTop by mutableIntStateOf(0)
    internal var hold by mutableStateOf(false)

    // How much of the bar shows now, which a spinner pulled down from the top of the page sits under.
    val shown: Float get() = (height - hidden).coerceAtLeast(0f)

    // Slides the bar by a scroll of the list, down hiding it and up bringing it back, unless the page holds it in place.
    internal fun move(list: ScrollableState, by: Float, top: Int, first: Boolean) {
        covering = list.canScrollBackward
        fromTop = top
        if (by == 0f && !first) {
            // A list that came back to its top without a scroll, such as when its rows changed, brings the bar back too.
            if (top == 0 && hidden > 0f) {
                active = list
                moves++
            }
            return
        }
        active = list
        if (!hold) hidden = (hidden + by).coerceIn(0f, height.toFloat())
        moves++
    }
}

// The bar of the page around, so the lists in it keep its room at their top and move it as they scroll. A sheet or a dialog sets it to nothing for what is in it.
val LocalHidingBar = compositionLocalOf<HidingBarState?> { null }

// The room the bar of the page around takes at the top, or nothing when there is no such bar.
@Composable
fun hidingBarRoom(): Dp {
    val bar = LocalHidingBar.current ?: return 0.dp
    return with(LocalDensity.current) { bar.height.toDp() }
}

// A page with its bar laid over the top of it. The lists of the page get the room of the bar as space at their top, so nothing moves when the bar slides. A page holds the bar in place while it is in use, such as while titles are picked.
@Composable
fun HidingBarFrame(
    modifier: Modifier = Modifier,
    hold: Boolean = false,
    top: @Composable () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val bar = remember { HidingBarState() }
    SideEffect { bar.hold = hold }
    Settle(bar)
    // Where the status bar of a phone can go away, the page reaches up under it and the bar takes its room, so the bars of the system slide off with the bar and the list runs to the top edge.
    val room = if (LocalStatusBarTaken.current) 0.dp else hideableStatusBarRoom()
    val lift = if (room > 0.dp) WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() else 0.dp
    if (room > 0.dp) FollowStatusBar(bar)
    CompositionLocalProvider(LocalHidingBar provides bar, LocalStatusBarTaken provides (room > 0.dp)) {
        Box(modifier.fillMaxSize().upBy(lift)) {
            content()
            BarFade(bar)
            Box(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { bar.height = it.height }
                    .graphicsLayer {
                        translationY = -bar.hidden
                        val gone = if (bar.height > 0) bar.hidden / bar.height else 0f
                        alpha = 1f - gone * 0.7f
                    }
                    // What slid past the top of the page is cut off, so it never shows through the see-through status bar of a phone.
                    .drawWithContent {
                        clipRect(-OpenEdge, bar.hidden, size.width + OpenEdge, size.height + OpenEdge) {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) { Box(Modifier.padding(top = room)) { top() } }
        }
    }
}

// Whether a bar around already took the room of the status bar, so a page inside it does not take it again.
private val LocalStatusBarTaken = compositionLocalOf { false }

// Reaches up past the room the page around keeps clear at the top, to the top edge of the window.
private fun Modifier.upBy(lift: Dp): Modifier = if (lift <= 0.dp) {
    this
} else {
    layout { measurable, constraints ->
        val by = lift.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, constraints.maxHeight + by))
        layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, -by) }
    }
}

// Wishes the bars of the system away while the bar is all the way gone, and back as soon as it shows again.
@Composable
private fun FollowStatusBar(bar: HidingBarState) {
    val gone by remember(bar) { derivedStateOf { bar.height > 0 && bar.hidden >= bar.height - 0.5f } }
    DisposableEffect(bar) { onDispose { SystemBarsWish.drop(bar) } }
    LaunchedEffect(bar, gone) { SystemBarsWish.wish(bar, gone) }
}

// When the page rests with the bar half gone, it eases to fully shown or fully gone. Near the top of the list, and while the page holds it, it always comes back.
@Composable
private fun Settle(bar: HidingBarState) {
    val still by rememberUpdatedState(LocalReduceMotion.current)
    val ms = motionMs(AppMotion.Fast) * 2
    LaunchedEffect(bar) {
        snapshotFlow { Triple(bar.active?.isScrollInProgress == true, bar.moves, bar.hold) }
            .collectLatest { (moving, _, hold) ->
                if (moving && !hold) return@collectLatest
                if (!hold) delay(RestMs.milliseconds)
                val height = bar.height.toFloat()
                val target = when {
                    hold || bar.fromTop < height -> 0f
                    bar.hidden <= 0f || bar.hidden >= height -> return@collectLatest
                    bar.hidden > height / 2 -> height
                    else -> 0f
                }
                if (bar.hidden == target) return@collectLatest
                if (still) {
                    bar.hidden = target
                } else {
                    animate(bar.hidden, target, animationSpec = tween(ms)) { value, _ -> bar.hidden = value }
                }
            }
    }
}

// One row of a lazy list as the bar follows it: its key and where it is.
private class Spot(val key: Any, val index: Int, val offset: Int)

private fun spots(list: ScrollableState): List<Spot>? = when (list) {
    is LazyGridState -> list.layoutInfo.visibleItemsInfo.map { Spot(it.key, it.index, it.offset.y) }
    is LazyListState -> list.layoutInfo.visibleItemsInfo.map { Spot(it.key, it.index, it.offset) }
    else -> null
}

// How far a list is from its very top, or a big number once its first row is gone.
private fun fromTop(list: ScrollableState): Int = when (list) {
    is LazyGridState -> if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else Int.MAX_VALUE
    is LazyListState -> if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset else Int.MAX_VALUE
    is ScrollState -> list.value
    else -> Int.MAX_VALUE
}

// Moves the bar of the page around by how far the list really moved on each frame, so a finger, the wheel, a fling and a mouse drag all move it the same, pixel for pixel.
@Composable
fun FollowHidingBar(list: ScrollableState) {
    val bar = LocalHidingBar.current ?: return
    LaunchedEffect(bar, list) {
        if (list is ScrollState) {
            var before = -1
            snapshotFlow { list.value }.collect { now ->
                bar.move(list, if (before < 0) 0f else (now - before).toFloat(), now, before < 0)
                before = now
            }
            return@LaunchedEffect
        }
        var before = emptyMap<Any, Spot>()
        var index = 0
        snapshotFlow { spots(list) }.collect { now ->
            val first = now?.firstOrNull() ?: return@collect
            val same = now.firstOrNull { it.key in before }
            val by = when {
                before.isEmpty() -> 0f

                // Rows that came in or changed places above it moved it, and not a scroll.
                same != null && before.getValue(same.key).index != same.index -> 0f

                same != null -> (before.getValue(same.key).offset - same.offset).toFloat()

                // A jump too far to measure, such as a tap that goes back to the top, moves it all the way.
                first.index > index -> bar.height.toFloat()

                else -> -bar.height.toFloat()
            }
            val firstTime = before.isEmpty()
            before = now.associateBy { it.key }
            index = first.index
            bar.move(list, by, fromTop(list), firstTime)
        }
    }
}

// The soft fade of the page color behind the bar while the page is under it. It is measured wider than the page and laid past both its sides to the edges of the window, so it has no edges of its own, and it moves with the bar. A page in a column of its own fades only over that column, up to its edges.
@Composable
private fun BarFade(bar: HidingBarState) {
    val page = MaterialTheme.colorScheme.background
    val bounds = LocalFadeBounds.current
    // Where the fade itself sits in the window, to reach the edges of its column from there.
    var left by remember { mutableFloatStateOf(0f) }
    var right by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .onGloballyPositioned {
                left = it.positionInWindow().x
                right = left + it.size.width
            }.layout { measurable, constraints ->
                val side = FadeSide.roundToPx()
                val before = if (bounds?.known == true) (left - bounds.left).roundToInt().coerceAtLeast(0) else side
                val after = if (bounds?.known == true) (bounds.right - right).roundToInt().coerceAtLeast(0) else side
                val tall = bar.height + FadeReach.roundToPx()
                val placeable = measurable.measure(
                    Constraints.fixed(constraints.maxWidth + before + after, tall.coerceAtLeast(0)),
                )
                layout(constraints.maxWidth, 0) { placeable.place(-before, -bar.hidden.roundToInt()) }
            }.drawBehind {
                if (!bar.covering || bar.height == 0) return@drawBehind
                val line = bar.height / size.height
                val strength = 1f - bar.hidden / bar.height
                // Nearly solid all the way down the bar, so no words of the page show through its own, then soft below it.
                val fade = Brush.verticalGradient(
                    0f to page.copy(alpha = 0.98f * strength),
                    line * 0.9f to page.copy(alpha = 0.97f * strength),
                    line to page.copy(alpha = 0.85f * strength),
                    1f to Color.Transparent,
                )
                drawRect(fade)
            },
    )
}
