package com.sumizuri.app.data.migration

import com.sumizuri.app.core.plainName
import com.sumizuri.app.data.net.siteNameOrNull
import com.sumizuri.app.source.Source
import com.sumizuri.app.source.SourceResult
import com.sumizuri.app.source.model.SourceChapter
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.model.names
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.valueOrNull
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

// The most results of one source that are looked at, and how like the title a name must be to be one of them.
private const val MostResults = 8
private const val WorthALook = 0.4

// How like the title the entry at its old address must be called to be taken without a person looking at it.
private const val KnownName = 0.6

// How many other names of a title are searched when its own finds nothing, and how like a name searched already one must be to be passed over.
private const val MostOtherNames = 2
private const val TooAlike = 0.8

// Looks for a title on one open source. The address the title has now is tried first when the source is of the same site, then the name is searched, and when that finds nothing a shorter name and the other names of the title are searched. The results are ranked by their names, and when the rules ask for it the chapters of the likeliest are read and counted in too, which costs a request for each.
class MigrationSearch(
    private val installed: InstalledSource,
    private val source: Source,
    private val rules: MigrationRules,
    private val stopped: () -> Boolean,
    // The addresses that are not an answer, such as the one the title has now.
    private val skipped: Set<String> = emptySet(),
) {
    suspend fun find(subject: MigrationSubject, address: String): MigrationFound {
        // An address can belong to another title by now, so one that shows another name is only offered when the search finds nothing better.
        var doubtful: MigrationFound? = null
        if (rules.tryAddress && address.isNotBlank() && address !in skipped && sameSite(address, installed.baseUrl)) {
            val there = byAddress(subject, address)
            if (there?.verdict == MigrationVerdict.Found) return there
            doubtful = there
        }
        var failure: String? = null
        var ruledOut = 0
        for (query in searchNames(subject, rules.tryShorterName)) {
            if (stopped()) break
            when (val answer = source.search(query, 1)) {
                is SourceResult.Err -> {
                    failure = answer.error.message
                    break
                }

                is SourceResult.Ok -> {
                    failure = null
                    pause()
                    val ranked = rank(subject, answer.value)
                    ruledOut = ranked.ruledOut
                    if (ranked.verdict != MigrationVerdict.NotFound) return ranked
                }
            }
        }
        return doubtful ?: MigrationFound(MigrationVerdict.NotFound, emptyList(), ruledOut, failure)
    }

    // The entry at the address the title has now, when the source can show it. Without reading chapters, the details the source gives are enough to know the address works.
    private suspend fun byAddress(subject: MigrationSubject, address: String): MigrationFound? {
        val shown = source.details(SourceEntry(url = address, title = "")).valueOrNull() ?: return null
        val entry = shown.copy(url = address, title = shown.title.ifBlank { subject.title })
        // A site that does not know the address may answer with its front page.
        if (plainName(entry.title) == plainName(installed.name)) return null
        val fit = MatchScoring.nameFit(subject.names, entry.names)
        val verdict = if (fit >= KnownName) MigrationVerdict.Found else MigrationVerdict.Review
        val score = if (fit >= KnownName) 1.0 else fit
        var chapters: List<SourceChapter>? = null
        if (rules.readChapters) {
            pause()
            chapters = source.chapters(entry).valueOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        }
        val option = MigrationOption(installed, entry, MigrationScore(score, score, null), chapters?.size, chapters)
        return MigrationFound(verdict, listOf(option), 0, null)
    }

    private suspend fun rank(subject: MigrationSubject, results: List<SourceEntry>): MigrationFound {
        val alike = results
            .filter { it.url !in skipped }
            .map { it to MatchScoring.nameFit(subject.names, it.names) }
            .filter { (_, fit) -> fit >= WorthALook }
            .sortedByDescending { (_, fit) -> fit }
            .take(MostResults)
            .map { (entry, _) -> entry }
        if (!rules.readChapters) return rankByName(subject, alike)
        val close = alike.take(rules.looksAt.coerceIn(1, MostResults))
        val lists = mutableListOf<List<SourceChapter>>()
        for (entry in close) {
            if (stopped()) break
            lists += source.chapters(entry).valueOrNull().orEmpty()
            pause()
        }
        val looked = close.take(lists.size)
        val candidates = looked.mapIndexed { index, entry ->
            MigrationCandidate(entry.names, entry.author, lists[index].mapNotNull { it.number }.toSet())
        }
        val ranking = MigrationRanker.rank(subject, candidates, rules)
        // Only the best match keeps its chapters.
        val options = ranking.ranked.mapIndexed { place, (index, score) ->
            MigrationOption(installed, looked[index], score, lists[index].size, lists[index].takeIf { place == 0 })
        }
        return MigrationFound(ranking.verdict, options, ranking.excluded, null)
    }

    // The results ranked by name and author alone, with no request more, so the rules about chapters have nothing to go on and let every result through.
    private fun rankByName(subject: MigrationSubject, close: List<SourceEntry>): MigrationFound {
        val ranking = MigrationRanker.rank(subject, close.map { MigrationCandidate(it.names, it.author, null) }, rules)
        val options = ranking.ranked.map { (index, score) -> MigrationOption(installed, close[index], score, null) }
        return MigrationFound(ranking.verdict, options, ranking.excluded, null)
    }

    private suspend fun pause() {
        if (rules.delayMs > 0) delay(rules.delayMs.toLong().milliseconds)
    }

    private fun sameSite(address: String, baseUrl: String): Boolean {
        val a = siteNameOrNull(address)
        return a != null && a == siteNameOrNull(baseUrl)
    }
}

// The names to search a title by: the whole name and the shorter ones, then the other names that are not much like it, in letters most sites can search.
internal fun searchNames(subject: MigrationSubject, shorter: Boolean): List<String> {
    val queries = if (shorter) shorterNames(subject.title).toMutableList() else mutableListOf(subject.title)
    var added = 0
    for (name in subject.otherNames) {
        if (added == MostOtherNames) break
        if (name.length < 3 || name.none { it in 'a'..'z' || it in 'A'..'Z' }) continue
        if (queries.any { MatchScoring.titleSimilarity(it, name) >= TooAlike }) continue
        queries += name
        added++
    }
    return queries
}

// The whole name, then what stands before a colon or a dash, then the first words.
private fun shorterNames(title: String): List<String> {
    val before = title.split(NameBreak).first().trim()
    val words = title.trim().split(Spaces)
    val first = if (words.size >= 5) words.take(4).joinToString(" ") else ""
    return listOf(title, before, first).filter { it.length >= 3 }.distinct().ifEmpty { listOf(title) }
}

// Where a name breaks into a shorter one, and a run of spaces.
private val NameBreak = Regex("\\s[-\u2013|]\\s|:")
private val Spaces = Regex("\\s+")
