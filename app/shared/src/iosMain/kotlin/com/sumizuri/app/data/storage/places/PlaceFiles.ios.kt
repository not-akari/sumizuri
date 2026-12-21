package com.sumizuri.app.data.storage.places

import androidx.compose.runtime.Composable
import com.sumizuri.app.data.storage.freeBytes
import okio.FileSystem
import okio.Path

actual val PlaceFiles: FileSystem = FileSystem.SYSTEM

// An iPhone lets the app keep files in its own storage or in its folder of the Files app. Backups and local files are in that folder already.
actual fun devicePlaces(kind: PlaceKind): List<DevicePlace> =
    if (kind == PlaceKind.Downloads) listOf(DevicePlace(FilesAppMark, DevicePlaceType.FilesApp, null)) else emptyList()

actual fun canChangePlace(kind: PlaceKind): Boolean = kind == PlaceKind.Downloads

actual fun isSharedPlace(address: String): Boolean = address.startsWith(FilesAppMark)

actual fun placeText(address: String): String = address.removePrefix(FilesAppMark).trimStart('/')

actual fun letGoOfPlace(address: String) = Unit

actual fun freeAt(path: Path): Long? = freeBytes(path.toString())

@Composable
actual fun rememberFolderPicker(onPicked: (String?) -> Unit): (() -> Unit)? = null

actual fun keepTime(from: Path, to: Path) = Unit

actual fun libraryPlace(): LibraryPlace? = null
