package com.sumizuri.app.feature.title

import com.sumizuri.app.data.model.names
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.feature.comments.CommentsTarget
import com.sumizuri.app.feature.downloads.EpisodeQualitySheet
import com.sumizuri.app.source.model.SourceCatalog
import com.sumizuri.app.source.repo.InstalledSource

@Composable
fun TitleRoute(titleId: Long, onBack: () -> Unit, onOpenChapter: (Long) -> Unit, onMigrate: (Long) -> Unit, onOpenComments: (CommentsTarget) -> Unit, onEdit: (Long) -> Unit, onOpenFeed: (InstalledSource, SourceCatalog) -> Unit) {
    val container = LocalAppContainer.current
    val viewModel = viewModel(key = "title_$titleId") {
        TitleViewModel(titleId, container.library, container.sync, container.sources, container.session, container.focus, container.manager, container.solver, container.libraryPrefs, container.downloads, container.autoDownloads, container.seasonCovers, container.settings, container.altNames)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val guard = rememberDuplicateGuard()
    // The episodes whose quality is being chosen.
    var choosing by remember { mutableStateOf<List<Long>?>(null) }
    val calls = remember(viewModel, onBack, onOpenChapter, onMigrate, onOpenComments, onEdit, onOpenFeed, guard) {
        TitleCallbacks(
            onBack = onBack,
            onRefresh = viewModel::onRefresh,
            onSolve = viewModel::onSolve,
            onMigrate = { onMigrate(titleId) },
            onEdit = { onEdit(titleId) },
            onEnableSource = viewModel::onEnableSource,
            onToggleSort = viewModel::onToggleSort,
            onToggleGrid = viewModel::onToggleGrid,
            onToggleGridPictures = viewModel::onToggleGridPictures,
            onToggleDuplicates = viewModel::onToggleDuplicates,
            onSort = viewModel::onSort,
            onFilter = viewModel::onFilter,
            onHideFacets = viewModel::onHideFacets,
            onSwitchVolumes = viewModel::onSwitchVolumes,
            // A title out of the library is checked for one of the same name before it goes back in. Taking one out needs no question.
            onToggleLibrary = {
                val title = viewModel.state.value.title
                if (title != null && !title.inLibrary) guard(title.names, title.kind, title.id, viewModel::onToggleLibrary) else viewModel.onToggleLibrary()
            },
            onToggleFavorite = viewModel::onToggleFavorite,
            onMarkAll = viewModel.chapters::onMarkAll,
            onComments = onOpenComments,
            onContinue = onOpenChapter,
            onSetFocus = viewModel::onSetFocus,
            onClearFocus = viewModel::onClearFocus,
            onOpenPerson = { viewModel.onOpenPerson(it, onOpenFeed) },
            chapters = ChapterCallbacks(onOpenChapter, viewModel.chapters::onToggleRead, viewModel.chapters::onToggleBookmark, viewModel.chapters::onSelect),
            selection = SelectionCallbacks(
                onClose = viewModel.chapters::onClearSelection,
                onSelectAll = viewModel.chapters::onSelectAll,
                onInvert = viewModel.chapters::onInvertSelection,
                onMarkRead = viewModel.chapters::onMarkSelected,
                onBookmark = viewModel.chapters::onBookmarkSelected,
                onMarkBelowRead = viewModel.chapters::onMarkBelowRead,
            ),
            downloads = DownloadCalls(
                onDownload = viewModel.chapters::onDownload,
                onRemove = viewModel.chapters::onRemoveDownload,
                onDownloadSelected = viewModel.chapters::onDownloadSelected,
                onRemoveSelected = viewModel.chapters::onRemoveSelectedDownloads,
                onDownloadAll = viewModel.chapters::onDownloadAll,
                onRemoveAll = viewModel.chapters::onRemoveAllDownloads,
                onChoose = { choosing = listOf(it) },
                onChooseSelected = { choosing = viewModel.chapters.pickedToSave() },
            ),
        )
    }
    TitleScreen(state, calls)
    choosing?.let { ids -> EpisodeQualitySheet(ids, { choosing = null }, viewModel.chapters::onClearSelection) }
}
