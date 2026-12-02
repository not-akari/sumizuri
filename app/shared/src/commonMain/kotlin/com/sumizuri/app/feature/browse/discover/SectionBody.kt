package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.browse.BrowseSection
import com.sumizuri.app.data.browse.SectionContent
import com.sumizuri.app.data.browse.SectionStyle
import com.sumizuri.app.data.browse.fromSources
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_section_empty
import com.sumizuri.app.ui.kit.card.SectionHead
import com.sumizuri.app.ui.kit.cover.CoverBlock
import com.sumizuri.app.ui.kit.cover.CoverPlace
import com.sumizuri.app.ui.kit.cover.CoverTile
import com.sumizuri.app.ui.kit.cover.PlaceBlock
import com.sumizuri.app.ui.kit.cover.PlaceGroup
import com.sumizuri.app.ui.kit.cover.PlaceLine
import com.sumizuri.app.ui.kit.cover.TilePlace
import com.sumizuri.app.ui.kit.cover.rememberPlaceGlow
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

// How many titles an endless grid shows while the page is changed, so the parts under it stay in reach.
private const val EditGridCount = 12

// One part as the page draws it now: the list it shows, where in that list it starts, and its titles.
internal class Slice(
    val section: BrowseSection,
    val key: String?,
    val page: FeedPage?,
    val from: Int,
    val items: List<Shown>,
    // How many titles the part shows, or null when it takes the rest of its list.
    val count: Int?,
) {

    // Whether the part has nothing to show and never will this time.
    val empty: Boolean
        get() = section.content != SectionContent.Strip && items.isEmpty() &&
            (page == null || page.ended || (page.settled && !page.loading))
}

// What every part needs to draw itself: the page, its calls, the width inside the gutters, and the cells of the library.
internal class SectionPage(
    val state: DiscoverState,
    val calls: DiscoverCalls,
    val onOpen: (Shown) -> Unit,
    val width: Dp,
    val cell: Dp,
    val gap: Dp,
    val editing: Boolean,
    // What the strip keeps across choices.
    val strip: StripMemory,
)

// The parts in order with the titles each shows. Parts that show the same list go on from each other, so each takes the next titles of it. A list that a part holds is kept as the same list while it has the same titles, so the part is not drawn again for nothing.
internal fun slicesOf(state: DiscoverState, editing: Boolean, kept: MutableMap<String, List<Shown>>): List<Slice> {
    val used = HashMap<String, Int>()
    val shown = state.sections.filter { editing || !it.hidden }
    // Only the last part of a list may take the rest of it, so a part after an endless row still gets titles.
    val last = HashMap<String, String>()
    for (section in shown) state.keys[section.id]?.let { last[it] = section.id }
    return shown.map { section ->
        val key = state.keys[section.id]
        val endless = key == null || last[key] == section.id
        val count = section.shownCount()
            ?: (if (endless) null else section.style.restCount())
            ?: EditGridCount.takeIf { editing && section.style == SectionStyle.Grid }
        val page = key?.let { state.pages[it] }
        // A chart is numbered from the top, so it always starts at the first title, whatever the parts above it showed.
        val from = if (section.fromTop || section.style == SectionStyle.Chart) 0 else key?.let { used[it] } ?: 0
        val all: List<Shown> = when {
            section.content == SectionContent.Strip -> emptyList()

            section.content.fromSources -> page?.picks.orEmpty().drop(from).let { rest ->
                if (section.content == SectionContent.ForYou) rest.filter { it.name !in state.owned } else rest
            }

            else -> state.held[section.content].orEmpty()
        }
        // A part that starts at the top still moves the next part past what it shows, so that one does not repeat it.
        if (key != null) used[key] = maxOf(used[key] ?: 0, from + (count ?: Int.MAX_VALUE / 2))
        val items = count?.let { all.take(it) } ?: all
        val same = kept[section.id]?.takeIf { it == items } ?: items.also { kept[section.id] = it }
        Slice(section, key, page, from, same, count)
    }
}

