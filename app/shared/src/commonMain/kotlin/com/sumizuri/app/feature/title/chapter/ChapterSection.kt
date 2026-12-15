package com.sumizuri.app.feature.title.chapter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.ChapterFilter
import com.sumizuri.app.feature.title.ChapterItem
import com.sumizuri.app.feature.title.TitleCallbacks
import com.sumizuri.app.feature.title.TitleState
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.chapters_empty
import com.sumizuri.app.ui.kit.card.SoftGap
import org.jetbrains.compose.resources.stringResource

// The room under each part of the title page. The rows of the chapters touch, as they make one card.
internal val ItemGap = 6.dp

// The space between the groups at the top of a title page: the name, the story, the continue card with its actions, and the chapters. Inside a group the parts sit closer.
internal val GroupGap = 22.dp
internal val InGroupGap = 12.dp

// The width a chapter cell is counted at, and the widths a poster card and a wide card of a season are given, in dp.
private const val ChapterCell = 170
private const val SeasonCell = 220
private const val WideSeasonCell = 320

// The width a volume cover is given in a list by volume, so a row holds a few more covers than chapter cells.
private const val VolumeCell = 120

// One item of the chapters, with room kept free at its end when the page has a panel beside the chapters.
private fun LazyListScope.room(key: Any, endInset: Dp, content: @Composable () -> Unit) {
    item(key = key) { Box(Modifier.padding(end = endInset, bottom = ItemGap)) { content() } }
}

