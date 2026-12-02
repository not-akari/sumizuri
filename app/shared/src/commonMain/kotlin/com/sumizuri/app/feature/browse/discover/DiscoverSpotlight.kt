package com.sumizuri.app.feature.browse.discover

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.sumizuri.app.navigation.LocalTabShown
import com.sumizuri.app.navigation.LocalTabsCovered
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_popular
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.ui.kit.cover.CoverArt
import com.sumizuri.app.ui.kit.cover.CoverBlock
import com.sumizuri.app.ui.kit.cover.CoverPlace
import com.sumizuri.app.ui.kit.cover.PlaceBlock
import com.sumizuri.app.ui.kit.cover.PlaceGroup
import com.sumizuri.app.ui.kit.cover.PlaceLine
import com.sumizuri.app.ui.kit.cover.TilePlace
import com.sumizuri.app.ui.kit.cover.focus.rememberSoftCover
import com.sumizuri.app.ui.kit.cover.rememberPlaceGlow
import com.sumizuri.app.ui.kit.image.imageRequest
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.bleed
import com.sumizuri.app.ui.kit.scroll.SideArrows
import com.sumizuri.app.ui.kit.scroll.mouseDragPager
import com.sumizuri.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

// How tall a spotlight card is on a narrow and a wide window, the widest it grows, and how long it stays before the next one comes.
private val NarrowHeight = 200.dp
private val WideHeight = 280.dp
private val CardMaxWidth = 960.dp
private const val StayMs = 7_000

// The first few popular titles as wide cards that swipe sideways, each over a blurred copy of its cover with the cover laid on it like a print. Under them a thin bar for each card fills while it is on show and the next comes when it is full. Touching the cards stops that for good, a pointer over them holds it, and with motion turned down it never runs.
@Composable
internal fun Spotlight(picks: List<Pick>, details: Map<String, SourceEntry>, onOpen: (Pick) -> Unit) {
    val pager = rememberPagerState { picks.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var touched by remember { mutableStateOf(false) }
    // A swipe stops the turning for good.
    LaunchedEffect(dragged) { if (dragged) touched = true }
    val fill = remember { Animatable(0f) }
    // It also rests while its tab is out of sight or a page covers it, so nobody pays for frames nobody sees.
    val inSight = LocalTabShown.current && !LocalTabsCovered.current
    val running = !LocalReduceMotion.current && !touched && !hovered && inSight && picks.size > 1
    AutoTurn(pager, fill, running)
    val side = PageGutter
    val page = MaterialTheme.colorScheme.background
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SideArrows(
            pager.canScrollBackward,
            pager.canScrollForward,
            { forward ->
                touched = true
                pager.animateScrollToPage((pager.currentPage + if (forward) 1 else -1).coerceIn(0, picks.size - 1))
            },
            Modifier.bleed(side).fillMaxWidth(),
            hover = hover,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // The cards start in line with the page. On a wide page the ones after show to the right, stepped back. On a narrow one each card fills the page and the next stays out of sight.
                val room = maxWidth - side * 2
                val wide = room >= 720.dp - PageGutter * 2
                val width = if (wide) min(room - 28.dp, CardMaxWidth) else room
                HorizontalPager(
                    pager,
                    // A mouse drags the cards like a finger, which stops them turning by themselves as a touch does.
                    Modifier.mouseDragPager(pager) { touched = true },
                    pageSize = PageSize.Fixed(width),
                    contentPadding = PaddingValues(horizontal = side),
                    pageSpacing = if (wide) 12.dp else side * 2,
                    key = { picks[it].key },
                ) { index ->
                    val pick = picks[index]
                    SpotlightCard(
                        pick,
                        details[pick.key],
                        index + 1,
                        if (wide) WideHeight else NarrowHeight,
                        wide,
                        // A shade of the page color rather than a see-through layer, which would cost a picture of its own every frame.
                        Modifier.drawWithContent {
                            drawContent()
                            val away = abs(pager.currentPage - index + pager.currentPageOffsetFraction).coerceAtMost(1f)
                            if (away > 0f) drawRect(page.copy(alpha = away * 0.55f))
                        },
                    ) { onOpen(pick) }
                }
            }
        }
        TurnBars(picks.size, pager.currentPage, { if (running) fill.value else 1f }) { page ->
            touched = true
            scope.launch { pager.animateScrollToPage(page) }
        }
    }
}

