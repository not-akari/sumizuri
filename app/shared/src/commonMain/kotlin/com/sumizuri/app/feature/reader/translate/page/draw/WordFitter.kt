package com.sumizuri.app.feature.reader.translate.page.draw

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import kotlin.math.max

// How many sizes are tried on the way from the largest letters to the smallest.
private const val SizesTried = 14

// How much taller than their room words may be rather than have small letters.
private const val IntoMargin = 1.25f

// How often a narrower room is tried to make the lines even.
private const val EvenTries = 5

// The sizes letters may have: the one to begin with, the smallest of usual writing, the smallest for these words, and the one for when nothing else is left.
class LetterSizes(val largest: Float, val usual: Float, val smallest: Float, val tiny: Float)

// Words laid out, and the room they go to the middle of.
class FittedWords(val text: TextLayoutResult, val room: Rect) {
    val size get() = text.layoutInput.style.fontSize.value
}

// Finds the largest letters some words fit one of several rooms with. It knows nothing of where the rooms are, so it serves anything that is written over a picture.
class WordFitter(private val measurer: TextMeasurer, private val style: TextStyle) {
    // One way through the sizes: from which to which, how much taller than the room the words may be, and whether long words may be cut in two.
    private class Pass(val from: Float, val to: Float, val taller: Float = 1f, val cuts: Boolean = false)

    fun fit(words: String, rooms: List<Rect>, sizes: LetterSizes, density: Density): FittedWords {
        val whole = fitAsTheyAre(words, rooms, sizes, density)
        // In a thin bubble the dots and signs after a word go below it when that lets the letters be clearly larger.
        val apart = words.withSignsBelow()
        if (apart == words) return whole
        val parted = fitAsTheyAre(apart, rooms, sizes, density)
        return if (parted.size > whole.size * ClearlyLarger || whole.room !in rooms) parted else whole
    }

    // The smallest letters are taken as they are, even when they need more room than there is.
    private fun fitAsTheyAre(words: String, rooms: List<Rect>, sizes: LetterSizes, density: Density): FittedWords {
        val passes = listOf(
            Pass(sizes.largest, sizes.usual),
            // Before the letters get smaller than usual, they may use a part of the margin.
            Pass(sizes.usual, sizes.smallest, IntoMargin),
            // A long word in a thin bubble is cut in two, and only then may it have smaller letters still.
            Pass(sizes.largest, sizes.smallest, cuts = true),
            Pass(sizes.smallest, sizes.tiny, IntoMargin),
        )
        for (pass in passes) {
            for (step in 0 until SizesTried) {
                val size = pass.from + (pass.to - pass.from) * step / (SizesTried - 1)
                fitAt(size, pass, words, rooms, density)?.let { return it }
            }
        }
        // Even where nothing fits, a word is rather let out of its room than broken.
        val widest = rooms.maxBy { it.width }
        val longest = words.split(' ', '\n').maxOf { widthOf(it, sizes.smallest, density) }
        val half = max(widest.width, longest + 1f) / 2
        val open = Rect(widest.center.x - half, widest.top, widest.center.x + half, widest.bottom)
        return FittedWords(measure(words, sizes.smallest, open.width, density), open)
    }

    private fun fitAt(size: Float, pass: Pass, words: String, rooms: List<Rect>, density: Density): FittedWords? =
        rooms.firstNotNullOfOrNull { room ->
            val ready = if (!pass.cuts) {
                words
            } else {
                words.split(' ').joinToString(" ") { word ->
                    if (widthOf(word, size, density) > room.width) word.cutInTwo() else word
                }
            }
            val text = measure(ready, size, room.width, density)
            val fits = text.size.height <= room.height * pass.taller && !text.breaksWords()
            if (fits) FittedWords(evened(text, ready, size, room.width, density), room) else null
        }

    // The same words with as many lines, but all about as long, so none holds only a short last word.
    private fun evened(
        text: TextLayoutResult,
        words: String,
        size: Float,
        width: Float,
        density: Density,
    ): TextLayoutResult {
        if (text.lineCount == 1) return text
        var best = text
        var low = width / 2
        var high = width
        repeat(EvenTries) {
            val middle = (low + high) / 2
            val tried = measure(words, size, middle, density)
            if (tried.lineCount == text.lineCount && !tried.breaksWords()) {
                best = tried
                high = middle
            } else {
                low = middle
            }
        }
        return best
    }

    // How wide a word is with nothing around it.
    private fun widthOf(word: String, size: Float, density: Density): Int =
        measure(word, size, null, density).size.width

    private fun measure(words: String, size: Float, width: Float?, density: Density) = measurer.measure(
        words,
        style.copy(fontSize = with(density) { size.toSp() }),
        constraints = if (width == null) Constraints() else Constraints(maxWidth = width.toInt().coerceAtLeast(1)),
        density = density,
    )
}
