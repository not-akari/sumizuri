package com.sumizuri.app.feature.browse.discover

import com.sumizuri.app.data.library.ShowRules
import com.sumizuri.app.data.library.seasonNumber
import com.sumizuri.app.data.library.showName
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

// How long one source may take for one page before it is left out, and how many genres feed the list for the person.
private const val AskMs = 20_000L

// How long one source may take for a page of a list before the next source waiting takes its place.
private const val ListAskMs = 12_000L

// How many failed pages in a row make a source count as having no more.
private const val FailsBeforeGone = 2
private const val GenresAsked = 2

// How many times a page asks again when it brought nothing new, before it waits for the next scroll.
private const val EmptyTries = 4

// A title a source offers on the Browse page, with the source it came from.
internal class Pick(val source: InstalledSource, val entry: SourceEntry, rules: ShowRules = ShowRules()) : Shown {
    override val key: String = source.id + "|" + entry.url
    override val title: Title = entry.asTitle(source.kind, source.id)
    override val name: String = sameName(entry.title)

    // The show it belongs to, so the seasons and parts of one show take one place where the rules join that kind.
    val show: String = if (rules.joins(source.kind)) sameName(showName(entry.title, rules)) else name

    // Where it comes among the seasons of its show, the first season or the show alone first.
    val seasonOrder: Int get() = seasonNumber(null, entry.title) ?: 1
    override val label: String get() = entry.title
    override val from: String get() = source.name
    override val genres: List<String> get() = entry.genres
}

// A title on Browse, from a source or from the library: its key, the title to draw, its name to compare, the words to show, where it is from and its genres.
internal interface Shown {
    val key: String
    val title: Title
    val name: String
    val label: String
    val from: String
    val genres: List<String>
}

// A title of the library on Browse, with the name of its source.
internal class Held(override val title: Title, override val from: String) : Shown {
    override val key: String = "held|" + title.id
    override val name: String = sameName(title.name)
    override val label: String get() = title.name
    override val genres: List<String> get() = title.genres
}

// A name as it is compared, so the same title from two sources is seen as one: only its letters and digits, in small letters, with spaces, marks and quotes left out. A name with none of those, such as one made of signs, is kept as it is.
internal fun sameName(name: String): String {
    val kept = buildString { for (char in name) if (char.isLetterOrDigit()) append(char.lowercaseChar()) }
    return kept.ifEmpty { name.trim().lowercase() }
}

// The lists the page can show.
internal enum class ListKind { Popular, Latest, ForYou, Search }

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

