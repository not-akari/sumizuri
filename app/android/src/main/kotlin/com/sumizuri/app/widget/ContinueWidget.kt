package com.sumizuri.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sumizuri.app.data.widget.ContinueFeed
import com.sumizuri.app.data.widget.WidgetFeed
import com.sumizuri.app.data.widget.WidgetTitle

// The most covers the widget shows in one row.
private const val MostTitles = 6

private val Edge = 12.dp

// The size the widget is shown at before it is put down, as it first lands on a phone.
internal val ContinuePreviewSize = DpSize(360.dp, 180.dp)
private val Gap = 8.dp

// How wide a cover is at the least before the row makes room for one more.
private val CellFrom = 76.dp

// A widget narrower than this inside shows the title read last as one cover from edge to edge.
private val PosterBelow = 200.dp

// The heading shows only when the widget is tall enough to keep the covers big.
private val HeadFrom = 150.dp
private val HeadHeight = 29.dp

// The room the name and the chapter take under a cover.
private val NamesHeight = 38.dp

// The titles read last, each a cover that opens the reader where the person left off. As many as fit in its width.
class ContinueWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    // The picker of widgets shows it with what was read, at the size it is put down at.
    override val previewSizeMode = SizeMode.Responsive(setOf(ContinuePreviewSize))

    override suspend fun provideGlance(context: Context, id: GlanceId) = show(context, live = true)

    override suspend fun providePreview(context: Context, widgetCategory: Int) = show(context, live = false)

    private suspend fun show(context: Context, live: Boolean): Nothing = provideFeed(
        context,
        live,
        { WidgetFeed.continueFeed(context, MostTitles) },
    ) { feed, theme -> ContinueContent(feed, theme) }
}

class ContinueWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ContinueWidget()
}

@Composable
private fun ContinueContent(feed: ContinueFeed, theme: WidgetTheme) {
    val context = LocalContext.current
    val size = LocalSize.current
    val inner = size.width - Edge * 2
    val fit = (inner.value / CellFrom.value).toInt().coerceAtLeast(1)
    val first = feed.items.firstOrNull()
    // A small widget gives all of itself to the title read last, as two covers would be too small to tell apart.
    val poster = first?.poster
    if (inner < PosterBelow && first != null && poster != null) {
        WidgetPoster(first, poster, theme, Widgets.openLink(context, first.link))
        return
    }
    val head = size.height >= HeadFrom
    WidgetPage(theme, GlanceModifier.padding(Edge)) {
        Column(GlanceModifier.fillMaxSize()) {
            if (head) {
                Text(
                    feed.head,
                    style = TextStyle(
                        color = theme.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = theme.heading,
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(start = Gap / 2, bottom = Gap)
                        .clickable(Widgets.openTab(context, "History")),
                )
            }
            if (feed.items.isEmpty()) {
                WidgetNote(feed.note, theme)
                return@Column
            }
            val room = size.height - Edge * 2 - (if (head) HeadHeight else 0.dp)
            val shelf = shelfOf(minOf(feed.items.size, MostTitles), fit, inner, room)
            feed.items.take(shelf.titles).chunked(shelf.perRow).forEachIndexed { index, row ->
                if (index > 0) Spacer(GlanceModifier.height(Gap))
                Row(GlanceModifier.fillMaxWidth()) {
                    row.forEach { item -> ContinueCell(item, theme, shelf.cell, shelf.cover) }
                }
            }
        }
    }
}

// How the covers sit: how many titles, how many to a row, how wide a place is and how tall a cover.
private class Shelf(val titles: Int, val perRow: Int, val cell: Dp, val cover: Dp)

// A tall widget stacks rows of covers at the size one row has, as many as the titles fill. The rows share the titles evenly, so the covers grow where they can.
private fun shelfOf(count: Int, fit: Int, inner: Dp, room: Dp): Shelf {
    val widest = inner / fit - Gap
    val rowHeight = widest * 1.5f + NamesHeight + Gap
    val rowsFit = ((room + Gap) / rowHeight).toInt().coerceAtLeast(1)
    val titles = minOf(count, fit * rowsFit)
    val rows = (titles + fit - 1) / fit
    val perRow = (titles + rows - 1) / rows
    val cell = inner / perRow - Gap
    val tallest = (room - Gap * (rows - 1)) / rows - NamesHeight
    return Shelf(titles, perRow, cell, minOf(cell * 1.5f, tallest).coerceAtLeast(24.dp))
}

@Composable
private fun ContinueCell(item: WidgetTitle, theme: WidgetTheme, width: Dp, coverHeight: Dp) {
    val context = LocalContext.current
    Column(
        GlanceModifier
            .width(width + Gap)
            .padding(horizontal = Gap / 2)
            .clickable(Widgets.openLink(context, item.link)),
    ) {
        // A short widget keeps the shape of the cover by making it narrower.
        WidgetCover(item, theme, minOf(width, coverHeight / 1.5f), coverHeight)
        Spacer(GlanceModifier.height(6.dp))
        Text(
            item.name,
            style = TextStyle(
                color = theme.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = theme.font,
            ),
            maxLines = 1,
        )
        Text(item.line, style = TextStyle(color = theme.muted, fontSize = 11.sp, fontFamily = theme.font), maxLines = 1)
    }
}
