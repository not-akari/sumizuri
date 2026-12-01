package com.sumizuri.app.data.storage

import com.sumizuri.app.core.log.AppLog
import kotlinx.cinterop.ExperimentalForeignApi
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

// The Documents folder of the app, which the Files app shows under On My iPhone, Sumizuri.
@OptIn(ExperimentalForeignApi::class)
actual fun visibleFolder(): Path? = NSFileManager.defaultManager
    .URLForDirectory(
        NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )?.path
    ?.toPath()

// Moves the local files and the backups of older versions, which were kept where the Files app cannot see them, into the Documents folder, and makes the folders of local files so the person sees where to put them.
fun bringIntoSight(app: Path) {
    val shown = visibleFolder() ?: return
    runCatching {
        moveChildren(app / "local", shown / "Local")
        moveChildren(app / "backups", shown / "Backups")
        moveChildren(app / "profiles" / "backups", shown / "Backups")
        FileSystem.SYSTEM.createDirectories(shown / "Local" / "Manga")
        FileSystem.SYSTEM.createDirectories(shown / "Local" / "Novels")
    }.onFailure { AppLog.warn("storage", "the files could not be moved into the Documents folder, ${it.message}") }
}

// Moves what a folder holds into another, going into a folder that is in both, and leaving a file that is in both where it was.
private fun moveChildren(from: Path, to: Path) {
    val files = FileSystem.SYSTEM
    if (!files.exists(from)) return
    files.createDirectories(to)
    for (child in files.list(from)) {
        val target = to / child.name
        if (!files.exists(target)) {
            files.atomicMove(child, target)
        } else if (files.metadata(child).isDirectory) {
            moveChildren(child, target)
        }
    }
}
