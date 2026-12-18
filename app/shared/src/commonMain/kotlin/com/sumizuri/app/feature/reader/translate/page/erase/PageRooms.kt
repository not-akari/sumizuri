package com.sumizuri.app.feature.reader.translate.page.erase

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.feature.reader.translate.page.points.area
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// How far the new words stay from the lines around them, as a part of the width of the page.
private const val RoomMargin = 0.012f

// The most of each half of a narrow room that goes to this margin.
private const val MarginPart = 0.15f

// How many rooms of different height are tried, and the narrowest one worth trying, as a part of the width of the page.
private const val RoomsTried = 8
private const val NarrowestRoom = 0.04f

// Rooms that hold less than the old words took are cramped, and one beside them must hold this many times as much to be taken.
private const val Cramped = 1f
private const val ClearlyRoomier = 1.3f

// How many letters the middle of a room may move to the sides and up or down for that.
private const val StepsAside = 2
private const val StepsAlong = 4

// How much longer than wide and wider than long a room may be for all of it to be of use.
private const val MostLong = 1.6f
private const val MostWide = 2f

// The rooms around a middle, or those around a point near it when words would be cramped there, as in a bubble that is not even on both sides. Such a point must be reached without crossing a line.
internal fun roomsNear(
    free: BooleanArray,
    width: Int,
    height: Int,
    middle: Offset,
    reach: Offset,
    page: Int,
    old: Rect,
    letter: Float,
): List<Rect> {
    val here = roomsIn(free, width, height, middle, reach, page)
    val enough = here.maxOfOrNull { it.use() } ?: 0f
    if (enough >= old.area * Cramped) return here

    fun reaches(to: Offset): Boolean {
        val steps = max(abs(to.x - middle.x), abs(to.y - middle.y)).toInt().coerceAtLeast(1)
        return (0..steps).all { step ->
            val x = (middle.x + (to.x - middle.x) * step / steps).toInt()
            val y = (middle.y + (to.y - middle.y) * step / steps).toInt()
            x in 0 until width && y in 0 until height && free[y * width + x]
        }
    }

    val near = (-StepsAside..StepsAside).flatMap { x ->
        (-StepsAlong..StepsAlong).map { y -> middle + Offset(x * letter, y * letter) }
    }
    return near
        .filter { old.inflate(letter * StepsAside).contains(it) && reaches(it) }
        .map { roomsIn(free, width, height, it, reach, page) }
        .filter { it.isNotEmpty() }
        .maxByOrNull { rooms -> rooms.maxOf { it.use() } }
        ?.takeIf { rooms -> rooms.maxOf { it.use() } > enough * ClearlyRoomier }
        ?: here
}

// How much of a room words written across can fill.
private fun Rect.use() = min(width, height * MostWide) * min(height, width * MostLong)

// The free rooms around a middle, each as wide as its tightest row lets it be. A round bubble has a low wide room and a high narrow one, and the words pick the one they fit best. The largest comes first.
internal fun roomsIn(
    free: BooleanArray,
    width: Int,
    height: Int,
    middle: Offset,
    reach: Offset,
    page: Int,
): List<Rect> {
    val x = middle.x.toInt().coerceIn(0, width - 1)
    val y = middle.y.toInt().coerceIn(0, height - 1)
    val margin = page * RoomMargin
    val sides = min(reach.x.toInt(), min(x, width - 1 - x))

    // A single stray point is noise and not a line.
    fun blocked(column: Int, start: Int, step: Int): Boolean {
        val next = column + step
        return !free[start + column] && (next !in 0 until width || !free[start + next])
    }

    fun halfAt(row: Int): Int {
        val start = row * width
        var half = 0
        while (half < sides && !blocked(x - half, start, -1) && !blocked(x + half, start, 1)) half++
        return half
    }

    val halves = ArrayList<Int>()
    val narrowest = page * NarrowestRoom / 2
    var tightest = Int.MAX_VALUE
    var step = 0
    while (y - step >= 0 && y + step < height && step <= reach.y + margin) {
        tightest = min(tightest, min(halfAt(y - step), halfAt(y + step)))
        if (tightest < narrowest) break
        halves += tightest
        step++
    }
    return (1..RoomsTried)
        .mapNotNull { part ->
            val tall = halves.size * part / RoomsTried - 1
            val half = halves.getOrNull(tall) ?: return@mapNotNull null
            // Capitals have air above and below them already.
            val air = margin / 2
            val side = half - min(margin, half * MarginPart)
            Rect(middle.x - side, middle.y - tall + air, middle.x + side, middle.y + tall - air)
        }.filter { it.width > 0 && it.height > 0 }
        .sortedByDescending { it.area }
}
