package com.sumizuri.app.feature.library

import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.SourceState
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.library.Category
import com.sumizuri.app.data.model.library.LibraryPrefs
import com.sumizuri.app.data.model.library.LibrarySearch
import com.sumizuri.app.data.model.library.SearchTarget
import com.sumizuri.app.data.model.library.SortRule
import com.sumizuri.app.data.model.library.SourceBrief
import com.sumizuri.app.data.model.library.shelf.ShelfContext
import com.sumizuri.app.data.text.nowMillis

// The filtered and ordered titles of the last build, with what they were worked out from.
internal class Listing(
    val shown: Shown,
    val sources: Map<String, SourceBrief>,
    val query: String,
    val kind: Kind?,
    val onlyUnreachable: Boolean,
    val prefs: LibraryPrefs,
    val titles: List<Title>,
    val here: Set<Long>,
    val unreachable: Int,
    val hasUncategorized: Boolean,
    val kinds: Set<Kind>,
)

// Works out which titles the library shows and in what order. Picking titles or a step of the check for new chapters changes the state but not the list, so the last list is kept and not filtered and ordered again.
internal class LibraryLister(private val seed: Long) {
    private var last: Listing? = null

    // What a search looks in for each title, made once for the titles and sources it was made from and kept while typing.
    private var targets: Triple<Shown, Map<String, SourceBrief>, Map<Long, SearchTarget>>? = null

    private fun searchTargets(
        now: Shown,
        sources: Map<String, SourceBrief>,
        shelfNames: Map<Long, String>,
        sourceNames: Map<String, String>,
    ): Map<Long, SearchTarget> {
        targets?.let { (shown, from, made) -> if (shown === now && from == sources) return made }
        val made = now.entries.associate { it.title.id to searchTargetOf(it, shelfNames, sourceNames) }
        targets = Triple(now, sources, made)
        return made
    }

    fun listingFor(
        now: Shown,
        besides: Around,
        typed: Look,
        categories: List<Category>,
        prefs: LibraryPrefs,
        rule: SortRule,
    ): Listing {
        last?.let { last ->
            if (last.shown === now && last.sources == besides.sources && last.query == typed.query &&
                last.kind == typed.kind &&
                last.onlyUnreachable == typed.onlyUnreachable &&
                last.prefs == prefs
            ) {
                return last
            }
        }
        val entries = now.entries
        val shelfNames = now.categories.associate { it.id to it.name.lowercase() }
        val search = LibrarySearch.parse(typed.query)
        // Titles are on a shelf when they were put there and when they meet its conditions.
        val context = ShelfContext.of(besides.sources.mapValues { it.value.name }, nowMillis(), entries)
        val only = categories.firstOrNull { it.id == prefs.category }?.status
        val sourceNames = besides.sources.mapValues { it.value.name.lowercase() }
        val here = HashSet<Long>()
        val shownEntries = entries.filter { entry ->
            val title = entry.title
            val inPlace =
                (typed.kind == null || title.kind == typed.kind) &&
                    isOnShelf(prefs.category, entry, now.categories, context)
            if (inPlace) here += title.id
            inPlace &&
                (!typed.onlyUnreachable || title.sourceState != SourceState.Ready) &&
                (only == null || title.status == only) &&
                prefs.filters.all { passesFilter(it, title, prefs.favoritesEnabled) } &&
                (
                    search.isEmpty ||
                        search.matches(searchTargets(now, besides.sources, shelfNames, sourceNames).getValue(title.id))
                    )
        }
        val order = OrderContext(besides.sources.mapValues { it.value.name }, seed, prefs.pinFavorites, prefs.pinUnread)
        return Listing(
            shown = now,
            sources = besides.sources,
            query = typed.query,
            kind = typed.kind,
            onlyUnreachable = typed.onlyUnreachable,
            prefs = prefs,
            titles = shownEntries.orderedBy(rule, order).map { it.title },
            here = here,
            unreachable = entries.count { it.title.sourceState != SourceState.Ready },
            hasUncategorized =
            categories.isNotEmpty() && entries.any { entry -> categories.none { it.holds(entry, context) } },
            kinds = entries.mapTo(HashSet()) { it.title.kind },
        ).also { last = it }
    }
}
