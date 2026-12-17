package com.sumizuri.app.feature.library

import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.text.nowMillis
import com.sumizuri.app.feature.title.chapter.ContinueTarget
import com.sumizuri.app.feature.title.chapter.continueTargetOf
import com.sumizuri.app.feature.title.toItem
import kotlinx.coroutines.flow.first

// What the continue button of a title would open, read from the chapters the title shows as its page works it out, or null for a title with no chapters yet.
internal suspend fun continueTargetOf(library: LibraryRepository, titleId: Long): ContinueTarget? {
    val chapters = library.chaptersInOrder(titleId).first().map { it.toItem() }
    return continueTargetOf(chapters, nowMillis(), library.chapterSort.first())
}

internal suspend fun continueChapterOf(library: LibraryRepository, titleId: Long): Long? =
    continueTargetOf(library, titleId)?.id
