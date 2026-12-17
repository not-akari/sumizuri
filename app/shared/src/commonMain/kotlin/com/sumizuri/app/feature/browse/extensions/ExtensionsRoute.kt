package com.sumizuri.app.feature.browse.extensions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.Repo
import com.sumizuri.app.data.sources.RepoMigration
import com.sumizuri.app.data.sources.SourceUpdate
import com.sumizuri.app.feature.browse.manage.SourceCalls
import com.sumizuri.app.feature.browse.manage.SourceCare
import com.sumizuri.app.feature.browse.repo.RemoveSourceDialog
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.input.rememberFilePicker
import com.sumizuri.app.data.model.Title
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// What the repos page can ask for.
@Immutable
internal class ReposCalls(
    val onBack: () -> Unit,
    val onOpenRepo: (Repo) -> Unit,
    val onOpenSource: (InstalledSource) -> Unit,
    val onAddRepo: () -> Unit,
    val onAddFile: () -> Unit,
    val onNewSource: () -> Unit,
    val onCheck: () -> Unit,
    val onUpdate: (SourceUpdate) -> Unit,
    val onUpdateAll: () -> Unit,
    val onRemoveRepo: (Repo) -> Unit,
    val onMoveRepo: (Repo) -> Unit,
    val source: SourceCalls,
    val bulk: BulkCalls,
    // The titles of the library with no source: linking them to the same source, moving them, and the page that lists each.
    val onLinkMissing: (List<Title>) -> Unit,
    val onStopLinking: () -> Unit,
    val onMigrate: (List<Long>) -> Unit,
    val onOpenMissing: () -> Unit,
)

// The page behind the button on Browse: the updates of the sources, the repos, the sources turned off, and the other ways to get a source.
@Composable
fun ReposRoute(
    onBack: () -> Unit,
    onOpenRepo: (Repo) -> Unit,
    onOpenSource: (InstalledSource) -> Unit,
    onNewExtension: () -> Unit,
    onEditSource: (InstalledSource) -> Unit,
    onMigrate: (List<Long>) -> Unit,
    onOpenMissing: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel {
        ExtensionsViewModel(
            container.repos,
            container.updates,
            SourceFileImporter(container.manager, container.sources),
            RepoMigration(container.manager.repos, container.sources, container.database),
        )
    }
    val care = viewModel { SourceCare(container.sources, container.manager, container.session, container.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val removing by care.removing.collectAsStateWithLifecycle()
    val installed by remember(container) { container.sources.shown }.collectAsStateWithLifecycle(emptyList())
    val pinned by remember(container) { container.session.browsePinned() }.collectAsStateWithLifecycle(emptySet())
    val missing by remember(container) { container.library.unreachableTitles() }.collectAsStateWithLifecycle(emptyList())
    val linking by container.matcher.linking.collectAsStateWithLifecycle()
    val removingMany by care.removingMany.collectAsStateWithLifecycle()
    val folders = rememberRepoFolders(container.session, installed)
    // A link that asks to add a repo fills the window of adding one, which still waits for the person to press Add.
    val linkedRepo by AppLinks.addRepo.collectAsStateWithLifecycle()
    LaunchedEffect(linkedRepo) {
        val address = linkedRepo ?: return@LaunchedEffect
        viewModel.onAddOpen()
        viewModel.onAddress(address)
        AppLinks.repoTaken()
    }
    val pickFile = rememberFilePicker(onPicked = viewModel::onImportPicked)
    // The titles of the library from these sources go to the page that moves titles, which says when there are none.
    val scope = rememberCoroutineScope()
    val migrateFrom: (Set<String>) -> Unit = remember(container, onMigrate) {
        { ids ->
            scope.launch {
                val titles = container.library.library.first().filter { it.inLibrary && it.sourceId in ids }
                if (titles.isNotEmpty()) onMigrate(titles.map { it.id })
            }
        }
    }
    val calls = remember(viewModel, care, onBack, onOpenRepo, onOpenSource, onNewExtension, onEditSource, pickFile, onMigrate, onOpenMissing) {
        ReposCalls(
            onBack = onBack,
            onOpenRepo = onOpenRepo,
            onOpenSource = onOpenSource,
            onAddRepo = viewModel::onAddOpen,
            onAddFile = pickFile,
            onNewSource = onNewExtension,
            onCheck = viewModel::onCheck,
            onUpdate = viewModel::onUpdate,
            onUpdateAll = viewModel::onUpdateAll,
            onRemoveRepo = viewModel::onRemoveAsk,
            onMoveRepo = viewModel::onMoveAsk,
            source = SourceCalls(
                care::onPin,
                care::onEnabled,
                onEditSource,
                care::onRemove,
                onMigrate = { migrateFrom(setOf(it.id)) },
                onMove = folders.onMove,
            ),
            bulk = BulkCalls(care::onPinMany, care::onEnabledMany, care::onRemoveMany, migrateFrom),
            onLinkMissing = container.matcher::linkAll,
            onStopLinking = container.matcher::stopLinking,
            onMigrate = onMigrate,
            onOpenMissing = onOpenMissing,
        )
    }
    ReposScreen(state, installed, pinned, missing, linking, calls, folders)
    state.adding?.let {
        AddRepoDialog(it, viewModel::onAddress, viewModel::onAddConfirm, viewModel::onAddDismiss)
    }
    state.removing?.let { RemoveRepoDialog(it, viewModel::onRemoveConfirm, viewModel::onRemoveDismiss) }
    state.importing?.let {
        ImportSourceDialog(
            it,
            viewModel::onImportName,
            viewModel::onImportKind,
            viewModel::onImportConfirm,
            viewModel::onImportDismiss,
        )
    }
    state.moving?.let { moving ->
        val others = state.repos.filter { it.url != moving.from.url }
        RepoMoveDialog(
            moving,
            others,
            viewModel::onMoveTarget,
            viewModel::onMoveRemoveOld,
            viewModel::onMoveConfirm,
            viewModel::onMoveDismiss,
        )
    }
    removing?.let { RemoveSourceDialog(it, care::onConfirmRemove, care::onCancelRemove) }
    removingMany?.let { ManyRemoveDialog(it, care::onConfirmRemoveMany, care::onCancelRemoveMany) }
}
