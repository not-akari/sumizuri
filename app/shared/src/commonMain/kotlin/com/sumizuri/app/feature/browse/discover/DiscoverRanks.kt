package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumizuri.app.ui.kit.cover.CoverArt
import com.sumizuri.app.ui.kit.cover.CoverBlock
import com.sumizuri.app.ui.kit.cover.CoverPlace
import com.sumizuri.app.ui.kit.cover.PlaceBlock
import com.sumizuri.app.ui.kit.cover.PlaceGroup
import com.sumizuri.app.ui.kit.cover.PlaceLine
import com.sumizuri.app.ui.kit.cover.TilePlace
import com.sumizuri.app.ui.kit.cover.rememberPlaceGlow
import com.sumizuri.app.ui.kit.page.EdgeRow
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.bleed
import com.sumizuri.app.ui.kit.scroll.mouseDragPager

// How many places one column of the chart holds, and how far apart the columns are.
private const val PerColumn = 5
private val ColumnGap = 20.dp

// How much paler the last place is than the first.
private const val InkFade = 0.6f

// Titles as a chart: columns of places with a small cover, the name and where it is from, that swipe sideways, with the number of each place or without it for a plain list. A wide window shows three columns whole. A narrow one shows one column at a time that turns like a page, so no part of the next one shows at the edge, with a dash for each column under it.
@Composable
internal fun RankChart(
    picks: List<Shown>,
    first: Int,
    owned: Set<String>,
    showSource: Boolean,
    numbers: Boolean,
    onOpen: (Shown) -> Unit,
) {
    val columns = picks.chunked(PerColumn)
    val column: @Composable (Int, Modifier) -> Unit = { index, modifier ->
        ChartColumn(columns[index], index, picks.size, first, owned, showSource, numbers, onOpen, modifier)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth
        if (room >= 840.dp) {
            val list = rememberLazyListState()
            EdgeRow(list, ColumnGap) {
                itemsIndexed(columns, key = { _, part -> part.first().key }) { index, _ ->
                    column(index, Modifier.width((room - ColumnGap * 2) / 3))
                }
            }
        } else {
            val count by rememberUpdatedState(columns.size)
            val pager = rememberPagerState { count }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalPager(
                    pager,
                    Modifier.bleed(PageGutter).fillMaxWidth().mouseDragPager(pager),
                    contentPadding = PaddingValues(horizontal = PageGutter),
                    pageSpacing = PageGutter * 2,
                    verticalAlignment = Alignment.Top,
                    key = { columns[it].first().key },
                ) { index -> column(index, Modifier.fillMaxWidth()) }
                if (columns.size > 1) PageDashes(columns.size, pager.currentPage)
            }
        }
    }
}

// The shape of a chart while its titles are on their way: as many columns as the chart shows, each with its places.
@Composable
internal fun ChartPlace(numbers: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 840.dp) 3 else 1
        PlaceGroup {
            Row(horizontalArrangement = Arrangement.spacedBy(ColumnGap)) {
                repeat(columns) {
                    Column(Modifier.weight(1f)) { repeat(PerColumn) { RowPlace(numbers) } }
                }
            }
        }
    }
}

// One place of a chart still on its way: its number, a small cover and two lines.
@Composable
private fun RowPlace(numbers: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (numbers) {
            Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                PlaceBlock(Modifier.size(width = 30.dp, height = 24.dp), RoundedCornerShape(6.dp))
            }
        }
        CoverBlock(Modifier.width(40.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlaceLine(0.8f, 13.dp)
            PlaceLine(0.45f, 10.dp)
        }
    }
}

// One column of the chart: its places with a thin line between them.
@Composable
private fun ChartColumn(
    part: List<Shown>,
    index: Int,
    total: Int,
    first: Int,
    owned: Set<String>,
    showSource: Boolean,
    numbers: Boolean,
    onOpen: (Shown) -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        part.forEachIndexed { row, pick ->
            if (row > 0) {
                HorizontalDivider(
                    Modifier.padding(start = if (numbers) 60.dp else 0.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
            }
            val place = index * PerColumn + row
            // The ink thins down the chart, as a brush runs dry.
            val ink = 1f - InkFade * place / (total - 1).coerceAtLeast(1)
            ChartRow(pick, if (numbers) first + place else null, ink, pick is Pick && pick.name in owned, showSource) {
                onOpen(pick)
            }
        }
    }
}

// A short dash for each column, the one on show in the accent.
@Composable
private fun PageDashes(count: Int, current: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        val colors = MaterialTheme.colorScheme
        repeat(count) { at ->
            val color = if (at == current) colors.primary else colors.outlineVariant
            Box(Modifier.size(width = 18.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

// The number of a place in two figures that line up, in ink as strong as asked, over a short stroke of the brush.
@Composable
private fun RankMark(rank: Int, ink: Float) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = ink)
    Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            rank.toString().padStart(2, '0'),
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 26.sp,
                fontFeatureSettings = "tnum",
                letterSpacing = 0.5.sp,
            ),
            fontWeight = FontWeight.ExtraBold,
            color = color,
        )
        Box(
            Modifier
                .width(18.dp)
                .height(3.dp)
                .rotate(-4f)
                .clip(RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 1.dp, bottomEnd = 4.dp))
                .background(color.copy(alpha = color.alpha * 0.6f)),
        )
    }
}

// One place: its number, the cover, the name and where it is from, with a tick when it is in the library.
@Composable
private fun ChartRow(pick: Shown, rank: Int?, ink: Float, saved: Boolean, showSource: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .suggestionClick(pick, onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rank != null) RankMark(rank, ink)
        CoverArt(pick.title, Modifier.width(40.dp), letterSize = 14)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                pick.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val genres = pick.genres.take(2)
            val line = (if (showSource && pick.from.isNotBlank()) listOf(pick.from) else emptyList()) + genres
            if (line.isNotEmpty()) {
                Text(
                    line.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (saved) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}
