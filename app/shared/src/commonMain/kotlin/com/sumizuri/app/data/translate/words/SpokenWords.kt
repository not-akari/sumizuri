package com.sumizuri.app.data.translate.words

// How many pages in a row must be in the language of the app already for the rest of the chapter to count as such, and every how many pages one is asked for anyway, in case the first ones were only a cover and its credits.
private const val PagesToTell = 3
private const val AskAgainEvery = 6

// The part of the letters that are capitals from which a text counts as written in them, and the fewest letters that tell.
private const val MostlyCapitals = 0.8f
private const val FewestLetters = 4

// What opens and ends speech in Japanese and Chinese, which the bubble shows already.
private const val SpeechMarks = "「」『』"

// The start of each sentence, with the signs before its first letter.
private val SentenceStart = Regex("(^|[.!?…]\\s+)([^\\p{L}]*)(\\p{L})")

// Finds out from the answers of the translate service whether a chapter is in the language of the app already, so its pages are not sent for nothing.
class SpokenLanguage(val wanted: String) {
    private var same = 0
    private var skipped = 0

    fun heard(from: String?) {
        if (from == null) return
        same = if (from.substringBefore('-') == wanted.substringBefore('-')) same + 1 else 0
    }

    fun skips(): Boolean {
        if (same < PagesToTell) return false
        skipped++
        return skipped % AskAgainEvery != 0
    }
}

// Comics are lettered in capitals, which the translate service understands worse than plain writing.
private fun String.readyToSend(): String {
    val plain = trim { it in SpeechMarks || it.isWhitespace() }
    val letters = plain.filter { it.isLetter() }
    val cased = letters.count { it.isUpperCase() || it.isLowerCase() }
    if (cased < FewestLetters || letters.count { it.isUpperCase() } < cased * MostlyCapitals) return plain
    return plain.lowercase().replace(SentenceStart) { start ->
        val (end, signs, first) = start.destructured
        end + signs + first.uppercase()
    }
}

internal fun String.saysTheSameAs(other: String): Boolean {
    fun String.plain() = filter { it.isLetterOrDigit() }.lowercase()
    return plain() == other.plain()
}

// What people in pictures say, in the language that is wanted. Lone sounds are written from a list of them, as translators take many for words. Another language than English gets them from their English form.
internal suspend fun WordTranslator.speech(texts: List<String>, spoken: SpokenLanguage): List<String> {
    val sounds = texts.map(::soundsIn)
    val ready = spoken.wanted == "en"
    val asked = texts.indices.filter { !ready || sounds[it] == null }
    val sent = asked.map { sounds[it] ?: texts[it].readyToSend() }
    val answer = together(sent, spoken.wanted)
    spoken.heard(answer.from)
    val given = asked.zip(answer.texts).toMap()
    return texts.indices.map { (given[it] ?: sounds[it].orEmpty()).tidied() }
}

// Signs the service sets apart from the words and from each other.
private val LooseSigns = Regex("\\s+(?=[!?.,…~])")

// Dots with the next word right behind them, where a line could not end otherwise.
private val TightDots = Regex("([^\\s.…])(\\.{3}|…+)(?=[^\\s.…!?,~])")

// Curly marks become plain ones, as a line may be broken after a curly one in the middle of a word.
private fun String.tidied() = replace(LooseSigns, "")
    .replace(TightDots, "$1$2 ")
    .replace('’', '\'')
    .replace('‘', '\'')
    .replace('“', '"')
    .replace('”', '"')
    .trim()
