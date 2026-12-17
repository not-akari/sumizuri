package com.sumizuri.app.feature.browse.extensions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.backup.LinkRun
import com.sumizuri.app.data.local.LocalSources
import com.sumizuri.app.data.model.Repo
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.feature.settings.system.AgeLimitButton
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_turned_off
import com.sumizuri.app.shared.resources.extensions_empty
import com.sumizuri.app.shared.resources.extensions_repos
import com.sumizuri.app.shared.resources.local_on_device
import com.sumizuri.app.shared.resources.repos_by_hand
import com.sumizuri.app.shared.resources.repos_find_source
import com.sumizuri.app.shared.resources.repos_get_sources
import com.sumizuri.app.shared.resources.repos_no_match
import com.sumizuri.app.shared.resources.repos_none_installed
import com.sumizuri.app.shared.resources.repos_off_hint
import com.sumizuri.app.shared.resources.repos_select
import com.sumizuri.app.shared.resources.selection_all
import com.sumizuri.app.shared.resources.sources_check
import com.sumizuri.app.shared.resources.sources_count
import com.sumizuri.app.shared.resources.sources_up_to_date
import com.sumizuri.app.shared.resources.sources_update_all
import com.sumizuri.app.shared.resources.sources_updates
import com.sumizuri.app.shared.resources.sources_updates_notice
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.repo.repoKey
import com.sumizuri.app.source.repo.repoPlaceOf
import com.sumizuri.app.ui.kit.art.InkCircularProgressIndicator
import com.sumizuri.app.ui.kit.card.SectionHead
import com.sumizuri.app.ui.kit.input.AppSearchBar
import com.sumizuri.app.ui.kit.page.HidingBarFrame
import com.sumizuri.app.ui.kit.page.PageList
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.ReadableWidth
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The sources under one heading: a repo with what was installed from it, or the ones added by hand or on the device.
private class Shelf(val key: String, val repo: Repo?, val sources: List<InstalledSource>)

