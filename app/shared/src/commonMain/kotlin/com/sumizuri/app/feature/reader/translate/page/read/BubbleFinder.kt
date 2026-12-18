package com.sumizuri.app.feature.reader.translate.page.read

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.sumizuri.app.data.translate.models.ModelRunner
import com.sumizuri.app.data.translate.page.PageModels
import com.sumizuri.app.feature.reader.translate.page.points.PagePixels
import com.sumizuri.app.feature.reader.translate.page.points.area
import com.sumizuri.app.feature.reader.translate.page.points.joined
import com.sumizuri.app.feature.reader.translate.page.points.modelPicture
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The side of the square the finder looks at.
private const val FindSide = 448

// The least sure a box may be to count, higher for words on the art, where the model is wrong more often.
private const val BubbleFrom = 0.4f
private const val LooseFrom = 0.5f

// Two boxes that share more than this part of both, or of the smaller one, are the same thing found twice.
private const val SameThing = 0.5f
private const val MostlyInside = 0.75f

// Each square of a page begins this far after the last, as a part of its side, so nothing small is cut by every square it is in.
private const val SquareStep = 0.7f

// The numbers the finder gives for each box, and the kinds it knows: a bubble, the words in one, and words on the art.
private const val BoxNumbers = 8
private const val KindBubble = 0
private const val KindLoose = 2

// How alike in width two parts of the same words are, and the largest step between them as a part of it.
private const val LikeWide = 0.6f
private const val SmallStep = 0.3f

// The same for two lines outside of bubbles, by their height.
private const val LikeHigh = 0.75f
private const val LineStep = 0.5f

// A box that ends this close to the edge of its square was likely cut by it, as a part of the side.
private const val CutNear = 0.03f

// What is on a page: its speech bubbles, and the words in them and outside of them.
class PageFinds(val bubbles: List<Rect>, val words: List<Rect>)

// Finds the speech bubbles and the words of a page.
class BubbleFinder(private val runner: ModelRunner) {
    private class Box(val kind: Int, val score: Float, val rect: Rect, val cut: Boolean)

    // The check is asked between two pieces of work, so it can be stopped.
    fun find(page: PagePixels, check: () -> Unit): PageFinds {
        val boxes = squares(page, check)
        val bubbles = boxes.filter { it.kind == KindBubble }.map { it.rect }
        return PageFinds(bubbles, wholeWords(boxes.filter { it.kind != KindBubble }, bubbles).map { it.rect })
    }

    // Looks at the page in squares as wide as its short side, as the finder misses small words on a whole page made small.
    private fun squares(page: PagePixels, check: () -> Unit): List<Box> {
        val side = min(page.width, page.height)
        val found = mutableListOf<Box>()
        for (top in starts(page.height, side)) {
            for (left in starts(page.width, side)) {
                check()
                val square = Rect(left.toFloat(), top.toFloat(), (left + side).toFloat(), (top + side).toFloat())
                found +=
                    look(
                        page.read(left, top, side, side),
                        side,
                        square,
                        Size(page.width.toFloat(), page.height.toFloat()),
                    )
            }
        }
        return found.groupBy { it.kind == KindBubble }.values.flatMap(::withoutDoubles)
    }

    private fun starts(length: Int, side: Int): List<Int> {
        if (length <= side) return listOf(0)
        val steps = ceil((length - side) / (side * SquareStep)).toInt()
        return (0..steps).map { ((length - side).toFloat() * it / steps).roundToInt() }
    }

