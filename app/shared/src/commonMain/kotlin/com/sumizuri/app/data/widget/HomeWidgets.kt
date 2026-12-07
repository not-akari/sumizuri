package com.sumizuri.app.data.widget

import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.home_widget_continue
import com.sumizuri.app.shared.resources.home_widget_continue_hint
import com.sumizuri.app.shared.resources.home_widget_news
import com.sumizuri.app.shared.resources.home_widget_news_hint
import com.sumizuri.app.shared.resources.home_widget_news_list
import com.sumizuri.app.shared.resources.home_widget_news_list_hint
import com.sumizuri.app.shared.resources.home_widget_year
import com.sumizuri.app.shared.resources.home_widget_year_hint
import org.jetbrains.compose.resources.StringResource

// A widget of the home screen the app has, with its name and what it shows.
enum class HomeWidget(val title: StringResource, val hint: StringResource) {
    Continue(Res.string.home_widget_continue, Res.string.home_widget_continue_hint),
    News(Res.string.home_widget_news, Res.string.home_widget_news_hint),
    NewsList(Res.string.home_widget_news_list, Res.string.home_widget_news_list_hint),
    Year(Res.string.home_widget_year, Res.string.home_widget_year_hint),
}

// The widgets the home screen of this device can show, and putting one there from the app where the home screen allows it.
expect object HomeWidgets {
    val offered: List<HomeWidget>

    // Whether the home screen takes a widget straight from the app. Where it does not, the page tells how to add one by hand.
    val canAdd: Boolean

    // How to add one by hand on this kind of device.
    val howTo: StringResource

    fun add(widget: HomeWidget)
}
