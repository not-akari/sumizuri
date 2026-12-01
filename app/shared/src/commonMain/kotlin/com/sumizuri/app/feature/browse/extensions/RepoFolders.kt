package com.sumizuri.app.feature.browse.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.browse.FolderKey
import com.sumizuri.app.data.browse.OwnFolder
import com.sumizuri.app.data.browse.SourceFolder
import com.sumizuri.app.data.browse.addBrowseFolder
import com.sumizuri.app.data.browse.folderOf
import com.sumizuri.app.data.browse.foldersOf
import com.sumizuri.app.data.browse.moveSource
import com.sumizuri.app.data.browse.renameBrowseFolder
import com.sumizuri.app.data.browse.text
import com.sumizuri.app.data.browse.withoutFolder
import com.sumizuri.app.data.local.LocalSources
import com.sumizuri.app.data.net.siteNameOf
import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_by_folder
import com.sumizuri.app.shared.resources.browse_by_repo
import com.sumizuri.app.shared.resources.browse_folders
import com.sumizuri.app.shared.resources.folder_back
import com.sumizuri.app.shared.resources.folder_none
import com.sumizuri.app.shared.resources.selection_all
import com.sumizuri.app.shared.resources.sources_count
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.repo.categoryOf
import com.sumizuri.app.ui.kit.card.SectionHead
import com.sumizuri.app.ui.kit.card.softPress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The repos page shows the sources by folder once there are folders, unless the person asks for them by repo. Folders of the person can be made, renamed and deleted here, and a source moves to a folder from its menu.

// The folders as the page needs them: whether it shows them, the person's folders and where sources were moved, and what changes them.
internal class RepoFolders(
    val on: Boolean,
    val own: List<OwnFolder>,
    val moved: Map<String, String>,
    // The names of the repos by their address, in the order they were added, for the folders of their sources with no category.
    val repos: Map<String, String>,
    val onShow: (Boolean) -> Unit,
    val onCreate: (String) -> Unit,
    val onRename: (String, String) -> Unit,
    val onDelete: (String) -> Unit,
    // The source whose folder is being picked, and the way to ask for one.
    val onMove: (InstalledSource) -> Unit,
    // The folder open on the page, or null for the tiles of every folder.
    val open: FolderKey?,
    val onOpen: (FolderKey?) -> Unit,
)

// The folders of the page, kept in the session, with the window that moves a source.
@Composable
internal fun rememberRepoFolders(session: SessionRepository, installed: List<InstalledSource>): RepoFolders {
    val scope = rememberCoroutineScope()
    val own by remember(session) { session.browseFolders() }.collectAsStateWithLifecycle(emptyList())
    val moved by remember(session) { session.browseFolderOf() }.collectAsStateWithLifecycle(emptyMap())
    val repos = rememberRepoNames()
    // What the person chose, by repo or by folder, or null when they never chose. It is read before the sources show, so a page set to repos never shows folders first.
    var read by remember { mutableStateOf(false) }
    var byRepo by remember { mutableStateOf<Boolean?>(null) }
    // Until the person chooses, folders show only once there are some, as with none every source would sit in No folder. The button is always there, so folders of their own can be started.
    val available = own.isNotEmpty() || installed.any { categoryOf(it) != null }
    val on = read && (byRepo?.not() ?: available)
    var open by remember { mutableStateOf<FolderKey?>(null) }
    // A folder that was deleted or emptied, or folders turned off, leave nothing open, so Back never closes a hidden one.
    val folderKeys = remember(installed, own, moved, repos) {
        foldersOf(installed.filter { it.enabled && !LocalSources.isLocal(it.id) }, own, moved, repos)
            .mapTo(HashSet()) { it.key }
    }
    val opened = open?.takeIf { on && it in folderKeys }
    // Back closes an open folder before it leaves the page.
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = opened != null) {
        open = null
    }
    LaunchedEffect(session) {
        byRepo = session.reposByRepo()
        read = true
    }
    return RepoFolders(
        on = on,
        own = own,
        moved = moved,
        repos = repos,
        onShow = {
            byRepo = !it
            open = null
            scope.launch { session.setReposByRepo(!it) }
        },
        onCreate = { name -> scope.launch { session.addBrowseFolder(name) } },
        onRename = { id, name -> scope.launch { session.renameBrowseFolder(id, name) } },
        onDelete = { id ->
            scope.launch {
                session.setBrowseFolders(session.browseFolders().first().filterNot { it.id == id })
                session.setBrowseFolderOf(withoutFolder(session.browseFolderOf().first(), id))
            }
        },
        onMove = rememberFolderMover(session),
        open = opened,
        onOpen = { open = it },
    )
}

// The window that moves a source to a folder, for the repos page and Browse alike, with the way to open it. The folders are read only while it is open.
@Composable
internal fun rememberFolderMover(session: SessionRepository): (InstalledSource) -> Unit {
    // The move outlives the window, which closes as it starts.
    val scope = rememberCoroutineScope()
    var moving by remember { mutableStateOf<InstalledSource?>(null) }
    moving?.let { source ->
        val own by remember(session) { session.browseFolders() }.collectAsStateWithLifecycle(null)
        val moved by remember(session) { session.browseFolderOf() }.collectAsStateWithLifecycle(null)
        val repos = rememberRepoNames()
        val folders = own ?: return@let
        val sources = moved ?: return@let
        MoveToFolderDialog(
            source,
            folders,
            repos,
            folderOf(source, folders, sources),
            { name -> session.addBrowseFolder(name) },
            { to ->
                moving = null
                scope.launch { session.moveSource(source, to) }
            },
        ) { moving = null }
    }
    return remember { { moving = it } }
}

