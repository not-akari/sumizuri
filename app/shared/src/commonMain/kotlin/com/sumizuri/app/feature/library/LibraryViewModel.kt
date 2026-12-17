package com.sumizuri.app.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sumizuri.app.core.flow.atMostEvery
import com.sumizuri.app.core.perf.timed
import com.sumizuri.app.data.library.CategoryRepository
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.library.youngestAge
import com.sumizuri.app.data.model.FeedItem
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Status
import com.sumizuri.app.data.model.library.Category
import com.sumizuri.app.data.model.library.LibraryEntry
import com.sumizuri.app.data.model.library.LibraryPrefs
import com.sumizuri.app.data.model.library.LibrarySection
import com.sumizuri.app.data.model.library.SortRule
import com.sumizuri.app.data.model.library.SourceBrief
import com.sumizuri.app.data.model.library.shelf.forKind
import com.sumizuri.app.data.settings.LibraryPrefsRepository
import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.data.sync.TitleSync
import com.sumizuri.app.data.sync.UpdateFailure
import com.sumizuri.app.data.sync.UpdateProgress
import com.sumizuri.app.feature.library.top.settled
import com.sumizuri.app.source.model.AgeLimit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

// The library is ordered again at most this often while its titles keep changing, as they do for each title a check for new chapters saves.
private const val ReorderGapMs = 500L

// What the page knows besides the library itself.
internal class Around(
    val sources: Map<String, SourceBrief>,
    val progress: UpdateProgress?,
    val failures: List<UpdateFailure>,
    val history: List<FeedItem>,
    val updates: List<FeedItem>,
    // How many titles the last check left unchecked because the connection was lost.
    val unchecked: Int,
)

// The choices and the shelves as they are now, with the titles of the library.
internal class Shown(
    val prefs: LibraryPrefs,
    val categories: List<Category>,
    val entries: List<LibraryEntry>,
    val hidesAdult: Boolean,
)

// What the person typed and picked on the page itself, which is not kept between runs, except the kind and the shelf a tab of one kind has open.
internal data class Look(
    val query: String = "",
    val kind: Kind? = null,
    val shelf: Long? = null,
    val onlyUnreachable: Boolean = false,
    // Whether the search looks in the whole library, until the words are cleared or another place is opened.
    val everywhere: Boolean = false,
    val selected: Set<Long> = emptySet(),
)

