package com.sumizuri.app.data.backup

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.title.TitleOrigin
import com.sumizuri.app.data.library.ChapterCarry
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.migration.TitleMigration
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.source.Source
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.valueOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

// The pause between two titles, so a title the person opens meanwhile is not kept waiting.
private val Pause = 1.seconds

// The longest one title may take.
private val LongestCheck = 45.seconds

// After this many titles in a row with no answer the site is taken as down, and the rest is left as it is.
private const val DownAfter = 5

// Titles with no answer are only put back while at least this many others were right for each of them.
private const val RightForEach = 4

// A title that was linked by its address alone, with where it was before.
internal class TrustedLink(
    val titleId: Long,
    val installed: InstalledSource,
    val before: TitleOrigin,
    val address: String,
)

// Asks the sites about the titles that were linked by their address alone, quietly and one at a time once the look is over. A title the site has gets its details. One the site does not have, or where it has another title, is searched by its names, and goes back to those without a source when that finds nothing.
internal class LinkCheck(
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val carry: ChapterCarry,
    private val sources: SourceRepository,
    private val manager: SourceManager,
    private val migration: TitleMigration,
    private val handover: TitleHandover,
) {
    private enum class Answer { Right, Wrong, None }

    suspend fun run(links: List<TrustedLink>) = coroutineScope {
        for (group in links.groupBy { it.installed.id }.values) {
            launch {
                try {
                    checkSource(group)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    AppLog.warn("backup", "checking the linked titles ended early, ${error.message}")
                }
            }
        }
    }

    private suspend fun checkSource(links: List<TrustedLink>) {
        // One that was only offered before has its code now that it is installed.
        val installed = sources.find(links.first().installed.id) ?: return
        val source = manager.open(installed).valueOrNull() ?: return
        var right = 0
        var back = 0
        var silent = 0
        val unsure = ArrayList<TrustedLink>()
        for (link in links) {
            if (!isWaiting(link)) continue
            when (ask(link, source)) {
                Answer.Right -> {
                    right++
                    silent = 0
                }

                Answer.Wrong -> {
                    if (!searchAgain(link, source)) back++
                    silent = 0
                }

                Answer.None -> {
                    unsure += link
                    if (++silent >= DownAfter) {
                        AppLog.info("backup", "${installed.id} stopped answering, $right linked titles were checked")
                        return
                    }
                }
            }
            delay(Pause)
        }
        if (unsure.size * RightForEach <= right) {
            for (link in unsure) {
                if (!isWaiting(link) || ask(link, source) == Answer.Right) continue
                if (!searchAgain(link, source)) back++
                delay(Pause)
            }
        }
        AppLog.info("backup", "${installed.id} has $right of ${links.size} linked titles, $back went back")
    }

    // Whether the title is still as the look left it. One that was opened since had its chapters read, so it needs no check.
    private suspend fun isWaiting(link: TrustedLink): Boolean {
        val origin = db.titles().origin(link.titleId) ?: return false
        return origin.sourceId == link.installed.id && origin.externalId == link.address && carry.waiting(link.titleId)
    }

    private suspend fun ask(link: TrustedLink, source: Source): Answer {
        val subject = migration.subjectOf(link.titleId) ?: return Answer.None
        val same = withTimeoutOrNull(LongestCheck) {
            val details = source.details(SourceEntry(url = link.address, title = "")).valueOrNull()
            val found = details?.takeIf { it.title.isNotBlank() }?.copy(url = link.address)
            found?.let { it to isSameTitle(subject, it, link.installed, source) }
        } ?: return Answer.None
        if (!same.second) return Answer.Wrong
        library.applyDetails(link.titleId, same.first)
        library.learnName(link.titleId, same.first.title)
        return Answer.Right
    }

    // Puts the title back and looks for it by its names. Gives whether the site has it under another address.
    private suspend fun searchAgain(link: TrustedLink, source: Source): Boolean {
        if (!isWaiting(link)) return true
        handover.giveBack(link.titleId, link.before)
        val subject = migration.subjectOf(link.titleId) ?: return false
        val found = withTimeoutOrNull(LongestCheck) { searchTitle(subject, link.installed, source).surely(source) }
        if (found == null) {
            AppLog.info("backup", "${link.installed.id} does not have title ${link.titleId} any more")
            return false
        }
        return withContext(NonCancellable) { handover.take(link.titleId, link.installed.id, found) }
    }
}
