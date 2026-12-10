package com.sumizuri.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.compose.ui.unit.DpSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.widget.HomeWidget
import com.sumizuri.app.data.widget.WidgetHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// Puts a widget on the home screen from the page of widgets. The home screen asks the person first, in its own window, which shows the widget as it will look at the size it lands at.
class WidgetPins(private val app: Context) : WidgetHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun canAdd(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        AppWidgetManager.getInstance(app).isRequestPinAppWidgetSupported

    override fun add(widget: HomeWidget) {
        if (!canAdd()) return
        val news = NewsWidget()
        val list = NewsListWidget()
        val (receiver, preview, size) = when (widget) {
            HomeWidget.Continue -> Triple(ContinueWidgetReceiver::class.java, ContinueWidget(), ContinuePreviewSize)
            HomeWidget.News -> Triple(NewsWidgetReceiver::class.java, news, news.previewSize)
            HomeWidget.NewsList -> Triple(NewsListWidgetReceiver::class.java, list, list.previewSize)
            HomeWidget.Year -> Triple(YearWidgetReceiver::class.java, YearWidget(), YearPreviewSize)
        }
        scope.launch {
            // Without its picture the window still asks, with the icon of the app in its place.
            val extras = runCatching { picture(preview, size) }.getOrNull()
            quietly {
                AppWidgetManager
                    .getInstance(
                        app,
                    ).requestPinAppWidget(ComponentName(app, receiver), extras, null)
            }
        }
    }

    private suspend fun picture(widget: GlanceAppWidget, size: DpSize): Bundle =
        Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, widget.compose(app, size = size)) }
}
