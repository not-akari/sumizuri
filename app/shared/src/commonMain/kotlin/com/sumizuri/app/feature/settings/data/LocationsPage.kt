package com.sumizuri.app.feature.settings.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.storage.places.PlaceKind
import com.sumizuri.app.data.storage.places.PlaceMove
import com.sumizuri.app.data.storage.places.PlaceMoves
import com.sumizuri.app.data.storage.places.PlaceSetting
import com.sumizuri.app.data.storage.places.Places
import com.sumizuri.app.data.storage.places.canChangePlace
import com.sumizuri.app.data.storage.places.isSharedPlace
import com.sumizuri.app.data.storage.places.libraryPlace
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.place_backups
import com.sumizuri.app.shared.resources.place_backups_missing
import com.sumizuri.app.shared.resources.place_change
import com.sumizuri.app.shared.resources.place_continue
import com.sumizuri.app.shared.resources.place_downloads
import com.sumizuri.app.shared.resources.place_downloads_missing
import com.sumizuri.app.shared.resources.place_fixed
import com.sumizuri.app.shared.resources.place_left
import com.sumizuri.app.shared.resources.place_local_missing
import com.sumizuri.app.shared.resources.place_looking
import com.sumizuri.app.shared.resources.place_manga
import com.sumizuri.app.shared.resources.place_moving
import com.sumizuri.app.shared.resources.place_moving_stop
import com.sumizuri.app.shared.resources.place_novels
import com.sumizuri.app.shared.resources.place_old_gone
import com.sumizuri.app.shared.resources.place_other
import com.sumizuri.app.shared.resources.place_problem
import com.sumizuri.app.shared.resources.place_shared_now
import com.sumizuri.app.shared.resources.place_stopped
import com.sumizuri.app.shared.resources.place_to_usual
import com.sumizuri.app.shared.resources.storage_free
import com.sumizuri.app.shared.resources.storage_group_paths
import com.sumizuri.app.shared.resources.storage_path_data
import com.sumizuri.app.shared.resources.storage_path_database
import com.sumizuri.app.shared.resources.storage_path_images
import com.sumizuri.app.shared.resources.storage_paths_hint
import com.sumizuri.app.ui.kit.art.InkLinearProgressIndicator
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.text.NoteText
import com.sumizuri.app.ui.text.byteSizeText
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

internal fun placeTitle(kind: PlaceKind): StringResource = when (kind) {
    PlaceKind.Downloads -> Res.string.place_downloads
    PlaceKind.Backups -> Res.string.place_backups
    PlaceKind.Manga -> Res.string.place_manga
    PlaceKind.Novels -> Res.string.place_novels
}

private fun placeIcon(kind: PlaceKind): ImageVector = when (kind) {
    PlaceKind.Downloads -> Icons.Outlined.Download
    PlaceKind.Backups -> Icons.Outlined.SettingsBackupRestore
    PlaceKind.Manga -> Icons.Outlined.PhotoLibrary
    PlaceKind.Novels -> Icons.AutoMirrored.Outlined.MenuBook
}

internal fun placeMissing(kind: PlaceKind): StringResource = when (kind) {
    PlaceKind.Downloads -> Res.string.place_downloads_missing
    PlaceKind.Backups -> Res.string.place_backups_missing
    else -> Res.string.place_local_missing
}

