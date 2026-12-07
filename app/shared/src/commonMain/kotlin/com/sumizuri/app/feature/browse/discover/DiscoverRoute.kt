package com.sumizuri.app.feature.browse.discover

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.feature.browse.extensions.rememberFolderMover
import com.sumizuri.app.feature.browse.manage.SourceCalls
import com.sumizuri.app.feature.browse.manage.SourceCare
import com.sumizuri.app.feature.browse.repo.RemoveSourceDialog
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource

@Composable
fun DiscoverRoute(
    onOpenSource: (InstalledSource) -> Unit,
    onOpenEntry: (InstalledSource, SourceEntry) -> Unit,
    onSearch: (Kind?) -> Unit,
    onManage: () -> Unit,
    onEditSource: (InstalledSource) -> Unit,
    onOpenSaved: (Long) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel {
        DiscoverViewModel(
            container.sources,
            container.library,
            container.manager,
            container.session,
            container.updates,
            container.browseLayouts,
            container.repos,
            container.showRules.rules,
        )
    }
    val care = viewModel { SourceCare(container.sources, container.manager, container.session, container.library) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val removing by care.removing.collectAsStateWithLifecycle()
    val moveToFolder = rememberFolderMover(container.session)
    // A link that asks to add a repo opens the repos page, which takes the link from there.
    val linkedRepo by AppLinks.addRepo.collectAsStateWithLifecycle()
    LaunchedEffect(linkedRepo) { if (linkedRepo != null) onManage() }
    val calls = remember(viewModel, care, onOpenSource, onOpenEntry, onSearch, onManage, onEditSource, onOpenSaved) {
        DiscoverCalls(
            viewModel::onKind,
            viewModel::onSource,
            viewModel::onMore,
            viewModel::onNeed,
            viewModel::onDetail,
            viewModel::onRefresh,
            onSearch,
            onManage,
            onOpenSource,
            onOpenEntry,
            onOpenSaved,
            LayoutCalls(viewModel::onSections, viewModel::onResetSections, viewModel::onCopySections, viewModel::onMix),
            SourceCalls(
                care::onPin,
                care::onEnabled,
                onEditSource,
                care::onRemove,
                onHide = viewModel::onHideSource,
                onMove = moveToFolder,
            ),
            viewModel::onHide,
            viewModel::onShowHidden,
        )
    }
    DiscoverScreen(state, calls)
    removing?.let { RemoveSourceDialog(it, care::onConfirmRemove, care::onCancelRemove) }
}
