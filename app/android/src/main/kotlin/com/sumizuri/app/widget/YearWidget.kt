package com.sumizuri.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sumizuri.app.data.widget.WidgetArt
import com.sumizuri.app.data.widget.WidgetFeed
import com.sumizuri.app.data.widget.YearFeed

private val Edge = 14.dp

// The room the streak and today take above the strip at the usual text size, and the width both of them need.
private val FiguresHeight = 48.dp
private val BothFiguresFrom = 150.dp

// How small and how large a day of the strip may be, and the fewest and most columns.
private val CellLeast = 4.dp
private val CellMost = 14.dp
private const val FewestWeeks = 8
private const val MostWeeks = 53
private const val MostStripDensity = 2f

// The year of reading as the profile draws it, with the streak and today.
class YearWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideFeed(
        context,
        { WidgetFeed.yearFeed() },
    ) { feed, theme -> YearContent(feed, theme) }
}

class YearWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = YearWidget()
}

@Composable
private fun YearContent(feed: YearFeed, theme: WidgetTheme) {
    val context = LocalContext.current
    val size = LocalSize.current
    WidgetPage(theme, GlanceModifier.padding(Edge).clickable(Widgets.openTab(context, "Profile"))) {
        if (feed.locked) {
            WidgetNote(feed.note, theme)
            return@WidgetPage
        }
        val inner = size.width - Edge * 2
        val figures = FiguresHeight * context.resources.configuration.fontScale
        val room = size.height - Edge * 2 - figures
        Column(GlanceModifier.fillMaxSize()) {
            // A narrow widget keeps the streak alone, and a short one leaves the strip out.
            Row {
                Figure(feed.streak, feed.streakLabel, theme)
                if (inner >= BothFiguresFrom) {
                    Spacer(GlanceModifier.width(18.dp))
                    Figure(feed.today, feed.todayLabel, theme)
                }
            }
            if (room >= CellLeast * 7) {
                Spacer(GlanceModifier.defaultWeight())
                Strip(feed, theme, inner, minOf(room / 7, CellMost))
            }
        }
    }
}

// As many weeks as fit, each day no taller than asked.
@Composable
private fun Strip(feed: YearFeed, theme: WidgetTheme, inner: Dp, tallest: Dp) {
    val density = LocalContext.current.resources.displayMetrics.density
    val weeks = (inner.value / tallest.value).toInt().coerceIn(FewestWeeks, MostWeeks)
    val cell = minOf(inner / weeks, tallest)
    val width = cell * weeks
    val pictures = remember(feed, theme, weeks, width) {
        listOf(false, true).map { dark ->
            WidgetArt
                .year(
                    theme.look,
                    theme.look.isDark(dark),
                    feed.daily,
                    feed.day,
                    weeks,
                    width.value,
                    minOf(density, MostStripDensity),
                ).asAndroidBitmap()
        }
    }
    DayNightImage(pictures[0], pictures[1], GlanceModifier.width(width).height(cell * 7))
}

// A number set large over a small label, as on the profile.
@Composable
private fun Figure(value: Int, label: String, theme: WidgetTheme) {
    Column {
        Text(
            value.toString(),
            style = TextStyle(color = theme.text, fontSize = 24.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Text(label, style = TextStyle(color = theme.muted, fontSize = 11.sp), maxLines = 1)
    }
}