// One list of one or more sources that loads a page at a time. Each page asks every source that still has more at once, and adds what they give at the end in the order they answered, taking turns between sources, so what is shown never moves. A source that gives nothing new, or fails, has no more, and the next source waiting in line takes its place. A page that brings nothing new asks again, so the list never stops while a source still has more.
internal class Feed(
    private val manager: SourceManager,
    private val sources: List<InstalledSource>,
    private val list: ListKind,
    private val genres: List<String>,
    private val scope: CoroutineScope,
    // The words a search list looks for.
    private val query: String = "",
    // The sources that take the place of one that runs out, in order.
    reserve: List<InstalledSource> = emptyList(),
    // How the seasons of one show are found to be one.
    private val rules: ShowRules = ShowRules(),
) {
    private val active = sources.toMutableList()
    private val waiting = ArrayDeque(reserve.filter { r -> sources.none { it.id == r.id } })

    // The next page of each source, since one that came in later starts at its first.
    private val pageOf = HashMap<String, Int>()

    // How many times in a row each source failed to give a page.
    private val failures = HashMap<String, Int>()
    private val mutable = MutableStateFlow(FeedPage(loading = false))
    val state: StateFlow<FeedPage> = mutable
    private val lock = Mutex()
    private val done = HashSet<String>()

    // What each source offers to ask by genre, read once. The sources are asked side by side, so these are kept under a lock of their own.
    private val memo = Mutex()
    private val genreAsks = HashMap<String, List<Pair<String, Any>>>()
    private val catalogs = HashMap<String, List<SourceCatalog>>()
    private var job: Job? = null

    // Asks for the next page, unless one is coming or there is no more.
    fun more() {
        if (job?.isActive == true || mutable.value.ended) return
        // The merging of what the sources give runs away from the screen, so a page coming in never stops a scroll.
        job = scope.launch(Dispatchers.Default) { nextPage() }
    }

    private suspend fun nextPage() {
        mutable.update { it.copy(loading = true) }
        var tries = 0
        while (tries < EmptyTries) {
            tries++
            val before = mutable.value.picks.size
            if (!askOnce() || mutable.value.picks.size > before) break
        }
        lock.withLock { mutable.update { it.copy(loading = false, pages = it.pages + 1) } }
    }

    // Asks every source that still has more for its next page once, and says whether there may be more after it.
    private suspend fun askOnce(): Boolean {
        refill()
        val asked = active.filter { it.id !in done }
        if (asked.isEmpty()) {
            mutable.update { it.copy(ended = true) }
            return false
        }
        // The page of each source is counted before they are asked side by side.
        val pages = asked.associate { it.id to (pageOf[it.id] ?: 0) + 1 }
        pageOf.putAll(pages)
        val before = mutable.value.picks
        val shown = before.mapTo(HashSet()) { it.show }
        val batch = LinkedHashMap<String, List<Pick>>()
        coroutineScope {
            // A source that runs out or fails is replaced at once by the next one waiting, which is asked for its first page in this same round, so the list never waits for the next scroll to go on.
            fun ask(installed: InstalledSource, page: Int) {
                launch {
                    val answer = withTimeoutOrNull(ListAskMs.milliseconds) { fetch(installed, page) }
                    val got = answer.orEmpty().map { Pick(installed, it, rules) }
                    val next = lock.withLock {
                        // A page that failed or took too long is asked again next time, and only a source that failed twice in a row is let go. One that answered with nothing new has no more.
                        val failedTimes = if (answer == null) (failures[installed.id] ?: 0) + 1 else 0
                        failures[installed.id] = failedTimes
                        if (answer == null && failedTimes < FailsBeforeGone) pageOf[installed.id] = page - 1
                        val gaveUp = answer == null && failedTimes >= FailsBeforeGone
                        val ranOut = gaveUp || (answer != null && got.none { it.show !in shown })
                        if (ranOut) {
                            done += installed.id
                        } else if (got.isNotEmpty()) {
                            batch[installed.id] = got
                        }
                        val fresh = oneEachShow(turns(batch.values.toList()).filter { it.show !in shown })
                        mutable.update { it.copy(picks = before + fresh) }
                        if (ranOut) {
                            waiting.removeFirstOrNull()?.also {
                                active += it
                                pageOf[it.id] = 1
                            }
                        } else {
                            null
                        }
                    }
                    if (next != null) ask(next, 1)
                }
            }
            for (installed in asked) ask(installed, pages.getValue(installed.id))
        }
        refill()
        val ended = active.all { it.id in done } && waiting.isEmpty()
        lock.withLock { mutable.update { it.copy(ended = ended) } }
        return !ended
    }

    // Lets go of the sources that ran out and fills their places from the ones waiting, so the list keeps as many sources as it started with.
    private fun refill() {
        active.removeAll { it.id in done }
        while (active.size < sources.size) active += waiting.removeFirstOrNull() ?: break
    }

    private val known = MutableStateFlow<Map<String, SourceEntry>>(emptyMap())

    // The full details of the titles asked for, by the key of the pick, for the ones shown large.
    val details: StateFlow<Map<String, SourceEntry>> = known
    private val detailAsked = HashSet<String>()

    // Asks the sources for the full details of these titles, once each.
    fun detail(picks: List<Pick>) {
        for (pick in picks) {
            if (!detailAsked.add(pick.key)) continue
            scope.launch(Dispatchers.Default) {
                val full = withTimeoutOrNull(AskMs.milliseconds) {
                    manager
                        .open(pick.source)
                        .valueOrNull()
                        ?.details(pick.entry)
                        ?.valueOrNull()
                }
                if (full != null) known.update { it + (pick.key to full) }
            }
        }
    }

    // The manager keeps each source running, and starts it again after an update, so it is asked each time.
    private suspend fun fetch(installed: InstalledSource, page: Int): List<SourceEntry>? {
        val source = manager.open(installed).valueOrNull() ?: return null
        return when (list) {
            ListKind.Popular -> source.popular(page).valueOrNull()
            ListKind.Latest -> source.latest(page).valueOrNull()
            ListKind.ForYou -> ofGenres(installed.id, source, page)
            ListKind.Search -> source.search(query, page, emptyMap()).valueOrNull()
        }
    }

    // The titles of a source in the genres of the person: through the genre tags of its search when it has them, or a list it names like the genre. Each genre is asked at the same time.
    private suspend fun ofGenres(id: String, source: Source, page: Int): List<SourceEntry> {
        val asks = memo.withLock { genreAsks[id] } ?: genreTags(source).also { memo.withLock { genreAsks[id] = it } }
        val lists = if (asks.isNotEmpty()) {
            coroutineScope {
                asks
                    .map { (key, value) -> async { source.search("", page, mapOf(key to value)).valueOrNull() } }
                    .awaitAll()
                    .filterNotNull()
            }
        } else {
            val named = memo.withLock { catalogs[id] }
                ?: source
                    .catalogs()
                    .valueOrNull()
                    .orEmpty()
                    .also { memo.withLock { catalogs[id] = it } }
            val picked = genres.mapNotNull { genre -> named.firstOrNull { it.name.trim().equals(genre, true) } }
            coroutineScope {
                picked.map { async { source.catalog(it.id, page).valueOrNull() } }.awaitAll().filterNotNull()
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
                val option = group.options.firstOrNull { it.value.isNotEmpty() && it.label.trim().equals(genre, true) }
                option?.let { group.key to (if (group.type == FilterType.MultiSelect) listOf(it.value) else it.value) }
            }
        }
    }
}

// One title for each show, in the place the show first came, and the earliest season of it that came.
private fun oneEachShow(picks: List<Pick>): List<Pick> =
    picks.groupBy { it.show }.values.map { same -> same.minBy { it.seasonOrder } }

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
