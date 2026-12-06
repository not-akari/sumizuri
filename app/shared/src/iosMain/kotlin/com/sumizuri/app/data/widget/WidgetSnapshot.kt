package com.sumizuri.app.data.widget

import com.sumizuri.app.ui.theme.spec.ShapeSpec
import com.sumizuri.app.ui.theme.spec.ShapeStyle
import kotlinx.serialization.Serializable

// What the app leaves for the widgets of an iPhone, which run on their own and cannot read the library. The widget project in iosApp reads the same names.
@Serializable
internal data class WidgetSnapshot(
    val light: WidgetColors,
    val dark: WidgetColors,
    val cover: Corners,
    val font: String,
    val headingFont: String,
    val locked: Boolean,
    val words: Words,
    val reading: List<Item>,
    // The chapters read on each day of the last year, by the number of the day, so the widget works out today and the streak on its own.
    val days: Map<String, Int>,
) {
    @Serializable
    data class Item(val id: Long, val name: String, val line: String, val link: String, val cover: String?)

    @Serializable
    data class Words(
        val reading: String,
        val empty: String,
        val locked: String,
        val year: String,
        val streak: String,
        val today: String,
    )

    // The corners of a cover in points, from the top left going round, or round ends when pill is set.
    @Serializable
    data class Corners(
        val topLeft: Float,
        val topRight: Float,
        val bottomRight: Float,
        val bottomLeft: Float,
        val pill: Boolean,
    )
}

internal fun ShapeSpec.corners(): WidgetSnapshot.Corners {
    val other = if (style == ShapeStyle.Asymmetric) small else large
    return WidgetSnapshot.Corners(large, other, large, other, style == ShapeStyle.Pill)
}