// Where the app keeps each kind of file, with a way to choose another place for it, and on a computer for the whole library. The files that stay where they are come last.
@Composable
internal fun LocationsRoute(onBack: () -> Unit) {
    val changer = rememberPlaceChanger()
    val settings by Places.setting.collectAsStateWithLifecycle()
    val moves by PlaceMoves.state.collectAsStateWithLifecycle()
    SettingsPageFrame(Res.string.storage_group_paths, onBack, subtitle = Res.string.storage_paths_hint) {
        for (kind in PlaceKind.entries) {
            PlaceSection(kind, settings[kind] ?: PlaceSetting(), moves[kind], changer)
        }
        libraryPlace()?.let { LibrarySection(it) }
        OtherPaths()
    }
    PlaceDialogs(changer)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceSection(kind: PlaceKind, setting: PlaceSetting, move: PlaceMove?, changer: PlaceChanger) {
    val facts = rememberPlaceFacts(kind)
    val places = rememberDevicePlaces(kind)
    val canChange = canChangePlace(kind) && (changer.canPick || places.isNotEmpty())
    val room = facts?.free?.let { stringResource(Res.string.storage_free, byteSizeText(it)) }
    SettingsSection(placeTitle(kind)) {
        row {
            val name = namedPlace(kind, setting.now, places)
            // The path of a drive is worth a look, and the one inside a phone is not.
            val line = listOfNotNull(
                facts?.path.takeIf { setting.now != null && name != null },
                room,
            ).joinToString("\n")
            PathRow(facts?.path.orEmpty(), placeIcon(kind), line, name)
        }
        if (facts?.there == false) padded { NoteText(stringResource(placeMissing(kind)), error = true) }
        val shared = facts?.there != false && setting.now?.let(::isSharedPlace) == true
        if (shared) padded { NoteText(stringResource(Res.string.place_shared_now)) }
        if (move?.running == true) {
            padded { MovingLine(kind, move) }
        } else if (setting.before.isNotEmpty()) {
            padded { WaitingLine(kind, setting, move) }
        }
        padded {
            if (canChange || setting.now != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canChange) {
                        InkOutlinedButton({ changer.change(kind, places) }, enabled = !changer.looking) {
                            val label = if (changer.looking) Res.string.place_looking else Res.string.place_change
                            Text(stringResource(label))
                        }
                    }
                    if (setting.now != null) {
                        InkTextButton({ changer.look(kind, "") }) { Text(stringResource(Res.string.place_to_usual)) }
                    }
                }
            } else {
                NoteText(stringResource(Res.string.place_fixed))
            }
        }
    }
}

@Composable
private fun MovingLine(kind: PlaceKind, move: PlaceMove) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.place_moving, move.done, move.total),
            style = MaterialTheme.typography.bodyMedium,
        )
        InkLinearProgressIndicator(
            progress = { if (move.total > 0) move.done.toFloat() / move.total else 0f },
            modifier = Modifier.fillMaxWidth().height(4.dp),
        )
        InkTextButton({ PlaceMoves.stop(kind) }) { Text(stringResource(Res.string.place_moving_stop)) }
    }
}

// Files that are still in the place before: stopped by the person, held up by an error, on a drive that is out, or with a name the new place has already.
@Composable
private fun WaitingLine(kind: PlaceKind, setting: PlaceSetting, move: PlaceMove?) {
    val gone = remember(setting, move) { setting.before.none { Places.isThere(kind, it) } }
    val left = move?.left ?: 0
    val problem = move?.problem
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        NoteText(
            when {
                gone -> stringResource(Res.string.place_old_gone)
                problem != null -> stringResource(Res.string.place_problem, problem)
                left > 0 -> pluralStringResource(Res.plurals.place_left, left, left)
                else -> stringResource(Res.string.place_stopped)
            },
            error = problem != null,
        )
        if (!gone) InkTextButton({ PlaceMoves.start(kind) }) { Text(stringResource(Res.string.place_continue)) }
    }
}

// The files that stay in the folder of the app, written out in full.
@Composable
private fun OtherPaths() {
    val context = LocalPlatformContext.current
    val database = LocalAppContainer.current.databasePath
    val images = remember {
        SingletonImageLoader
            .get(context)
            .diskCache
            ?.directory
            ?.toString()
            .orEmpty()
    }
    val folder = remember(database) { database.substringBeforeLast('/', database.substringBeforeLast('\\', "")) }
    val rows = listOfNotNull(
        Triple(Res.string.storage_path_database, database, Icons.Outlined.Description),
        // A computer shows it above, as the folder of the library.
        Triple(Res.string.storage_path_data, folder, Icons.Outlined.Folder).takeIf { libraryPlace() == null },
        Triple(Res.string.storage_path_images, images, Icons.Outlined.Image),
    ).filter { it.second.isNotBlank() }
    SettingsSection(Res.string.place_other) {
        for ((title, path, icon) in rows) row { PathRow(path, icon, path, stringResource(title)) }
    }
}
