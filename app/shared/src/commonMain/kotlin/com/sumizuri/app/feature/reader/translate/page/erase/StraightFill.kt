package com.sumizuri.app.feature.reader.translate.page.erase

import com.sumizuri.app.feature.reader.translate.page.points.color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

// How many points at the end of a stretch give its color, so a single stray one does not become a stripe.
private const val EndPoints = 3

// How little two ends may differ and still count as the same, and how much a stretch that is open at one end counts as differing.
private const val SameEnds = 3f
private const val OpenEnd = 40f

// The ways a stretch may run: across, down, and the two between them.
private val Ways = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)

// Fills what was erased along straight stretches from one side to the other. The ways whose two ends look alike count most, so the edge of a picture behind the words goes on through them. Gives which points are still open.
internal class StraightFill(
    private val points: IntArray,
    private val width: Int,
    private val height: Int,
    private val erased: BooleanArray,
    private val known: BooleanArray,
) {
    private val open = points.indices.filter { erased[it] }
    private val left = open.minOf { it % width }
    private val top = open.first() / width
    private val across = open.maxOf { it % width } - left + 1
    private val down = open.last() / width - top + 1
    private val sums = FloatArray(across * down * 3)
    private val weights = FloatArray(across * down)

    fun fill(into: IntArray): BooleanArray {
        for ((x, y) in Ways) for (point in open) if (!isErased(point % width - x, point / width - y)) run(point, x, y)
        val rest = BooleanArray(points.size)
        for (point in open) {
            val at = placeOf(point)
            val weight = weights[at]
            if (weight == 0f) {
                rest[point] = true
            } else {
                into[point] = color(
                    (sums[at * 3] / weight + 0.5f).toInt(),
                    (sums[at * 3 + 1] / weight + 0.5f).toInt(),
                    (sums[at * 3 + 2] / weight + 0.5f).toInt(),
                )
            }
        }
        return rest
    }

    private fun placeOf(point: Int) = (point / width - top) * across + point % width - left

    private fun isErased(x: Int, y: Int) = x in 0 until width && y in 0 until height && erased[y * width + x]

    private fun run(start: Int, x: Int, y: Int) {
        val fromX = start % width
        val fromY = start / width
        var long = 1
        while (isErased(fromX + x * long, fromY + y * long)) long++
        val first = endAt(fromX - x, fromY - y, -x, -y)
        val last = endAt(fromX + x * long, fromY + y * long, x, y)
        if (first == null && last == null) return
        val apart = if (first == null || last == null) OpenEnd else first.indices.maxOf { abs(first[it] - last[it]) }
        val alike = (apart + SameEnds) * (apart + SameEnds) * (apart + SameEnds)
        val one = first ?: last ?: return
        val other = last ?: one
        for (step in 0 until long) {
            val at = placeOf(start + step * (y * width + x))
            val part = (step + 1f) / (long + 1)
            // Close to an end its color counts for more, so the patch has no seam there.
            val near = max(1, minOf(if (first == null) long else step + 1, if (last == null) long else long - step))
            val weight = 1f / (alike * sqrt(near.toFloat()))
            for (channel in 0..2) {
                sums[at * 3 + channel] +=
                    (one[channel] + (other[channel] - one[channel]) * part) * weight
            }
            weights[at] += weight
        }
    }

    // The usual color of the first known points on one side of a stretch, or null when there is none.
    private fun endAt(x: Int, y: Int, stepX: Int, stepY: Int): FloatArray? {
        val sum = FloatArray(3)
        var count = 0
        for (step in 0 until EndPoints) {
            val atX = x + stepX * step
            val atY = y + stepY * step
            if (atX !in 0 until width || atY !in 0 until height || !known[atY * width + atX]) break
            val color = points[atY * width + atX]
            sum[0] += (color shr 16 and 0xFF).toFloat()
            sum[1] += (color shr 8 and 0xFF).toFloat()
            sum[2] += (color and 0xFF).toFloat()
            count++
        }
        if (count == 0) return null
        for (channel in 0..2) sum[channel] /= count.toFloat()
        return sum
    }
}
