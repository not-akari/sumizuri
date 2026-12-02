package com.sumizuri.app.feature.browse.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.all
import com.sumizuri.app.shared.resources.remove
import com.sumizuri.app.shared.resources.repo_copy_address
import com.sumizuri.app.shared.resources.repo_empty
import com.sumizuri.app.shared.resources.repo_install_all
import com.sumizuri.app.shared.resources.repo_filtered_empty
import com.sumizuri.app.shared.resources.repo_obsolete
import com.sumizuri.app.shared.resources.repo_obsolete_hint
import com.sumizuri.app.shared.resources.repo_search_hint
import com.sumizuri.app.shared.resources.repo_show_nsfw
import com.sumizuri.app.shared.resources.section_count
import com.sumizuri.app.ui.kit.card.SoftGap
import com.sumizuri.app.ui.kit.card.softCard
import com.sumizuri.app.ui.kit.chips.ChipRow
import com.sumizuri.app.ui.kit.chips.ChoiceChip
import com.sumizuri.app.ui.kit.chips.ToggleChip
import com.sumizuri.app.ui.kit.cover.SourceMark
import com.sumizuri.app.ui.kit.input.AppSearchBar
import com.sumizuri.app.ui.kit.page.LoadStatus
import com.sumizuri.app.ui.kit.page.PageGrid
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.TileWidth
import com.sumizuri.app.ui.kit.page.fullSpan
import com.sumizuri.app.ui.kit.page.readableLine
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.motion.entrance
import com.sumizuri.app.ui.text.languageName
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import com.sumizuri.app.ui.kit.page.HidingBarFrame
import com.sumizuri.app.ui.kit.card.SectionHead
import com.sumizuri.app.ui.kit.cover.SourceRing
import com.sumizuri.app.ui.kit.cover.rememberPlaceGlow
import org.jetbrains.compose.resources.pluralStringResource
import com.sumizuri.app.shared.resources.sources_count
import com.sumizuri.app.ui.kit.chips.FilterTabs
import com.sumizuri.app.ui.kit.page.ToolLine
import com.sumizuri.app.shared.resources.sources_update_all
import com.sumizuri.app.shared.resources.sources_updates_notice

// The sources one repo lists, under a heading for each language, with the kinds as tabs, a field that narrows them by name and the languages as chips, each tile with the one thing to do with it. Everything uses the whole width like Browse.
@Composable
fun RepoScreen(state: RepoState, actions: RepoActions) {
    val glow = rememberPlaceGlow()
    val kind = state.kind
    val groups = state.groups
    val updates = state.updates
    HidingBarFrame(top = {
        PageTopBar(state.repo.name, subtitle = state.repo.url, onBack = actions.onBack) {
            IconButton(
                actions.onCopyAddress,
            ) { Icon(Icons.Outlined.ContentCopy, stringResource(Res.string.repo_copy_address)) }
        }
    }) {
        // A tile here also holds a button, so it needs a little more room than a tile of Browse.
        PageGrid(
            Modifier.fillMaxSize(),
            gap = SoftGap + 2.dp,
            rowGap = SoftGap + 2.dp,
            columns = GridCells.Adaptive(TileWidth + 60.dp),
        ) {
            readableLine("status") { LoadStatus(false, state.error, actions.onLoad) }
            // While the repo is read, places in the shape of its tiles stand where they will be.
            if (state.loading && state.available.isEmpty()) {
                items(RepoPlaces, contentType = { "place" }) { RepoRowPlace(glow) }
            }
            if (state.available.isNotEmpty()) {
                fullSpan("chips") {
                    Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ToolLine(
                            field = {
                                AppSearchBar(state.query, actions.onQuery, stringResource(Res.string.repo_search_hint), it)
                            },
                            tabs = {
                                if (state.kinds.size > 1 && kind != null) {
                                    FilterTabs(state.kinds.map { it to stringResource(it.label) }, kind, actions.onKind)
                                }
                            },
                        ) {
                            if (state.hasNsfw) {
                                ToggleChip(stringResource(Res.string.repo_show_nsfw), state.showNsfw, {
                                    actions.onShowNsfw(!state.showNsfw)
                                })
                            }
                        }
                        // A repo with sources in several languages can be narrowed to one of them.
                        val languages = state.languages
                        if (languages.size > 1) {
                            // A wide window shows every language at once, a phone scrolls them sideways.
                            BoxWithConstraints { ChipRow(wrap = maxWidth >= 600.dp) {
                                ChoiceChip(
                                    stringResource(Res.string.all),
                                    state.language == null,
                                ) { actions.onLanguage(null) }
                                for (each in languages) {
                                    ChoiceChip(languageName(each), each == state.language) { actions.onLanguage(each) }
                                }
                            } }
                        }
                    }
                }
                if (updates.isNotEmpty()) {
                    fullSpan("updates") {
                        SectionHead(
                            pluralStringResource(Res.plurals.sources_updates_notice, updates.size, updates.size),
                            Modifier.animateItem(),
                            action = stringResource(Res.string.sources_update_all).takeIf { state.busy.isEmpty() },
                            onAction = actions.onUpdateAll,
                        )
                    }
                }
            }
            if (!state.loading && state.error == null && state.available.isEmpty()) {
                readableLine("empty") { Message(Res.string.repo_empty) }
            } else if (state.available.isNotEmpty() && groups.isEmpty()) {
                readableLine("filtered") { Message(Res.string.repo_filtered_empty) }
            }
            for (group in groups) {
                fullSpan("label:${group.language}") {
                    SectionHead(
                        languageName(group.language),
                        Modifier.animateItem().padding(bottom = 4.dp),
                        note = pluralStringResource(Res.plurals.sources_count, group.sources.size, group.sources.size),
                        action = stringResource(Res.string.repo_install_all)
                            .takeIf { group.sources.any { state.installed[it.id] == null } && state.busy.isEmpty() },
                        onAction = { actions.onInstallAll(group.sources) },
                    )
                }
                items(group.sources, key = { source -> "${group.language}:${source.id}" }) { source ->
                    val have = state.installed[source.id]
                    RepoSourceRow(
                        source,
                        have,
                        busy = source.id in state.busy || have?.id in state.busy,
                        onInstall = { actions.onInstall(source) },
                        onRemove = { have?.let { actions.onRemove(it.id, source.name) } },
                        modifier = Modifier.animateItem().entrance(),
                    )
                }
            }
            val obsolete = state.obsolete
            if (obsolete.isNotEmpty()) {
                fullSpan("label:obsolete") {
                    SectionHead(
                        stringResource(Res.string.repo_obsolete),
                        Modifier.animateItem().padding(bottom = 4.dp),
                        note = pluralStringResource(Res.plurals.sources_count, obsolete.size, obsolete.size),
                    )
                }
                items(obsolete, key = { have -> "obsolete:${have.id}" }) { have ->
                    SettingRow(
                        have.name,
                        modifier = Modifier.animateItem().entrance().softCard(),
                        subtitle = stringResource(Res.string.repo_obsolete_hint),
                        leading = { SourceRing(have.iconUrl, have.id, size = 34.dp) },
                        trailing = {
                            IconButton({
                                actions.onRemove(have.id, have.name)
                            }) { Icon(Icons.Outlined.DeleteOutline, stringResource(Res.string.remove)) }
                        },
                    )
                }
            }
        }
    }
}

// How many tiles stand in while a repo is read.
private const val RepoPlaces = 8

@Composable
private fun Message(text: StringResource) {
    Text(
        stringResource(text),
        Modifier.fillMaxWidth().padding(vertical = 32.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.outline,
        textAlign = TextAlign.Center,
    )
}
