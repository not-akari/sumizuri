package com.sumizuri.app.feature.browse.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.feature.browse.asTitle
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.all
import com.sumizuri.app.shared.resources.global_search_hint
import com.sumizuri.app.shared.resources.global_search_intro
import com.sumizuri.app.shared.resources.global_search_no_sources
import com.sumizuri.app.shared.resources.global_search_no_sources_kind
import com.sumizuri.app.shared.resources.global_search_none
import com.sumizuri.app.shared.resources.global_search_title
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.art.InkCircularProgressIndicator
import com.sumizuri.app.ui.kit.card.softCard
import com.sumizuri.app.ui.kit.chips.FilterTabs
import com.sumizuri.app.ui.kit.cover.CoverTile
import com.sumizuri.app.ui.kit.cover.SourceRing
import com.sumizuri.app.ui.kit.cover.shownName
import com.sumizuri.app.ui.kit.input.AppSearchBar
import com.sumizuri.app.ui.kit.input.SearchFocus
import com.sumizuri.app.ui.kit.page.EdgeRow
import com.sumizuri.app.ui.kit.page.FollowHidingBar
import com.sumizuri.app.ui.kit.page.HidingBarFrame
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.ReadableWidth
import com.sumizuri.app.ui.kit.page.hidingBarRoom
import com.sumizuri.app.ui.motion.entrance
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

// A cover in the rows of results is as wide as one in the rows of Browse.
private val CellWidth = 124.dp

// The next page of a source is read when this few covers are left in its row.
private const val MoreBefore = 4

// The search of every source: the field, which takes the keys at once while it is empty, the kinds as the tabs Browse has when there is more than one, and a row of covers for each source that runs to the edges of the window. The sources that found something come first, the ones still asking next, and the ones that found nothing or failed last, each on one quiet line.
@Composable
internal fun GlobalSearchScreen(
    state: GlobalSearchState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onKind: (Kind?) -> Unit,
    onMore: (InstalledSource) -> Unit,
    onOpen: (InstalledSource, SourceEntry) -> Unit,
) {
    // A page opened with a name to search shows its results, with no keyboard over them.
    LaunchedEffect(Unit) {
        if (state.query.isNotBlank()) return@LaunchedEffect
        delay(80.milliseconds)
        SearchFocus.request()
    }
    // Sorted only when an answer comes in, not on every key typed.
    val ordered = remember(state.results) {
        state.results.sortedBy { result ->
            when {
                result.entries.isNotEmpty() -> 0
                result.loading -> 1
                else -> 2
            }
        }
    }
    HidingBarFrame(top = { SearchTop(state, onBack, onQuery, onKind) }) {
        val results = rememberLazyListState()
        FollowHidingBar(results)
        LazyColumn(
            Modifier.fillMaxSize(),
            state = results,
            contentPadding = PaddingValues(
                start = PageGutter,
                end = PageGutter,
                top = 12.dp + hidingBarRoom(),
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (state.noSources) {
                item(key = "none") {
                    Note(
                        state.kind?.let {
                            stringResource(Res.string.global_search_no_sources_kind, stringResource(it.label))
                        } ?: stringResource(Res.string.global_search_no_sources),
                    )
                }
            } else if (state.query.isBlank()) {
                item(key = "intro") { Note(stringResource(Res.string.global_search_intro)) }
            }
            items(ordered, key = { it.source.id }) { result ->
                SourceSection(
                    result,
                    state.kind == null && state.kinds.size > 1,
                    onMore,
                    onOpen,
                    Modifier.animateItem(),
                )
            }
        }
    }
}

// The bar, the field and the kinds, which slide away together as the results scroll.
@Composable
private fun SearchTop(
    state: GlobalSearchState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onKind: (Kind?) -> Unit,
) {
    Column {
        PageTopBar(stringResource(Res.string.global_search_title), onBack = onBack)
        Column(
            Modifier.widthIn(max = ReadableWidth).padding(horizontal = PageGutter),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppSearchBar(state.query, onQuery, stringResource(Res.string.global_search_hint), historyPlace = "global")
            // Every kind at once, or one of them.
            if (state.kinds.size > 1) {
                val all = stringResource(Res.string.all)
                val tabs = listOf<Kind?>(null).plus(state.kinds).map {
                    it to
                        (it?.let { k -> stringResource(k.label) } ?: all)
                }
                FilterTabs(tabs, state.kind, onKind)
            }
        }
    }
}

// A quiet card with a mark of ink, for the start of a search and for when no source can search.
@Composable
private fun Note(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .entrance()
            .softCard()
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.TravelExplore, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Text(
            text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// The answer of one source: its round print and name, and its kind when every kind is searched, with a spinner while it is asked, then its covers, or a quiet line when it found nothing or could not be searched.
@Composable
private fun SourceSection(
    result: SourceResults,
    showKind: Boolean,
    onMore: (InstalledSource) -> Unit,
    onOpen: (InstalledSource, SourceEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val source = result.source
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SourceRing(source.iconUrl, source.id, size = 26.dp)
            Text(
                source.shownName(),
                Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showKind) {
                Text(
                    stringResource(source.kind.label),
                    Modifier
                        .background(
                            colors.primary.copy(alpha = 0.14f),
                            CircleShape,
                        ).padding(horizontal = 8.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                )
            }
            Spacer(Modifier.weight(1f))
            when {
                result.loading -> InkCircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)

                result.entries.isNotEmpty() -> Text(
                    if (result.hasMore) "${result.entries.size}+" else result.entries.size.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.outline,
                )

                else -> Text(
                    result.error ?: stringResource(Res.string.global_search_none),
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.error != null) colors.error else colors.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (result.entries.isNotEmpty()) {
            val row = rememberLazyListState()
            val nearEnd by remember(row, result.entries.size) {
                derivedStateOf {
                    (
                        row.layoutInfo.visibleItemsInfo
                            .lastOrNull()
                            ?.index ?: 0
                        ) >= result.entries.size - MoreBefore
                }
            }
            LaunchedEffect(nearEnd, result.page, result.hasMore) { if (nearEnd && result.hasMore) onMore(source) }
            EdgeRow(row, 12.dp) {
                items(result.entries, key = { it.url }) { entry ->
                    CoverTile(
                        remember(entry) { entry.asTitle(source.kind, source.id) },
                        onClick = { onOpen(source, entry) },
                        modifier = Modifier.width(CellWidth),
                        saved = entry.url in result.saved,
                    )
                }
                if (result.loadingMore) {
                    item(key = "more") {
                        Box(Modifier.width(CellWidth).padding(top = 72.dp), contentAlignment = Alignment.Center) {
                            InkCircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }
                }
            }
        }
    }
}
