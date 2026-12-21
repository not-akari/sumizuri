package com.sumizuri.app.feature.settings.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.storage.places.LibraryLook
import com.sumizuri.app.data.storage.places.LibraryPlace
import com.sumizuri.app.data.storage.places.freeAt
import com.sumizuri.app.data.storage.places.rememberFolderPicker
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.cancel
import com.sumizuri.app.shared.resources.library_found
import com.sumizuri.app.shared.resources.library_found_open
import com.sumizuri.app.shared.resources.library_move
import com.sumizuri.app.shared.resources.library_move_action
import com.sumizuri.app.shared.resources.library_move_how
import com.sumizuri.app.shared.resources.library_next
import com.sumizuri.app.shared.resources.library_next_open
import com.sumizuri.app.shared.resources.library_problem
import com.sumizuri.app.shared.resources.place_change
import com.sumizuri.app.shared.resources.place_library
import com.sumizuri.app.shared.resources.place_library_hint
import com.sumizuri.app.shared.resources.place_new
import com.sumizuri.app.shared.resources.place_no_room
import com.sumizuri.app.shared.resources.place_not_writable
import com.sumizuri.app.shared.resources.place_overlaps
import com.sumizuri.app.shared.resources.place_same
import com.sumizuri.app.shared.resources.place_to_usual
import com.sumizuri.app.shared.resources.place_usual
import com.sumizuri.app.shared.resources.storage_free
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.text.NoteText
import com.sumizuri.app.ui.text.byteSizeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.stringResource

// The folder of the whole library on a computer. It is open while the app runs, so a change is planned here and done when the app starts next.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySection(place: LibraryPlace) {
    val scope = rememberCoroutineScope()
    val plan by place.plan.collectAsStateWithLifecycle()
    var look by remember { mutableStateOf<LibraryLook?>(null) }
    val free by produceState<Long?>(null) { value = withContext(Dispatchers.IO) { freeAt(place.folder.toPath()) } }
    val room = free?.let { stringResource(Res.string.storage_free, byteSizeText(it)) }
    val pick = rememberFolderPicker { picked -> scope.launch { if (picked != null) look = place.look(picked) } }
    SettingsSection(Res.string.place_library, Res.string.place_library_hint) {
        row { PathRow(place.folder, Icons.Outlined.Storage, room) }
        plan.problem?.let { padded { NoteText(stringResource(Res.string.library_problem, it), error = true) } }
        padded {
            val next = plan.next
            if (next != null) {
                Column(Modifier.fillMaxWidth()) {
                    val line = if (plan.opens) Res.string.library_next_open else Res.string.library_next
                    NoteText(stringResource(line, next.ifEmpty { stringResource(Res.string.place_usual) }))
                    InkTextButton({ scope.launch { place.cancel() } }) { Text(stringResource(Res.string.cancel)) }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pick?.let { InkOutlinedButton(it) { Text(stringResource(Res.string.place_change)) } }
                    if (!place.isUsual) {
                        InkTextButton({ scope.launch { look = place.look("") } }) {
                            Text(stringResource(Res.string.place_to_usual))
                        }
                    }
                }
            }
        }
    }
    val close = { look = null }
    val plans: (String, Boolean) -> Unit = { address, opens ->
        look = null
        scope.launch { place.planNext(address, opens) }
    }
    when (val now = look) {
        null -> Unit
        LibraryLook.Same -> RefusedDialog(stringResource(Res.string.place_same), close)
        LibraryLook.Overlaps -> RefusedDialog(stringResource(Res.string.place_overlaps), close)
        LibraryLook.NotWritable -> RefusedDialog(stringResource(Res.string.place_not_writable), close)
        is LibraryLook.Found -> FoundDialog(now, { plans(now.address, true) }, close)
        is LibraryLook.Good -> MoveDialog(now, { plans(now.address, false) }, close)
    }
}

@Composable
private fun FoundDialog(look: LibraryLook.Found, onOpen: () -> Unit, onClose: () -> Unit) = AppDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(Res.string.place_library)) },
    text = {
        Text(stringResource(Res.string.library_found, look.address.ifEmpty { stringResource(Res.string.place_usual) }))
    },
    confirmButton = { InkButton(onOpen) { Text(stringResource(Res.string.library_found_open)) } },
    dismissButton = { CancelButton(onClose) },
)

@Composable
private fun MoveDialog(look: LibraryLook.Good, onMove: () -> Unit, onClose: () -> Unit) = AppDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(Res.string.library_move)) },
    text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val name = look.address.ifEmpty { stringResource(Res.string.place_usual) }
            Text(stringResource(Res.string.place_new, name))
            Text(stringResource(Res.string.library_move_how, byteSizeText(look.bytes)))
            if (!look.fits) {
                Text(
                    stringResource(Res.string.place_no_room, byteSizeText(look.bytes), byteSizeText(look.free ?: 0)),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    },
    confirmButton = {
        InkButton(onMove, enabled = look.fits) { Text(stringResource(Res.string.library_move_action)) }
    },
    dismissButton = { CancelButton(onClose) },
)
