package com.sumizuri.app.feature.reader.translate.page.erase

import com.sumizuri.app.feature.reader.translate.page.points.around
import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min

// The tallest a line is next to its usual letter, how much taller it must be to be several that touch, the least of a line on each side of a cut, and the most ink the row between two lines has next to the others.
private const val LineOverLetter = 1.9f
private const val TwoLines = 1.6f
private const val LeastLine = 0.6f
private const val ThinRow = 0.5f

// The most a line is high or a column is wide next to its usual letter.
private const val OneLetterWide = 2.2f

// How the letters of some words are lined up, told from the points they cover in the part of the page around them.
internal class WordLines(
    private val letters: BooleanArray,
    private val width: Int,
    private val height: Int,
    private val box: Rect,
    private val letter: Float,
) {
    // Whether the words go down in columns, as most of Japanese does. Columns are one letter wide, and lines are one letter high. Where the letters stand so evenly that both fit, there is more room between two columns or two lines than between two letters.
    fun inColumns(): Boolean {
        val across = box.left.toInt() until box.right.toInt()
        val down = box.top.toInt() until box.bottom.toInt()
        val (column, betweenColumns) = across.parts { x -> down.none { letters[it * width + x] } }
        val (line, betweenLines) = down.parts { y -> across.none { letters[y * width + it] } }
        return when {
            max(column, line) > letter * OneLetterWide -> column < line
            betweenColumns == 0f || betweenLines == 0f -> box.height > box.width
            else -> betweenColumns > betweenLines
        }
    }

    // The widest part with letters, and how much room there is between two parts on the whole.
    private fun IntRange.parts(isFree: (Int) -> Boolean): Pair<Int, Float> {
        var widest = 0
        var open = 0
        var room = 0
        var rooms = 0
        var before = false
        for (at in this) {
            val free = isFree(at)
            open = if (free == before) open + 1 else 1
            if (free) room++ else widest = max(widest, open)
            if (free && !before) rooms++
            before = free
        }
        return widest to if (rooms == 0) 0f else room.toFloat() / rooms
    }

    // The lines of words written across, cut where a row has no letters. The parts of one letter that stand over each other stay together.
    fun lines(): List<Rect> {
        val rows = (box.top.toInt() until box.bottom.toInt()).filter { y ->
            (box.left.toInt() until box.right.toInt()).any { letters[y * width + it] }
        }
        if (rows.isEmpty()) return emptyList()
        val parts = mutableListOf(rows.first()..rows.first())
        for (row in rows.drop(1)) {
            if (row == parts.last().last + 1) parts[parts.lastIndex] = parts.last().first..row else parts += row..row
        }
        val tallest = parts.maxOf { it.last - it.first + 1 }
        val lines = mutableListOf<IntRange>()
        for (part in parts) {
            val before = lines.lastOrNull()
            if (before != null && part.last - before.first + 1 <= tallest * 1.2f) {
                lines[lines.lastIndex] = before.first..part.last
            } else {
                lines += part
            }
        }
        val ink = IntArray(height) { y -> (box.left.toInt() until box.right.toInt()).count { letters[y * width + it] } }
        val middle = lines.map { it.last - it.first + 1 }.sorted().let { it[(it.size - 1) / 2] }
        val usual = min(middle.toFloat(), letter * LineOverLetter)
        val apart = lines.flatMap { it.cutWhereThin(ink, usual) }
        return apart.filter { it.last - it.first + 1 >= min(tallest.toFloat(), usual * TwoLines) * 0.4f }.mapNotNull { line ->
            val marks = (box.left.toInt() until box.right.toInt()).filter { x -> line.any { letters[it * width + x] } }
            if (marks.isEmpty()) return@mapNotNull null
            Rect(marks.first().toFloat(), line.first.toFloat(), marks.last() + 1f, line.last + 1f)
        }
    }

    // Lines written by hand may touch or reach into each other, and are taken apart at the rows with the least ink.
    private fun IntRange.cutWhereThin(ink: IntArray, usual: Float): List<IntRange> {
        val tall = last - first + 1
        val least = max((usual * LeastLine).toInt(), 1)
        if (tall < usual * TwoLines || tall <= 2 * least) return listOf(this)
        fun around(row: Int) = ink[row - 1] + ink[row] + ink[row + 1]
        val row = (first + least..last - least).minBy(::around)
        if (around(row) / 3f > sumOf { ink[it] } / tall * ThinRow) return listOf(this)
        return (first until row).cutWhereThin(ink, usual) + (row + 1..last).cutWhereThin(ink, usual)
    }
}
