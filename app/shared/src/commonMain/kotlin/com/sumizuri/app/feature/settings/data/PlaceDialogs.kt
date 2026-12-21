package com.sumizuri.app.feature.settings.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.storage.places.PlaceKind
import com.sumizuri.app.data.storage.places.PlaceLook
import com.sumizuri.app.data.storage.places.Places
import com.sumizuri.app.data.storage.places.placeText
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.close
import com.sumizuri.app.shared.resources.place_choose
import com.sumizuri.app.shared.resources.place_files
import com.sumizuri.app.shared.resources.place_missing_old
import com.sumizuri.app.shared.resources.place_move
import com.sumizuri.app.shared.resources.place_move_files
import com.sumizuri.app.shared.resources.place_move_how
import com.sumizuri.app.shared.resources.place_move_nothing
import com.sumizuri.app.shared.resources.place_new
import com.sumizuri.app.shared.resources.place_no_room
import com.sumizuri.app.shared.resources.place_not_writable
import com.sumizuri.app.shared.resources.place_only_use
import com.sumizuri.app.shared.resources.place_only_use_hint
import com.sumizuri.app.shared.resources.place_overlaps
import com.sumizuri.app.shared.resources.place_pick
import com.sumizuri.app.shared.resources.place_same
import com.sumizuri.app.shared.resources.place_shared
import com.sumizuri.app.shared.resources.place_use
import com.sumizuri.app.shared.resources.place_use_action
import com.sumizuri.app.shared.resources.place_usual_risk
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.canOpenFolders
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.text.byteSizeText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The questions of changing a place: which one, and then whether to go on with what the app found out about it.
@Composable
internal fun PlaceDialogs(changer: PlaceChanger) {
    changer.choosing?.let { kind -> ChooseDialog(kind, changer) }
    changer.found?.let { (kind, look) ->
        if (look is PlaceLook.Good) {
            UseDialog(
                kind,
                look,
                changer,
            )
        } else {
            RefusedDialog(placeRefusal(look), changer::dismiss)
        }
    }
}

@Composable
private fun ChooseDialog(kind: PlaceKind, changer: PlaceChanger) {
    val places = rememberDevicePlaces(kind)
    AppDialog(
        onDismissRequest = { changer.choosing = null },
        title = { Text(stringResource(Res.string.place_choose)) },
        text = {
            Column {
                if (Places.of(kind).now != null) {
                    InkTextButton({ changer.look(kind, "") }) { Text(placeName(null)) }
                }
                for (place in places) {
                    InkTextButton({ changer.look(kind, place.address) }) { Text(placeName(place)) }
                }
                if (changer.canPick) {
                    InkTextButton(
                        { changer.pick(kind) },
                    ) { Text(stringResource(Res.string.place_pick)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { CancelButton({ changer.choosing = null }) },
    )
}

@Composable
private fun UseDialog(kind: PlaceKind, look: PlaceLook.Good, changer: PlaceChanger) {
    // Local files are the person's own and may be in the new folder already, so moving is only one of two ways.
    val local = kind.folderName == null
    val moves = look.files > 0
    AppDialog(
        onDismissRequest = changer::dismiss,
        title = { Text(stringResource(if (moves) Res.string.place_move else Res.string.place_use)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (line in placeLines(look)) Text(line)
                if (local && moves) Text(stringResource(Res.string.place_only_use_hint))
                if (look.shared) {
                    Text(stringResource(Res.string.place_shared), color = MaterialTheme.colorScheme.error)
                }
                if (local && moves && look.address.isEmpty() && !canOpenFolders()) {
                    Text(stringResource(Res.string.place_usual_risk), color = MaterialTheme.colorScheme.error)
                }
                if (!look.fits) Text(placeRoom(look), color = MaterialTheme.colorScheme.error)
                if (local && moves) {
                    InkTextButton(
                        { changer.use(look, moves = false) },
                    ) { Text(stringResource(Res.string.place_only_use)) }
                }
            }
        },
        confirmButton = {
            InkButton({ changer.use(look) }, enabled = look.fits) {
                Text(stringResource(if (moves) Res.string.place_move_files else Res.string.place_use_action))
            }
        },
        dismissButton = { CancelButton(changer::dismiss) },
    )
}

// What will happen, in plain words: where the files go, how many there are, and that nothing is removed before its copy is checked.
@Composable
internal fun placeLines(look: PlaceLook.Good): List<String> = listOfNotNull(
    stringResource(
        Res.string.place_new,
        if (look.address.isEmpty()) placeName(null) else placeText(look.address),
    ),
    if (look.files > 0) {
        pluralStringResource(Res.plurals.place_files, look.files, look.files, byteSizeText(look.bytes)) + " " +
            stringResource(Res.string.place_move_how)
    } else {
        stringResource(Res.string.place_move_nothing).takeIf { !look.oldMissing }
    },
    stringResource(Res.string.place_missing_old).takeIf { look.oldMissing },
)

@Composable
internal fun placeRoom(look: PlaceLook.Good): String =
    stringResource(Res.string.place_no_room, byteSizeText(look.bytes), byteSizeText(look.free ?: 0))

@Composable
internal fun placeRefusal(look: PlaceLook): String = stringResource(
    when (look) {
        PlaceLook.Same -> Res.string.place_same
        PlaceLook.Overlaps -> Res.string.place_overlaps
        else -> Res.string.place_not_writable
    },
)

@Composable
internal fun RefusedDialog(text: String, onClose: () -> Unit) = AppDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(Res.string.place_choose)) },
    text = { Text(text) },
    confirmButton = { InkButton(onClose) { Text(stringResource(Res.string.close)) } },
)
