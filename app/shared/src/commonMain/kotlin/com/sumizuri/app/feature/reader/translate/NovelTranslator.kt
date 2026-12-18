package com.sumizuri.app.feature.reader.translate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.translate.words.TranslateService
import com.sumizuri.app.data.translate.words.WordTranslator
import com.sumizuri.app.data.translate.words.inBatches
import com.sumizuri.app.feature.reader.ReaderPage
import com.sumizuri.app.feature.reader.ReaderState
import kotlinx.coroutines.CancellationException

// How many paragraphs are kept translated while the app runs, all dropped at once when full, so a long reading does not fill the memory.
private const val KeepAtMost = 5_000

// How many letters go in one batch, below what the service takes in one call.
private const val BatchLetters = 4_000

// What outlives one chapter while the app runs: whether the translation was left on, and the paragraphs translated so far by their text, so each one is asked for once.
private object Kept {
    val left = LeftOn()
    var language = ""
    val done = HashMap<String, String>()
}

// Puts the words of a novel into the language of the app. Paragraphs go to the service together in batches.
class NovelTranslator(words: WordTranslator = TranslateService(Kind.Novel)) : ChapterTranslator(Kept.left, words) {
    // The translation of each paragraph that has one, by the text of the paragraph.
    var translations by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    // Translates the paragraphs of the pages that have no translation yet, to the language with the code given, such as es.
    suspend fun translate(pages: List<ReaderPage>, language: String) {
        // Translations to another language are no use once the app speaks a new one.
        if (Kept.language != language || Kept.done.size > KeepAtMost) {
            Kept.done.clear()
            Kept.language = language
        }
        val missing = pages.mapNotNull { it.text }.filter { it.isNotBlank() && it !in Kept.done }.distinct()
        translations = Kept.done.toMap()
        // A batch that fails leaves its paragraphs as the source gave them while the others go on, and the next pass asks for them again.
        var failed = 0
        for (batch in missing.inBatches(BatchLetters)) {
            try {
                val parts = words.together(batch, language).texts
                batch.zip(parts).forEach { (text, translated) -> Kept.done[text] = translated }
                translations = Kept.done.toMap()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed++
            }
        }
        // Failed only when nothing at all came back.
        status = if (failed > 0 && translations.isEmpty()) TranslateStatus.Failed else TranslateStatus.On
    }
}

// The state with the words of each paragraph that has a translation put in their place.
fun ReaderState.translatedWith(translations: Map<String, String>): ReaderState {
    if (translations.isEmpty()) return this
    return copy(pages = pages.map { page -> page.text?.let(translations::get)?.let { page.copy(text = it) } ?: page })
}
