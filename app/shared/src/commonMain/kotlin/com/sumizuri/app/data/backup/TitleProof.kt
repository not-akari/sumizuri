package com.sumizuri.app.data.backup

import com.sumizuri.app.core.plainName
import com.sumizuri.app.data.library.isSurelyId
import com.sumizuri.app.data.migration.MatchScoring
import com.sumizuri.app.data.migration.MigrationFound
import com.sumizuri.app.data.migration.MigrationRules
import com.sumizuri.app.data.migration.MigrationSearch
import com.sumizuri.app.data.migration.MigrationSubject
import com.sumizuri.app.data.migration.MigrationVerdict
import com.sumizuri.app.data.migration.Strictness
import com.sumizuri.app.source.Source
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.model.names
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.valueOrNull

// How alike the names must be, how many of the chapters must be there, and how many chapters a title needs before they say anything.
private const val NamesAgree = 0.75
private const val ChaptersAgree = 0.8

// The same for a title found by a search, where the name has to be nearly exact.
private const val SearchedName = 0.93
private const val SearchedChapters = 0.75
private const val FewestChapters = 3

// A shorter part of an address could be a word with a number in it.
private const val ShortestId = 5

private val AddressParts = Regex("[^\\p{L}\\p{N}]+")

// A search reads the chapters of the closest results. A site can list one title more than once, by different groups, and then the fullest one is taken.
private val SearchRules = MigrationRules(
    strictness = Strictness.Balanced,
    preferMoreChapters = true,
    readChapters = true,
    looksAt = 3,
    tryAddress = false,
)

// Tells whether what a source gave for the address of a title is that title, as a site can give an address to another title or answer a wrong one with its front page. One of the names agreeing is enough. A site may also know the title by a name no one wrote down here, and then an id in the address or the chapters speak for it.
internal suspend fun isSameTitle(
    subject: MigrationSubject,
    found: SourceEntry,
    installed: InstalledSource,
    source: Source,
): Boolean {
    if (plainName(found.title) == plainName(installed.name)) return false
    if (MatchScoring.nameFit(subject.names, found.names) >= NamesAgree) return true
    if (found.url.split(AddressParts).any { it.length >= ShortestId && isSurelyId(it) }) return true
    if (subject.chapterNumbers.size < FewestChapters) return false
    val chapters = source
        .chapters(found)
        .valueOrNull()
        ?.mapNotNull { it.number }
        ?.toSet()
    return (MatchScoring.chapterFit(subject, chapters) ?: 0.0) >= ChaptersAgree
}

// Looks for a title by its names on the source it came from, for when the site no longer knows its address.
internal suspend fun searchTitle(
    subject: MigrationSubject,
    installed: InstalledSource,
    source: Source,
): MigrationFound = MigrationSearch(installed, source, SearchRules, { false }).find(subject, address = "")

// The match of a search whose name and chapters both leave no doubt, with all its details.
internal suspend fun MigrationFound.surely(source: Source): SourceEntry? {
    if (verdict != MigrationVerdict.Found) return null
    val best = options.firstOrNull() ?: return null
    if (best.score.title < SearchedName || (best.score.chapters ?: 1.0) < SearchedChapters) return null
    val entry = best.entry
    val details = source.details(entry).valueOrNull()?.takeIf { it.title.isNotBlank() } ?: return entry
    return details.copy(url = entry.url)
}
