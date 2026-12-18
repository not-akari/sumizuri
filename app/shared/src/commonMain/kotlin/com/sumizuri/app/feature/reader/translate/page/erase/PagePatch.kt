package com.sumizuri.app.feature.reader.translate.page.erase

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.feature.reader.translate.page.points.area
import com.sumizuri.app.feature.reader.translate.page.points.around
import com.sumizuri.app.feature.reader.translate.page.points.color
import com.sumizuri.app.feature.reader.translate.page.points.distance

// How often the filled points are evened out.
private const val SoftenTimes = 4

// How far from the shade of the paper a point still counts as paper.
private const val NearPaper = 12

// The share of the paper that has to be of one shade for the patch to take that shade as it is.
private const val FlatFrom = 0.7f

// How far a second shade of the paper is off the first at most, and the least part of the room around the letters it has.
private const val OtherShadeTo = 60
private const val OtherShadePart = 0.08f

// Makes up what is behind the letters taken away from a part of a page.
internal class PagePatch(
    private val points: IntArray,
    private val width: Int,
    private val height: Int,
    private val paper: Int,
) {
    // Fills the erased points from one side to the other, so shades and edges behind the words go on. What no side reaches is filled from its edge inwards, each point with the middle of the known ones around it.
    fun patchOf(erased: BooleanArray, dark: Float, move: Offset, flat: Boolean): ErasedPatch {
        var open = erased.indices.filter { erased[it] }
        if (open.isEmpty()) return ErasedPatch(move.x.toInt(), move.y.toInt(), 1, 1, IntArray(1))
        val left = open.minOf { it % width }
        val right = open.maxOf { it % width }
        val top = open.first() / width
        val bottom = open.last() / width
        // A frame or the line of a bubble close by would run into the patch, so nothing is taken from it as long as there is anything else.
        var known = BooleanArray(points.size) { !erased[it] && points[it].distance(paper) < dark }
        var all = false
        val filled = points.copyOf()
        val rest = StraightFill(points, width, height, erased, known).fill(filled)
        for (point in open) if (!rest[point]) known[point] = true
        open = open.filter { rest[it] }
        while (open.isNotEmpty()) {
            val done = ArrayList<Int>()
            val rest = ArrayList<Int>()
            for (point in open) {
                var red = 0
                var green = 0
                var blue = 0
                var count = 0
                around(point % width, point / width, width, height) { next ->
                    if (known[next]) {
                        red += filled[next] shr 16 and 0xFF
                        green += filled[next] shr 8 and 0xFF
                        blue += filled[next] and 0xFF
                        count++
                    }
                }
                if (count == 0) {
                    rest += point
                } else {
                    filled[point] = color(
                        (red + count / 2) / count,
                        (green + count / 2) / count,
                        (blue + count / 2) / count,
                    )
                    done += point
                }
            }
            if (done.isEmpty()) {
                if (all) break
                all = true
                val left = open.toSet()
                known = BooleanArray(points.size) { it !in left }
                continue
            }
            for (point in done) known[point] = true
            open = rest
        }
        soften(filled, erased, dark)
        val across = right - left + 1
        val down = bottom - top + 1
        val out = IntArray(across * down) {
            val point = (top + it / across) * width + left + it % across
            when {
                !erased[point] -> 0
                flat && filled[point].distance(paper) <= DustFrom -> paper
                else -> filled[point]
            }
        }
        return ErasedPatch(move.x.toInt() + left, move.y.toInt() + top, across, down, out)
    }

    // Whether the paper around the letters is one even shade. On paper that slowly changes its shade, a patch of one shade would show the old letters.
    fun isFlat(letters: BooleanArray): Boolean {
        var near = 0
        var same = 0
        for (point in points.indices) {
            if (letters[point]) continue
            val off = points[point].distance(paper)
            if (off <= NearPaper) near++
            if (off <= 1) same++
        }
        return same >= near * FlatFrom
    }

    // Whether the paper around the letters has a second even shade, as it has where the edge of a picture shines through. That one is no glow and no dust of the letters.
    fun hasOtherShade(letters: BooleanArray, area: Rect): Boolean {
        val inside = area.intersect(Rect(0f, 0f, width.toFloat(), height.toFloat()))
        val counts = HashMap<Int, Int>()
        var all = 0
        for (y in inside.top.toInt() until inside.bottom.toInt()) {
            for (x in inside.left.toInt() until inside.right.toInt()) {
                val point = y * width + x
                if (letters[point]) continue
                all++
                if (points[point].distance(paper) !in DustFrom until OtherShadeTo) continue
                val shade = points[point] and 0xFCFCFC
                counts[shade] = (counts[shade] ?: 0) + 1
            }
        }
        return (counts.values.maxOrNull() ?: 0) > all * OtherShadePart
    }

    // Evens out the filled points, which carry every change along their edge inwards as a stripe.
    private fun soften(filled: IntArray, erased: BooleanArray, dark: Float) {
        val inner = erased.indices.filter {
            erased[it] && it % width in 1..width - 2 && it / width in 1..height - 2
        }
        val before = filled.copyOf()
        val beside = IntArray(4)
        repeat(SoftenTimes) {
            for (point in inner) {
                beside[0] = point - 1
                beside[1] = point + 1
                beside[2] = point - width
                beside[3] = point + width
                var red = 0
                var green = 0
                var blue = 0
                for (next in beside) {
                    val from = if (erased[next] || points[next].distance(paper) < dark) before[next] else before[point]
                    red += from shr 16 and 0xFF
                    green += from shr 8 and 0xFF
                    blue += from and 0xFF
                }
                filled[point] = color((red + 2) / 4, (green + 2) / 4, (blue + 2) / 4)
            }
            for (point in inner) before[point] = filled[point]
        }
    }
}
