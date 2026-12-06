package com.sumizuri.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceComposable
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sumizuri.app.LookColors
import com.sumizuri.app.MainActivity
import com.sumizuri.app.R
import com.sumizuri.app.data.widget.WidgetTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val Prefs = "widgets"
private const val ColorKeys = "colors"

// The look of the widgets until the app has opened once: a dark page with soft ink colors.
private val FallbackLook = LookColors(
    background = 0xFF15171C.toInt(),
    card = 0xFF24272E.toInt(),
    text = 0xFFE9E6DF.toInt(),
    muted = 0xFF9C9A95.toInt(),
    accent = 0xFFB9C5E2.toInt(),
    onAccent = 0xFF15171C.toInt(),
)

// The widgets of the home screen: when they read their titles again, the colors of the app they are drawn in, and where a tap takes the person.
object Widgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Goes up each time the library may have changed, which a widget on screen watches to read its titles again.
    private val stampNow = MutableStateFlow(0L)
    val stamp: StateFlow<Long> = stampNow

    // True from a tap on the check button until the check ends.
    val checking = MutableStateFlow(false)

    // Reads every widget again. Does nothing when none is on the home screen.
    fun refresh(context: Context) {
        val app = context.applicationContext
        stampNow.value += 1
        checking.value = false
        scope.launch {
            runCatching {
                ContinueWidget().updateAll(app)
                NewsWidget().updateAll(app)
                NewsListWidget().updateAll(app)
            }
        }
    }

    // Keeps the colors of the look in use for the widgets.
    fun keepLook(context: Context, look: LookColors?) {
        if (look == null) return
        val saved = with(look) { listOf(background, card, text, muted, accent, onAccent) }.joinToString(",")
        val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        if (prefs.getString(ColorKeys, null) != saved) prefs.edit().putString(ColorKeys, saved).apply()
    }

    fun look(context: Context): LookColors {
        val saved = context
            .getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            .getString(ColorKeys, null)
            ?.split(",")
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 6 }
            ?: return FallbackLook
        return LookColors(saved[0], saved[1], saved[2], saved[3], saved[4], saved[5])
    }

    // Opens a sumizuri link in the app, as a notice does.
    fun openLink(context: Context, link: String): Action =
        actionStartActivity(appIntent(context).setAction(Intent.ACTION_VIEW).setData(Uri.parse(link)))

    // Opens a tab of the app, as a shortcut of the launcher does. The action tells the taps of the tabs apart, since the system sees the extra as the same.
    fun openTab(context: Context, tab: String): Action =
        actionStartActivity(appIntent(context).setAction("com.sumizuri.app.widget.$tab").putExtra("tab", tab))

    private fun appIntent(context: Context) = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

// Shows what a widget reads, and reads it again each time the library may have changed while the widget is on screen.
internal suspend fun <T> GlanceAppWidget.provideFeed(
    context: Context,
    load: suspend () -> T,
    content:
    @Composable @GlanceComposable
    (T, LookColors) -> Unit,
): Nothing {
    val first = load()
    val firstStamp = Widgets.stamp.value
    provideContent {
        val stamp by Widgets.stamp.collectAsState()
        var feed by remember { mutableStateOf(first) }
        LaunchedEffect(stamp) {
            if (stamp != firstStamp) runCatching { load() }.onSuccess { feed = it }
        }
        val look = remember(stamp) { Widgets.look(context) }
        content(feed, look)
    }
}

internal fun colorOf(argb: Int) = ColorProvider(Color(argb))

// A rounded shape in a color of the look, drawn from one white shape so it is round on every Android version.
internal fun GlanceModifier.rounded(shape: Int, argb: Int): GlanceModifier =
    background(ImageProvider(shape), colorFilter = ColorFilter.tint(colorOf(argb)))

// The page of a widget in the background color of the app.
internal fun GlanceModifier.widgetPage(look: LookColors): GlanceModifier = fillMaxSize()
    .appWidgetBackground()
    .cornerRadius(WidgetCorner)
    .rounded(R.drawable.widget_round, look.background)

private val WidgetCorner: Dp = 20.dp
private val CoverCorner: Dp = 8.dp

// The cover of a title, or a plain card in its place while it has none.
@Composable
internal fun WidgetCover(item: WidgetTitle, look: LookColors, modifier: GlanceModifier) {
    val cover = item.cover
    if (cover == null) {
        Box(modifier.cornerRadius(CoverCorner).rounded(R.drawable.widget_card, look.card)) {}
    } else {
        Image(
            ImageProvider(cover),
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = modifier.cornerRadius(CoverCorner),
        )
    }
}

// A quiet line in the middle of a widget, such as when nothing was read yet or the app is locked, which opens the app on a tap.
@Composable
internal fun WidgetNote(text: String, look: LookColors, modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    Box(
        modifier.fillMaxSize().padding(8.dp).clickable(Widgets.openTab(context, "Library")),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(color = colorOf(look.muted), fontSize = 13.sp, textAlign = TextAlign.Center),
            maxLines = 3,
        )
    }
}
