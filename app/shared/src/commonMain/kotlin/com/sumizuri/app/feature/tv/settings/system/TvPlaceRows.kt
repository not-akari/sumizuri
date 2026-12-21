package com.sumizuri.app.feature.tv.settings.system

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.storage.places.PlaceKind
import com.sumizuri.app.data.storage.places.PlaceLook
import com.sumizuri.app.data.storage.places.PlaceMoves
import com.sumizuri.app.data.storage.places.Places
import com.sumizuri.app.feature.settings.data.PlaceChanger
import com.sumizuri.app.feature.settings.data.placeLines
import com.sumizuri.app.feature.settings.data.placeMissing
import com.sumizuri.app.feature.settings.data.placeName
import com.sumizuri.app.feature.settings.data.placeRefusal
import com.sumizuri.app.feature.settings.data.placeRoom
import com.sumizuri.app.feature.settings.data.rememberDevicePlaces
import com.sumizuri.app.feature.settings.data.rememberPlaceChanger
import com.sumizuri.app.feature.settings.data.rememberPlaceFacts
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.cancel
import com.sumizuri.app.shared.resources.close
import com.sumizuri.app.shared.resources.download_place
import com.sumizuri.app.shared.resources.place_change
import com.sumizuri.app.shared.resources.place_choose
import com.sumizuri.app.shared.resources.place_continue
import com.sumizuri.app.shared.resources.place_move
import com.sumizuri.app.shared.resources.place_move_files
import com.sumizuri.app.shared.resources.place_moving
import com.sumizuri.app.shared.resources.place_moving_stop
import com.sumizuri.app.shared.resources.place_pick
import com.sumizuri.app.shared.resources.place_shared
import com.sumizuri.app.shared.resources.place_stopped
import com.sumizuri.app.shared.resources.place_use
import com.sumizuri.app.shared.resources.place_use_action
import com.sumizuri.app.shared.resources.storage_free
import com.sumizuri.app.ui.text.byteSizeText
import org.jetbrains.compose.resources.stringResource

// Where the downloads of a TV are kept, with a row for each other place under it while one is being chosen: its own storage, a drive that is plugged in, or a folder where the TV has a chooser for one.
@Composable
internal fun TvDownloadPlace() {
    val kind = PlaceKind.Downloads
    val changer = rememberPlaceChanger()
    val places = rememberDevicePlaces(kind)
    val settings by Places.setting.collectAsStateWithLifecycle()
    val moves by PlaceMoves.state.collectAsStateWithLifecycle()
    val now = settings[kind]
    val facts = rememberPlaceFacts(kind)
    val missing = facts?.there == false
    val canChange = places.isNotEmpty() || changer.canPick || now?.now != null
    val name = when (val address = now?.now) {
        null -> placeName(null)
        else -> places.firstOrNull { address.startsWith(it.address) }?.let { placeName(it) } ?: facts?.path.orEmpty()
    }
    TvInfoRow(
        stringResource(Res.string.download_place),
        if (missing) {
            stringResource(placeMissing(kind))
        } else {
            listOfNotNull(name, facts?.free?.let { stringResource(Res.string.storage_free, byteSizeText(it)) })
                .joinToString(", ")
        },
        stringResource(
            if (changer.choosing ==
                null
            ) {
                Res.string.place_change
            } else {
                Res.string.cancel
            },
        ).takeIf { canChange },
        { if (canChange) changer.choosing = if (changer.choosing == null) kind else null },
        valueColor = if (missing) MaterialTheme.colorScheme.error else Color.Unspecified,
        lines = 4,
    )
    val move = moves[kind]
    if (move?.running == true) {
        TvInfoRow(
            stringResource(Res.string.place_moving, move.done, move.total),
            null,
            stringResource(Res.string.place_moving_stop),
            { PlaceMoves.stop(kind) },
        )
    } else if (now?.before.orEmpty().isNotEmpty()) {
        TvInfoRow(
            stringResource(Res.string.place_stopped),
            move?.problem,
            stringResource(Res.string.place_continue),
            { PlaceMoves.start(kind) },
        )
    }
    if (changer.choosing != null) {
        if (now?.now != null) TvInfoRow(placeName(null), null, null, { changer.look(kind, "") })
        for (place in places) TvInfoRow(placeName(place), place.address, null, { changer.look(kind, place.address) })
        if (changer.canPick) TvInfoRow(stringResource(Res.string.place_pick), null, null, { changer.pick(kind) })
    }
    changer.found?.let { (_, look) -> TvFound(look, changer) }
}

// What was found out about the place that was picked, and the rows that go on with it or leave it.
@Composable
private fun TvFound(look: PlaceLook, changer: PlaceChanger) {
    if (look !is PlaceLook.Good) {
        TvInfoRow(
            stringResource(Res.string.place_choose),
            placeRefusal(look),
            stringResource(Res.string.close),
            changer::dismiss,
        )
        return
    }
    val moves = look.files > 0
    val lines = placeLines(look) +
        listOfNotNull(
            if (look.shared) stringResource(Res.string.place_shared) else null,
            if (look.fits) null else placeRoom(look),
        )
    TvInfoRow(
        stringResource(if (moves) Res.string.place_move else Res.string.place_use),
        lines.joinToString(" "),
        if (look.fits) {
            stringResource(
                if (moves) Res.string.place_move_files else Res.string.place_use_action,
            )
        } else {
            null
        },
        { if (look.fits) changer.use(look) },
        // The whole text, as it says who can see the files.
        lines = 8,
    )
    TvInfoRow(stringResource(Res.string.cancel), null, null, changer::dismiss)
}
