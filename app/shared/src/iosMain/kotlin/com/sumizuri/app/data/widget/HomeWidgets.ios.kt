package com.sumizuri.app.data.widget

import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.home_widgets_how_ios
import org.jetbrains.compose.resources.StringResource
// An iPhone has its own two widgets, which only the home screen itself can add.
actual object HomeWidgets {
    actual val offered: List<HomeWidget> = listOf(HomeWidget.Continue, HomeWidget.Year)

    actual val canAdd: Boolean = false

    actual val howTo: StringResource = Res.string.home_widgets_how_ios

    actual fun add(widget: HomeWidget) = Unit
}
