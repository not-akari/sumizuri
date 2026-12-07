package com.sumizuri.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sumizuri.app.data.widget.WidgetArt
import com.sumizuri.app.data.widget.WidgetFeed
import com.sumizuri.app.data.widget.YearFeed
import com.sumizuri.app.data.widget.YearFigure

private val Edge = 14.dp

// The size the widget is shown at before it is put down, as it first lands on a phone.
internal val YearPreviewSize = DpSize(360.dp, 180.dp)

// The room the figures take above the strip at the usual text size, the room between two of them, and about how wide a letter of a label and a digit of a number are.
private val FiguresHeight = 48.dp
private val FigureGap = 18.dp
private val LetterWidth = 6.dp
private val DigitWidth = 15.dp

// A year in one strip with days smaller than this is shown as two halves when the widget is tall enough.
private val HalvesBelow = 8.dp

// How small and how large a day of the strip may be, and the fewest and most columns.
private val CellLeast = 4.dp
private val CellMost = 14.dp
private const val FewestWeeks = 8
private const val MostWeeks = 53
private const val MostStripDensity = 2f

// The year of reading as the profile draws it, with the streak and today.
class YearWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    // The picker of widgets shows it with the real year, at the size it is put down at.
    override val previewSizeMode = SizeMode.Responsive(setOf(YearPreviewSize))

    override suspend fun provideGlance(context: Context, id: GlanceId) = show(context, live = true)

    override suspend fun providePreview(context: Context, widgetCategory: Int) = show(context, live = false)

    private suspend fun show(context: Context, live: Boolean): Nothing = provideFeed(
        context,
        live,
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
        val scale = context.resources.configuration.fontScale
        val inner = size.width - Edge * 2
        val room = size.height - Edge * 2 - FiguresHeight * scale
        Column(GlanceModifier.fillMaxSize()) {
            // The streak always shows, and the others follow while they fit across.
            Row {
                figuresThatFit(feed.figures, inner, scale).forEachIndexed { index, figure ->
                    if (index > 0) Spacer(GlanceModifier.width(FigureGap))
                    Figure(figure, theme)
                }
            }
            // A short widget leaves the strip out.
            if (room >= CellLeast * 7) {
                Spacer(GlanceModifier.defaultWeight())
                Strip(feed, theme, inner, room)
            }
        }
    }
}

// The figures in order for as long as their words fit across, at least the first.
private fun figuresThatFit(figures: List<YearFigure>, inner: Dp, scale: Float): List<YearFigure> {
    val count = (1..figures.size).lastOrNull { figures.take(it).widthOf(scale) <= inner } ?: 1
    return figures.take(count)
}

// About how wide the figures are side by side, from the length of their words and numbers.
private fun List<YearFigure>.widthOf(scale: Float): Dp = foldIndexed(0.dp) { index, sum, figure ->
    sum + maxOf(LetterWidth * figure.label.length, DigitWidth * figure.value.toString().length) * scale +
        (if (index > 0) FigureGap else 0.dp)
}

// As many weeks as fit, each day no taller than the room allows. A tall widget whose year would be too fine in one strip shows it as two halves, one over the other.
@Composable
private fun Strip(feed: YearFeed, theme: WidgetTheme, inner: Dp, room: Dp) {
    val density = LocalContext.current.resources.displayMetrics.density
    val halfWeeks = (MostWeeks + 1) / 2
    val halfCell = minOf(inner / halfWeeks, CellMost)
    val halves = if (inner / MostWeeks < HalvesBelow && room >= halfCell * (7 * 2 + 1)) 2 else 1
    val tallest = if (halves == 2) halfCell else minOf(room / 7, CellMost)
    val weeks = if (halves == 2) halfWeeks else (inner.value / tallest.value).toInt().coerceIn(FewestWeeks, MostWeeks)
    val cell = minOf(inner / weeks, tallest)
    val width = cell * weeks
    val pictures = remember(feed, theme, weeks, width, halves) {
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
                    halves,
                ).asAndroidBitmap()
        }
    }
    val height = WidgetArt.yearHeight(width.value, weeks, halves).dp
    DayNightImage(pictures[0], pictures[1], GlanceModifier.width(width).height(height))
}

// A number set large over a small label, as on the profile.
@Composable
private fun Figure(figure: YearFigure, theme: WidgetTheme) {
    Column {
        Text(
            figure.value.toString(),
            style = TextStyle(
                color = theme.text,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = theme.heading,
            ),
            maxLines = 1,
        )
        Text(
            figure.label,
            style = TextStyle(color = theme.muted, fontSize = 11.sp, fontFamily = theme.font),
            maxLines = 1,
        )
    }
}
