package com.sumizuri.app.feature.migration

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer

// The page for moving many titles at once. The work lives in the session of the app, so it goes on while the page is left, and the ids say which titles to take, with none for the whole library.
@Composable
fun MigrationRoute(ids: List<Long>, onBack: () -> Unit, onOpenTitle: (Long) -> Unit) {
    val container = LocalAppContainer.current
    val session = container.migrations
    val state by session.state.collectAsStateWithLifecycle()
    val shelves by container.categories.categories.collectAsStateWithLifecycle(emptyList())
    // Whether the titles asked for are the ones in the state, which still holds the last ones as the page opens.
    var ready by remember(ids) { mutableStateOf(false) }
    LaunchedEffect(ids) {
        session.load(ids)
        ready = true
    }
    MigrationScreen(state, ready, shelves, session, onBack, onOpenTitle)
}
