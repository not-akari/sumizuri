package com.sumizuri.app.feature.profile.layouts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.blocks.ProfileBlocksRepository
import com.sumizuri.app.data.blocks.ProfilePreset
import com.sumizuri.app.data.blocks.ProfileTop
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.library.StatisticsRepository
import com.sumizuri.app.data.model.FeedItem
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.stats.ReadingStats
import com.sumizuri.app.data.profile.LocalProfiles
import com.sumizuri.app.data.profile.Profile
import com.sumizuri.app.data.profile.ProfileHost
import com.sumizuri.app.feature.profile.ShownBlock
import com.sumizuri.app.feature.profile.bannerCovers
import com.sumizuri.app.feature.profile.showBlocks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

// Each layout drawn with the reading of the person as it is now, so it can be seen before it is chosen.
class LayoutsState(
    val previews: Map<ProfilePreset, List<ShownBlock>> = emptyMap(),
    val stats: ReadingStats = ReadingStats(),
    val recent: List<FeedItem> = emptyList(),
    // The open profile and how many there are, for the top of the preview.
    val active: Profile? = null,
    val profileCount: Int = 0,
    // The titles read lately that have a cover, for the banner of the preview.
    val covers: List<Title> = emptyList(),
)

class LayoutsViewModel(
    host: ProfileHost,
    private val blocks: ProfileBlocksRepository,
    statistics: StatisticsRepository,
    library: LibraryRepository,
) : ViewModel() {
    val state: StateFlow<LayoutsState> = combine(
        host.state,
        statistics.reading,
        library.history,
    ) { registry, reading, history ->
        LayoutsState(
            ProfilePreset.entries.associateWith { showBlocks(it.layout(), reading) },
            reading.stats,
            history.distinctBy { it.title.id }.take(RecentCount),
            registry.active,
            registry.profiles.size,
            bannerCovers(history),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), LayoutsState())

    // Puts the layout with the chosen top in place of the blocks, then closes the page.
    fun onUse(preset: ProfilePreset, top: ProfileTop, done: () -> Unit) {
        viewModelScope.launch {
            blocks.save(preset.layout().copy(top = top.name))
            done()
        }
    }

    private companion object {
        const val RecentCount = 8
    }
}

@Composable
fun LayoutsRoute(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val profiles = LocalProfiles.current
    val viewModel = viewModel { LayoutsViewModel(profiles, container.blocks, container.statistics, container.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LayoutsScreen(state, onUse = { preset, top -> viewModel.onUse(preset, top, onBack) }, onBack = onBack)
}
