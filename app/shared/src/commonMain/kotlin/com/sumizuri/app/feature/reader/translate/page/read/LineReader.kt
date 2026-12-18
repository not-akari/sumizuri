package com.sumizuri.app.feature.reader.translate.page.read

import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.data.translate.models.ModelRunner
import com.sumizuri.app.data.translate.page.LineLanguage
import com.sumizuri.app.data.translate.page.LineLanguages
import com.sumizuri.app.data.translate.page.Turn
import com.sumizuri.app.data.translate.words.isEastern
import com.sumizuri.app.data.translate.words.isOfTheEast
import com.sumizuri.app.data.translate.words.withPlainDots
import com.sumizuri.app.feature.reader.translate.page.points.PagePixels
import com.sumizuri.app.feature.reader.translate.page.points.modelPicture
import kotlin.math.max
import kotlin.math.roundToInt

// How high the picture of a line is for the models that read lines, and the widest it may get, which is more than any bubble holds.
private const val LineHeight = 48
private const val WidestLine = 1600

// How much room is left above and below a line and at its two ends, as parts of its height, and how much wider than tall it is made. Each was measured on real pages, where together they halved the letters read wrong.
private const val RoomAbove = 0.35f
private const val RoomBeside = 0.6f
private const val Widened = 1.63f

// How many texts with marked letters a reader looks at in vain before a chapter counts as another language.
private const val MostInVain = 8

// The last letter without any mark.
private const val LastPlain = 0x7F

// A word cut in two at the end of a line. After only one or two letters it is somebody who stutters.
private val CutWord = Regex("\\p{L}{3,}-$")

