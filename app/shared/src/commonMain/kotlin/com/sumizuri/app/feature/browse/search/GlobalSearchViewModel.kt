package com.sumizuri.app.feature.browse.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.library.recognize
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.SourceResult
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.valueOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.time.Duration.Companion.milliseconds

// How long the typing must pause before the sources are asked, and how many sources are asked at once.
private const val PauseMs = 500L
private const val AtOnce = 3

// Searches every installed source that is on for the words, of every kind or of one, a few sources at once, and shows each answer as it comes. The sources used last are asked first.
class GlobalSearchViewModel(
    initial: String,
    private val initialKind: Int?,
    private val sources: SourceRepository,
    private val manager: SourceManager,
    private val library: LibraryRepository,
) : ViewModel() {
    private val mutable = MutableStateFlow(GlobalSearchState(query = initial))
    val state: StateFlow<GlobalSearchState> = mutable

    private var job: Job? = null

    // The words the results shown are for, and the further pages being read for them, which are called off when the results change.
    private var searched = ""
    private var further = furtherScope()
    private var installed: List<InstalledSource> = emptyList()

    init {
        viewModelScope.launch {
            installed = sources.shown.first().filter { it.enabled }
            val kinds = Kind.entries.filter { kind -> installed.any { it.kind == kind } }
            // It starts in every kind, so manga, novels and anime are all found by one search, unless the page that opened it asked for one.
            mutable.update { it.copy(loaded = true, kinds = kinds, kind = initialKind?.let(Kind::fromCode)) }
            if (mutable.value.query.isNotBlank()) restart(0)
        }
    }

    fun onQuery(text: String) {
        mutable.update { it.copy(query = text) }
        restart(PauseMs)
    }

    // One kind, or null for every kind.
    fun onKind(kind: Kind?) {
        mutable.update { it.copy(kind = kind) }
        restart(0)
    }

    // The id of the title saved from this entry, so a saved one opens as itself and not as a preview.
    suspend fun savedId(source: InstalledSource, entry: SourceEntry): Long? =
        library.savedId(source.id, entry, moved = true)

    private fun furtherScope() =
        CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))

    private fun restart(delayMs: Long) {
        job?.cancel()
        job = viewModelScope.launch {
            delay(delayMs.milliseconds)
            val now = mutable.value
            val query = now.query.trim()
            further.cancel()
            further = furtherScope()
            val wanted = installed
                .filter {
                    now.kind == null || it.kind == now.kind
                }.sortedWith(compareByDescending<InstalledSource> { it.lastUsedAt }.thenBy { it.name.lowercase() })
            if (query.isEmpty() || wanted.isEmpty()) {
                mutable.update { it.copy(results = emptyList()) }
                return@launch
            }
            searched = query
            mutable.update { it.copy(results = wanted.map { source -> SourceResults(source) }) }
            val gate = Semaphore(AtOnce)
            coroutineScope {
                wanted.map { source -> async { gate.withPermit { settle(searchOne(source, query)) } } }.awaitAll()
            }
        }
    }

    private suspend fun searchOne(source: InstalledSource, query: String): SourceResults {
        val opened = when (val result = manager.open(source)) {
            is SourceResult.Err -> return SourceResults(source, loading = false, error = result.error.message)
            is SourceResult.Ok -> result.value
        }
        return when (val found = opened.search(query, 1)) {
            is SourceResult.Err -> SourceResults(source, loading = false, error = found.error.message)

            is SourceResult.Ok -> {
                val entries = found.value.distinctBy { it.url }
                SourceResults(
                    source,
                    entries,
                    savedOf(source, entries),
                    loading = false,
                    hasMore = entries.isNotEmpty(),
                )
            }
        }
    }

    private suspend fun savedOf(source: InstalledSource, entries: List<SourceEntry>): Set<String> {
        val inLibrary = library.savedKeys(source.id).first()
        return entries.map { it.url }.filterTo(HashSet()) { it in inLibrary } + library.recognize(source.id, entries)
    }

    // Adds the next page of one source to its row. A page with nothing new is the end of it.
    fun onMore(source: InstalledSource) {
        val now = mutable.value.results.firstOrNull { it.source.id == source.id } ?: return
        if (now.loading || now.loadingMore || !now.hasMore) return
        settle(now.copy(loadingMore = true))
        val query = searched
        further.launch {
            val found = manager
                .open(source)
                .valueOrNull()
                ?.search(query, now.page + 1)
                ?.valueOrNull()
                .orEmpty()
            val entries = (now.entries + found).distinctBy { it.url }
            settle(
                now.copy(
                    entries = entries,
                    saved = savedOf(source, entries),
                    page = now.page + 1,
                    hasMore = entries.size > now.entries.size,
                ),
            )
        }
    }

    private fun settle(result: SourceResults) = mutable.update { now ->
        now.copy(results = now.results.map { if (it.source.id == result.source.id) result else it })
    }
}
