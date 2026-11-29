package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.feature.lists.libraryGrid
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_for_you
import com.sumizuri.app.shared.resources.browse_for_you_hint
import com.sumizuri.app.shared.resources.browse_from
import com.sumizuri.app.shared.resources.browse_latest
import com.sumizuri.app.shared.resources.browse_manage
import com.sumizuri.app.shared.resources.browse_more
import com.sumizuri.app.shared.resources.browse_popular
import com.sumizuri.app.shared.resources.browse_popular_on
import com.sumizuri.app.shared.resources.browse_refresh
import com.sumizuri.app.shared.resources.browse_see_all
import com.sumizuri.app.shared.resources.browse_title
import com.sumizuri.app.shared.resources.browse_top
import com.sumizuri.app.shared.resources.global_search_title
import com.sumizuri.app.shared.resources.sources_count
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.chips.FilterTabs
import com.sumizuri.app.ui.kit.cover.CoverTile
import com.sumizuri.app.ui.kit.page.HidingBarFrame
import com.sumizuri.app.ui.kit.page.PageGrid
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.ReadableColumn
import com.sumizuri.app.ui.kit.page.fullSpan
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// What the Browse page can ask for.
internal class DiscoverCalls(
    val onKind: (Kind) -> Unit,
    val onSource: (String?) -> Unit,
    val onMore: (ListKind) -> Unit,
    val onRefresh: () -> Unit,
    val onSearch: (Kind?) -> Unit,
    val onManage: () -> Unit,
    val onOpenSource: (InstalledSource) -> Unit,
    val onOpenEntry: (InstalledSource, SourceEntry) -> Unit,
)

// The widest the page grows before it is centered, as the other pages of covers.
private val PageWidth = 1100.dp

// How close to the end of the page more popular titles are asked for, and how many the ranks hold after the spotlight.
private const val MoreWithin = 8
private const val Ranked = 15

