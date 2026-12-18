package com.sumizuri.app.feature.reader.translate.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLocale
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import com.sumizuri.app.data.model.reader.ReaderMode
import com.sumizuri.app.feature.reader.ReaderPage
import com.sumizuri.app.feature.reader.ReaderState
import com.sumizuri.app.feature.reader.translate.page.points.PageSlices
import com.sumizuri.app.feature.reader.translate.page.points.joined
import com.sumizuri.app.feature.reader.view.panelKey
import com.sumizuri.app.feature.reader.view.readSlices

// Keeps the translator going over the pages of the chapter while it is on, from the page in view.
@Composable
fun PageTranslating(translator: PageTranslator, state: ReaderState, page: Int) {
    val context: PlatformContext = LocalPlatformContext.current
    val language = LocalLocale.current.language
    val at by rememberUpdatedState(page)
    val shown = state.shownPages(context)
    LaunchedEffect(translator, translator.active, language, shown) {
        if (translator.active) translator.work(shown, language) { at }
    }
}

// The pages the reader shows, cut and sized the way it draws them. Two are the same while nothing about that changed.
private data class ShownPages(
    private val context: PlatformContext,
    private val pages: List<ReaderPage>,
    private val headers: Map<String, String>,
    private val width: Int?,
    private val crop: Boolean,
    override val joined: Boolean,
) : ChapterPages {
    override val size get() = pages.size

    override fun keyOf(index: Int) = pages[index].imageUrl?.let { panelKey(it, crop) }

    override suspend fun read(index: Int): PageSlices? {
        val page = pages[index]
        val url = page.imageUrl ?: return null
        return readSlices(context, url, headers, width, page.descramble, crop)
    }
}

private fun ReaderState.shownPages(context: PlatformContext): ChapterPages {
    // Only pages that scroll by as one strip go on into each other, and only the turned ones are drawn with their blank borders cut.
    val strip = mode == ReaderMode.Continuous
    return ShownPages(context, pages, imageHeaders, settings.quality.maxWidth, settings.cropBorders && !strip, strip)
}
