package com.sumizuri.app.feature.reader.translate.page.draw

import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.abs

// The last letter of the languages written with spaces between words, and what a cut word ends its line with.
private const val LastSpacedLetter = 0x590
private const val Hyphen = '-'

// Whether a line ends inside a word. Only the letters written with spaces between words are looked at, as others may end a line anywhere.
internal fun TextLayoutResult.breaksWords(): Boolean {
    val words = layoutInput.text
    return (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        val before = words.getOrNull(end - 1) ?: return@any false
        val after = words.getOrNull(end) ?: return@any false
        !before.isWhitespace() && !after.isWhitespace() && before != Hyphen && before.code < LastSpacedLetter
    }
}

// Dots and signs right behind a word, and how much larger the letters must get for them to go on a line of their own.
private val SignsAfterWord = Regex("(\\p{L}{3,})([.!?…]{3,})")
internal const val ClearlyLarger = 1.2f

internal fun String.withSignsBelow() = replace(SignsAfterWord, "$1\n$2")

// The shortest word that may be cut in two, the fewest letters on each side, and the letters that stay together.
private val LongWord = Regex("[A-Z]{7,}")
private const val LeastSide = 3
private const val Vowels = "AEIOUY"
private val Together = setOf("TH", "SH", "CH", "PH", "WH", "GH", "CK", "QU")

// The same word with a hyphen and a new line about in its middle, where one syllable ends and the next begins.
internal fun String.cutInTwo() = replace(LongWord) { found ->
    val word = found.value
    val places = (LeastSide..word.length - LeastSide).filter { at ->
        val before = word[at - 1]
        val after = word[at]
        after !in Vowels && word.substring(at - 1, at + 1) !in Together && when {
            before in Vowels -> word[at + 1] in Vowels
            else -> word.take(at).any { it in Vowels } && word.drop(at).any { it in Vowels }
        }
    }
    val at = places.minByOrNull { abs(it * 2 - word.length) } ?: return@replace word
    word.take(at) + "-\n" + word.drop(at)
}
