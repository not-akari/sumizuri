package com.sumizuri.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.sumizuri.app.R
import com.sumizuri.app.data.sync.checkLibraryNow
import com.sumizuri.app.data.widget.NewsFeed
import com.sumizuri.app.data.widget.WidgetFeed
import com.sumizuri.app.data.widget.WidgetTitle
import com.sumizuri.app.navigation.AppLinks

// The most titles the list holds, with covers and as names only.
private const val MostTitles = 12
private const val MostNames = 20

private val Edge = 12.dp

// The sizes the widgets are shown at before they are put down, as they first land on a phone.
private val PreviewSize = DpSize(270.dp, 270.dp)
private val ListPreviewSize = DpSize(180.dp, 180.dp)

// The titles with new chapters, newest first, with how many there are in all and a button that checks for more.
open class NewsWidget(private val compact: Boolean = false) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    // The picker of widgets shows it with the real titles, at the size it is put down at.
    override val previewSizeMode = SizeMode.Responsive(setOf(previewSize))

    val previewSize: DpSize get() = if (compact) ListPreviewSize else PreviewSize

    override suspend fun provideGlance(context: Context, id: GlanceId) = show(context, live = true)

    override suspend fun providePreview(context: Context, widgetCategory: Int) = show(context, live = false)

    private suspend fun show(context: Context, live: Boolean): Nothing = provideFeed(
        context,
        live,
        { WidgetFeed.newsFeed(context, if (compact) MostNames else MostTitles, covers = !compact) },
    ) { feed, theme ->
        val checking = live && Widgets.checking.collectAsState().value
        NewsContent(feed, theme, checking, compact)
    }
}

// The same list with names only and no covers, so about twice as many titles fit.
class NewsListWidget : NewsWidget(true)

class NewsListWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsListWidget()
}

class NewsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsWidget()
}

// The check button: checks the library soon, and the widget reads its titles again when the check ends.
class CheckAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Widgets.checking.value = true
        checkLibraryNow(context)
    }
}

@Composable
private fun NewsContent(feed: NewsFeed, theme: WidgetTheme, checking: Boolean, compact: Boolean) {
    val context = LocalContext.current
    WidgetPage(theme, GlanceModifier.padding(Edge)) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    GlanceModifier
                        .defaultWeight()
                        .padding(start = 4.dp)
                        .clickable(Widgets.openLink(context, "${AppLinks.Scheme}://updates")),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        feed.head,
                        style = TextStyle(
                            color = theme.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = theme.heading,
                        ),
                        maxLines = 1,
                    )
                    if (feed.count > 0) {
                        Spacer(GlanceModifier.width(8.dp))
                        Box(
                            GlanceModifier
                                .background(
                                    ImageProvider(R.drawable.widget_pill),
                                    colorFilter = ColorFilter.tint(theme.accent),
                                ).padding(horizontal = 7.dp, vertical = 1.dp),
                        ) {
                            Text(
                                feed.count.toString(),
                                style = TextStyle(
                                    color = theme.onAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
                if (!feed.locked) {
                    Image(
                        ImageProvider(R.drawable.widget_refresh),
                        contentDescription = feed.check,
                        colorFilter = ColorFilter.tint(if (checking) theme.accent else theme.muted),
                        modifier = GlanceModifier.size(32.dp).padding(6.dp).clickable(actionRunCallback<CheckAction>()),
                    )
                }
            }
            if (checking) {
                Text(
                    feed.busy,
                    style = TextStyle(color = theme.accent, fontSize = 11.sp, fontFamily = theme.font),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(start = 4.dp),
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            if (feed.items.isEmpty()) {
                WidgetNote(feed.note, theme)
            } else {
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(feed.items, itemId = { it.id }) { item ->
                        if (compact) NewsNameRow(item, theme) else NewsRow(item, theme)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsRow(item: WidgetTitle, theme: WidgetTheme) {
    val context = LocalContext.current
    Row(
        GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(Widgets.openLink(context, item.link)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WidgetCover(item, theme, 36.dp, 54.dp)
        Spacer(GlanceModifier.width(10.dp))
        Column(GlanceModifier.defaultWeight()) {
            Text(
                item.name,
                style = TextStyle(
                    color = theme.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = theme.font,
                ),
                maxLines = 1,
            )
            Text(
                item.line,
                style = TextStyle(color = theme.muted, fontSize = 12.sp, fontFamily = theme.font),
                maxLines = 1,
            )
        }
    }
}

// A title of the compact list: its name, and how many chapters are new at the end.
@Composable
private fun NewsNameRow(item: WidgetTitle, theme: WidgetTheme) {
    val context = LocalContext.current
    Row(
        GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 5.dp)
            .clickable(Widgets.openLink(context, item.link)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            item.name,
            style = TextStyle(
                color = theme.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = theme.font,
            ),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            item.badge,
            style = TextStyle(
                color = theme.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = theme.font,
            ),
            maxLines = 1,
        )
    }
}
