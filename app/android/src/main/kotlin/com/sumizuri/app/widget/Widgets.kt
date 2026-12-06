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
import androidx.glance.GlanceComposable
import androidx.glance.action.Action
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import com.sumizuri.app.MainActivity
import com.sumizuri.app.data.widget.WidgetLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val Prefs = "widgets"
private const val LookKey = "look"

// The widgets of the home screen: when they read their titles again, the look of the app they are drawn in, and where a tap takes the person.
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
                YearWidget().updateAll(app)
            }
        }
    }

    // Keeps the look in use for the widgets.
    fun keepLook(context: Context, look: WidgetLook?) {
        if (look == null) return
        val saved = look.encode()
        val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        if (prefs.getString(LookKey, null) != saved) prefs.edit().putString(LookKey, saved).apply()
    }

    fun look(context: Context): WidgetLook =
        WidgetLook.decode(context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).getString(LookKey, null))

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
    (T, WidgetTheme) -> Unit,
): Nothing {
    val first = load()
    val firstStamp = Widgets.stamp.value
    provideContent {
        val stamp by Widgets.stamp.collectAsState()
        var feed by remember { mutableStateOf(first) }
        LaunchedEffect(stamp) {
            if (stamp != firstStamp) runCatching { load() }.onSuccess { feed = it }
        }
        val theme = remember(stamp) { WidgetTheme(Widgets.look(context)) }
        content(feed, theme)
    }
}
