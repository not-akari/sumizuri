package com.sumizuri.app.feature.title

import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.sync.TitleSync
import com.sumizuri.app.source.model.SourceEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// The other list of a title page: its volumes, or the title its volumes belong to, with the quiet refresh of a list by volume that runs behind the chapters.
internal class TitleOtherList(
    private val titleId: Long,
    private val library: LibraryRepository,
    private val sync: TitleSync,
    private val freshForMs: Long,
) {
    private var otherId: Long? = null
    private var behind: Job? = null

    // True when this title is itself the list by volume of another saved title.
    var isVolumes = false

    // The id of the other list, saved out of the library the first time it is needed.
    suspend fun find(kind: Kind): Long? {
        otherId?.let { return it }
        val origin = library.origin(titleId) ?: return null
        if (isVolumes) return library.mainOfVolumes(origin.sourceId, origin.externalId)?.also { otherId = it }
        val volumesId = library.volumesIdOf(titleId).first() ?: return null
        val entry = SourceEntry(url = volumesId, title = library.nameOf(titleId))
        return (
            library.savedId(origin.sourceId, entry)
                ?: library.addFromSource(origin.sourceId, kind, entry, emptyList(), inLibrary = false)
            ).also { otherId = it }
    }

    // A list by volume made before is asked again behind the chapters, while the source still has the page at hand, so turning to it shows it at once and up to date.
    fun refreshBehind(scope: CoroutineScope, shown: () -> Long) {
        if (isVolumes) return
        behind = scope.launch {
            val origin = library.origin(titleId) ?: return@launch
            val volumesId = library.volumesIdOf(titleId).first() ?: return@launch
            val other = otherId
                ?: library.savedId(origin.sourceId, SourceEntry(url = volumesId, title = ""))?.also { otherId = it }
                ?: return@launch
            if (shown() == other || sync.isFresh(other, freshForMs)) return@launch
            sync.refresh(other)
        }
    }

    // The quiet refresh still running, so turning to the list waits for it instead of asking twice.
    fun running(): Job? = behind?.takeIf { it.isActive }
}
