package com.sumizuri.app.feature.browse.discover

import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.feature.browse.asTitle
import com.sumizuri.app.source.Source
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.model.FilterType
import com.sumizuri.app.source.model.SourceCatalog
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.valueOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

// How long one source may take for one page before it is left out, and how many genres feed the list for the person.
private const val AskMs = 20_000L
private const val GenresAsked = 2

// A title a source offers on the Browse page, with the source it came from.
internal class Pick(val source: InstalledSource, val entry: SourceEntry) {
    val key: String = source.id + "|" + entry.url
    val title: Title = entry.asTitle(source.kind, source.id)
    val name: String = entry.title.trim().lowercase()
}

// The lists the page can show.
internal enum class ListKind { Popular, Latest, ForYou }

// One list as it pages in: the titles so far, whether a page is coming, whether the sources have no more, and how many pages are done.
internal data class FeedPage(
    val picks: List<Pick> = emptyList(),
    val loading: Boolean = true,
    val ended: Boolean = false,
    val pages: Int = 0,
) {
    // The places are only settled once a page is done, since titles still coming in take turns with the ones there.
    val settled: Boolean get() = pages > 0 || ended
}

// The sources of one kind the person uses most: the ones the library has the most titles from, then the ones opened last. With nothing used yet, the first ones by name stand in.
internal fun mostUsed(
    sources: List<InstalledSource>,
    library: List<Title>,
    kind: Kind,
    count: Int,
): List<InstalledSource> {
    val held = library.filter { it.kind == kind }.groupingBy { it.sourceId }.eachCount()
    return sources
        .filter { it.enabled && it.kind == kind }
        .sortedWith(
            compareByDescending<InstalledSource> { held[it.id] ?: 0 }
                .thenByDescending { it.lastUsedAt }
                .thenBy { it.name.lowercase() },
        ).take(count)
}

// The genres the library of one kind has most, as the titles write them.
internal fun topGenres(library: List<Title>, kind: Kind): List<String> = library
    .filter { it.kind == kind }
    .flatMap { title ->
        title.genres
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }.groupBy { it.lowercase() }
    .entries
    .sortedByDescending { it.value.size }
    .take(GenresAsked)
    .map { it.value.first() }

// One list of one or more sources that loads a page at a time. Each page asks every source that still has more at once, and adds what they give at the end in the order they answered, taking turns between sources, so what is shown never moves. A source that gives nothing new has no more.
internal class Feed(
    private val manager: SourceManager,
    private val sources: List<InstalledSource>,
    private val list: ListKind,
    private val genres: List<String>,
    private val scope: CoroutineScope,
) {
    private val mutable = MutableStateFlow(FeedPage(loading = false))
    val state: StateFlow<FeedPage> = mutable
    private val lock = Mutex()
    private var page = 0
    private val done = HashSet<String>()
    private val opened = HashMap<String, Source>()
    private val genreAsks = HashMap<String, List<Pair<String, Any>>>()
    private val catalogs = HashMap<String, List<SourceCatalog>>()
    private var job: Job? = null

    // Asks for the next page, unless one is coming or there is no more.
    fun more() {
        if (job?.isActive == true || mutable.value.ended) return
        job = scope.launch { nextPage() }
    }

    private suspend fun nextPage() {
        page += 1
        val asked = sources.filter { it.id !in done }
        if (asked.isEmpty()) {
            mutable.update { it.copy(loading = false, ended = true) }
            return
        }
        mutable.update { it.copy(loading = true) }
        val before = mutable.value.picks
        val shown = before.mapTo(HashSet()) { it.name }
        val batch = LinkedHashMap<String, List<Pick>>()
        coroutineScope {
            for (installed in asked) {
                launch {
                    val got = withTimeoutOrNull(AskMs) { fetch(installed, page) }.orEmpty().map { Pick(installed, it) }
                    lock.withLock {
                        if (got.none { it.name !in shown }) done += installed.id else batch[installed.id] = got
                        val fresh = turns(batch.values.toList()).filter { it.name !in shown }.distinctBy { it.name }
                        mutable.update { it.copy(picks = before + fresh) }
                    }
                }
            }
        }
        lock.withLock {
            mutable.update { it.copy(loading = false, ended = sources.all { s -> s.id in done }, pages = it.pages + 1) }
        }
    }

    private val known = MutableStateFlow<Map<String, SourceEntry>>(emptyMap())

    // The full details of the titles asked for, by the key of the pick, for the ones shown large.
    val details: StateFlow<Map<String, SourceEntry>> = known
    private val detailAsked = HashSet<String>()

    // Asks the sources for the full details of these titles, once each.
    fun detail(picks: List<Pick>) {
        for (pick in picks) {
            if (!detailAsked.add(pick.key)) continue
            scope.launch {
                val full = withTimeoutOrNull(AskMs) {
                    val source =
                        opened[pick.source.id] ?: manager.open(pick.source).valueOrNull()
                            ?: return@withTimeoutOrNull null
                    source.details(pick.entry).valueOrNull()
                }
                if (full != null) known.update { it + (pick.key to full) }
            }
        }
    }

    private suspend fun fetch(installed: InstalledSource, page: Int): List<SourceEntry>? {
        val source =
            opened[installed.id] ?: manager.open(installed).valueOrNull()?.also { opened[installed.id] = it }
                ?: return null
        return when (list) {
            ListKind.Popular -> source.popular(page).valueOrNull()
            ListKind.Latest -> source.latest(page).valueOrNull()
            ListKind.ForYou -> ofGenres(installed.id, source, page)
        }
    }

    // The titles of a source in the genres of the person: through the genre tags of its search when it has them, or a list it names like the genre.
    private suspend fun ofGenres(id: String, source: Source, page: Int): List<SourceEntry> {
        val asks = genreAsks[id] ?: genreTags(source).also { genreAsks[id] = it }
        val lists = if (asks.isNotEmpty()) {
            asks.mapNotNull { (key, value) -> source.search("", page, mapOf(key to value)).valueOrNull() }
        } else {
            val named = catalogs[id] ?: source
                .catalogs()
                .valueOrNull()
                .orEmpty()
                .also { catalogs[id] = it }
            genres.mapNotNull { genre ->
                named
                    .firstOrNull {
                        it.name.trim().equals(
                            genre,
                            ignoreCase = true,
                        )
                    }?.let { source.catalog(it.id, page).valueOrNull() }
            }
        }
        return turns(lists).distinctBy { it.title.trim().lowercase() }
    }

    // The genre tags of the search of a source that match the genres of the person, as what to search with.
    private suspend fun genreTags(source: Source): List<Pair<String, Any>> {
        val groups = source
            .filters()
            .valueOrNull()
            .orEmpty()
            .filter { it.key.startsWith("tags") }
        return genres.mapNotNull { genre ->
            groups.firstNotNullOfOrNull { group ->
                group.options
                    .firstOrNull {
                        it.value.isNotEmpty() && it.label.trim().equals(
                            genre,
                            ignoreCase = true,
                        )
                    }?.let { option ->
                        group.key to (if (group.type == FilterType.MultiSelect) listOf(option.value) else option.value)
                    }
            }
        }
    }
}

// Lists taken in turn, one from each, with the same title kept once.
private fun <T> turns(lists: List<List<T>>): List<T> {
    val out = ArrayList<T>()
    var index = 0
    while (lists.any { index < it.size }) {
        for (list in lists) list.getOrNull(index)?.let { out += it }
        index++
    }
    return out
}
