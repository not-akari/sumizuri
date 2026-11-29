package com.sumizuri.app.feature.browse.discover

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource

@Composable
fun DiscoverRoute(
    onOpenSource: (InstalledSource) -> Unit,
    onOpenEntry: (InstalledSource, SourceEntry) -> Unit,
    onSearch: (Kind?) -> Unit,
    onManage: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel {
        DiscoverViewModel(container.sources, container.library, container.manager, container.session, container.updates)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // A link that asks to add a repo opens the page that manages sources, which takes the link from there.
    val linkedRepo by AppLinks.addRepo.collectAsStateWithLifecycle()
    LaunchedEffect(linkedRepo) { if (linkedRepo != null) onManage() }
    val calls = remember(viewModel, onOpenSource, onOpenEntry, onSearch, onManage) {
        DiscoverCalls(
            viewModel::onKind,
            viewModel::onSource,
            viewModel::onMore,
            viewModel::onRefresh,
            onSearch,
            onManage,
            onOpenSource,
            onOpenEntry,
        )
    }
    DiscoverScreen(state, calls)
}