// Reads words written across, line by line. Which readers there are and what each is for stands in the list of languages, and nothing here knows any of them by name.
class LineReader(
    private val runner: ModelRunner,
    private val letters: ModelLetters,
    private val languages: List<LineLanguage> = LineLanguages,
) {
    private class Read(val words: String, val sure: Float)

    private val main = languages.first { it.turn == Turn.Main }

    // What the last lines were written in, when it was not the main reader that knew. The rest of a chapter mostly goes on in it, and its short words may have no letter that tells.
    private var usual: LineLanguage? = null

    // How many texts each reader looked at that were not in its language.
    private val inVain = mutableMapOf<LineLanguage, Int>()

    private fun at(turn: Turn) = languages.filter { it.turn == turn }

    // The words, or null when no reader is sure of them.
    fun read(page: PagePixels, lines: List<Rect>, paper: Int): String? {
        val widest = lines.maxByOrNull { it.width } ?: return null
        fun all(language: LineLanguage) = whole(lines.map { readLine(language, page, it, paper) })

        // The widest line tells whether it is one of these, so words of other languages cost little.
        for (language in at(Turn.ByItsLook)) {
            val test = readLine(language, page, widest, paper)
            if (!language.looksLike(test.words)) continue
            val read = lines.map { if (it === widest) test else readLine(language, page, it, paper) }
            // A lone sign on a line of its own is a part of the art.
            val whole = whole(read.filter { it.words.trim().length > 1 || it.words.any(language.owns) })
            if (language.knows(whole)) return whole.words
        }
        // Short words of some languages look like Latin ones, so after others of them their own reader goes first.
        val early = usual?.takeIf { it.turn == Turn.Last }
        early?.let(::all)?.takeIf { early.knows(it) }?.let { return it.words }
        val plain = all(main)
        for (language in at(Turn.ForMarks)) {
            if (language.mayKnow(plain.words)) language.marked(all(language))?.let { return it }
        }
        if (main.knows(plain)) return plain.words
        for (language in at(Turn.Last)) {
            if (language === early) continue
            val read = all(language)
            if (!language.knows(read)) continue
            usual = language
            return read.words
        }
        return null
    }

    private fun LineLanguage.looksLike(words: String): Boolean {
        val known = words.filter { it.isLetter() }
        return known.isNotEmpty() && known.count(owns) >= known.length * ownPart
    }

    private fun LineLanguage.isSureOf(read: Read): Boolean {
        val known = read.words.filter { it.isLetter() }
        return read.sure >= sureFrom(known.count(owns), known.length)
    }

    private fun LineLanguage.knows(read: Read) = looksLike(read.words) && isSureOf(read)

    // The main reader leaves out the letters it does not know, but hardly ever all that are not plain. Many languages have such letters, so a reader that was wrong too often is not asked again.
    private fun LineLanguage.mayKnow(words: String): Boolean {
        val known = words.filter { it.isLetter() }
        if (known.isEmpty() || known.any { it.isEastern() }) return false
        return usual === this || ((inVain[this] ?: 0) < MostInVain && known.any { it.code > LastPlain })
    }

    // Once a chapter is in the language, texts without any of its marks are in it too.
    private fun LineLanguage.marked(read: Read): String? {
        if (!isSureOf(read)) return null
        if (looksLike(read.words)) usual = this
        if (usual === this) return read.words
        inVain[this] = (inVain[this] ?: 0) + 1
        return null
    }

    // All lines as one text. The reader counts as sure of it as it is of its letters, so a long line says more than a short one.
    private fun whole(lines: List<Read>): Read {
        val some = lines.filter { it.words.isNotBlank() }
        if (some.isEmpty()) return Read("", 0f)
        val sure = some.sumOf { (it.sure * it.words.length).toDouble() } / some.sumOf { it.words.length }
        val words = some.map { it.words.trim() }.reduce { before, next ->
            when {
                CutWord.containsMatchIn(before) && next.first().isLetter() -> before.dropLast(1) + next
                before.last().isOfTheEast() && next.first().isOfTheEast() -> before + next
                else -> "$before $next"
            }
        }
        return Read(words.withPlainDots(), sure.toFloat())
    }

    private fun readLine(language: LineLanguage, page: PagePixels, line: Rect, paper: Int): Read {
        val above = (line.height * RoomAbove).toInt()
        val beside = (line.height * RoomBeside).toInt()
        val width = line.width.toInt() + 2 * beside
        val height = line.height.toInt() + 2 * above
        // The room around the line is plain paper, as the page has parts of the next lines there.
        val own = page.read(line.left.toInt(), line.top.toInt(), line.width.toInt(), line.height.toInt())
        val points = IntArray(width * height) { paper }
        for (y in 0 until line.height.toInt()) {
            val from = y * line.width.toInt()
            own.copyInto(points, (y + above) * width + beside, from, from + line.width.toInt())
        }
        val across = (width * Widened * LineHeight / height).roundToInt().coerceIn(LineHeight, WidestLine)
        // The readers of lines were taught with blue first and numbers from minus one to one.
        val picture = modelPicture(
            points,
            width,
            height,
            across,
            LineHeight,
            cubic = true,
            blueFirst = true,
        ) { _, value -> value / 127.5f - 1f }
        return lettersOf(runner.answer(language.reader, picture), letters.inLines(language.letters))
    }

    // The letters a model saw along a line. Nothing is the first of its choices, then come the letters of its list, and a space is the last.
    private fun lettersOf(scores: FloatArray, letters: List<String>): Read {
        val choices = letters.size + 2
        val text = StringBuilder()
        var sure = 0f
        var written = 0
        var last = 0
        for (step in 0 until scores.size / choices) {
            val from = step * choices
            var best = 0
            for (choice in 1 until choices) if (scores[from + choice] > scores[from + best]) best = choice
            if (best != 0 && best != last) {
                val letter = if (best == choices - 1) " " else letters[best - 1]
                text.append(letter)
                // Dots and signs are read with less belief and say nothing about the language.
                if (letter.first().isLetter()) {
                    sure += scores[from + best]
                    written++
                }
            }
            last = best
        }
        return Read(text.toString(), sure / max(written, 1))
    }
}
