package com.sumizuri.app.feature.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.ChapterPlace
import com.sumizuri.app.feature.comments.CommentsTarget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun ReaderRoute(
    chapterId: Long,
    onBack: () -> Unit,
    onOpenChapter: (Long) -> Unit,
    onOpenComments: (CommentsTarget) -> Unit,
    // What the opener already knows of the chapter, shown while the reader reads the rest.
    opening: ChapterPlace? = null,
    quiet: Boolean = false,
) {
    val container = LocalAppContainer.current
    val viewModel = viewModel(key = "reader_$chapterId") {
        ReaderViewModel(
            chapterId,
            container.library,
            container.reading,
            container.sources,
            container.manager,
            container.solver,
            container.downloads,
            container.autoDownloads,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(viewModel) { viewModel.open() }
    DisposableEffect(viewModel) { onDispose { viewModel.onLeave() } }
    val actions = remember(viewModel, container, scope, onBack, onOpenChapter, onOpenComments) {
        ReaderActions(
            onProgress = viewModel::onProgress,
            onRetry = viewModel::onRetry,
            onSolve = viewModel::onSolve,
            onOpenChapter = onOpenChapter,
            onBack = onBack,
            onAspects = viewModel::onAspects,
            onMode = viewModel::onMode,
            onDefaultMode = viewModel::onDefaultMode,
            onSettings = viewModel::onSettings,
            onTapZones = { layout, on ->
                scope.launch {
                    val current = container.controls.reader.first()
                    container.controls.setReader(current.withTapZonesEnabled(layout, on))
                }
            },
            onBookmark = viewModel::onBookmark,
            onSetCover = viewModel::onSetCover,
            onActive = viewModel::onActive,
            onNearEnd = viewModel::onNearEnd,
            onComments = onOpenComments,
        )
    }
    ReaderScreen(state, actions, opening, quiet)
}
