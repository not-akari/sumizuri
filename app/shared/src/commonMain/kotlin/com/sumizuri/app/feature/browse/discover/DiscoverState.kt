package com.sumizuri.app.feature.browse.discover

import com.sumizuri.app.data.browse.BrowseSection
import com.sumizuri.app.data.browse.SectionContent
import com.sumizuri.app.data.browse.SourceFolder
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource

// How many titles the spotlight shows large unless its part says.
internal const val SpotlightCount = 5

// How many titles of the library a part can show at most.
private const val HeldMax = 60

// What the Browse page shows: the kinds of the sources installed, the sources of the kind for the strip, the one chosen or all, the parts of the page for the kind, and the lists of those parts so far.
internal data class DiscoverState(
    val loaded: Boolean = false,
    val kinds: List<Kind> = emptyList(),
    val kind: Kind? = null,
    val strip: List<InstalledSource> = emptyList(),
    // The pinned sources, which lead the strip with a pin on them.
    val pinned: Set<String> = emptySet(),
    // The source chosen in the strip, or null for the most used ones mixed.
    val chosen: InstalledSource? = null,
    val mixing: List<InstalledSource> = emptyList(),
    // How many sources All mixes.
    val mixCount: Int = 3,
    // The genres the list for the person is about, which is offered only when the library has some.
    val genres: List<String> = emptyList(),
    val sections: List<BrowseSection> = emptyList(),
    // The list each part shows, by the id of the part, and the lists by their keys. A part with no list of the sources has none.
    val keys: Map<String, String> = emptyMap(),
    val pages: Map<String, FeedPage> = emptyMap(),
    // The titles of the library for the parts that show them.
    val held: Map<SectionContent, List<Held>> = emptyMap(),
    // The full details of the titles in the spotlights, by the key of the pick.
    val details: Map<String, SourceEntry> = emptyMap(),
    // The names of the titles of the library, to mark them and to leave them out of the list for the person.
    val owned: Set<String> = emptySet(),
    val sourceCount: Int = 0,
    val updates: Int = 0,
    // The suggestions hidden one by one, which every list leaves out.
    val hidden: Set<String> = emptySet(),
    // The sources sent to Hidden, which leave the strip and the mix of All and wait at the end of the strip.
    val hiddenSources: List<InstalledSource> = emptyList(),
    // The sources of the strip in their folders, which the strip shows as circles that open when there are two or more.
    val folders: List<SourceFolder> = emptyList(),
) {
    // The place the page keeps for each choice, so a new choice starts at its top.
    val place: String get() = "${kind?.code}|${chosen?.id}"
}

// What one list of the sources is made from: which list, which sources, the genres or words it looks for, and the round of asking, which all make its key.
internal class FeedSpec(
    val list: ListKind,
    val sources: List<InstalledSource>,
    val genres: List<String>,
    val query: String,
    round: Int,
    // The sources that take over when one runs out, for a list of all of them mixed.
    val reserve: List<InstalledSource> = emptyList(),
) {
    val key: String =
        listOf(
            list.name,
            sources.joinToString(",") { it.id },
            genres.joinToString(","),
            query,
            "$round",
        ).joinToString("|")
}

// The list of the sources a part shows: its own source or the choice of the strip, or nothing for a part of the library, a search with no words, a list for the person with no genres, or a source that is gone.
internal fun specOf(
    section: BrowseSection,
    strip: List<InstalledSource>,
    feeding: List<InstalledSource>,
    genres: List<String>,
    round: Int,
    // Whether the strip has All picked, so the rest of its sources wait in line behind the mixed ones.
    mixed: Boolean,
    // The sources sent to Hidden, which a part set to one of them still shows.
    away: List<InstalledSource> = emptyList(),
): FeedSpec? {
    val list = when (section.content) {
        SectionContent.Popular -> ListKind.Popular
        SectionContent.Latest -> ListKind.Latest
        SectionContent.ForYou -> ListKind.ForYou
        SectionContent.Search -> ListKind.Search
        else -> return null
    }
    val query = section.query.trim()
    if (list == ListKind.Search && query.isEmpty()) return null
    if (list == ListKind.ForYou && genres.isEmpty()) return null
    val own = section.source?.let { id -> strip.firstOrNull { it.id == id } ?: away.firstOrNull { it.id == id } }
    val sources = if (section.source != null) listOfNotNull(own) else feeding
    if (sources.isEmpty()) return null
    val reserve = if (mixed && section.source == null) strip else emptyList()
    val asked = if (list == ListKind.ForYou) genres else emptyList()
    return FeedSpec(list, sources, asked, query.lowercase(), round, reserve)
}

// The titles of the library for each part that shows them, of one kind: the ones read lately, added lately, with chapters not read, and the favorites.
internal fun heldOf(
    library: List<Title>,
    reading: List<Long>,
    kind: Kind,
    names: Map<String, String>,
): Map<SectionContent, List<Held>> {
    val mine = library.filter { it.inLibrary && it.kind == kind }
    val byId = mine.associateBy { it.id }
    fun List<Title>.held() = take(HeldMax).map { Held(it, names[it.sourceId].orEmpty()) }
    return mapOf(
        SectionContent.Reading to reading.distinct().mapNotNull { byId[it] }.held(),
        SectionContent.Added to mine.sortedByDescending { it.addedAt }.held(),
        SectionContent.Unread to mine.filter { it.unread > 0 }.sortedByDescending { it.unread }.held(),
        SectionContent.Favorites to mine.filter { it.favorite }.sortedBy { it.name.lowercase() }.held(),
    )
}
