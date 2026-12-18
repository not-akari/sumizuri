package com.sumizuri.app.feature.reader.translate.page.read

import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.data.translate.models.ModelRunner
import com.sumizuri.app.data.translate.page.PageModels
import com.sumizuri.app.data.translate.words.isEastern
import com.sumizuri.app.data.translate.words.withPlainDots
import com.sumizuri.app.feature.reader.translate.page.points.PagePixels
import com.sumizuri.app.feature.reader.translate.page.points.color
import com.sumizuri.app.feature.reader.translate.page.points.modelPicture
import kotlin.math.exp
import kotlin.math.max

// The side of the square the reader looks at.
private const val ReadSide = 224

// How much room is left around the words for the reading, as a part of their box.
private const val ReadMargin = 0.06f

// The letters the reader starts and ends with, how many numbers come before the first letter of its list, and the most it may write.
private const val StartLetter = 1
private const val EndLetter = 2
private const val FirstLetter = 4
private const val MostLetters = 256

// A letter already written counts for less, and one written this many times in a row ends the reading, so it never runs on. Signs such as dots may repeat more.
private const val RepeatCost = 1.2f
private const val SameLetters = 12
private const val SameSigns = 16
private const val LongSounds = "ーｰ〜~"

// A reader that lost its place says the same few letters over and over.
private val LoopLengths = 3..10
private const val LoopTimes = 4

private val LineEnd = Regex("(\\S)\\s*\\n\\s*")

// The usual brightness of red, green and blue the reader was taught with.
private val Middle = floatArrayOf(0.485f, 0.456f, 0.406f)
private val Spread = floatArrayOf(0.229f, 0.224f, 0.225f)

// Reads a whole block of words at once, letter by letter, the way Japanese is written in columns.
class ColumnReader(private val runner: ModelRunner, known: ModelLetters) {
    private val letters by lazy { known.inJson(PageModels.Columns.letters) }

    // Reads the words in a box, and says how sure the reader was of its letters from 0 to 1.
    fun read(page: PagePixels, box: Rect): Pair<String, Float> {
        val margin = max(box.width, box.height) * ReadMargin
        val left = (box.left - margin).toInt().coerceAtLeast(0)
        val top = (box.top - margin).toInt().coerceAtLeast(0)
        val width = (box.right + margin).toInt().coerceAtMost(page.width) - left
        val height = (box.bottom + margin).toInt().coerceAtMost(page.height) - top
        val points = page.read(left, top, width, height)
        val picture =
            modelPicture(points, width, height, ReadSide, ReadSide, cubic = true, blueFirst = false) { color, value ->
                (value / 255f - Middle[color]) / Spread[color]
            }
        val written = mutableListOf<Int>()
        val seen = mutableSetOf(StartLetter)
        var sure = 0f
        runner.write(PageModels.Columns, picture, StartLetter) { scores ->
            for (letter in seen) {
                scores[letter] =
                    if (scores[letter] < 0) scores[letter] * RepeatCost else scores[letter] / RepeatCost
            }
            val best = scores.indices.maxBy { scores[it] }
            written += best
            sure += share(scores, best)
            seen += best
            best.takeIf { it != EndLetter && written.size < MostLetters && !runsOn(written) }
        }
        val text = written.mapNotNull { letters.getOrNull(it - FirstLetter) }.joinToString("")
        return text.trim().replace(LineEnd, ::joint).withPlainDots() to sure / written.size
    }

    // Lines of one bubble are one sentence, joined with a space only between words that are written with them.
    private fun joint(end: MatchResult): String {
        val before = end.groupValues[1]
        return if (before[0].isEastern()) before else "$before "
    }

    // How much of all the belief the reader has goes to one letter.
    private fun share(scores: FloatArray, letter: Int): Float {
        val top = scores[letter]
        var all = 0.0
        for (score in scores) all += exp((score - top).toDouble())
        return (1 / all).toFloat()
    }

    private fun runsOn(written: List<Int>): Boolean {
        val last = written.last()
        val letter = letters.getOrNull(last - FirstLetter)?.firstOrNull()
        val most = if (letter != null && letter.isLetterOrDigit() && letter !in LongSounds) SameLetters else SameSigns
        return (written.size >= most && written.takeLast(most).all { it == last }) ||
            LoopLengths.any(written::endsInLoopOf)
    }
}

private fun List<Int>.endsInLoopOf(length: Int): Boolean {
    val from = size - length * LoopTimes
    return from >= 0 && (from until size - length).all { this[it] == this[it + length] }
}
