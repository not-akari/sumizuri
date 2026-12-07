package com.sumizuri.app.data.widget

import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.home_widgets_how_android
import org.jetbrains.compose.resources.StringResource
// A computer has no home screen widgets.
actual object HomeWidgets {
    actual val offered: List<HomeWidget> = emptyList()

    actual val canAdd: Boolean = false

    actual val howTo: StringResource = Res.string.home_widgets_how_android

    actual fun add(widget: HomeWidget) = Unit
}
