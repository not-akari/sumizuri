package com.sumizuri.app.data.storage.places

import androidx.compose.runtime.Composable
import okio.FileSystem
import okio.Path

// The files of the device together with the folders the person picked. A phone gives a picked folder only through the system, so there this reads and writes it that way, and every other path is a plain file.
expect val PlaceFiles: FileSystem

// What sets a place the device offers by itself apart from the usual one.
enum class DevicePlaceType { Card, FilesApp }

// A place the device offers besides the usual one, such as the folder of the app on a memory card, with the name the system gives it.
class DevicePlace(val address: String, val type: DevicePlaceType, val name: String?)

// The places the device offers for a kind of file, without a folder being picked.
expect fun devicePlaces(kind: PlaceKind): List<DevicePlace>

// Whether the place of a kind can be another one on this device.
expect fun canChangePlace(kind: PlaceKind): Boolean

// Whether other apps and people who use the device can see the files at an address.
expect fun isSharedPlace(address: String): Boolean

// The words for an address that a person can read, such as Card/Manga for a folder picked on a phone.
expect fun placeText(address: String): String

// Gives back what the system allowed for a picked folder once nothing is kept in it any more.
expect fun letGoOfPlace(address: String)

// The room left at a path, also in a folder picked on a phone. Null when the system does not say.
expect fun freeAt(path: Path): Long?

// Gives a way to ask the person for a folder, or null when this device has no chooser for one. The callback gets the address of the folder, or null when it is one the app cannot use, such as a folder of an online drive.
@Composable
expect fun rememberFolderPicker(onPicked: (String?) -> Unit): (() -> Unit)?

// Gives a copy the time its file was changed, where the system lets the app do so.
expect fun keepTime(from: Path, to: Path)
