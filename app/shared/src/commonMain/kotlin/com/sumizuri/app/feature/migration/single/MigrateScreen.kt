package com.sumizuri.app.feature.migration.single

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.Status
import com.sumizuri.app.data.text.statusFromText
import com.sumizuri.app.feature.browse.asTitle
import com.sumizuri.app.feature.migration.NameChips
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.all
import com.sumizuri.app.shared.resources.migrate_gone
import com.sumizuri.app.shared.resources.migrate_no_results
import com.sumizuri.app.shared.resources.migrate_no_sources
import com.sumizuri.app.shared.resources.migrate_none
import com.sumizuri.app.shared.resources.migrate_others
import com.sumizuri.app.shared.resources.migrate_same_name
import com.sumizuri.app.shared.resources.migrate_search_hint
import com.sumizuri.app.shared.resources.migrate_sources
import com.sumizuri.app.shared.resources.migrate_sources_change
import com.sumizuri.app.shared.resources.migrate_sources_count
import com.sumizuri.app.shared.resources.migrate_sources_done
import com.sumizuri.app.shared.resources.migrate_subtitle
import com.sumizuri.app.shared.resources.migrate_title
import com.sumizuri.app.shared.resources.title_in_library
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.art.InkCircularProgressIndicator
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.card.AppListRow
import com.sumizuri.app.ui.kit.card.AppSectionLabel
import com.sumizuri.app.ui.kit.cover.CoverArt
import com.sumizuri.app.ui.kit.cover.shownName
import com.sumizuri.app.ui.kit.input.AppSearchBar
import com.sumizuri.app.ui.kit.page.HidingBarFrame
import com.sumizuri.app.ui.kit.page.PageList
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.ReadableColumn
import com.sumizuri.app.ui.kit.setting.ChipsSetting
import com.sumizuri.app.ui.kit.text.NoteText
import org.jetbrains.compose.resources.stringResource

// Searches the installed sources of the same kind for a saved title, so it can move to the entry that is picked. The sources to search fold into one line until they are changed, so the results start near the top. The results that have the same name as the title are marked and come first, the sources that have one come before the rest, and the less alike results of a source open with a button.
@Composable
fun MigrateScreen(
    state: MigrateState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onToggleSource: (String) -> Unit,
    onChooseAll: (Boolean) -> Unit,
    onPick: (InstalledSource, SourceEntry) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    // The sources whose every result is shown.
    var opened by remember { mutableStateOf(emptySet<String>()) }
    ReadableColumn {
        val title = state.title
        HidingBarFrame(top = {
            PageTopBar(
                stringResource(Res.string.migrate_title),
                subtitle = if (title ==
                    null
                ) {
                    null
                } else {
                    stringResource(Res.string.migrate_subtitle, title.name, state.from)
                },
                onBack = onBack,
            )
        }) {
            // The sources by their best result.
            val ranked = state.results.sortedByDescending { it.hits.firstOrNull()?.fit ?: -1.0 }
            PageList(Modifier.fillMaxSize()) {
                if (state.loaded &&
                    title == null
                ) {
                    item { NoteText(stringResource(Res.string.migrate_gone), Modifier.padding(vertical = 4.dp)) }
                }
                if (state.loaded && title != null &&
                    state.candidates.isEmpty()
                ) {
                    item { NoteText(stringResource(Res.string.migrate_no_sources), Modifier.padding(vertical = 4.dp)) }
                }
                if (state.candidates.isNotEmpty()) {
                    item {
                        AppSearchBar(
                            state.query,
                            onQuery,
                            stringResource(Res.string.migrate_search_hint),
                            historyPlace = "migrate",
                        )
                    }
                    if (title != null) item { NameChips(title, state.query, onQuery) }
                    item {
                        if (choosing) {
                            Column {
                                ChipsSetting(
                                    title = stringResource(Res.string.migrate_sources),
                                    options = state.candidates.map { it.id to it.name },
                                    selected = state.chosen,
                                    onToggle = onToggleSource,
                                )
                                Row {
                                    InkTextButton({ onChooseAll(true) }) { Text(stringResource(Res.string.all)) }
                                    InkTextButton(
                                        { onChooseAll(false) },
                                    ) { Text(stringResource(Res.string.migrate_none)) }
                                    InkTextButton(
                                        { choosing = false },
                                    ) { Text(stringResource(Res.string.migrate_sources_done)) }
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(
                                        Res.string.migrate_sources_count,
                                        state.chosen.size,
                                        state.candidates.size,
                                    ),
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                InkTextButton(
                                    { choosing = true },
                                ) { Text(stringResource(Res.string.migrate_sources_change)) }
                            }
                        }
                    }
                }
                for (result in ranked) {
                    if (!result.loading && result.error == null && result.hits.isEmpty()) continue
                    item { AppSectionLabel(result.source.shownName()) }
                    if (result.loading) {
                        item {
                            InkCircularProgressIndicator(
                                Modifier.padding(8.dp).size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                    result.error?.let { message ->
                        item {
                            NoteText(
                                message,
                                Modifier.padding(vertical = 4.dp),
                                error = true,
                            )
                        }
                    }
                    val shown = if (result.source.id in opened) result.hits else result.first
                    items(shown.size) { index ->
                        val hit = shown[index]
                        val entry = hit.entry
                        AppListRow(
                            title = entry.title,
                            subtitle = entry.author?.takeIf { it.isNotBlank() }
                                ?: statusFromText(
                                    entry.status,
                                ).takeIf { it != Status.Unknown }?.let { stringResource(it.label) },
                            leading = {
                                CoverArt(
                                    entry.asTitle(result.source.kind, result.source.id),
                                    Modifier.width(44.dp),
                                    letterSize = 16,
                                )
                            },
                            trailing = when {
                                hit.saved -> ({ HitMark(stringResource(Res.string.title_in_library)) })
                                hit.sameName -> ({ HitMark(stringResource(Res.string.migrate_same_name)) })
                                else -> null
                            },
                            onClick = { onPick(result.source, entry) },
                        )
                    }
                    val more = result.hits.size - shown.size
                    if (more > 0) {
                        item {
                            InkTextButton({ opened = opened + result.source.id }) {
                                Text(stringResource(Res.string.migrate_others, more))
                            }
                        }
                    }
                }
                if (state.results.isNotEmpty() && !state.searching &&
                    state.results.all { it.hits.isEmpty() && it.error == null }
                ) {
                    item { NoteText(stringResource(Res.string.migrate_no_results), Modifier.padding(vertical = 4.dp)) }
                }
            }
        }
    }
}

// A small tinted mark on a result that has the same name as the title or is in the library already.
@Composable
private fun HitMark(text: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text,
        Modifier
            .clip(
                RoundedCornerShape(10.dp),
            ).background(colors.primary.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.primary,
    )
}