// The library: the titles the person saved, narrowed by kind, shelf, quick filters and a search, put in the order chosen, with the rows above them and the picking of titles for bulk actions. A tab of a split library shows only its own kind and keeps its own open shelf.
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val library: LibraryRepository,
    private val session: SessionRepository,
    private val prefsRepository: LibraryPrefsRepository,
    private val shelves: CategoryRepository,
    sources: SourceRepository,
    private val sync: TitleSync,
    private val only: Kind? = null,
) : ViewModel() {
    private val look = MutableStateFlow(Look())

    // The age each installed source is rated for, read when the sources change.
    private val sourceAges = sources.installed
        .map { list ->
            list.associate {
                it.id to it.youngestAge()
            }
        }.distinctUntilChanged()

    // A number for the random order, new each time the library is opened.
    private val seed = Random.nextLong()

    // The shelf that is open can order its titles in its own way, and then the times for that order are the ones to read.
    private val shown = combine(
        prefsRepository.prefs,
        shelves.categories,
        AgeLimit.changes,
        ::Triple,
    ).flatMapLatest { (saved, all, hideFrom) ->
        // While titles for older readers are hidden, the shelves marked 18+ go with the titles on them, and so does every title rated for that age.
        val adultShelves = if (hideFrom > 0) all.filter { it.adult }.map { it.id }.toSet() else emptySet()
        val categories = all.filterNot { it.id in adultShelves }
        val prefs = saved.settled(categories)
        val entries = library.entries(fieldsInUse(prefs, categories)).atMostEvery(ReorderGapMs)
        if (hideFrom <= 0) return@flatMapLatest entries.map { Shown(prefs, categories, it, hidesAdult = false) }
        combine(entries, sourceAges) { list, ages ->
            val kept = list.filter { entry ->
                entry.categories.none { it in adultShelves } &&
                    entry.title.youngestAge(ages[entry.title.sourceId] ?: 0) < hideFrom
            }
            Shown(prefs, categories, kept, hidesAdult = true)
        }
    }

    private val around =
        combine(
            sources.installed,
            sync.progress,
            combine(sync.failures, sync.unchecked, ::Pair),
            library.history,
            library.updates,
        ) { installed, progress, (failures, unchecked), history, updates ->
            Around(
                installed.associate { it.id to SourceBrief(it.name, it.lang) },
                progress,
                failures,
                history,
                updates,
                unchecked,
            )
        }

    val state: StateFlow<LibraryState> = combine(shown, around, look) { now, besides, typed ->
        timed("Library list") {
            build(now, besides, typed)
        }
    }
        // Filtering and ordering tens of thousands of titles must not take the time of the screen, so it is done off the main thread.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), LibraryState())

    init {
        viewModelScope.launch {
            val kind = only ?: session.libraryKind()?.let { code -> Kind.fromCode(code) }
            val shelf = only?.let { session.libraryShelf(it.code) }
            look.update { it.copy(kind = kind, shelf = shelf) }
        }
    }

    private val lister = LibraryLister(seed)

    private fun build(now: Shown, besides: Around, typed: Look): LibraryState {
        // Only the shelves made for the open kind show, with the ones for every kind.
        val categories = now.categories.forKind(typed.kind)
        val prefs = (if (only == null) now.prefs else now.prefs.copy(category = typed.shelf)).settled(categories)
        val entries = now.entries
        val rule = effectiveRule(prefs, typed.kind, categories.firstOrNull { it.id == prefs.category })
        val list = lister.listingFor(now, besides, typed, categories, prefs, rule)
        val here = list.here
        val picked = if (typed.selected.isEmpty()) emptyList() else entries.filter { it.title.id in typed.selected }
        // The shelves the picked titles can all go on: the ones for their kind, or for every kind when they are of several kinds.
        val pickedKinds = picked.map { it.title.kind }.toSet()
        val pickShelves = now.categories.filter { it.kind == null || pickedKinds.all { kind -> kind == it.kind } }
        return LibraryState(
            loaded = true,
            query = typed.query,
            kind = typed.kind,
            titles = list.titles,
            elsewhere = list.elsewhere,
            everywhere = list.everywhere,
            hidesAdult = now.hidesAdult,
            rule = rule,
            total = entries.size,
            unreachable = list.unreachable,
            onlyUnreachable = typed.onlyUnreachable && list.unreachable > 0,
            prefs = prefs,
            categories = categories,
            pickShelves = pickShelves,
            pickKind = pickedKinds.singleOrNull(),
            hasUncategorized = list.hasUncategorized,
            // A tab of one kind offers no other kinds.
            kinds = if (only == null) list.kinds else emptySet(),
            selected = typed.selected,
            selectedShelves = picked.flatMap { it.categories }.groupingBy { it }.eachCount(),
            progress = besides.progress,
            failures = besides.failures,
            unchecked = besides.unchecked,
            recent = libraryRowOf(besides.history, here, prefs.countOf(LibrarySection.Continue)),
            updates = libraryRowOf(besides.updates, here, prefs.countOf(LibrarySection.Updates)),
            history = libraryRowOf(besides.history, here, prefs.countOf(LibrarySection.History)),
            sources = besides.sources,
        )
    }

    // Checks the library for new chapters, or only the titles shown when a shelf is open.
    fun onUpdate() {
        val only = state.value
            .takeIf { it.prefs.category != null }
            ?.titles
            ?.map { it.id }
            ?.toSet()
        viewModelScope.launch { sync.refreshLibrary(only) }
    }

    fun onCancelUpdate() = sync.cancelRefresh()

    fun onDismissFailures() = sync.clearFailures()

    // The id of a title picked by chance from the ones shown, or null when there are none.
    fun randomTitle(): Long? = state.value.titles
        .randomOrNull()
        ?.id

    fun onQuery(text: String) = look.update { it.copy(query = text, everywhere = it.everywhere && text.isNotBlank()) }

    fun onSearchEverywhere() = look.update { it.copy(everywhere = true) }

    fun onKind(value: Kind?) {
        if (only != null) return
        look.update { it.copy(kind = value, everywhere = false) }
        viewModelScope.launch {
            session.setLibraryKind(value?.code)
            // A shelf of another kind that was open falls back to one this kind has.
            val visible = shelves.categories.first().forKind(value)
            prefsRepository.update { it.settled(visible) }
        }
    }

    fun onToggleUnreachable() {
        val next = !state.value.onlyUnreachable
        look.update { it.copy(onlyUnreachable = next) }
    }

    // Changes any of the choices about the look and the order, which are saved. A tab of one kind keeps the shelf it opens to itself, so each kind stays on its own shelf.
    fun onPrefs(change: (LibraryPrefs) -> LibraryPrefs) {
        val before = state.value.prefs
        val after = change(before)
        if (after.category != before.category || after.filters != before.filters) {
            look.update { it.copy(everywhere = false) }
        }
        if (only == null) {
            viewModelScope.launch { prefsRepository.update(change) }
            return
        }
        val shelf = after.category
        if (shelf != before.category) {
            look.update { it.copy(shelf = shelf) }
            viewModelScope.launch { session.setLibraryShelf(only.code, shelf) }
        }
        viewModelScope.launch { prefsRepository.update { change(it).copy(category = it.category) } }
    }

    // What the open shelf is ordered by and shows, with a null rule for the order of the library.
    fun onShelfRule(id: Long, rule: SortRule?, status: Status?) {
        viewModelScope.launch { shelves.setRule(id, rule, status) }
    }

    fun onSelect(id: Long) = look.update {
        it.copy(
            selected = if (id in
                it.selected
            ) {
                it.selected - id
            } else {
                it.selected + id
            },
        )
    }

    fun onClearSelection() = look.update { it.copy(selected = emptySet()) }

    // Picks every title shown, or none when all of them are picked already.
    fun onSelectAll() {
        val ids = state.value.titles
            .map { it.id }
            .toSet()
        look.update { it.copy(selected = if (it.selected == ids) emptySet() else ids) }
    }

    fun onInvertSelection() {
        val ids = state.value.titles
            .map { it.id }
            .toSet()
        look.update { it.copy(selected = ids - it.selected) }
    }

    fun onMarkRead(read: Boolean) {
        val ids = look.value.selected
        viewModelScope.launch {
            for (id in ids) library.setReadMany(id, library.chapterIds(id), read)
            onClearSelection()
        }
    }

    fun onFavorite(favorite: Boolean) {
        val ids = look.value.selected
        viewModelScope.launch {
            library.setFavorite(ids, favorite)
            onClearSelection()
        }
    }

    fun onRemove() {
        val ids = look.value.selected
        viewModelScope.launch {
            library.removeFromLibrary(ids)
            onClearSelection()
        }
    }

    // Puts the picked titles on the shelves to add and takes them off the shelves to remove.
    fun onShelves(add: Set<Long>, remove: Set<Long>) {
        val ids = look.value.selected
        viewModelScope.launch {
            shelves.change(ids, add, remove)
            onClearSelection()
        }
    }

    // Puts titles dragged onto a shelf there, and lets the picked ones go.
    fun onDropOnShelf(titles: Set<Long>, shelf: Long) {
        viewModelScope.launch {
            shelves.change(titles, setOf(shelf), emptySet())
            onClearSelection()
        }
    }

    // Makes a shelf, and gives its id so the dialog can tick it, or null when the name is not usable.
    suspend fun onCreateShelf(name: String): Long? = shelves.add(name, state.value.pickKind)
}
