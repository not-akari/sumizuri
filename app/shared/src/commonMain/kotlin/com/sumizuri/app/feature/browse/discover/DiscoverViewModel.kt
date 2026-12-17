package com.sumizuri.app.feature.browse.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sumizuri.app.data.browse.BrowseLayouts
import com.sumizuri.app.data.browse.BrowseSection
import com.sumizuri.app.data.browse.DefaultMix
import com.sumizuri.app.data.browse.FolderKey
import com.sumizuri.app.data.browse.OwnFolder
import com.sumizuri.app.data.browse.SourceFolder
import com.sumizuri.app.data.browse.foldersOf
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.library.ShowRules
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.names
import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.data.sources.RepoRepository
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.data.sources.SourceUpdates
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

// How many lists are kept for going back, counting the ones on show, which are never let go.
private const val KeptFeeds = 40

// The folders of the strip. Sources only split by their repo stay one plain strip, so the strip shows folders once a category or a folder of the person holds some of them.
private fun stripFolders(strip: List<InstalledSource>, keep: Keeping, repos: Map<String, String>): List<SourceFolder> {
    val folders = foldersOf(strip, keep.own, keep.moved, repos).filter { it.sources.isNotEmpty() }
    return if (folders.any { it.key is FolderKey.Factory || it.key is FolderKey.Own }) folders else emptyList()
}

// The parts of the page with the list each of them shows, worked out from the choice and the parts saved for the kind.
private class Plan(val state: DiscoverState, val specs: Map<String, FeedSpec>)

// The pins, how many sources All mixes for each kind, the suggestions and sources hidden, and the folders of the person with where they moved each source.
private class Keeping(
    val pinned: Set<String>,
    val mixes: Map<Kind, Int>,
    val hidden: Set<String>,
    val hiddenSources: Set<String>,
    val own: List<OwnFolder>,
    val moved: Map<String, String>,
)

