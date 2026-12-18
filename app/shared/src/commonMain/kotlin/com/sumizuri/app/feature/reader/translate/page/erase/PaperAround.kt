package com.sumizuri.app.feature.reader.translate.page.erase

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min

// The paper some words stand on when a line closes it in, such as the inside of a bubble: its points, the box around it and its middle.
internal class PaperAround(
    private val points: BooleanArray,
    private val width: Int,
    val box: Rect,
    val middle: Offset,
) {
    fun holds(place: Offset): Boolean {
        val height = points.size / width
        if (place.x < 0 || place.y < 0 || place.x >= width || place.y >= height) return false
        return points[place.y.toInt() * width + place.x.toInt()] || box.contains(place)
    }
}

// The paper that can be reached from the words without crossing a line, or null when it runs out of the part looked at.
internal fun paperAround(free: BooleanArray, width: Int, height: Int, box: Rect): PaperAround? {
    val seen = BooleanArray(free.size)
    val line = IntArray(free.size)
    var count = 0
    for (y in box.top.toInt().coerceAtLeast(0) until min(box.bottom.toInt(), height)) {
        for (x in box.left.toInt().coerceAtLeast(0) until min(box.right.toInt(), width)) {
            val point = y * width + x
            if (free[point]) {
                seen[point] = true
                line[count++] = point
            }
        }
    }
    if (count == 0) return null
    var at = 0
    var left = width
    var right = 0
    var top = height
    var bottom = 0
    var sumX = 0L
    var sumY = 0L
    while (at < count) {
        val point = line[at++]
        val x = point % width
        val y = point / width
        if (x == 0 || y == 0 || x == width - 1 || y == height - 1) return null
        left = min(left, x)
        right = max(right, x)
        top = min(top, y)
        bottom = max(bottom, y)
        sumX += x
        sumY += y
        for (next in intArrayOf(point - 1, point + 1, point - width, point + width)) {
            if (free[next] && !seen[next]) {
                seen[next] = true
                line[count++] = next
            }
        }
    }
    val middle = Offset(sumX.toFloat() / count, sumY.toFloat() / count)
    return PaperAround(seen, width, Rect(left.toFloat(), top.toFloat(), right + 1f, bottom + 1f), middle)
}
