package com.sumizuri.app.data.backup

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.log.AutoCopyName
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.profile.AvatarsFolder
import com.sumizuri.app.data.profile.ProfilesFolder
import com.sumizuri.app.data.storage.visibleFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path

// The folders of the app copied whole, which hold the libraries of the profiles and their pictures.
private val RescueFolders = setOf(ProfilesFolder, AvatarsFolder)

// How the copies of safe mode start their names, and how many of the ones made when asked are kept.
private const val RescuePrefix = "sumizuri_rescue"
private const val KeptRescueCopies = 3

// The folder the copies of safe mode go in: the backups the person sees in the files app when the device has one, else the backups beside the library.
fun rescueFolder(app: Path): Path = visibleFolder()?.let { it / "Backups" } ?: (app / "backups")

// Copies the library as safe mode asks, into a folder named by the time, and keeps only the newest few of these so trying safe mode often does not fill the device.
suspend fun rescueCopy(app: Path, library: Path?): Path = withContext(Dispatchers.IO) {
    val copy =
        copyLibrary(app, backupFileName().removeSuffix(BackupEnding).replace("sumizuri_backup", RescuePrefix), library)
    pruneRescueCopies(copy.parent!!)
    copy
}

// Deletes the older copies safe mode made when asked, past the newest few. The names hold the time, so the newest sort last. The copy made on its own is kept, since it replaces itself.
private fun pruneRescueCopies(folder: Path) {
    val fs = FileSystem.SYSTEM
    fs
        .list(folder)
        .filter { it.name.startsWith("${RescuePrefix}_") && it.name != AutoCopyName && !it.name.endsWith(".part") }
        .sortedBy { it.name }
        .dropLast(KeptRescueCopies)
        .forEach { old -> quietly { fs.deleteRecursively(old) } }
}

// The size of a copy, all its files together.
suspend fun copySize(copy: Path): Long = withContext(Dispatchers.IO) { sizeOf(FileSystem.SYSTEM, copy) }

private fun sizeOf(fs: FileSystem, path: Path): Long {
    val meta = fs.metadataOrNull(path) ?: return 0
    return if (meta.isDirectory) fs.list(path).sumOf { sizeOf(fs, it) } else meta.size ?: 0
}

// Packs a copy into one zip file among the temporary files, so it can be saved anywhere the person picks. The file is theirs to delete once it is saved.
suspend fun zipRescueCopy(copy: Path): Path = withContext(Dispatchers.IO) {
    val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "sumizuri-rescue"
    FileSystem.SYSTEM.deleteRecursively(folder)
    FileSystem.SYSTEM.createDirectories(folder)
    val zip = folder / "${copy.name}.zip"
    zipFolder(copy, zip)
    zip
}

// Copies the files of every library as they are, without opening any of them, so an app that keeps closing on start cannot lose them. The first library may live outside the folder of the app, and its file comes along with its journal files. The copy is made beside its place and moved there when whole, so a copy cut short never looks finished. A copy that replaces keeps the older one until the new one is whole.
fun copyLibrary(app: Path, name: String, library: Path? = null, replace: Boolean = false): Path {
    val fs = FileSystem.SYSTEM
    val folder = rescueFolder(app)
    val target = folder / name
    val making = folder / "$name.part"
    fs.deleteRecursively(making)
    fs.createDirectories(making)
    fs.list(app).forEach { path ->
        val meta = fs.metadataOrNull(path) ?: return@forEach
        when {
            // The lock file of a database belongs to the run that made it.
            meta.isRegularFile && !path.name.endsWith(".lck") -> fs.copy(path, making / path.name)

            meta.isDirectory && path.name in RescueFolders -> copyFolder(fs, path, making / path.name)
        }
    }
    library?.parent?.takeIf { it != app }?.let { place ->
        fs
            .list(place)
            .filter {
                it.name.startsWith(library.name) && !it.name.endsWith(".lck") &&
                    fs.metadataOrNull(it)?.isRegularFile == true
            }.forEach { fs.copy(it, making / it.name) }
    }
    if (replace) fs.deleteRecursively(target)
    fs.atomicMove(making, target)
    AppLog.info("backup", "the library was copied as it is to $target")
    return target
}

private fun copyFolder(fs: FileSystem, from: Path, to: Path) {
    fs.createDirectories(to)
    fs.list(from).forEach { path ->
        val meta = fs.metadataOrNull(path) ?: return@forEach
        if (meta.isDirectory) {
            copyFolder(fs, path, to / path.name)
        } else if (meta.isRegularFile) {
            fs.copy(path, to / path.name)
        }
    }
}
