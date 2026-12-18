package com.sumizuri.app.feature.reader.translate.page.erase

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.feature.reader.translate.page.points.PagePixels
import com.sumizuri.app.feature.reader.translate.page.points.brightness
import com.sumizuri.app.feature.reader.translate.page.points.color
import com.sumizuri.app.feature.reader.translate.page.points.distance
import com.sumizuri.app.feature.reader.translate.page.points.joined
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// How near to the darkest or the lightest a color is for it to be a letter on a busy part of the art, and the least part of the box such letters fill.
internal const val EndOfScale = 70
private const val LettersFill = 0.08f
private const val MostLettersFill = 0.4f

// How far around the words the page is looked at, as a part of its width, or of their own size when they are large.
private const val LookAround = 0.3f
private const val LookAroundLarge = 0.6f

// A small picture laid over the page that has the art where the old letters were, and nothing anywhere else.
class ErasedPatch(val left: Int, val top: Int, val width: Int, val height: Int, val points: IntArray)

// Words told from what is behind them: where all their letters are, how large those are and their color, the patch that takes them away, their lines, whether they are written in columns, and the rooms new words fit in with the largest first.
class LiftedWords(
    val box: Rect,
    val letter: Float,
    val ink: Int,
    val patch: ErasedPatch,
    val lines: List<Rect>,
    val inColumns: Boolean,
    val rooms: List<Rect>,
)

// The same for letters with no edge around them: black or white ones that take up about as much room as letters do, and the middle of everything else as the color behind them. Null when those two are too alike to be told apart.
fun PagePixels.plainLettersOnArt(box: Rect): Pair<Int, Int>? {
    val inside = box.intersect(Rect(0f, 0f, width.toFloat(), height.toFloat()))
    val points = read(inside.left.toInt(), inside.top.toInt(), inside.width.toInt(), inside.height.toInt())
    for (letters in listOf(color(255, 255, 255), color(0, 0, 0))) {
        val (own, other) = points.partition { it.distance(letters) < EndOfScale }
        if (own.size < points.size * LettersFill || own.size > points.size * MostLettersFill) continue
        val behind = color(
            other.sumOf { it shr 16 and 0xFF } / other.size,
            other.sumOf { it shr 8 and 0xFF } / other.size,
            other.sumOf { it and 0xFF } / other.size,
        )
        if (abs(behind.brightness() - letters.brightness()) >= ReadableFrom) return letters to behind
    }
    return null
}

// Black or white, whichever the letters on a busy part of the art are, and the other one, which is the edge around them. Null when neither stands out.
fun PagePixels.lettersOnArt(box: Rect): Pair<Int, Int>? {
    val inside = box.intersect(Rect(0f, 0f, width.toFloat(), height.toFloat()))
    val points = read(inside.left.toInt(), inside.top.toInt(), inside.width.toInt(), inside.height.toInt())
    val black = color(0, 0, 0)
    val white = color(255, 255, 255)
    val dark = points.count { it.distance(black) < EndOfScale }
    val light = points.count { it.distance(white) < EndOfScale }
    // Letters take less room than their edge and what is between them, and both have to be there.
    if (min(dark, light) < points.size * LettersFill) return null
    return if (dark <= light) black to white else white to black
}

// Looks at the points around some words. The finder only says about where they are, so their letters are gathered from there on, and the line of the bubble is followed on the page itself.
fun PagePixels.lift(
    found: Rect,
    bubble: Rect?,
    others: List<Rect>,
    paper: Int,
    onArt: Int?,
    grows: Boolean,
): LiftedWords {
    val page = Rect(0f, 0f, width.toFloat(), height.toFloat())
    val whole = bubble?.joined(found) ?: found
    // The finder may only have seen a part of a large bubble.
    val region = whole
        .inflate(
            max(width * LookAround, max(whole.width, whole.height) * LookAroundLarge),
        ).intersect(page)
    val left = region.left.toInt()
    val top = region.top.toInt()
    val across = region.width.toInt().coerceIn(1, width - left)
    val down = (region.bottom.toInt() - top).coerceIn(1, height - top)
    val move = Offset(left.toFloat(), top.toFloat())
    return Lifter(
        read(left, top, across, down),
        across,
        down,
        width,
        paper,
        onArt,
        top == 0,
        top + down == height,
        grows,
    ).lift(
        found.translate(-move),
        bubble?.translate(-move),
        others.map { it.translate(-move) },
        move,
    )
}