// The chapters of the page as items of a lazy list: the header, the notes about repeats and breaks, and then the rows or the cells of a grid. The end inset leaves room on the right for a panel that stands beside them.
internal fun LazyListScope.chapterSection(
    state: TitleState,
    calls: TitleCallbacks,
    model: ChapterListModel,
    columns: Int,
    endInset: Dp = 0.dp,
    onSeason: (String?) -> Unit = {},
    wideRows: Boolean = false,
) {
    val title = state.title ?: return
    room("chapters-header", endInset) { ChapterHeader(state, calls) }
    // A title with seasons shows them as cards first, and an open season shows the way back over its episodes.
    if (model.pickingSeason) {
        val wide = seasonsAreWide(model.seasons, title, state.seasonCovers)
        // A season card is bigger than a chapter cell, so a row holds fewer and the pictures can be seen.
        val perRow = maxOf(2, columns * ChapterCell / if (wide) WideSeasonCell else SeasonCell)
        itemsIndexed(model.seasons.chunked(perRow), key = { _, row -> "season-" + row.first().id }) { _, row ->
            SeasonRow(row, perRow, title, state.seasonCovers, wide, {
                onSeason(it.id)
            }, Modifier.padding(end = endInset, bottom = 8.dp))
        }
        return
    }
    model.openSeason?.let { group -> room("season-heading", endInset) { SeasonHeading(group) { onSeason(null) } } }
    // Only while repeats show, as a way to hide them. Once hidden they are not mentioned, and the menu brings them back.
    if (model.duplicates > 0 && !state.hideDuplicates) {
        room("chapters-duplicates", endInset) {
            DuplicatesBanner(model.duplicates, state.hideDuplicates, calls.onToggleDuplicates)
        }
    }
    if (state.grid && model.missing.isNotEmpty()) room("chapters-missing", endInset) { MissingSummary(model.missing) }
    // How many covers a row of a list by volume holds.
    val coversPerRow = maxOf(3, columns * ChapterCell / VolumeCell)
    if (state.chapters.isEmpty()) {
        room("chapters-empty", endInset) {
            when {
                // A list by volume that is still coming shows the shape of its covers, so the switch does not jump from bars to cards.
                state.loading -> ChapterSkeleton(covers = if (state.volumeSwitch == true) coversPerRow else 0)

                state.error == null -> Text(
                    stringResource(Res.string.chapters_empty),
                    Modifier.fillMaxWidth().padding(24.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
        return
    }
    if (model.shown.isEmpty() && state.filtering) {
        room("chapters-filtered", endInset) {
            FilteredEmpty {
                calls.onFilter(ChapterFilter())
                calls.onHideFacets(emptySet())
            }
        }
        return
    }
    // With pictures found for some episodes, every row and card has one, so they line up. An episode without its own takes the picture of its season or of the title.
    val standInOf: (ChapterItem) -> String? = { chapter ->
        chapter.seasonCoverUrl ?: chapter.season?.let(state.seasonCovers::get) ?: title.coverUrl
    }
    val artOf: (ChapterItem) -> String? = { chapter ->
        if (model.art.isEmpty()) null else model.art[chapter.key]?.url ?: standInOf(chapter)
    }
    // A list by volume with covers always shows them as a shelf of covers, as a volume is known by its cover.
    val shelf = state.volumeSwitch == true && model.art.isNotEmpty()
    if (state.grid || shelf) {
        val perRow = if (shelf) coversPerRow else columns
        val rows = model.shown.chunked(perRow)
        itemsIndexed(rows, key = { _, row -> row.first().key }) { _, row ->
            Row(
                Modifier.animateItem().fillMaxWidth().padding(end = endInset, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (chapter in row) {
                    val art = artOf(chapter)?.let { url -> remember(title, url) { title.copy(coverUrl = url) } }
                    if (art != null) {
                        EpisodeGridCell(
                            chapter,
                            art,
                            state.preview,
                            chapter.id == state.target?.id,
                            state.selecting,
                            chapter.id in state.selected,
                            calls.chapters,
                            Modifier.weight(1f),
                            calls.downloads?.let { RowDownload(state.downloads[chapter.id], it) },
                            model.art[chapter.key],
                            standInOf(chapter),
                            title.kind,
                        )
                        continue
                    }
                    ChapterGridCell(
                        chapter,
                        title.kind,
                        state.preview,
                        state.selecting,
                        chapter.id in state.selected,
                        calls.chapters,
                        Modifier.weight(1f),
                        calls.downloads?.let { RowDownload(state.downloads[chapter.id], it) },
                        pictures = state.gridPictures && !state.preview,
                    )
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    } else {
        itemsIndexed(model.shown, key = { _, chapter -> chapter.key }) { index, chapter ->
            // A small gap around each row, so every chapter is a card of its own.
            Column(Modifier.animateItem().padding(end = endInset, top = SoftGap / 2, bottom = SoftGap / 2)) {
                if (index == 0 && model.gaps.before.isNotEmpty()) GapMarker(model.gaps.before)
                // A season made of parts says where each part begins.
                if (model.openSeason?.merged == true && model.shown.getOrNull(index - 1)?.season != chapter.season) {
                    PartLabel(chapter.seasonName ?: chapter.season.orEmpty(), first = index == 0)
                }
                val picked = chapter.id in state.selected
                val art = artOf(chapter)?.let { url -> remember(title, url) { title.copy(coverUrl = url) } }
                // Picking has its own rows with pick boxes. Every other list uses one kind of row, so a phone and a computer look alike, and a phone can swipe a saved chapter.
                if (state.selecting) {
                    ChapterListRow(chapter, title.kind, state.preview, state.selecting, picked, calls.chapters)
                } else if (wideRows || state.preview) {
                    ChapterWideRow(
                        chapter,
                        title.kind,
                        state.preview,
                        chapter.id == state.target?.id,
                        calls.chapters,
                        calls.downloads?.let { RowDownload(state.downloads[chapter.id], it) },
                        art,
                        model.art[chapter.key],
                        standInOf(chapter),
                    )
                } else {
                    SwipeableChapterRow(
                        chapter,
                        title.kind,
                        chapter.id == state.target?.id,
                        calls.chapters,
                        calls.downloads?.let {
                            RowDownload(state.downloads[chapter.id], it)
                        },
                        art,
                        model.art[chapter.key],
                        standInOf(chapter),
                    )
                }
                model.gaps.after
                    .getOrNull(index)
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { GapMarker(it) }
            }
        }
    }
}

// The name of a part over its first episode, in a season shown as its parts together.
@Composable
private fun PartLabel(name: String, first: Boolean) {
    Text(
        name,
        Modifier.padding(start = 4.dp, top = if (first) 0.dp else 14.dp, bottom = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}