// The Browse page: a strip of the sources of a kind, the most used first with the pinned ones in front, and the parts the person laid out for the kind, each with a list of the sources, a list of the library, or the strip. The lists of the sources are made once for each key and kept, so going back to a choice shows them at once.
@OptIn(ExperimentalCoroutinesApi::class)
internal class DiscoverViewModel(
    sources: SourceRepository,
    library: LibraryRepository,
    private val manager: SourceManager,
    private val session: SessionRepository,
    updates: SourceUpdates,
    private val layouts: BrowseLayouts,
    repos: RepoRepository,
    showRules: Flow<ShowRules>,
) : ViewModel() {
    // How the seasons of one show are joined, as the lists are made. A change asks the sources again, so what is shown follows it.
    private val rules = showRules.stateIn(viewModelScope, SharingStarted.Eagerly, ShowRules())

    private val kind = MutableStateFlow<Kind?>(null)
    private val source = MutableStateFlow<String?>(null)
    private val round = MutableStateFlow(0)

    // The lists made so far, oldest first, so the oldest are let go once there are many.
    private val feeds = LinkedHashMap<String, Feed>()

    private val keeping = combine(
        combine(session.browsePinned(), layouts.mixes, ::Pair),
        session.hiddenSuggestions(),
        session.hiddenSources(),
        session.browseFolders(),
        session.browseFolderOf(),
    ) { (pinned, mixes), hidden, away, own, moved -> Keeping(pinned, mixes, hidden, away, own, moved) }

    // The strip and the mix of the kind on show. The library can hold thousands of titles, so this is worked out once, away from the screen, and shared, and picking a source in the strip does not work it out again.
    private val shelf = combine(
        sources.shown,
        library.library,
        kind,
        keeping,
        repos.repos,
    ) { installed, titles, picked, keep, added ->
        val pinned = keep.pinned
        val kinds = Kind.entries.filter { k -> installed.any { it.enabled && it.kind == k } }
        val shown = picked?.takeIf { it in kinds } ?: kinds.firstOrNull()
        val ofKind = titles.filter { it.kind == shown }
        val (away, strip) = shown
            ?.let { mostUsed(installed, ofKind, it, Int.MAX_VALUE) }
            .orEmpty()
            .sortedByDescending { it.id in pinned }
            .partition { it.id in keep.hiddenSources }
        val mix = shown?.let { keep.mixes[it] } ?: DefaultMix
        DiscoverState(
            loaded = true,
            kinds = kinds,
            kind = shown,
            strip = strip,
            pinned = pinned,
            mixing = mixOf(strip, pinned, ofKind.groupingBy { it.sourceId }.eachCount(), keep.hidden, mix),
            mixCount = mix,
            genres = shown?.let { topGenres(ofKind, it) }.orEmpty(),
            sourceCount = installed.count { it.enabled },
            hidden = keep.hidden,
            hiddenSources = away,
            folders = stripFolders(strip, keep, added.associate { it.url to it.name }),
        )
    }.flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    // The names of the library as they are compared, which only change with the library.
    private val owned = library.library
        .map { titles -> titles.flatMapTo(HashSet()) { title -> title.names.map(::sameName) } }
        .flowOn(Dispatchers.Default)

    private val base = combine(shelf, owned, source) { now, names, id ->
        now.copy(owned = names, chosen = id?.let { (now.strip + now.hiddenSources).firstOrNull { it.id == id } })
    }.shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    private val sections = shelf
        .map { it.kind }
        .distinctUntilChanged()
        .flatMapLatest { k -> if (k == null) flowOf(emptyList()) else layouts.sections(k) }

    private val plan = combine(base, sections, round) { now, parts, turn ->
        val feeding = now.chosen?.let { listOf(it) } ?: now.mixing
        val specs = parts
            .filter { !it.hidden }
            .mapNotNull { part ->
                val mixed = now.chosen == null
                specOf(part, now.strip, feeding, now.genres, turn, mixed, now.hiddenSources)?.let { part.id to it }
            }.toMap()
        Plan(now.copy(sections = parts, keys = specs.mapValues { it.value.key }), specs)
    }.flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    // The lists the parts show now, one for each key, made once and asked for their first page.
    private val current = plan
        .map { p -> p.specs.values.distinctBy { it.key } }
        .distinctUntilChanged { a, b -> a.map { it.key } == b.map { it.key } }
        .map { specs ->
            val now = specs.associate { spec ->
                spec.key to feeds.getOrPut(spec.key) {
                    // A list asks for its first page only once its part comes into sight, so the page starts with what is on screen and the rest follow as it scrolls.
                    Feed(
                        manager,
                        spec.sources,
                        spec.list,
                        spec.genres,
                        viewModelScope,
                        spec.query,
                        spec.reserve,
                        rules.value,
                    )
                }
            }
            // Going back to a choice shows its lists at once, but a long visit through many sources keeps only the newest lists.
            val extra = feeds.size - KeptFeeds
            if (extra > 0) {
                feeds.keys
                    .filter { it !in now }
                    .take(extra)
                    .forEach(feeds::remove)
            }
            now
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val pages = current.flatMapLatest { now ->
        if (now.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(now.map { (key, feed) -> feed.state.map { key to it } }) { it.toMap() }
        }
    }

    private val details = current.flatMapLatest { now ->
        if (now.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(now.values.map { it.details }) { all -> buildMap<String, SourceEntry> { all.forEach(::putAll) } }
        }
    }

    private val held = combine(shelf, library.library, library.readingTitles) { now, titles, (rows, _) ->
        val k = now.kind ?: return@combine emptyMap()
        heldOf(titles, rows.map { it.titleId }, k, now.strip.associate { it.id to it.name })
    }

    val state: StateFlow<DiscoverState> = combine(
        plan,
        pages,
        details,
        held,
        updates.state,
    ) { p, page, known, mine, pending ->
        p.state.copy(
            pages = page.mapValues { it.value.withoutHidden(p.state.hidden) },
            details = known,
            held = mine,
            updates = pending.updates.size,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), DiscoverState())

    init {
        viewModelScope.launch { rules.drop(1).collect { onRefresh() } }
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

    // The next page of a list, as its row or the end of the page comes near.
    fun onMore(key: String) {
        current.value[key]?.more()
    }

    // Asks for pages of a list until it holds this many titles, for a part that shows a set number.
    fun onNeed(key: String, count: Int) {
        val feed = current.value[key] ?: return
        val now = feed.state.value
        // Hidden suggestions are left out of the part, so only the ones it can show count.
        val hidden = state.value.hidden
        val shown = if (hidden.isEmpty()) now.picks.size else now.picks.count { it.key !in hidden }
        if (shown < count && !now.loading && !now.ended) feed.more()
    }

    // The full details of the titles of a spotlight.
    fun onDetail(key: String, picks: List<Pick>) {
        current.value[key]?.detail(picks)
    }

    // Hides one suggestion, which also counts against its source in All.
    fun onHide(pick: Pick) {
        viewModelScope.launch { session.setHiddenSuggestions(session.hiddenSuggestions().first() + pick.key) }
    }

    // Sends a source to Hidden, or brings it back.
    fun onHideSource(source: InstalledSource, hide: Boolean) {
        viewModelScope.launch {
            val now = session.hiddenSources().first()
            session.setHiddenSources(if (hide) now + source.id else now - source.id)
        }
    }

    // Shows every hidden suggestion again.
    fun onShowHidden() {
        viewModelScope.launch { session.setHiddenSuggestions(emptySet()) }
    }

    // Asks the sources again, forgetting the lists kept.
    fun onRefresh() {
        feeds.clear()
        round.value += 1
    }

    // Keeps the parts of the kind on show as the person laid them out.
    fun onSections(parts: List<BrowseSection>) {
        val k = state.value.kind ?: return
        viewModelScope.launch { layouts.save(k, parts) }
    }

    // Puts the parts of the kind back to the ones Browse came with.
    fun onResetSections() {
        val k = state.value.kind ?: return
        viewModelScope.launch { layouts.reset(k) }
    }

    // How many sources All mixes for the kind on show.
    fun onMix(count: Int) {
        val k = state.value.kind ?: return
        viewModelScope.launch { layouts.setMix(k, count) }
    }

    // Gives the kind on show the parts of another kind.
    fun onCopySections(from: Kind) {
        val k = state.value.kind ?: return
        if (from != k) viewModelScope.launch { layouts.copy(from, k) }
    }
}
