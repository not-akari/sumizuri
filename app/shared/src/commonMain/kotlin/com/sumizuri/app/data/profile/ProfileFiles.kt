package com.sumizuri.app.data.profile

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.backup.backupFolder
import com.sumizuri.app.data.library.coverFolder
import com.sumizuri.app.data.local.localFileAddress
import com.sumizuri.app.data.storage.places.PlaceKind
import com.sumizuri.app.data.storage.places.Places
import com.sumizuri.app.ui.kit.image.snapshotFolder
import okio.FileSystem
import okio.Path

// The folders named after the database of a profile that go with it: its downloads, its chosen covers and its page pictures.
private fun ownFolders(database: Path): List<Path> = Places.allFolders(PlaceKind.Downloads, database.toString()) +
    listOf(coverFolder(database.toString()), snapshotFolder(database.toString()))

// The folders of its automatic backups, in every place that has some.
private fun backupFolders(database: Path): List<Path> =
    (Places.allFolders(PlaceKind.Backups, database.toString()) + backupFolder(database.toString())).distinct()

// The files beside a database that belong to it: its journal, its lock, and what the syncs remember of it.
private fun sideFiles(database: Path, system: FileSystem): List<Path> =
    system.listOrNull(database.parent!!).orEmpty().filter {
        it.name.startsWith("${database.name}-") || it.name.startsWith("${database.name}.")
    }

// The names a new profile may not use, since something of another profile is still kept under them, such as the backups of one that was deleted. What the given database owns is left out.
internal fun leftoverFileNames(folder: Path, own: String?, system: FileSystem): List<String> {
    val sample = folder / "sample.db"
    val holders = (ownFolders(sample) + backupFolders(sample)).mapNotNull { it.parent }.distinct()
    val names = holders.flatMap { system.listOrNull(it).orEmpty() }.map { "${it.name}.db" } +
        system
            .listOrNull(folder)
            .orEmpty()
            .map { it.name }
            .filter { it.endsWith(".db") }
    return names.filterNot { it.equals(own, ignoreCase = true) }
}

// Gives everything of a profile that is not open the name of its new database. Either all of it moves or none, and nothing that is already there is replaced.
internal fun moveProfileFiles(from: Path, to: Path, system: FileSystem): Boolean {
    // While a drive with files of the profile is out, the profile keeps its file names, so nothing on the drive is left behind.
    if (!Places.allThere()) return false
    val folders = (ownFolders(from) + backupFolders(from))
        .zip(ownFolders(to) + backupFolders(to))
        .filter { (old, _) -> system.exists(old) }
    val sides = sideFiles(from, system).map { it to to.parent!! / (to.name + it.name.removePrefix(from.name)) }
    // The database goes last, so a move that is cut short is finished at the next start.
    val moves = folders + sides + (from to to)
    if (moves.any { (_, target) -> system.exists(target) }) return false
    val done = mutableListOf<Pair<Path, Path>>()
    try {
        for ((old, target) in moves) {
            system.atomicMove(old, target)
            done += old to target
        }
    } catch (failure: Throwable) {
        for ((old, target) in done.asReversed()) quietly { system.atomicMove(target, old) }
        return false
    }
    quietly { relinkCovers(from, to, system) }
    return true
}

// The titles hold the full address of a chosen cover, so it is written again after the covers moved.
private fun relinkCovers(from: Path, to: Path, system: FileSystem) {
    val covers = system.listOrNull(coverFolder(to.toString())).orEmpty()
    if (covers.isEmpty()) return
    val before = coverFolder(from.toString())
    BundledSQLiteDriver().open(to.toString()).use { connection ->
        for (cover in covers) {
            val titleId = cover.name.substringBefore('-').toLongOrNull() ?: continue
            connection.prepare("UPDATE title SET coverUrl = ? WHERE id = ? AND coverUrl = ?").use {
                it.bindText(1, localFileAddress(cover.toString()))
                it.bindLong(2, titleId)
                it.bindText(3, localFileAddress((before / cover.name).toString()))
                it.step()
            }
        }
    }
}

// Removes the database of a deleted profile with all that belongs only to it. Its automatic backups stay, as they may be the last copy of its library.
internal fun deleteProfileFiles(database: Path, system: FileSystem) {
    quietly { system.delete(database) }
    for (file in sideFiles(database, system)) quietly { system.delete(file) }
    for (folder in ownFolders(database)) quietly { system.deleteRecursively(folder) }
}
