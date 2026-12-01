package com.sumizuri.app.feature.browse.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.feature.browse.repo.RemovePrompt
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.repo.InstalledSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// What the menu of an installed source does: pin it, turn it off or on, and remove it, which asks first when saved titles came from it.
// Sources about to be removed together while saved titles still came from them.
internal class ManyRemove(val ids: List<String>, val titles: Int)

internal class SourceCare(
    private val sources: SourceRepository,
    private val manager: SourceManager,
    private val session: SessionRepository,
    private val library: LibraryRepository,
) : ViewModel() {
    private val asking = MutableStateFlow<RemovePrompt?>(null)
    val removing: StateFlow<RemovePrompt?> = asking

    // Many sources waiting for a yes before they are removed, with how many saved titles came from them.
    private val askingMany = MutableStateFlow<ManyRemove?>(null)
    val removingMany: StateFlow<ManyRemove?> = askingMany

    fun onPin(source: InstalledSource) {
        viewModelScope.launch {
            val now = session.browsePinned().first()
            session.setBrowsePinned(if (source.id in now) now - source.id else now + source.id)
        }
    }

    fun onEnabled(source: InstalledSource, enabled: Boolean) {
        viewModelScope.launch {
            if (!enabled) manager.close(source.id)
            sources.setEnabled(source.id, enabled)
        }
    }

    fun onRemove(source: InstalledSource) {
        viewModelScope.launch {
            val titles = library.countOf(source.id)
            if (titles == 0) remove(source.id) else asking.value = RemovePrompt(source.id, source.name, titles)
        }
    }

    fun onConfirmRemove() {
        val prompt = asking.value ?: return
        asking.value = null
        viewModelScope.launch { remove(prompt.id) }
    }

    fun onCancelRemove() = asking.update { null }

    // Pins all of these sources, or takes the pin off all of them.
    fun onPinMany(ids: Set<String>, pin: Boolean) {
        viewModelScope.launch {
            val now = session.browsePinned().first()
            session.setBrowsePinned(if (pin) now + ids else now - ids)
        }
    }

    fun onEnabledMany(picked: List<InstalledSource>, enabled: Boolean) {
        viewModelScope.launch {
            for (source in picked) {
                if (!enabled) manager.close(source.id)
                sources.setEnabled(source.id, enabled)
            }
        }
    }

    // Removes many sources at once, after one yes that says how many saved titles came from them all.
    fun onRemoveMany(picked: List<InstalledSource>) {
        viewModelScope.launch {
            val ids = picked.map { it.id }
            val titles = ids.sumOf { library.countOf(it) }
            if (titles == 0) ids.forEach { remove(it) } else askingMany.value = ManyRemove(ids, titles)
        }
    }

    fun onConfirmRemoveMany() {
        val prompt = askingMany.value ?: return
        askingMany.value = null
        viewModelScope.launch { prompt.ids.forEach { remove(it) } }
    }

    fun onCancelRemoveMany() = askingMany.update { null }

    private suspend fun remove(id: String) {
        manager.close(id)
        sources.remove(id)
        val pinned = session.browsePinned().first()
        if (id in pinned) session.setBrowsePinned(pinned - id)
    }
}
