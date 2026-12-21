package com.sumizuri.app.data.storage.places

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.sumizuri.app.AndroidApp
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.storage.freeBytes
import okio.Path
import okio.Path.Companion.toPath

// A TV without a chooser has an app in its place that only says so.
private const val StandIn = "packagestubs"

private const val ReadAndWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

// The folders of the app on memory cards and drives, which it may use without asking.
actual fun devicePlaces(kind: PlaceKind): List<DevicePlace> {
    if (kind.folderName == null) return emptyList()
    val context = AndroidApp.context
    val storage = context.getSystemService(StorageManager::class.java)
    return context.getExternalFilesDirs(null).filterNotNull().filter {
        runCatching { Environment.isExternalStorageRemovable(it) && Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED }
            .getOrDefault(false)
    }.map { DevicePlace(it.absolutePath, DevicePlaceType.Card, storage?.getStorageVolume(it)?.getDescription(context)) }
}

actual fun canChangePlace(kind: PlaceKind): Boolean = true

// The folder of the app on a card is closed to other apps, but a picked folder is open to every app that may read files.
actual fun isSharedPlace(address: String): Boolean = treeOf(address.toPath()) != null

actual fun placeText(address: String): String {
    val path = address.toPath()
    val tree = treeOf(path) ?: return address
    val id = DocumentsContract.getTreeDocumentId(tree)
    val drive = id.substringBefore(':').takeIf { it != "primary" }
    return (listOfNotNull(drive, id.substringAfter(':').ifEmpty { null }) + path.segments.drop(2)).joinToString("/")
}

actual fun letGoOfPlace(address: String) {
    val tree = treeOf(address.toPath()) ?: return
    // Another kind of file may be kept in the same picked folder.
    val used = Places.setting.value.values
        .flatMap { it.before + listOfNotNull(it.now) }
    if (used.any { it.isNotEmpty() && treeOf(it.toPath()) == tree }) return
    quietly { AndroidApp.context.contentResolver.releasePersistableUriPermission(tree, ReadAndWrite) }
}

actual fun freeAt(path: Path): Long? =
    if (treeOf(path) == null) freeBytes(path.toString()) else freeInPicked(nearestPicked(path))

// A TV often has no chooser of folders, and then there is only the storage of the app and its drives.
@Composable
actual fun rememberFolderPicker(onPicked: (String?) -> Unit): (() -> Unit)? {
    val context = LocalContext.current
    val latest = rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree: Uri? ->
        if (tree == null) return@rememberLauncherForActivityResult
        if (tree.authority != DeviceFiles) {
            latest.value(null)
            return@rememberLauncherForActivityResult
        }
        val kept = runCatching { context.contentResolver.takePersistableUriPermission(tree, ReadAndWrite) }
        latest.value(if (kept.isSuccess) pickedPath(tree) else null)
    }
    val there = remember(context) {
        val chooser = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).resolveActivity(context.packageManager)
        chooser != null && StandIn !in chooser.packageName
    }
    if (!there) return null
    return {
        try {
            launcher.launch(null)
        } catch (error: ActivityNotFoundException) {
            AppLog.warn("places", "this device has no chooser of folders")
        }
    }
}

actual fun libraryPlace(): LibraryPlace? = null
