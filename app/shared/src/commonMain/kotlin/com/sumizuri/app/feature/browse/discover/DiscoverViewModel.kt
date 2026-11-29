package com.sumizuri.app.feature.browse.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.data.sources.SourceUpdates
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// How many sources the lists of all of them mix, and how many titles the spotlight shows large.
private const val MixedSources = 3
internal const val SpotlightCount = 5

// What the Browse page shows: the kinds of the sources installed, the sources of the kind for the strip, the one chosen or all, and the three lists of the choice so far.
internal data class DiscoverState(
    val loaded: Boolean = false,
    val kinds: List<Kind> = emptyList(),
    val kind: Kind? = null,
    val strip: List<InstalledSource> = emptyList(),
    // The source chosen in the strip, or null for the most used ones mixed.
    val chosen: InstalledSource? = null,
    val mixing: List<InstalledSource> = emptyList(),
    // The genres the list for the person is about, which is offered only when the library has some.
    val genres: List<String> = emptyList(),
    val popular: FeedPage = FeedPage(),
    val latest: FeedPage = FeedPage(),
    val forYou: FeedPage? = null,
    // The full details of the titles in the spotlight, by the key of the pick.
    val details: Map<String, SourceEntry> = emptyMap(),
    // The names of the titles of the library, to mark them and to leave them out of the list for the person.
    val owned: Set<String> = emptySet(),
    val sourceCount: Int = 0,
    val updates: Int = 0,
) {
    // The place the page keeps for each choice, so a new choice starts at its top.
    val place: String get() = "${kind?.code}|${chosen?.id}"
}

// What a feed is made from. The feed of the same choice is kept, so going back to a choice shows it at once.
private data class FeedKey(val sources: List<String>, val list: ListKind, val genres: List<String>, val round: Int)

private data class Keys(val sources: List<String>, val genres: List<String>, val round: Int)

private class Choice(val kind: Kind?, val source: String?)

private class Base(val state: DiscoverState, val keys: Keys?, val feeding: List<InstalledSource>)

// The three lists of one choice.
private class Feeds(val popular: Feed, val latest: Feed, val forYou: Feed?)

private class Pages(
    val popular: FeedPage,
    val latest: FeedPage,
    val forYou: FeedPage?,
    val details: Map<String, SourceEntry>,
)

// The Browse page: a strip of the sources of a kind, the most used first, with all of them mixed in front, and for the choice a spotlight and ranks of the popular, the latest, the ones that fit the genres the library has most, and more popular ones that page in as the page scrolls.
@OptIn(ExperimentalCoroutinesApi::class)
internal class DiscoverViewModel(
    sources: SourceRepository,
    library: LibraryRepository,
    private val manager: SourceManager,
    private val session: SessionRepository,
    updates: SourceUpdates,
) : ViewModel() {
    private val kind = MutableStateFlow<Kind?>(null)
    private val source = MutableStateFlow<String?>(null)
    private val round = MutableStateFlow(0)
    private val feeds = HashMap<FeedKey, Feed>()

    private val choice = combine(kind, source) { k, s -> Choice(k, s) }

    private val base = combine(sources.installed, library.library, choice, round) { installed, titles, picked, turn ->
        val kinds = Kind.entries.filter { k -> installed.any { it.enabled && it.kind == k } }
        val shown = picked.kind?.takeIf { it in kinds } ?: kinds.firstOrNull()
        val strip = shown?.let { mostUsed(installed, titles, it, Int.MAX_VALUE) }.orEmpty()
        val chosen = strip.firstOrNull { it.id == picked.source }
        val mixing = strip.take(MixedSources)
        val genres = shown?.let { topGenres(titles, it) }.orEmpty()
        val feeding = chosen?.let { listOf(it) } ?: mixing
        Base(
            DiscoverState(
                loaded = true,
                kinds = kinds,
                kind = shown,
                strip = strip,
                chosen = chosen,
                mixing = mixing,
                genres = genres,
                owned = titles.mapTo(HashSet()) { it.name.trim().lowercase() },
                sourceCount = installed.count { it.enabled },
            ),
            Keys(feeding.map { it.id }, genres.map { it.lowercase() }, turn).takeIf { feeding.isNotEmpty() },
            feeding,
        )
    }

    // The feed of one list of the choice, made once and asked for its first page.
    private fun feedOf(keys: Keys, list: ListKind, feeding: List<InstalledSource>): Feed {
        val genres = if (list == ListKind.ForYou) keys.genres else emptyList()
        return feeds.getOrPut(FeedKey(keys.sources, list, genres, keys.round)) {
            Feed(manager, feeding, list, genres, viewModelScope).also { it.more() }
        }
    }

    private val current = base
        .map { it.keys to it.feeding }
        .distinctUntilChanged { a, b -> a.first == b.first }
        .map { (keys, feeding) ->
            keys?.let {
                Feeds(
                    feedOf(it, ListKind.Popular, feeding),
                    feedOf(it, ListKind.Latest, feeding),
                    if (it.genres.isEmpty()) null else feedOf(it, ListKind.ForYou, feeding),
                )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val pages = current.flatMapLatest { f ->
        if (f == null) {
            val none = FeedPage(loading = false, ended = true)
            flowOf(Pages(none, none, null, emptyMap()))
        } else {
            combine(f.popular.state, f.latest.state, f.forYou?.state ?: flowOf(null), f.popular.details) { p, l, y, d ->
                // The spotlight asks for the details of its titles once their places are settled.
                if (p.settled) f.popular.detail(p.picks.take(SpotlightCount))
                Pages(p, l, y, d)
            }
        }
    }

    val state: StateFlow<DiscoverState> = combine(base, pages, updates.state) { now, page, pending ->
        now.state.copy(
            popular = page.popular,
            latest = page.latest,
            forYou = page.forYou,
            details = page.details,
            updates = pending.updates.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverState())

    init {
        viewModelScope.launch { kind.value = session.browseKind()?.takeIf { it >= 0 }?.let { Kind.fromCode(it) } }
    }

    fun onKind(value: Kind) {
        kind.value = value
        source.value = null
        viewModelScope.launch { session.setBrowseKind(value.code) }
    }

    // A source of the strip, or null for all of them mixed.
    fun onSource(id: String?) {
        source.value = id
    }

    // The next page of a list, as its row or the grid nears its end.
    fun onMore(list: ListKind) {
        val f = current.value ?: return
        when (list) {
            ListKind.Popular -> f.popular
            ListKind.Latest -> f.latest
            ListKind.ForYou -> f.forYou
        }?.more()
    }

    // Asks the sources again, forgetting the lists kept.
    fun onRefresh() {
        feeds.clear()
        round.value += 1
    }
}
