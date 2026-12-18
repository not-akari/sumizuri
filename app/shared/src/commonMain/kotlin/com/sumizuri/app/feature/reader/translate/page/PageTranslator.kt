package com.sumizuri.app.feature.reader.translate.page

import androidx.compose.runtime.snapshotFlow
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.translate.words.SpokenLanguage
import com.sumizuri.app.data.translate.words.TranslateService
import com.sumizuri.app.data.translate.words.WordTranslator
import com.sumizuri.app.data.translate.words.saysTheSameAs
import com.sumizuri.app.data.translate.words.speech
import com.sumizuri.app.feature.reader.translate.ChapterTranslator
import com.sumizuri.app.feature.reader.translate.LeftOn
import com.sumizuri.app.feature.reader.translate.TranslateStatus
import com.sumizuri.app.feature.reader.translate.page.points.PageSlices
import com.sumizuri.app.feature.reader.translate.page.points.PageStrip
import com.sumizuri.app.feature.reader.translate.page.points.StripMaker
import com.sumizuri.app.feature.reader.translate.page.points.joined
import com.sumizuri.app.feature.reader.translate.page.read.FoundWords
import com.sumizuri.app.feature.reader.translate.page.read.PageSight
import com.sumizuri.app.ui.kit.image.release
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.time.TimeSource

private const val Tag = "pagetranslate"

// How many pages after the one in view are translated ahead, so they are ready when the reader gets there.
private const val PagesAhead = 3

// Whether pages were left translated.
val PagesLeftOn = LeftOn()

// The pages of a chapter as the translator needs them. They are known by a key each, and by their place in the chapter, and only places in it are ever asked for.
interface ChapterPages {
    val size: Int

    // Whether the pages go on into each other, as those of a long strip do.
    val joined: Boolean

    // Null for a page that has no picture.
    fun keyOf(index: Int): String?

    suspend fun read(index: Int): PageSlices?
}

private fun ChapterPages.keyAt(index: Int) = if (index in 0 until size) keyOf(index) else null

// Puts the words of pictures into another language. What finds and reads them and what translates them are handed in, so both can be changed for others.
class PageTranslator(words: WordTranslator = TranslateService(Kind.Manga), private val openSight: () -> PageSight) :
    ChapterTranslator(PagesLeftOn, words) {
    // The words to draw over a page, or null while they are not asked for or not there yet.
    fun wordsOf(page: String): List<PageWords>? = if (active) KeptPages[page]?.words else null

    // Goes through the pages from the one in view on, one at a time, for as long as it is left to run. The models are only in the memory meanwhile.
    suspend fun work(pages: ChapterPages, language: String, at: () -> Int) = withContext(Dispatchers.Default) {
        KeptPages.speak(language)
        val spoken = SpokenLanguage(language)
        val strips = StripMaker(pages.joined) { if (it in 0 until pages.size) pages.read(it) else null }
        // Pages that went wrong are left alone until the person asks again.
        val failed = mutableSetOf<String>()
        fun open(page: Int): Boolean = pages.keyAt(page)?.let { KeptPages[it]?.done != true && it !in failed } == true
        var sight: PageSight? = null
        try {
            while (true) {
                val now = at()
                status = when {
                    open(now) -> TranslateStatus.Working
                    pages.keyAt(now) in failed -> TranslateStatus.Failed
                    else -> TranslateStatus.On
                }
                val next = (now..now + PagesAhead).firstOrNull(::open)
                if (next == null) {
                    // With the whole chapter done the models have nothing left to do, so their memory is given back.
                    if ((0 until pages.size).none(::open)) {
                        sight?.close()
                        sight = null
                    }
                    snapshotFlow(at).first { it != now }
                    continue
                }
                val key = pages.keyAt(next) ?: continue
                // Pages done at an earlier time only have to be read from the drive.
                if (KeptPages.find(key)?.done == true) continue
                try {
                    val eyes = sight ?: openSight().also { sight = it }
                    val slices = pages.read(next) ?: error("the page could not be read")
                    try {
                        translate(eyes, strips.around(next, slices), spoken, pages)
                    } finally {
                        slices.release()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    AppLog.warn(Tag, "a page could not be translated, ${error.message ?: error::class.simpleName}")
                    failed += key
                }
            }
        } finally {
            // Nothing runs on the models anymore here, as each run ends before the stop is seen.
            sight?.close()
        }
    }

    // Reads a page, has its words put in another language and keeps them, for this page and for those next to it they reach into.
    private suspend fun translate(sight: PageSight, strip: PageStrip, spoken: SpokenLanguage, pages: ChapterPages) {
        val context = coroutineContext
        val started = TimeSource.Monotonic.markNow()
        val own = pages.keyAt(strip.own.index) ?: return
        val across = strip.pixels.width
        // What a page next to this one already read across the edge between them stays as it was read there.
        val given = KeptPages[own]?.words.orEmpty()
        val found = sight.read(strip.pixels, given.map { it.box.onto(strip.own, across) }) { context.ensureActive() }
        val spent = started.elapsedNow()
        // A chapter already in the language of the app has nothing to ask for.
        val asked = if (spoken.skips()) emptyList() else found
        AppLog.info(
            Tag,
            "${found.size} texts read in ${spent.inWholeMilliseconds} ms, ${asked.size} to translate, ${strip.others.size} pages joined",
        )
        val placed = answersTo(asked, spoken)
        for (other in strip.others) {
            val key = pages.keyAt(other.index) ?: continue
            placed
                .map { (found, answer) -> found.placed(answer, across, other) }
                .filter { it.touchesPage() }
                .forEach { KeptPages.give(key, it) }
        }
        KeptPages.finish(own, given + placed.map { (found, answer) -> found.placed(answer, across, strip.own) })
    }

    // Each text with its translation. Those that say the same in both languages are left as they are on the page.
    private suspend fun answersTo(found: List<FoundWords>, spoken: SpokenLanguage): List<Pair<FoundWords, String>> {
        if (found.isEmpty()) return emptyList()
        return found.zip(words.speech(found.map { it.text }, spoken)).filterNot { (old, answer) ->
            answer.isBlank() || answer.saysTheSameAs(old.text)
        }
    }
}
