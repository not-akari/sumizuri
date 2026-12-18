package com.sumizuri.app.feature.reader.translate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sumizuri.app.data.translate.words.WordTranslator

// Where the translation of a chapter is: off, being made, shown, or stopped because the service did not answer.
enum class TranslateStatus { Off, Working, On, Failed }

// What the translate button of the reader needs from the translator behind it, for words and for pictures alike.
interface ReaderTranslator {
    val status: TranslateStatus

    // Whether translated words are asked for, which they are while they are being made and once they are shown.
    val active: Boolean get() = status == TranslateStatus.Working || status == TranslateStatus.On

    // Turns the translation on, or off when it is on. Off shows the chapter as the source gave it.
    fun toggle()
}

// Whether the translation was left on, so the next chapter opens translated too.
class LeftOn(var on: Boolean = false)

// The part every translator of chapters shares: its button, and the service it asks, which is closed with it.
abstract class ChapterTranslator(private val left: LeftOn, protected val words: WordTranslator) :
    ReaderTranslator,
    AutoCloseable {
    final override var status by mutableStateOf(if (left.on) TranslateStatus.Working else TranslateStatus.Off)
        protected set

    final override fun toggle() {
        status = if (active) TranslateStatus.Off else TranslateStatus.Working
        left.on = active
    }

    override fun close() = words.close()
}