// Browse: a tab for each kind, a strip of its sources with all of them in front, then for the choice a spotlight of the top popular titles, the ranks after them, rows of the latest and of the ones for the person, and more popular titles that page in as the page scrolls. Managing repos and sources is a page of its own behind the bar.
@Composable
internal fun DiscoverScreen(state: DiscoverState, calls: DiscoverCalls) {
    ReadableColumn(PageWidth) {
        val kind = state.kind
        if (kind == null) {
            Column(Modifier.fillMaxSize()) {
                TopBar(state, calls)
                if (state.loaded) NoSources(calls.onManage, Modifier.padding(top = 8.dp))
            }
            return@ReadableColumn
        }
        // Each choice has its own place on the page, so a new choice starts at its top.
        val grid = key(state.place) { rememberLazyGridState() }
        HidingBarFrame(top = { TopBar(state, calls) }) {
            val look = libraryGrid()
            val latest by rememberUpdatedState(calls.onMore)
            LaunchedEffect(grid) {
                // The count is part of what is watched, so a page that is still near its end after more came asks again.
                snapshotFlow {
                    val info = grid.layoutInfo
                    val near = (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - MoreWithin
                    near to info.totalItemsCount
                }.distinctUntilChanged().collect { (near, _) -> if (near) latest(ListKind.Popular) }
            }
            PageGrid(
                Modifier.fillMaxSize(),
                maxCell = look.cellWidth.dp,
                state = grid,
                gap = look.gridGap.dp,
            ) {
                if (state.kinds.size > 1) {
                    fullSpan(
                        "tabs",
                    ) { FilterTabs(state.kinds.map { it to stringResource(it.label) }, kind, calls.onKind) }
                }
                fullSpan("strip") { SourceStrip(state, calls) }
                popularParts(state, calls)
                rowParts(state, calls)
                moreParts(state, calls)
            }
        }
    }
}

// The bar of the page: its name, how many sources there are, and the ways to search, ask again and manage the sources.
@Composable
private fun TopBar(state: DiscoverState, calls: DiscoverCalls) {
    PageTopBar(
        stringResource(Res.string.browse_title),
        subtitle = if (state.loaded) {
            pluralStringResource(
                Res.plurals.sources_count,
                state.sourceCount,
                state.sourceCount,
            )
        } else {
            null
        },
    ) {
        if (state.sourceCount > 0) {
            IconButton({
                calls.onSearch(state.kind)
            }) { Icon(Icons.Outlined.Search, stringResource(Res.string.global_search_title)) }
            IconButton(
                calls.onRefresh,
            ) { Icon(Icons.Outlined.Refresh, stringResource(Res.string.browse_refresh)) }
        }
        IconButton(calls.onManage) {
            BadgedBox(badge = { if (state.updates > 0) Badge() }) {
                Icon(Icons.Outlined.Extension, stringResource(Res.string.browse_manage))
            }
        }
    }
}

private fun open(calls: DiscoverCalls): (Pick) -> Unit = { calls.onOpenEntry(it.source, it.entry) }

// The spotlight and the ranks after it, which wait until their places are settled.
private fun LazyGridScope.popularParts(state: DiscoverState, calls: DiscoverCalls) {
    val popular = state.popular
    val chosen = state.chosen
    fullSpan("popular-head") {
        SectionHead(
            if (chosen ==
                null
            ) {
                stringResource(Res.string.browse_popular)
            } else {
                stringResource(Res.string.browse_popular_on, chosen.name)
            },
            note = if (chosen ==
                null
            ) {
                stringResource(Res.string.browse_from, state.mixing.joinToString { it.name })
            } else {
                null
            },
            action = chosen?.let { stringResource(Res.string.browse_see_all) },
            onAction = { chosen?.let(calls.onOpenSource) },
        )
    }
    when {
        !popular.settled -> fullSpan("spotlight-place") { SpotlightPlace() }

        popular.picks.isEmpty() -> fullSpan("popular-empty") { FeedEnd(true, calls.onRefresh) }

        else -> fullSpan("spotlight") {
            key(state.place) { Spotlight(popular.picks.take(SpotlightCount), state.details, open(calls)) }
        }
    }
    val ranked = if (popular.settled) popular.picks.drop(SpotlightCount).take(Ranked) else emptyList()
    if (ranked.isNotEmpty()) {
        fullSpan("top-head") { SectionHead(stringResource(Res.string.browse_top)) }
        fullSpan("top") { RankChart(ranked, SpotlightCount + 1, state.owned, chosen == null, open(calls)) }
    }
}

// The rows of the latest and of the ones for the person, left out once they come back empty.
private fun LazyGridScope.rowParts(state: DiscoverState, calls: DiscoverCalls) {
    val mixed = state.chosen == null
    val latest = state.latest
    if (!(latest.ended && latest.picks.isEmpty())) {
        fullSpan("latest-head") { SectionHead(stringResource(Res.string.browse_latest)) }
        fullSpan("latest") {
            CoverRow(latest.picks, latest.loading, state.owned, mixed, open(calls)) { calls.onMore(ListKind.Latest) }
        }
    }
    val forYou = state.forYou ?: return
    val picks = forYou.picks.filter { it.name !in state.owned }
    if (forYou.ended && picks.isEmpty()) return
    fullSpan("for-you-head") {
        SectionHead(
            stringResource(Res.string.browse_for_you),
            note = stringResource(Res.string.browse_for_you_hint, state.genres.joinToString(" and ")),
        )
    }
    fullSpan("for-you") {
        CoverRow(picks, forYou.loading, state.owned, mixed, open(calls)) { calls.onMore(ListKind.ForYou) }
    }
}

// The popular titles after the ranks, as a grid that pages in at the end of the page.
private fun LazyGridScope.moreParts(state: DiscoverState, calls: DiscoverCalls) {
    val popular = state.popular
    if (!popular.settled) return
    val more = popular.picks.drop(SpotlightCount + Ranked)
    if (more.isEmpty() && !popular.loading) return
    fullSpan("more-head") { SectionHead(stringResource(Res.string.browse_more)) }
    items(more, key = { it.key }) { pick ->
        Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CoverTile(pick.title, { open(calls)(pick) }, saved = pick.name in state.owned, showUnread = false)
            if (state.chosen == null) SourceLabel(pick)
        }
    }
    // The places have no key, so covers that arrive in front of them do not move the grid.
    if (popular.loading) items(3) { CoverPlace() }
    if (popular.ended) fullSpan("end") { FeedEnd(false, calls.onRefresh) }
}
