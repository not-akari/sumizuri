package com.sumizuri.app.feature.reader.translate.page.points

import com.sumizuri.app.data.translate.models.ModelPicture
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

// A part of a page the way a model wants to see it: in its size, with red or blue first, and every value put on the scale it was taught with. The value comes with the number of its color, where red is the first.
internal inline fun modelPicture(
    pixels: IntArray,
    width: Int,
    height: Int,
    toWidth: Int,
    toHeight: Int,
    cubic: Boolean,
    blueFirst: Boolean,
    scale: (Int, Float) -> Float,
): ModelPicture {
    val colors = shrink(pixels, width, height, toWidth, toHeight, cubic)
    val count = toWidth * toHeight
    val values = FloatArray(count * colors.size)
    for (channel in colors.indices) {
        val color = if (blueFirst) colors.lastIndex - channel else channel
        for (at in 0 until count) values[channel * count + at] = scale(color, colors[color][at])
    }
    return ModelPicture(values, toWidth, toHeight)
}

// Brings a picture to another size and gives its red, green and blue apart, from 0 to 255. Every point of the new picture takes in all the points it covers of the old one, so thin strokes do not get lost.
internal fun shrink(
    pixels: IntArray,
    width: Int,
    height: Int,
    toWidth: Int,
    toHeight: Int,
    cubic: Boolean,
): Array<FloatArray> {
    val across = weights(width, toWidth, cubic)
    val down = weights(height, toHeight, cubic)
    return Array(3) { channel ->
        val shift = 16 - channel * 8
        val rows = FloatArray(toWidth * height)
        for (y in 0 until height) {
            for (x in 0 until toWidth) {
                val (from, parts) = across[x]
                var sum = 0f
                for (at in parts.indices) sum += parts[at] * ((pixels[y * width + from + at] shr shift) and 0xFF)
                rows[y * toWidth + x] = sum
            }
        }
        FloatArray(toWidth * toHeight) { place ->
            val (from, parts) = down[place / toWidth]
            var sum = 0f
            for (at in parts.indices) sum += parts[at] * rows[(from + at) * toWidth + place % toWidth]
            sum.coerceIn(0f, 255f)
        }
    }
}

// For each point of a line made shorter or longer, the first old point it takes in and how much each of them counts.
private fun weights(from: Int, to: Int, cubic: Boolean): List<Pair<Int, FloatArray>> {
    val scale = from.toFloat() / to
    val stretch = max(scale, 1f)
    val reach = stretch * if (cubic) 2f else 1f
    return List(to) { index ->
        val center = (index + 0.5f) * scale
        val first = floor(center - reach + 0.5f).toInt().coerceIn(0, from - 1)
        val last = floor(center + reach + 0.5f).toInt().coerceIn(first + 1, from)
        val parts = FloatArray(last - first) { weight((first + it + 0.5f - center) / stretch, cubic) }
        val sum = parts.sum().takeIf { it != 0f } ?: 1f
        first to FloatArray(parts.size) { parts[it] / sum }
    }
}

private fun weight(distance: Float, cubic: Boolean): Float {
    val x = abs(distance)
    return when {
        !cubic -> max(0f, 1f - x)
        x < 1f -> (1.5f * x - 2.5f) * x * x + 1f
        x < 2f -> ((-0.5f * x + 2.5f) * x - 4f) * x + 2f
        else -> 0f
    }
}
