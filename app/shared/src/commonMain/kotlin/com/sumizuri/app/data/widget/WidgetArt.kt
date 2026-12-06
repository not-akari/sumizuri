package com.sumizuri.app.data.widget

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.sumizuri.app.data.text.weekdayOf
import com.sumizuri.app.feature.profile.drawYearCells
import com.sumizuri.app.ui.theme.background.BackdropPainter
import com.sumizuri.app.ui.theme.background.backdropColors
import com.sumizuri.app.ui.theme.background.backdropStrength
import com.sumizuri.app.ui.theme.colorScheme
import com.sumizuri.app.ui.theme.spec.ShapeSpec

// The pictures of a widget, drawn by the same code as the screens of the app, since a widget cannot draw for itself.
object WidgetArt {
    // The page of the theme with its background standing still, cut to the corners when some are given. Sizes are in dp.
    fun backdrop(
        look: WidgetLook,
        dark: Boolean,
        width: Float,
        height: Float,
        density: Float,
        corners: ShapeSpec?,
    ): ImageBitmap {
        val spec = look.specFor(dark)
        val scheme = spec.colorScheme(dark)
        val page = Color(look.colors(dark).page)
        val background = spec.options.background
        return drawn(width, height, density) {
            val cut = Path()
            if (corners == null) {
                cut.addRect(
                    androidx.compose.ui.geometry
                        .Rect(0f, 0f, size.width, size.height),
                )
            } else {
                cut.addOutline(corners.toShape().createOutline(size, layoutDirection, this))
            }
            clipPath(cut) {
                drawRect(page)
                val strength = backdropStrength(spec.options.effects.bloom, dark)
                with(BackdropPainter()) { draw(0L, background, backdropColors(background, scheme), strength, dark) }
            }
        }
    }

    // The year strip of the profile, a column for each week up to today. The width is in dp and the height follows from it.
    fun year(
        look: WidgetLook,
        dark: Boolean,
        daily: Map<Long, Int>,
        today: Long,
        weeks: Int,
        width: Float,
        density: Float,
    ): ImageBitmap {
        val colors = look.colors(dark)
        val start = today - ((weeks - 1) * 7 + weekdayOf(today) - 1)
        val counts = (start..today).map { daily[it] ?: 0 }
        return drawn(width, width * 7 / weeks, density) {
            drawYearCells(counts, weeks, Color(colors.faint), Color(colors.accent))
        }
    }

    private fun drawn(width: Float, height: Float, density: Float, draw: DrawScope.() -> Unit): ImageBitmap {
        val image = ImageBitmap((width * density).toInt().coerceAtLeast(1), (height * density).toInt().coerceAtLeast(1))
        val size = Size(image.width.toFloat(), image.height.toFloat())
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(image), size, draw)
        return image
    }
}
