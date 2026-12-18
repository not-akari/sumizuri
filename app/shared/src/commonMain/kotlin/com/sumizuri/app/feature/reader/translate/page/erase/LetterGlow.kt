package com.sumizuri.app.feature.reader.translate.page.erase

import com.sumizuri.app.feature.reader.translate.page.points.distance
import com.sumizuri.app.feature.reader.translate.page.points.grown
// Letters glow when the points right around them are this far off the paper, and this many times as far as those where a glow would have ended.
private const val GlowFrom = 40
private const val GlowOverRest = 4f

// The most a glow is off the paper next to the letters in it. More is the line of a bubble or a frame.
private const val GlowOfLetter = 0.85f

// How many points wide the ring is in which the colors around the letters are looked at.
private const val Ring = 3

// All the points around letters that shine in a color of their own, or nothing when they do not. Such a glow is uneven, so it can not be followed point by point.
internal fun glowAround(
    points: IntArray,
    width: Int,
    height: Int,
    paper: Int,
    letters: BooleanArray,
    strongest: Int,
    softEdge: Int,
    reach: Int,
): BooleanArray? {
    val most = strongest * GlowOfLetter

    fun meanBetween(inner: BooleanArray, outer: BooleanArray): Float {
        var sum = 0L
        var count = 0
        for (point in points.indices) {
            if (inner[point] || !outer[point]) continue
            val off = points[point].distance(paper)
            if (off >= most) continue
            sum += off
            count++
        }
        return if (count == 0) 0f else sum.toFloat() / count
    }

    val core = grown(letters, width, height, softEdge)
    val near = meanBetween(core, grown(core, width, height, Ring))
    val all = grown(core, width, height, reach)
    if (near < GlowFrom) return null
    if (near < meanBetween(all, grown(all, width, height, Ring)) * GlowOverRest) return null
    return BooleanArray(points.size) { all[it] && (core[it] || points[it].distance(paper) < most) }
}
