package com.sumizuri.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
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
private val Gap = 8.dp

// How wide a cover is at the least before the row makes room for one more.
private val CellFrom = 76.dp

// The heading shows only when the widget is tall enough to keep the covers big.
private val HeadFrom = 150.dp
private val HeadHeight = 29.dp

// The room the name and the chapter take under a cover.
private val NamesHeight = 38.dp

// The titles read last, each a cover that opens the reader where the person left off. As many as fit in its width.
class ContinueWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideFeed(
        context,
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
    val head = size.height >= HeadFrom
    WidgetPage(theme, GlanceModifier.padding(Edge)) {
        Column(GlanceModifier.fillMaxSize()) {
            if (head) {
                Text(
                    feed.head,
                    style = TextStyle(color = theme.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium),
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
            val inner = size.width - Edge * 2
            val count = (inner.value / CellFrom.value).toInt().coerceIn(1, minOf(feed.items.size, MostTitles))
            val cell = inner / count - Gap
            val room = size.height - Edge * 2 - (if (head) HeadHeight else 0.dp) - NamesHeight
            val cover = minOf(cell * 1.5f, room).coerceAtLeast(24.dp)
            Row(GlanceModifier.fillMaxWidth()) {
                feed.items.take(count).forEach { item -> ContinueCell(item, theme, cell, cover) }
            }
        }
    }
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
            style = TextStyle(color = theme.text, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Text(item.line, style = TextStyle(color = theme.muted, fontSize = 11.sp), maxLines = 1)
    }
}
