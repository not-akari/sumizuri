package com.sumizuri.app.feature.settings.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.storage.places.DevicePlace
import com.sumizuri.app.data.storage.places.DevicePlaceType
import com.sumizuri.app.data.storage.places.PlaceKind
import com.sumizuri.app.data.storage.places.PlaceLook
import com.sumizuri.app.data.storage.places.Places
import com.sumizuri.app.data.storage.places.canChangePlace
import com.sumizuri.app.data.storage.places.devicePlaces
import com.sumizuri.app.data.storage.places.freeAt
import com.sumizuri.app.data.storage.places.letGoOfPlace
import com.sumizuri.app.data.storage.places.lookAtPlace
import com.sumizuri.app.data.storage.places.placeText
import com.sumizuri.app.data.storage.places.rememberFolderPicker
import com.sumizuri.app.data.storage.places.usePlace
import com.sumizuri.app.data.storage.visibleFolder
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.place_card
import com.sumizuri.app.shared.resources.place_files_app
import com.sumizuri.app.shared.resources.place_usual
import com.sumizuri.app.ui.kit.canOpenFolders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.seconds

// How often a page looks again whether a place is there and how much room it has.
private val LookEvery = 3.seconds

// What a page shows of the place of a kind: its path in words a person can read, whether it is there, and the room left.
internal class PlaceFacts(val path: String, val there: Boolean, val free: Long?)

@Composable
internal fun rememberPlaceFacts(kind: PlaceKind): PlaceFacts? {
    val database = LocalAppContainer.current.databasePath
    val settings by Places.setting.collectAsStateWithLifecycle()
    val setting = settings[kind]
    val facts by produceState<PlaceFacts?>(null, kind, setting, database) {
        while (true) {
            value = withContext(Dispatchers.IO) {
                val there = Places.isThere(kind)
                val folder = Places.folder(kind, database)
                val now = Places.of(kind).now
                PlaceFacts(placeText(now ?: folder.toString()), there, if (there) freeAt(folder) else null)
            }
            delay(LookEvery)
        }
    }
    return facts
}

// Asks for another place and what the person says to it. The page draws the questions and this keeps what was found out.
internal class PlaceChanger(private val scope: CoroutineScope, private val pickFolder: ((PlaceKind) -> Unit)?) {
    // The kind whose places are being chosen from.
    var choosing by mutableStateOf<PlaceKind?>(null)

    // The kind and what was found out about the place picked for it.
    var found by mutableStateOf<Pair<PlaceKind, PlaceLook>?>(null)
        private set
    var looking by mutableStateOf(false)
        private set
    private var asked: String? = null

    val canPick: Boolean get() = pickFolder != null

    fun change(kind: PlaceKind, places: List<DevicePlace>) {
        // With nothing but the picker to choose from, it opens right away.
        if (places.isEmpty() && pickFolder != null) pickFolder.invoke(kind) else choosing = kind
    }

    fun pick(kind: PlaceKind) {
        choosing = null
        pickFolder?.invoke(kind)
    }

    fun look(kind: PlaceKind, address: String?) {
        choosing = null
        if (address == null) {
            found = kind to PlaceLook.NotWritable
            return
        }
        asked = address
        looking = true
        scope.launch {
            found = kind to lookAtPlace(kind, address)
            looking = false
        }
    }

    fun use(good: PlaceLook.Good, moves: Boolean = true) {
        found = null
        asked = null
        scope.launch { usePlace(good, moves) }
    }

    // Says no to what was found, which also gives back a folder that was picked and is not used.
    fun dismiss() {
        found = null
        asked?.let { address -> if (address.isNotEmpty()) letGoOfPlace(address) }
        asked = null
    }
}

@Composable
internal fun rememberPlaceChanger(): PlaceChanger {
    // Work goes on when the page is left, as a move is asked for once.
    val scope = rememberCoroutineScope()
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Pair<PlaceKind, String?>?>(null) }
    val open = rememberFolderPicker { address ->
        PlaceKind.entries.firstOrNull { it.id == picking }?.let { picked = it to address }
        picking = null
    }
    val changer = remember(scope, open == null) {
        PlaceChanger(
            scope,
            open?.let { ask ->
                { kind ->
                    picking = kind.id
                    ask()
                }
            },
        )
    }
    LaunchedEffect(picked) {
        val (kind, address) = picked ?: return@LaunchedEffect
        picked = null
        changer.look(kind, address)
    }
    return changer
}

// The places the device offers for a kind besides the usual one, looked for once.
@Composable
internal fun rememberDevicePlaces(kind: PlaceKind): List<DevicePlace> = remember(kind) {
    if (canChangePlace(kind)) runCatching { devicePlaces(kind) }.getOrDefault(emptyList()) else emptyList()
}

// The name of the place in use where its path says little: the storage of the app on a phone, one of its drives, or the folder of the Files app. Null when the path is the name.
@Composable
internal fun namedPlace(kind: PlaceKind, address: String?, places: List<DevicePlace>): String? {
    if (address != null) return places.firstOrNull { address.startsWith(it.address) }?.let { placeName(it) }
    if (canOpenFolders()) return null
    val shown = visibleFolder() != null && !canChangePlace(kind)
    return stringResource(if (shown) Res.string.place_files_app else Res.string.place_usual)
}

@Composable
internal fun placeName(place: DevicePlace?): String = when (place?.type) {
    null -> stringResource(Res.string.place_usual)
    DevicePlaceType.Card -> place.name ?: stringResource(Res.string.place_card)
    DevicePlaceType.FilesApp -> stringResource(Res.string.place_files_app)
}
