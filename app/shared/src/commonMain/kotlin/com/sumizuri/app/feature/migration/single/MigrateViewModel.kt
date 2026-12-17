package com.sumizuri.app.feature.migration.single

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.backup.missingSourceName
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.migration.MigrationSubject
import com.sumizuri.app.data.migration.TitleMigration
import com.sumizuri.app.data.migration.rankedByName
import com.sumizuri.app.data.migration.searchNames
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.SourceResult
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.cover.localSourceName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.getString
import kotlin.time.Duration.Companion.milliseconds

private const val SearchDelayMs = 500L
private const val AtOnce = 3
private const val PerSource = 8

// How alike a name must be for the other names of the title not to be searched too.
private const val GoodFit = 0.6

// Next to a result that good, one less alike than this is another title and is left out.
private const val OtherTitle = 0.4

// Looks for a saved title in other sources, and moves it to the entry the person picks.
class MigrateViewModel(
    private val titleId: Long,
    private val library: LibraryRepository,
    private val sources: SourceRepository,
    private val manager: SourceManager,
    private val migration: TitleMigration,
) : ViewModel() {
    private val mutableState = MutableStateFlow(MigrateState())
    val state: StateFlow<MigrateState> = mutableState

    private var searchJob: Job? = null
    private var pickJob: Job? = null
    private var ownSourceId = ""
    private var ownUrl = ""
    private var subject: MigrationSubject? = null

    // The name the results on the page were searched with, so ticking one more source asks only that one.
    private var searched = ""

    init {
        viewModelScope.launch {
            val title = library.title(titleId).first()
            val origin = library.origin(titleId)
            val installed = sources.installed.first()
            subject = migration.subjectOf(titleId)
            ownSourceId = origin?.sourceId.orEmpty()
            ownUrl = origin?.externalId.orEmpty()
            val own = installed.firstOrNull { it.id == ownSourceId }
            val from = own?.let { source -> localSourceName(source.id)?.let { getString(it) } ?: source.name }
                ?: missingSourceName(ownSourceId)
            val candidates = installed.filter { it.enabled && it.kind == title?.kind }.sortedBy { it.name.lowercase() }
            mutableState.update {
                it.copy(
                    loaded = true,
                    title = title,
                    from = from,
                    query = title?.name.orEmpty(),
                    candidates = candidates,
                    chosen = candidates.map { source -> source.id }.toSet(),
                )
            }
            if (title != null) restart(0)
        }
    }

    fun onQuery(text: String) {
        mutableState.update { it.copy(query = text) }
        restart(SearchDelayMs)
    }

    fun onToggleSource(id: String) {
        mutableState.update { it.copy(chosen = if (id in it.chosen) it.chosen - id else it.chosen + id) }
        restart(SearchDelayMs)
    }

    fun onChooseAll(all: Boolean) {
        mutableState.update {
            it.copy(
                chosen = if (all) it.candidates.map { source -> source.id }.toSet() else emptySet(),
            )
        }
        restart(SearchDelayMs)
    }

    fun onToggleKeep() = mutableState.update { it.copy(keepOld = !it.keepOld) }

    // Reads the chapters of the entry, only so the person can see what would carry over before they agree.
    fun onPick(source: InstalledSource, entry: SourceEntry) {
        pickJob?.cancel()
        mutableState.update { it.copy(picked = MigrateChoice(source, entry), problem = null) }
        pickJob = viewModelScope.launch {
            val opened = when (val result = manager.open(source)) {
                is SourceResult.Err -> return@launch failPick(result.error.message)
                is SourceResult.Ok -> result.value
            }
            when (val result = opened.chapters(entry)) {
                is SourceResult.Err -> failPick(result.error.message)

                is SourceResult.Ok -> {
                    val plan = migration.plan(titleId, result.value)
                    val joins = library.libraryId(source.id, entry).let { it != null && it != titleId }
                    mutableState.update { it.copy(picked = it.picked?.copy(plan = plan, joins = joins)) }
                }
            }
        }
    }

    fun onDismissPick() {
        pickJob?.cancel()
        mutableState.update { it.copy(picked = null) }
    }

    // Moves the title, then tells the caller the id of the title to open.
    fun onConfirm(onMoved: (Long) -> Unit) {
        val now = mutableState.value
        val choice = now.picked ?: return
        if (now.working || choice.plan == null) return
        mutableState.update { it.copy(working = true, problem = null) }
        viewModelScope.launch {
            try {
                // The chapters read for the plan are not written: the title brings its marked chapters, and the page of the title that opens next asks the source for its chapters and details.
                val id = migration.migrate(
                    titleId,
                    choice.source.id,
                    choice.source.kind,
                    choice.entry,
                    null,
                    now.keepOld,
                )
                AppLog.info("migrate", "title $titleId moved to ${choice.source.id} as title $id")
                onMoved(id)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                AppLog.error("migrate", "title $titleId could not be moved", error)
                mutableState.update { it.copy(working = false, problem = error.message.orEmpty()) }
            }
        }
    }

    private fun failPick(message: String) = mutableState.update { it.copy(picked = it.picked?.copy(error = message)) }

    // Searches every ticked source for the name, a few at a time, and shows each answer as it comes.
    private fun restart(delayMs: Long) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(delayMs.milliseconds)
            val now = mutableState.value
            val query = now.query.trim()
            val wanted = now.candidates.filter { it.id in now.chosen }
            if (query.isEmpty() || wanted.isEmpty()) {
                mutableState.update { it.copy(results = emptyList()) }
                return@launch
            }
            val kept = if (query == searched) now.results.filter { !it.loading && it.error == null } else emptyList()
            val before = kept.associateBy { it.source.id }
            searched = query
            mutableState.update {
                it.copy(
                    results = wanted.map { source -> before[source.id] ?: MigrateResult(source) },
                )
            }
            val gate = Semaphore(AtOnce)
            coroutineScope {
                val asked = wanted.filter { it.id !in before }
                asked.map { source -> async { gate.withPermit { settle(searchOne(source, query)) } } }.awaitAll()
            }
        }
    }

    private suspend fun searchOne(source: InstalledSource, query: String): MigrateResult {
        val opened = when (val result = manager.open(source)) {
            is SourceResult.Err -> return MigrateResult(source, loading = false, error = result.error.message)
            is SourceResult.Ok -> result.value
        }
        val title = mutableState.value.title ?: return MigrateResult(source, loading = false)
        // The name of the title is tried as the move of many titles does, with its other names when it finds nothing close. A name that was typed is searched as it is.
        val known = subject?.takeIf { query == title.name }
        val queries = known?.let { searchNames(it, shorter = true) } ?: listOf(query)
        val found = LinkedHashMap<String, SourceEntry>()
        var failure: String? = null
        for (name in queries) {
            when (val answer = opened.search(name, 1)) {
                is SourceResult.Err -> {
                    failure = answer.error.message
                    break
                }

                is SourceResult.Ok -> for (entry in answer.value) if (entry.url !in found) found[entry.url] = entry
            }
            if (rankedByName(found.values, title, query).any { it.second >= GoodFit }) break
        }
        if (found.isEmpty() && failure != null) return MigrateResult(source, loading = false, error = failure)
        val hits = rankedByName(found.values.filterNot { source.id == ownSourceId && it.url == ownUrl }, title, query)
        val sure = known != null && hits.isNotEmpty() && hits.first().second >= GoodFit
        val shown = if (sure) hits.filter { it.second >= OtherTitle } else hits
        val results = shown.take(PerSource).map { (entry, fit) ->
            MigrateHit(entry, fit, library.libraryId(source.id, entry).let { it != null && it != titleId })
        }
        return MigrateResult(source, results, loading = false)
    }

    private fun settle(result: MigrateResult) = mutableState.update { now ->
        now.copy(results = now.results.map { if (it.source.id == result.source.id) result else it })
    }
}
