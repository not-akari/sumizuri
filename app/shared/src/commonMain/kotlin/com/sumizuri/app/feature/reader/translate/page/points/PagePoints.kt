package com.sumizuri.app.feature.reader.translate.page.points

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal fun Rect.joined(other: Rect) =
    Rect(min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom))

internal val Rect.area: Float get() = width * height

internal fun color(red: Int, green: Int, blue: Int) = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

internal fun Int.distance(other: Int): Int = max(
    abs((this shr 16 and 0xFF) - (other shr 16 and 0xFF)),
    max(abs((this shr 8 and 0xFF) - (other shr 8 and 0xFF)), abs((this and 0xFF) - (other and 0xFF))),
)

internal fun Int.brightness() = ((this shr 16 and 0xFF) * 3 + (this shr 8 and 0xFF) * 6 + (this and 0xFF)) / 10

// The same points and those up to a few steps around them.
internal fun grown(points: BooleanArray, width: Int, height: Int, steps: Int): BooleanArray {
    val wide = BooleanArray(points.size)
    for (point in points.indices) {
        if (!points[point]) continue
        val x = point % width
        val start = point - x
        for (next in max(0, x - steps)..min(width - 1, x + steps)) wide[start + next] = true
    }
    val out = BooleanArray(points.size)
    for (point in wide.indices) {
        if (!wide[point]) continue
        val y = point / width
        for (next in max(0, y - steps)..min(height - 1, y + steps)) out[next * width + point % width] = true
    }
    return out
}

// The size at which half of the room all shapes take is reached. Letters are made of several strokes and may stand between many dots, and both are more in number but take little room.
internal fun usualSize(sizes: List<Float>): Float? {
    val half = sizes.sumOf { (it * it).toDouble() } / 2
    var room = 0.0
    return sizes.sorted().firstOrNull { size ->
        room += size * size
        room >= half
    }
}

// The place of a point and of those next to it on all sides.
internal inline fun around(x: Int, y: Int, width: Int, height: Int, use: (Int) -> Unit) {
    for (ny in max(0, y - 1)..min(height - 1, y + 1)) {
        for (nx in max(0, x - 1)..min(width - 1, x + 1)) use(ny * width + nx)
    }
}