    private fun look(pixels: IntArray, side: Int, square: Rect, page: Size): List<Box> {
        // The finder was taught with blue first and plain numbers up to 255.
        val picture =
            modelPicture(pixels, side, side, FindSide, FindSide, cubic = false, blueFirst = true) { _, value -> value }
        val answer = runner.answer(PageModels.Finder, picture)
        val scale = side.toFloat() / FindSide
        return buildList {
            for (at in answer.indices step BoxNumbers) {
                val scores = (0..2).map { answer[at + 5 + it] }
                val kind = scores.indices.maxBy { scores[it] }
                val score = answer[at + 4] * scores[kind]
                if (score < (if (kind == KindLoose) LooseFrom else BubbleFrom)) continue
                val halfWidth = answer[at + 2] / 2
                val halfHeight = answer[at + 3] / 2
                val rect = Rect(
                    (answer[at] - halfWidth) * scale + square.left,
                    (answer[at + 1] - halfHeight) * scale + square.top,
                    (answer[at] + halfWidth) * scale + square.left,
                    (answer[at + 1] + halfHeight) * scale + square.top,
                )
                // A box cut by the edge of its square is whole in the next one, so it only counts when that one missed it.
                val near = side * CutNear
                val cut = (rect.top <= square.top + near && square.top > 0) ||
                    (rect.left <= square.left + near && square.left > 0) ||
                    (rect.bottom >= square.bottom - near && square.bottom < page.height) ||
                    (rect.right >= square.right - near && square.right < page.width)
                val inside = rect.intersect(Rect(0f, 0f, page.width, page.height))
                if (inside.width >= 4 && inside.height >= 4) add(Box(kind, score, inside, cut))
            }
        }
    }

    // Each thing once. The squares lie over each other, so most things are found twice, and one that is cut by the edge of a square is put together from its parts.
    private fun withoutDoubles(boxes: List<Box>): List<Box> {
        val kept = mutableListOf<Box>()
        for (box in boxes.sortedWith(compareBy({ it.cut }, { -it.score }))) {
            val same = kept.indexOfFirst {
                val shared = it.rect.intersect(box.rect).let { both -> if (both.isEmpty) 0f else both.area }
                shared / (it.rect.area + box.rect.area - shared) > SameThing ||
                    it.rect.shares(box.rect) > MostlyInside ||
                    (it.cut && box.cut && shared > 0 && it.rect.goesOnIn(box.rect))
            }
            if (same < 0) {
                kept += box
            } else if (kept[same].cut) {
                val before = kept[same]
                kept[same] = Box(before.kind, max(before.score, box.score), before.rect.joined(box.rect), true)
            }
        }
        return kept
    }

    // Words the finder took apart are put together again when one part stands right above the other, with nothing but a small step between them. Outside of bubbles wide lines must be alike in height, as they are often a name and what stands under it.
    private fun wholeWords(words: List<Box>, bubbles: List<Rect>): List<Box> {
        fun bubbleOf(box: Box) = bubbles.filter { it.contains(box.rect.center) }.minByOrNull { it.area }
        val whole = words.toMutableList()
        while (true) {
            val (above, below) = whole.firstNotNullOfOrNull { first ->
                val bubble = bubbleOf(first)
                whole
                    .firstOrNull {
                        bubbleOf(it) == bubble && when {
                            bubble == null && first.rect.height < first.rect.width -> first.rect.isLineOver(it.rect)
                            else -> first.rect.goesOnBelow(it.rect)
                        }
                    }?.let { first to it }
            } ?: return whole
            whole -= setOf(above, below)
            whole +=
                Box(above.kind, max(above.score, below.score), above.rect.joined(below.rect), above.cut || below.cut)
        }
    }

    private fun Rect.isLineOver(other: Rect): Boolean {
        val low = min(height, other.height)
        return other.top > top && other.bottom > bottom && low > max(height, other.height) * LikeHigh &&
            other.top - bottom < low * LineStep && goesOnIn(other)
    }

    private fun Rect.goesOnBelow(other: Rect): Boolean {
        val narrow = min(width, other.width)
        return other.top > top && other.bottom > bottom && narrow > max(width, other.width) * LikeWide &&
            other.top - bottom < narrow * SmallStep && goesOnIn(other)
    }

    // Whether two boxes lie over each other in one column, as the two parts of something cut across do.
    private fun Rect.goesOnIn(other: Rect) =
        min(right, other.right) - max(left, other.left) > min(width, other.width) * MostlyInside
}
