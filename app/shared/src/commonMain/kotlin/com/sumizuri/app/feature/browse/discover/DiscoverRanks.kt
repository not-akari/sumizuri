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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumizuri.app.ui.kit.cover.CoverArt
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.bleed
import com.sumizuri.app.ui.kit.scroll.mouseDragScroll

// How many places one column of the chart holds, and how far apart the columns are.
private const val PerColumn = 5
private val ColumnGap = 20.dp

// How much paler the last place is than the first.
private const val InkFade = 0.6f

// The popular titles after the spotlight as a chart: columns of places with a small cover, the name and the source, that swipe sideways. A wide window shows three columns whole, a narrow one a column with the edge of the next.
@Composable
internal fun RankChart(picks: List<Pick>, first: Int, owned: Set<String>, showSource: Boolean, onOpen: (Pick) -> Unit) {
    BoxWithConstraints(Modifier.bleed(PageGutter).fillMaxWidth()) {
        val room = maxWidth - PageGutter * 2
        val column = if (room >= 840.dp) (room - ColumnGap * 2) / 3 else room - 40.dp
        val list = rememberLazyListState()
        LazyRow(
            Modifier.fillMaxWidth().mouseDragScroll(list, horizontal = true),
            state = list,
            contentPadding = PaddingValues(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(ColumnGap),
        ) {
            itemsIndexed(picks.chunked(PerColumn), key = { _, part -> part.first().key }) { index, part ->
                Column(Modifier.width(column)) {
                    part.forEachIndexed { row, pick ->
                        if (row >
                            0
                        ) {
                            HorizontalDivider(
                                Modifier.padding(start = 44.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            )
                        }
                        val place = index * PerColumn + row
                        // The ink thins down the chart, as a brush runs dry.
                        val ink = 1f - InkFade * place / (picks.size - 1).coerceAtLeast(1)
                        ChartRow(pick, first + place, ink, pick.name in owned, showSource) { onOpen(pick) }
                    }
                }
            }
        }
    }
}

// The number of a place in two figures that line up, in ink as strong as asked, over a short stroke of the brush.
@Composable
private fun RankMark(rank: Int, ink: Float) {
    val color = MaterialTheme.colorScheme.primary.copy(alpha = ink)
    Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            rank.toString().padStart(2, '0'),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum", letterSpacing = 0.5.sp),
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
private fun ChartRow(pick: Pick, rank: Int, ink: Float, saved: Boolean, showSource: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RankMark(rank, ink)
        CoverArt(pick.title, Modifier.width(48.dp), letterSize = 16)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                pick.entry.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val genres = pick.entry.genres.take(2)
            val line = (if (showSource) listOf(pick.source.name) else emptyList()) + genres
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