// The turned on sources of the list in their folders, which the device sources stay out of.
internal fun shownFolders(shown: List<InstalledSource>, folders: RepoFolders): List<SourceFolder> =
    foldersOf(shown.filter { it.enabled && !LocalSources.isLocal(it.id) }, folders.own, folders.moved, folders.repos)

// The names of the repos by their address, in the order they were added.
@Composable
private fun rememberRepoNames(): Map<String, String> {
    val repos = LocalAppContainer.current.repos
    val list by remember(repos) { repos.repos }.collectAsStateWithLifecycle(emptyList())
    return remember(list) { list.associate { it.url to it.name } }
}

// The button of the bar that shows the sources by folder or by repo.
@Composable
internal fun FolderSwitch(folders: RepoFolders) {
    IconButton({ folders.onShow(!folders.on) }) {
        Icon(
            if (folders.on) Icons.Outlined.Inventory2 else Icons.Outlined.Folder,
            stringResource(if (folders.on) Res.string.browse_by_repo else Res.string.browse_by_folder),
        )
    }
}

// The turned on sources by folder: the folders as tiles with a way to make one, or the sources of the one open. A search, or picking sources, shows every folder with what it holds as a panel. The sources of the device keep a panel of their own.
internal fun LazyListScope.folderShelves(
    all: List<SourceFolder>,
    searching: Boolean,
    pinned: Set<String>,
    folders: RepoFolders,
    calls: ReposCalls,
    pick: PickTiles,
) {
    val open = all.firstOrNull { it.key == folders.open }
    if (searching || pick.on) {
        for (folder in all.filter { it.sources.isNotEmpty() }) {
            item(key = "folder:" + folder.key.text()) {
                Panel(Modifier.animateItem()) {
                    SectionHead(
                        folderTitle(folder.key, folder.name),
                        note = pluralStringResource(
                            Res.plurals.sources_count,
                            folder.sources.size,
                            folder.sources.size,
                        ),
                        action = stringResource(Res.string.selection_all).takeIf { pick.on },
                        onAction = { pick.all(folder.sources.map { it.id }) },
                    )
                    TileGrid(
                        folder.sources,
                        { it.id },
                    ) { source, place -> SourceTile(source, source.id in pinned, calls, place, pick) }
                }
            }
        }
        return
    }
    if (open != null) {
        item(key = "folder:open") {
            Panel(Modifier.animateItem()) {
                FolderHeader(open) { folders.onOpen(null) }
                TileGrid(
                    open.sources,
                    { it.id },
                ) { source, place -> SourceTile(source, source.id in pinned, calls, place, pick) }
            }
        }
        return
    }
    item(key = "folders") {
        Panel(Modifier.animateItem()) {
            SectionHead(stringResource(Res.string.browse_folders))
            // The last tile makes a new folder.
            TileGrid(all + null, { it?.key?.text() ?: "new" }) { folder, place ->
                if (folder == null) {
                    NewFolderTile(folders.onCreate, place)
                } else {
                    FolderTile(folder, { folders.onOpen(folder.key) }, place) {
                        val own = (folder.key as? FolderKey.Own)?.let { key ->
                            folders.own.firstOrNull { it.id == key.id }
                        }
                        own?.let {
                            OwnFolderMenu(
                                it,
                                { name -> folders.onRename(it.id, name) },
                                { folders.onDelete(it.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

// One folder as a tile the size of a source: its icon, its name and how many sources it holds. A tap opens it.
@Composable
private fun FolderTile(folder: SourceFolder, onOpen: () -> Unit, modifier: Modifier, menu: @Composable () -> Unit) {
    Row(
        modifier.softPress(onOpen).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(folderIcon(folder.key), null, Modifier.size(40.dp).padding(6.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                folderTitle(folder.key, folder.name),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pluralStringResource(Res.plurals.sources_count, folder.sources.size, folder.sources.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        menu()
    }
}

// The top of an open folder: a way back to the folders, its icon, its name and how many sources it holds.
@Composable
private fun FolderHeader(folder: SourceFolder, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(Res.string.folder_back)) }
        Icon(folderIcon(folder.key), null, tint = MaterialTheme.colorScheme.primary)
        Text(
            folderTitle(folder.key, folder.name),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            pluralStringResource(Res.plurals.sources_count, folder.sources.size, folder.sources.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

// The words and the icon of a folder.
@Composable
internal fun folderTitle(key: FolderKey, name: String?): String = when (key) {
    is FolderKey.Factory -> stringResource(key.category.label)
    is FolderKey.Own -> name.orEmpty()
    is FolderKey.Repo -> name?.takeIf { it.isNotBlank() } ?: siteNameOf(key.url)
    FolderKey.None -> stringResource(Res.string.folder_none)
}

internal fun folderIcon(key: FolderKey): ImageVector = when (key) {
    is FolderKey.Factory -> key.category.icon
    is FolderKey.Own -> Icons.Outlined.Folder
    is FolderKey.Repo -> Icons.Outlined.Inventory2
    FolderKey.None -> Icons.Outlined.FolderOff
}
