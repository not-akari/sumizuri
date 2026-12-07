package com.sumizuri.app.data.widget

import com.sumizuri.app.AndroidApp
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.home_widgets_how_android
import org.jetbrains.compose.resources.StringResource

// The phone app sets the hook that asks the home screen to take a widget. The TV app has none, so it offers no widgets.
actual object HomeWidgets {
    actual val offered: List<HomeWidget> get() = if (AndroidApp.widgets == null) emptyList() else HomeWidget.entries

    actual val canAdd: Boolean get() = AndroidApp.widgets?.canAdd() == true

    actual val howTo: StringResource = Res.string.home_widgets_how_android

    actual fun add(widget: HomeWidget) {
        AndroidApp.widgets?.add(widget)
    }
}

// What the phone app does for the page of widgets, since only it knows its widgets.
interface WidgetHost {
    fun canAdd(): Boolean

    fun add(widget: HomeWidget)
}