// The repos page: a field that finds a source, the ways to get sources as big cards, then soft panels for the sources with a newer version, for the titles of the library that lost their source, for each repo with what was installed from it, for the ones added by hand or on the device, and for the ones turned off, each panel with its sources as tiles. A long press on a tile, or the button in the bar, starts picking sources, and a dock then acts on all the picked ones at once.
@Composable
internal fun ReposScreen(
    state: ExtensionsState,
    installed: List<InstalledSource>,
    pinned: Set<String>,
    missing: List<Title>,
    linking: LinkRun,
    calls: ReposCalls,
    folders: RepoFolders,
) {
    val updates = state.updates
    var query by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    val words = query.trim().lowercase()
    val shown = remember(installed, words) {
        if (words.isEmpty()) {
            installed
        } else {
            installed.filter {
                words in it.name.lowercase() ||
                    words in it.baseUrl.lowercase()
            }
        }
    }
    val shelves = remember(shown, state.repos, words) {
        shelvesOf(shown, state.repos).filter { words.isEmpty() || it.sources.isNotEmpty() }
    }
    // Worked out only when the folders show, and again only when the sources or the folders change.
    val inFolders = remember(shown, folders.on, folders.own, folders.moved) {
        if (folders.on) shownFolders(shown, folders) else emptyList()
    }
    val off = remember(shown) {
        shown.filter { !it.enabled && !LocalSources.isLocal(it.id) }.sortedBy { it.name.lowercase() }
    }
    val pick = PickTiles(
        on = picking,
        picked = picked,
        onStart = {
            picking = true
            picked = picked + it
        },
        onSet = { picked = it },
    )
    HidingBarFrame(top = { Bar(state, installed.any { it.repoUrl != null }, calls, folders) { picking = true } }) {
        PageList(gap = 14.dp) {
            item(key = "find") {
                AppSearchBar(
                    query,
                    { query = it },
                    stringResource(Res.string.repos_find_source),
                    Modifier.animateItem().widthIn(max = ReadableWidth),
                )
            }
            if (words.isEmpty() && !picking) {
                item(key = "ways") { WayCards(calls, Modifier.animateItem()) }
            }
            if (updates.updates.isNotEmpty() && words.isEmpty()) {
                item(key = "updates") {
                    Panel(Modifier.animateItem()) {
                        SectionHead(
                            stringResource(Res.string.sources_updates),
                            note = pluralStringResource(
                                Res.plurals.sources_updates_notice,
                                updates.updates.size,
                                updates.updates.size,
                            ),
                            action = stringResource(Res.string.sources_update_all).takeIf { updates.busy.isEmpty() },
                            onAction = calls.onUpdateAll,
                        )
                        TileGrid(updates.updates, { it.installedId }) { update, place ->
                            UpdateCard(update, update.installedId in updates.busy, calls, place)
                        }
                    }
                }
            }
            updates.problem?.let { problem ->
                item(key = "problem") {
                    Text(
                        problem,
                        Modifier.animateItem().padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if ((missing.isNotEmpty() || linking.checking != null) && words.isEmpty()) {
                item(key = "missing") { MissingPanel(missing, linking, calls, Modifier.animateItem()) }
            }
            if (state.loaded && state.repos.isEmpty() && words.isEmpty()) {
                item(key = "empty") {
                    SectionHead(
                        stringResource(Res.string.extensions_repos),
                        Modifier.animateItem(),
                        note = stringResource(Res.string.extensions_empty),
                    )
                }
            }
            if (words.isNotEmpty() && shown.isEmpty()) {
                item(key = "no-match") {
                    Text(
                        stringResource(Res.string.repos_no_match),
                        Modifier.animateItem().padding(vertical = 16.dp),
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            if (folders.on) folderShelves(inFolders, words.isNotEmpty(), pinned, folders, calls, pick)
            for (shelf in shelves) {
                // By folder, only the sources of the device keep their shelf, as they are in no folder.
                if (folders.on && shelf.key != DeviceShelf) continue
                item(key = "shelf:${shelf.key}") {
                    Panel(Modifier.animateItem()) {
                        ShelfHead(shelf, state.repos.size > 1, calls, pick)
                        if (shelf.sources.isEmpty()) {
                            Text(
                                stringResource(Res.string.repos_none_installed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline,
                            )
                        } else {
                            TileGrid(shelf.sources, { it.id }) { source, place ->
                                SourceTile(source, source.id in pinned, calls, place, pick)
                            }
                        }
                    }
                }
            }
            if (off.isNotEmpty()) {
                item(key = "off") {
                    Panel(Modifier.animateItem()) {
                        SectionHead(
                            stringResource(Res.string.browse_turned_off),
                            note = stringResource(Res.string.repos_off_hint),
                            action = stringResource(Res.string.selection_all).takeIf { picking },
                            onAction = { pick.all(off.map { it.id }) },
                        )
                        TileGrid(
                            off,
                            { it.id },
                        ) { source, place -> SourceTile(source, source.id in pinned, calls, place, pick) }
                    }
                }
            }
            // Room under the last panel so the dock never covers it.
            if (picking) item(key = "dock-room") { Spacer(Modifier.height(DockRoom)) }
        }
        AnimatedVisibility(
            picking,
            Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            SourcePickDock(picked, shown, pinned, updates, calls, {
                picked = it
                if (it.isEmpty()) picking = false
            })
        }
    }
}

// How much room the dock of picked sources takes at the foot of the page.
private val DockRoom = 140.dp

// The heading of a shelf: the repo with its site and how many came from it, a way to get more from it and its menu, or the name of the sources that came from no repo. While sources are picked, its way out picks all of the shelf.
@Composable
private fun ShelfHead(
    shelf: Shelf,
    canMove: Boolean,
    calls: ReposCalls,
    pick: PickTiles,
    modifier: Modifier = Modifier,
) {
    val count = pluralStringResource(Res.plurals.sources_count, shelf.sources.size, shelf.sources.size)
    val repo = shelf.repo
    val all = stringResource(Res.string.selection_all).takeIf { pick.on && shelf.sources.isNotEmpty() }
    val pickAll = { pick.all(shelf.sources.map { it.id }) }
    if (repo == null) {
        val title = if (shelf.key == DeviceShelf) Res.string.local_on_device else Res.string.repos_by_hand
        SectionHead(stringResource(title), modifier, note = count, action = all, onAction = pickAll)
        return
    }
    SectionHead(
        repo.name,
        modifier,
        note = if (shelf.sources.isEmpty()) repoPlaceOf(repo.url) else count + " · " + repoPlaceOf(repo.url),
        action = all ?: stringResource(Res.string.repos_get_sources),
        onAction = if (all != null) pickAll else ({ calls.onOpenRepo(repo) }),
    ) { RepoMenu(repo, canMove, calls) }
}

// The name of the page, what the last look for updates found, and the buttons that look again and add.
@Composable
private fun Bar(
    state: ExtensionsState,
    fromRepos: Boolean,
    calls: ReposCalls,
    folders: RepoFolders,
    onPick: () -> Unit,
) {
    val updates = state.updates
    val subtitle = when {
        updates.updates.isNotEmpty() -> pluralStringResource(
            Res.plurals.sources_updates_notice,
            updates.updates.size,
            updates.updates.size,
        )

        updates.checked && !updates.checking && fromRepos -> stringResource(Res.string.sources_up_to_date)

        else -> null
    }
    PageTopBar(stringResource(Res.string.extensions_repos), subtitle = subtitle, onBack = calls.onBack) {
        // Hides the sources for adults here and in the rest of Browse, with the titles for adults in the library.
        AgeLimitButton()
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (updates.checking) {
                InkCircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                IconButton(calls.onCheck) { Icon(Icons.Outlined.Refresh, stringResource(Res.string.sources_check)) }
            }
        }
        FolderSwitch(folders)
        IconButton(onPick) { Icon(Icons.Outlined.Checklist, stringResource(Res.string.repos_select)) }
        AddMenu(calls)
    }
}

private const val HandShelf = "hand"
private const val DeviceShelf = "device"

// The turned on sources under the repo they came from, in the order the repos were added, then the ones added by hand or from a repo that is gone, then the ones on the device. Each shelf is by name.
private fun shelvesOf(installed: List<InstalledSource>, repos: List<Repo>): List<Shelf> {
    val on = installed.filter { it.enabled }.sortedBy { it.name.lowercase() }
    val keys = repos.mapTo(HashSet()) { repoKey(it.url) }
    val byRepo = on.groupBy { source -> source.repoUrl?.let(::repoKey) }
    val hand = on.filter { !LocalSources.isLocal(it.id) && it.repoUrl?.let(::repoKey) !in keys }
    val device = on.filter { LocalSources.isLocal(it.id) }
    return buildList {
        for (repo in repos) add(Shelf("repo:${repo.url}", repo, byRepo[repoKey(repo.url)].orEmpty()))
        if (hand.isNotEmpty()) add(Shelf(HandShelf, null, hand))
        if (device.isNotEmpty()) add(Shelf(DeviceShelf, null, device))
    }
}
