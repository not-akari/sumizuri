package com.sumizuri.app.feature.browse.extensions

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.browse.FolderKey
import com.sumizuri.app.data.browse.OwnFolder
import com.sumizuri.app.data.browse.addBrowseFolder
import com.sumizuri.app.data.browse.folderOf
import com.sumizuri.app.data.browse.foldersOf
import com.sumizuri.app.data.browse.moveSource
import com.sumizuri.app.data.browse.text
import com.sumizuri.app.data.browse.withoutFolder
import com.sumizuri.app.data.local.LocalSources
import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_by_folder
import com.sumizuri.app.shared.resources.browse_by_repo
import com.sumizuri.app.shared.resources.folder_none
import com.sumizuri.app.shared.resources.selection_all
import com.sumizuri.app.shared.resources.sources_count
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.card.SectionHead
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The repos page shows the sources by folder unless the person asks for them by repo, as Akari lays them out. Folders of the person can be made, renamed and deleted here, and a source moves to a folder from its menu.

// The folders as the page needs them: whether it shows them, the person's folders and where sources were moved, and what changes them.
internal class RepoFolders(
    val on: Boolean,
    val own: List<OwnFolder>,
    val moved: Map<String, String>,
    val onShow: (Boolean) -> Unit,
    val onCreate: (String) -> Unit,
    val onRename: (String, String) -> Unit,
    val onDelete: (String) -> Unit,
    // The source whose folder is being picked, and the way to ask for one.
    val onMove: (InstalledSource) -> Unit,
)

// The folders of the page, kept in the session, with the window that moves a source.
@Composable
internal fun rememberRepoFolders(session: SessionRepository): RepoFolders {
    val scope = rememberCoroutineScope()
    val own by remember(session) { session.browseFolders() }.collectAsStateWithLifecycle(emptyList())
    val moved by remember(session) { session.browseFolderOf() }.collectAsStateWithLifecycle(emptyMap())
    var on by remember { mutableStateOf(true) }
    var moving by remember { mutableStateOf<InstalledSource?>(null) }
    LaunchedEffect(session) { on = !session.reposByRepo() }
    moving?.let { source ->
        MoveToFolderDialog(
            source,
            own,
            folderOf(source, own, moved),
            { name -> session.addBrowseFolder(name) },
            { to ->
                moving = null
                scope.launch { session.moveSource(source, to) }
            },
        ) { moving = null }
    }
    return RepoFolders(
        on = on,
        own = own,
        moved = moved,
        onShow = {
            on = it
            scope.launch { session.setReposByRepo(!it) }
        },
        onCreate = { name -> scope.launch { session.addBrowseFolder(name) } },
        onRename = { id, name ->
            scope.launch {
                session.setBrowseFolders(
                    session.browseFolders().first().map {
                        if (it.id ==
                            id
                        ) {
                            it.copy(name = name)
                        } else {
                            it
                        }
                    },
                )
            }
        },
        onDelete = { id ->
            scope.launch {
                session.setBrowseFolders(session.browseFolders().first().filterNot { it.id == id })
                session.setBrowseFolderOf(withoutFolder(session.browseFolderOf().first(), id))
            }
        },
        onMove = { moving = it },
    )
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

// The turned on sources under their folders, each as a panel like a repo, then a way to make a folder. The sources of the device keep a panel of their own.
internal fun LazyListScope.folderShelves(
    shown: List<InstalledSource>,
    searching: Boolean,
    pinned: Set<String>,
    folders: RepoFolders,
    calls: ReposCalls,
    pick: PickTiles,
) {
    val on = shown.filter { it.enabled && !LocalSources.isLocal(it.id) }.sortedBy { it.name.lowercase() }
    val all = foldersOf(on, folders.own, folders.moved).filter { !searching || it.sources.isNotEmpty() }
    for (folder in all) {
        item(key = "folder:" + folder.key.text()) {
            Panel(Modifier.animateItem()) {
                val count = pluralStringResource(Res.plurals.sources_count, folder.sources.size, folder.sources.size)
                val own = (folder.key as? FolderKey.Own)?.let { key -> folders.own.firstOrNull { it.id == key.id } }
                SectionHead(
                    folderTitle(folder.key, folder.name),
                    note = count,
                    action = stringResource(Res.string.selection_all).takeIf { pick.on && folder.sources.isNotEmpty() },
                    onAction = { pick.all(folder.sources.map { it.id }) },
                ) {
                    own?.let {
                        OwnFolderMenu(
                            it,
                            { name -> folders.onRename(it.id, name) },
                            { folders.onDelete(it.id) },
                        )
                    }
                }
                TileGrid(folder.sources, { it.id }) { source, place ->
                    SourceTile(source, source.id in pinned, calls, place, pick)
                }
            }
        }
    }
    if (!searching && !pick.on) item(key = "folder:new") { NewFolderTile(folders.onCreate, Modifier.animateItem()) }
}

// The words and the icon of a folder.
@Composable
internal fun folderTitle(key: FolderKey, name: String?): String = when (key) {
    is FolderKey.Factory -> stringResource(key.category.label)
    is FolderKey.Own -> name.orEmpty()
    FolderKey.None -> stringResource(Res.string.folder_none)
}

internal fun folderIcon(key: FolderKey): ImageVector = when (key) {
    is FolderKey.Factory -> key.category.icon
    is FolderKey.Own -> Icons.Outlined.Folder
    FolderKey.None -> Icons.Outlined.FolderOff
}
