package com.sumizuri.app.feature.browse.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.browse.FolderKey
import com.sumizuri.app.data.browse.OwnFolder
import com.sumizuri.app.data.browse.moveChoices
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.folder_add
import com.sumizuri.app.shared.resources.folder_delete
import com.sumizuri.app.shared.resources.folder_delete_ask
import com.sumizuri.app.shared.resources.folder_move_apply
import com.sumizuri.app.shared.resources.folder_move_title
import com.sumizuri.app.shared.resources.folder_name
import com.sumizuri.app.shared.resources.folder_new
import com.sumizuri.app.shared.resources.folder_rename
import com.sumizuri.app.shared.resources.folder_save
import com.sumizuri.app.shared.resources.more
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.card.softPress
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.kit.dialog.ConfirmDialog
import com.sumizuri.app.ui.kit.input.AppTextField
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// Puts one source in one folder, the way shelves are picked in the library. The folders of its repo for its kind come first, then the person's, and a new one made here is picked at once.
@Composable
internal fun MoveToFolderDialog(
    source: InstalledSource,
    own: List<OwnFolder>,
    repos: Map<String, String>,
    current: FolderKey,
    onCreate: suspend (String) -> FolderKey,
    onMove: (FolderKey) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(current) }
    var name by remember { mutableStateOf("") }
    val choices = moveChoices(source, own, repos)
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.folder_move_title)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    for ((key, ownName) in choices) {
                        Row(
                            Modifier.fillMaxWidth().clickable { picked = key },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(picked == key, null)
                            Icon(
                                folderIcon(key),
                                null,
                                Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(folderTitle(key, ownName), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppTextField(name, {
                        name = it
                    }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(Res.string.folder_new)) })
                    TextButton({
                        scope.launch {
                            picked = onCreate(name.trim())
                            name = ""
                        }
                    }, enabled = name.isNotBlank()) { Text(stringResource(Res.string.folder_add)) }
                }
            }
        },
        confirmButton = { InkButton({ onMove(picked) }) { Text(stringResource(Res.string.folder_move_apply)) } },
        dismissButton = { CancelButton(onDismiss) },
    )
}

// Asks for the name of a folder, to make one or to rename it.
@Composable
internal fun FolderNameDialog(start: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(start) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (start.isEmpty()) Res.string.folder_new else Res.string.folder_rename)) },
        text = {
            AppTextField(name, {
                name = it
            }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(Res.string.folder_name)) })
        },
        confirmButton = {
            InkButton({ onSave(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(if (start.isEmpty()) Res.string.folder_add else Res.string.folder_save))
            }
        },
        dismissButton = { CancelButton(onDismiss) },
    )
}

// The menu of a folder of the person: rename it or delete it, which first asks.
@Composable
internal fun OwnFolderMenu(folder: OwnFolder, onRename: (String) -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Box {
        IconButton({
            open = true
        }) { Icon(Icons.Outlined.MoreVert, stringResource(Res.string.more), tint = MaterialTheme.colorScheme.outline) }
        AppMenu(open, { open = false }) {
            AppMenuItem(
                text = { Text(stringResource(Res.string.folder_rename)) },
                leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null, Modifier.size(20.dp)) },
                onClick = {
                    open = false
                    renaming = true
                },
            )
            AppMenuItem(
                text = { Text(stringResource(Res.string.folder_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        null,
                        Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    open = false
                    deleting = true
                },
            )
        }
    }
    if (renaming) {
        FolderNameDialog(folder.name, {
            renaming = false
            onRename(it)
        }) { renaming = false }
    }
    if (deleting) {
        ConfirmDialog(
            stringResource(Res.string.folder_delete),
            stringResource(Res.string.folder_delete_ask, folder.name),
            stringResource(Res.string.folder_delete),
            {
                deleting = false
                onDelete()
            },
        ) { deleting = false }
    }
}

// The tile at the end of the folders that makes a new one.
@Composable
internal fun NewFolderTile(onCreate: (String) -> Unit, modifier: Modifier = Modifier) {
    var asking by remember { mutableStateOf(false) }
    Row(
        modifier.softPress({ asking = true }).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.CreateNewFolder, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(Res.string.folder_new),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
    if (asking) {
        FolderNameDialog("", {
            asking = false
            onCreate(it)
        }) { asking = false }
    }
}
