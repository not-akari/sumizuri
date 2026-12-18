package com.sumizuri.app.feature.reader.translate.page.read

import com.sumizuri.app.data.translate.models.ModelRunner
import com.sumizuri.app.data.translate.words.chantIn
import com.sumizuri.app.data.translate.words.isOfTheEast
import com.sumizuri.app.feature.reader.translate.page.erase.LiftedWords
import com.sumizuri.app.feature.reader.translate.page.points.PagePixels

// A reader that lost its place says the same few letters over and over.
private val Loop = Regex("(.{3,10}?)\\1{3}")

// How sure the reader must be of its letters on the whole. Art taken for words is read as something too, but with little belief.
private const val SureFrom = 0.84f

// The same for one sound said over and over.
private const val ChantFrom = 0.6f

// How much taller than wide words must be to be likely columns.
private const val TallBlock = 1.15f

// Tells what words say, with the reader that suits the way they are written.
class WordReader(runner: ModelRunner, known: ModelLetters) {
    private val liner = LineReader(runner, known)
    private val columns = ColumnReader(runner, known)

    // What the words say, or null when no reader is sure of it. Lines written across are read best one by one, and columns all at once.
    fun read(page: PagePixels, lifted: LiftedWords, paper: Int, inBubble: Boolean): String? {
        fun across() = liner.read(page, lifted.lines, paper)?.let { (if (inBubble) chantIn(it) else null) ?: it }
        // Small letters that tell how a word is said fill the room between columns, so tall blocks of Japanese are not trusted to be lines.
        val lines = if (lifted.inColumns) null else across()
        val tall = lifted.lines.size > 1 && lifted.box.height > lifted.box.width * TallBlock
        if (lines != null && !(tall && lines.any { it.isOfTheEast() && it.isLetter() })) return lines
        val (words, sure) = columns.read(page, lifted.box)
        // The reader is less sure of a long chant, as it looks the same everywhere.
        if (inBubble && sure > ChantFrom) chantIn(words)?.let { return it }
        // It also writes Latin letters, but the reader of lines knows those far better.
        if (sure >= SureFrom && words.any { it.isOfTheEast() && it.isLetter() } &&
            !Loop.containsMatchIn(words)
        ) {
            return words
        }
        return if (lifted.inColumns) across() else lines
    }
}