// The items of one part on the page: its heading and its titles in the style it asks for. A part with nothing to show is left out, unless the page is being changed.
internal fun LazyListScope.sectionParts(slice: Slice, page: SectionPage) {
    val section = slice.section
    val id = section.id
    if (section.hidden) return
    if (slice.empty && !page.editing) return
    if (section.style != SectionStyle.Strip) {
        item(key = "head:$id") { SectionTitle(slice, page) }
    }
    if (slice.empty) {
        item(key = "empty:$id") {
            Text(
                stringResource(Res.string.browse_section_empty),
                Modifier.animateItem().padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        return
    }
    val state = page.state
    val showSource =
        section.showSource && (section.content.fromSources.not() || (section.source == null && state.chosen == null))
    when (section.style) {
        SectionStyle.Strip -> item(key = id) { SourceStrip(state, page.calls, page.strip) }

        SectionStyle.Spotlight -> item(key = id) {
            val picks = slice.items.filterIsInstance<Pick>()
            val settled = slice.page?.settled ?: true
            if (!settled) {
                SpotlightPlace()
            } else {
                LaunchedEffect(slice.key, picks) { slice.key?.let { page.calls.onDetail(it, picks) } }
                key(state.place) { Spotlight(picks, state.details, page.onOpen) }
            }
        }

        SectionStyle.Chart, SectionStyle.List -> item(key = id) {
            val numbers = section.style == SectionStyle.Chart
            // A chart waits for its places to settle, and a list for its first titles, with the shape of the part in their place.
            val unsettled = numbers && slice.page?.settled == false
            val coming = slice.items.isEmpty() && slice.page?.loading == true
            if (unsettled || coming) {
                ChartPlace(numbers)
            } else {
                RankChart(slice.items, slice.from + 1, state.owned, showSource, numbers, page.onOpen)
            }
        }

        SectionStyle.Row -> item(key = id) {
            val cover = cellOf(page, section).second
            CoverRow(slice.items, slice.page?.loading == true, state.owned, showSource, cover, page.onOpen) {
                if (slice.count == null) slice.key?.let(page.calls.onMore)
            }
        }

        SectionStyle.Grid -> gridLines(slice, page, showSource)
    }
}

// The heading of a part, which also asks for enough of its list for the count it shows.
@Composable
private fun SectionTitle(slice: Slice, page: SectionPage) {
    val key = slice.key
    val count = slice.count
    // The heading comes into sight first, so it asks for the list, and for enough of it for the count the part shows.
    if (key != null) {
        val need = slice.from + (count ?: 1)
        LaunchedEffect(key, need, slice.page?.picks?.size, slice.page?.loading) { page.calls.onNeed(key, need) }
    }
    val head = headOf(slice, page.state)
    SectionHead(
        head.title,
        Modifier.alpha(if (slice.section.hidden) 0.5f else 1f),
        note = head.note.takeIf { slice.section.showNote },
    )
}

// How many covers fit in a line of a part and how wide each is, from the cells of the library and the size the part asks for.
private fun cellOf(page: SectionPage, section: BrowseSection): Pair<Int, Dp> {
    val cell = page.cell * section.size.factor
    val columns = ceil(page.width / (cell + page.gap)).toInt().coerceAtLeast(1)
    return columns to (page.width - page.gap * (columns - 1)) / columns
}

// A grid as lines of covers, each line its own item so a long grid only draws what is in sight.
private fun LazyListScope.gridLines(slice: Slice, page: SectionPage, showSource: Boolean) {
    val (columns, cover) = cellOf(page, slice.section)
    val lines = slice.items.chunked(columns)
    val owned = page.state.owned
    items(
        lines.size,
        key = { "${slice.section.id}:${lines[it].first().key}" },
        contentType = { "cover-line" },
    ) { index ->
        Row(Modifier.animateItem().fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(page.gap)) {
            for (pick in lines[index]) SuggestionCover(pick, owned, showSource, page.onOpen, Modifier.width(cover))
            Spacer(Modifier.weight(1f))
        }
    }
    val feed = slice.page ?: return
    if (feed.loading) {
        item(key = "${slice.section.id}:places") {
            PlaceGroup {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(page.gap)) {
                    repeat(columns) { TilePlace(Modifier.width(cover)) }
                }
            }
        }
    }
    if (slice.count == null && feed.ended) {
        item(key = "${slice.section.id}:end") { FeedEnd(false, page.calls.onRefresh) }
    }
}
