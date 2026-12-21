package com.sumizuri.app.data.storage.places

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.sumizuri.app.core.windows.WindowsFileDialog
import com.sumizuri.app.data.storage.freeBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path
import java.awt.EventQueue
import java.awt.FileDialog
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.io.File
import javax.swing.JFileChooser

actual val PlaceFiles: FileSystem = FileSystem.SYSTEM

actual fun devicePlaces(kind: PlaceKind): List<DevicePlace> = emptyList()

actual fun canChangePlace(kind: PlaceKind): Boolean = true

// The usual folder of a computer is open to the same people as any other, so another one shows no more than before.
actual fun isSharedPlace(address: String): Boolean = false

actual fun placeText(address: String): String = address

actual fun letGoOfPlace(address: String) = Unit

actual fun freeAt(path: Path): Long? = freeBytes(path.toString())

private val osName = System.getProperty("os.name").orEmpty().lowercase()

@Composable
actual fun rememberFolderPicker(onPicked: (String?) -> Unit): (() -> Unit)? {
    val scope = rememberCoroutineScope()
    val latest = rememberUpdatedState(onPicked)
    return { scope.launch { pickFolder()?.let { latest.value(it.absolutePath) } } }
}

// Asks for a folder with the dialog each system has for it. Null when the person cancels.
private suspend fun pickFolder(): File? {
    val owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow as? Frame
    if (WindowsFileDialog.available) return WindowsFileDialog.folder(owner)
    if ("mac" !in osName) return withContext(Dispatchers.IO) { javaFolder(owner) }
    return withContext(Dispatchers.IO) {
        System.setProperty("apple.awt.fileDialogForDirectories", "true")
        try {
            val dialog = FileDialog(owner, "", FileDialog.LOAD)
            dialog.isVisible = true
            dialog.file?.let { File(dialog.directory, it) }
        } finally {
            System.setProperty("apple.awt.fileDialogForDirectories", "false")
        }
    }
}

private fun javaFolder(owner: Frame?): File? {
    var chosen: File? = null
    EventQueue.invokeAndWait {
        val chooser = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
        if (chooser.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION) chosen = chooser.selectedFile
    }
    return chosen
}