// Fills the bar of the card on show and then turns to the next, back to the first after the last. When it stops partway through a turn, the card it was going to is finished in place.
@Composable
private fun AutoTurn(pager: PagerState, fill: Animatable<Float, *>, running: Boolean) {
    LaunchedEffect(running) {
        if (!running) {
            val partway = pager.currentPageOffsetFraction != 0f && !pager.isScrollInProgress
            if (partway) pager.animateScrollToPage(pager.currentPage)
            return@LaunchedEffect
        }
        while (true) {
            fill.snapTo(0f)
            fill.animateTo(1f, tween(StayMs, easing = LinearEasing))
            pager.animateScrollToPage(if (pager.canScrollForward) pager.settledPage + 1 else 0)
        }
    }
}

// One thin bar for each card: the ones before the card on show are full, its own fills with time, and a tap goes to that card.
@Composable
private fun TurnBars(count: Int, current: Int, fill: () -> Float, onPick: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.primary
    val rest = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Row(Modifier.widthIn(max = 260.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onPick(index) }
                        .padding(vertical = 6.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(rest)
                        .drawBehind {
                            // The fill is read while drawing, so the card on show is not built again on every frame.
                            val amount = when {
                                index < current -> 1f
                                index == current -> fill()
                                else -> 0f
                            }
                            drawRect(ink, size = size.copy(width = size.width * amount))
                        },
                )
            }
        }
    }
}

// One title large: a blurred copy of its cover behind, its seal with its place, name, rating, source, genres and the start of its story, and the cover itself laid on the right at a slight turn.
@Composable
private fun SpotlightCard(
    pick: Pick,
    detail: SourceEntry?,
    rank: Int,
    height: Dp,
    wide: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val entry = detail ?: pick.entry
    val shape = RoundedCornerShape(28.dp)
    val url = pick.title.coverUrl
    val soft = if (url.isNullOrBlank()) null else rememberSoftCover(imageRequest(url, sourceId = pick.source.id))
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .then(modifier)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .suggestionClick(pick, onClick),
    ) {
        if (soft != null) {
            Image(
                soft,
                null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                // The picture is already blurred, so the cheapest smoothing looks the same.
                filterQuality = FilterQuality.Low,
            )
        }
        // A dark wash, so the words read the same over any cover and in any theme, with a faint edge.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .border(1.dp, Color.White.copy(alpha = 0.1f), shape),
        )
        Row(
            Modifier.fillMaxSize().padding(start = 20.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Seal(rank)
                Text(
                    entry.title.ifBlank { pick.entry.title },
                    style = if (wide) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                CardFacts(entry, pick)
                val story = entry.description?.trim().orEmpty()
                if (story.isNotEmpty()) {
                    Text(
                        story,
                        Modifier.widthIn(max = 560.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = if (wide) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // The cover laid on the card like a print, turned a little and lifted off it.
            Box(
                Modifier.fillMaxHeight().padding(vertical = 22.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                CoverArt(
                    pick.title,
                    Modifier
                        .height(height - 52.dp)
                        .rotate(3.5f)
                        .shadow(14.dp, RoundedCornerShape(8.dp)),
                )
            }
        }
    }
}

// The place of a title as a seal of ink, stamped a little crooked, as a print is signed.
@Composable
private fun Seal(rank: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .rotate(-6f)
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.primary)
                .border(1.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                .padding(2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$rank",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Text(
            stringResource(Res.string.browse_popular),
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 1.2.sp,
            color = Color.White.copy(alpha = 0.6f),
        )
    }
}

// The rating when the source gives one, the source and the first genres, on one quiet line.
@Composable
private fun CardFacts(entry: SourceEntry, pick: Pick) {
    val genres = entry.genres
        .ifEmpty { pick.entry.genres }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(3)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val rating = entry.rating?.takeIf { it > 0 }
        if (rating != null) {
            Icon(Icons.Rounded.Star, null, Modifier.size(15.dp), tint = Color(0xFFF5B942))
            Text(
                ((rating * 10).toInt() / 10.0).toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
        Text(
            (listOf(pick.source.name) + genres).joinToString("  ·  "),
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// The place of the spotlight while its titles are on their way.
@Composable
internal fun SpotlightPlace() {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val height = if (maxWidth >= 720.dp - PageGutter * 2) WideHeight else NarrowHeight
        CoverPlace(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(28.dp)), aspect = null)
    }
}
