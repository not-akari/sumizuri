package com.sumizuri.app.feature.reader.translate.page.points

import androidx.compose.ui.graphics.ImageBitmap
import com.sumizuri.app.ui.kit.image.release
import kotlin.math.max
import kotlin.math.min

// How far the pages above and below are looked into, as a part of the width. A bubble that goes further is rare.
private const val Reach = 0.8f

// How many pages keep their edges in memory, which are used again for the pages next to them.
private const val EdgesKept = 6

// How far the colors of a row may be apart for it to still count as one plain color, as saved pictures are never quite even.
private const val PlainWithin = 40

// The picture of a page cut into pieces that can be read point by point.
typealias PageSlices = List<ImageBitmap>

// Some rows of points, from a picture or copied out of one.
class PixelRows private constructor(
    val width: Int,
    val height: Int,
    private val picture: ImageBitmap?,
    private val points: IntArray?,
) {
    constructor(picture: ImageBitmap) : this(picture.width, picture.height, picture, null)
    constructor(points: IntArray, width: Int) : this(width, points.size / width, null, points)

    fun read(out: IntArray, left: Int, row: Int, width: Int, rows: Int, offset: Int) {
        if (picture != null) {
            picture.readPixels(out, left, row, width, rows, offset, width)
        } else if (points != null) {
            for (y in 0 until rows) {
                val start = (row + y) * this.width + left
                points.copyInto(out, offset + y * width, start, start + width)
            }
        }
    }
}

// The points of a page as one picture, with the edges of the pages it goes on into above and below it. The page itself is the part between the two rows.
class PagePixels(private val parts: List<PixelRows>, val from: Int = 0, to: Int? = null) {
    val width = parts.first().width
    val height = parts.sumOf { it.height }
    val to = to ?: height

    fun read(left: Int, top: Int, width: Int, height: Int): IntArray {
        val out = IntArray(width * height)
        var start = 0
        for (part in parts) {
            val first = max(top, start)
            val last = min(top + height, start + part.height)
            if (last > first) part.read(out, left, first - start, width, last - first, (first - top) * width)
            start += part.height
        }
        return out
    }
}

// Where one page is in the points read around it. The top of a page above is before the first row when only its end was read.
class PagePlace(val index: Int, val top: Int, val height: Int)

// A page with what is around it, and every page that takes part in it.
class PageStrip(val pixels: PagePixels, val own: PagePlace, val others: List<PagePlace>)

// Puts a page together with the pages it was cut from. Long strips often come cut at a fixed height, through the middle of bubbles, and half a bubble cannot be read.
class StripMaker(private val joins: Boolean, private val read: suspend (Int) -> PageSlices?) {
    private class Edges(val width: Int, val height: Int, val top: IntArray, val bottom: IntArray)

    private val kept = LinkedHashMap<Int, Edges>()

    suspend fun around(index: Int, slices: PageSlices): PageStrip {
        val own = PagePixels(slices.map(::PixelRows))
        if (!joins) return PageStrip(own, PagePlace(index, 0, own.height), emptyList())
        val edges = edgesOf(own).also { keep(index, it) }
        val above = walk(index, edges, -1)
        val below = walk(index, edges, 1)
        val from = above.sumOf { it.second.height }
        val places = mutableListOf<PagePlace>()
        var top = from
        for ((page, _, height) in above) {
            top -= height
            places += PagePlace(page, top, height)
        }
        top = from + own.height
        for ((page, _, height) in below) {
            places += PagePlace(page, top, height)
            top += height
        }
        val parts = above.reversed().map { it.second } + slices.map(::PixelRows) + below.map { it.second }
        return PageStrip(PagePixels(parts, from, from + own.height), PagePlace(index, from, own.height), places)
    }

    // The pages that go on from this one in one direction, the nearest first, each with the rows needed of it and its whole height.
    private suspend fun walk(index: Int, start: Edges, step: Int): List<Triple<Int, PixelRows, Int>> = buildList {
        val width = start.width
        var open = reachOf(width)
        var last = start
        var at = index + step
        while (open > 0 && !last.plainAt(step)) {
            val next = kept[at] ?: load(at) ?: break
            if (next.width != width || next.plainAt(-step)) break
            val rows = min(open, next.height)
            val points = if (step > 0) {
                next.top.copyOfRange(0, rows * width)
            } else {
                next.bottom.copyOfRange(next.bottom.size - rows * width, next.bottom.size)
            }
            add(Triple(at, PixelRows(points, width), next.height))
            open -= rows
            last = next
            at += step
        }
    }

    private suspend fun load(index: Int): Edges? {
        val slices = read(index) ?: return null
        return try {
            edgesOf(PagePixels(slices.map(::PixelRows))).also { keep(index, it) }
        } finally {
            slices.release()
        }
    }

    private fun keep(index: Int, edges: Edges) {
        kept.remove(index)
        kept[index] = edges
        while (kept.size > EdgesKept) kept.remove(kept.keys.first())
    }

    private fun edgesOf(page: PagePixels): Edges {
        val rows = min(page.height, reachOf(page.width))
        return Edges(
            page.width,
            page.height,
            page.read(0, 0, page.width, rows),
            page.read(0, page.height - rows, page.width, rows),
        )
    }

    private fun reachOf(width: Int) = (width * Reach).toInt().coerceAtLeast(1)

    // Whether the last row, or the first when looking up, is all one color. Nothing goes on over such an edge.
    private fun Edges.plainAt(step: Int): Boolean {
        val points = if (step > 0) bottom else top
        val start = if (step > 0) points.size - width else 0
        return listOf(0, 8, 16).all { shift ->
            var least = 255
            var most = 0
            for (x in start until start + width) {
                val value = points[x] shr shift and 0xFF
                least = min(least, value)
                most = max(most, value)
            }
            most - least < PlainWithin
        }
    }
}
