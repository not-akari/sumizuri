package com.sumizuri.app.data.translate.words

// Pieces of text in another language, one for one, and the language they were in. That one is null when all of them were known already.
class Translated(val texts: List<String>, val from: String?)

// Puts words into another language, wherever they come from: a novel, a page or anything else with text.
interface WordTranslator : AutoCloseable {
    // The pieces of text in the language with the code given, such as es, one for one.
    suspend fun together(texts: List<String>, language: String): Translated
}

// The texts in groups that each stay under a number of letters. A text longer than that goes alone.
fun List<String>.inBatches(most: Int): List<List<String>> {
    val batches = mutableListOf<MutableList<String>>()
    var letters = 0
    for (text in this) {
        if (batches.isEmpty() || letters + text.length > most) {
            batches += mutableListOf<String>()
            letters = 0
        }
        batches.last() += text
        letters += text.length + Gap.length
    }
    return batches
}

// The pieces of a batch are sent apart by a blank line.
internal const val Gap = "\n\n"
