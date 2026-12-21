package com.sumizuri.app.data.storage.places

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.download.SavingParts
import com.sumizuri.app.data.work.BusyKind
import com.sumizuri.app.data.work.BusyWork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.HashingSink
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.blackholeSink
import okio.buffer
import okio.use
import kotlin.coroutines.coroutineContext

// One thing that moves as a whole, such as a saved chapter, a backup or a title of local files.
internal class PlaceUnit(val from: Path, val to: Path)

// How far moving the files of a kind is. Left counts the things that stay in the old place because the new one has something else by that name.
data class PlaceMove(
    val running: Boolean,
    val done: Int = 0,
    val total: Int = 0,
    val left: Int = 0,
    val problem: String? = null,
)

// This many failures in a row mean the place itself has a problem, such as no room left, so the move stops.
private const val MostFailures = 3

// Moves files to the place chosen for them, one chapter, backup or title at a time. Each is copied under another name, read again to check it, given its name, and only then removed from the old place, so a stop at any moment loses nothing and the next start goes on.
object PlaceMoves {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val jobs = mutableMapOf<PlaceKind, Job>()
    private val mutable = MutableStateFlow<Map<PlaceKind, PlaceMove>>(emptyMap())
    val state: StateFlow<Map<PlaceKind, PlaceMove>> = mutable

    // Goes on with every move that was cut short, but not with one the person stopped.
    fun goOn() {
        for (kind in PlaceKind.entries) {
            val setting = Places.of(kind)
            if (setting.before.isNotEmpty() && !setting.stopped && jobs[kind]?.isActive != true) start(kind)
        }
    }

    fun start(kind: PlaceKind) {
        scope.launch {
            lock.withLock {
                jobs[kind]?.cancelAndJoin()
                if (Places.of(kind).stopped) Places.set(kind, Places.of(kind).copy(stopped = false))
                jobs[kind] = scope.launch { move(kind) }
            }
        }
    }

    // Stops moving until the person goes on. What moved already stays in the new place and the rest is used from the old one.
    fun stop(kind: PlaceKind) {
        scope.launch {
            lock.withLock {
                jobs[kind]?.cancelAndJoin()
                Places.set(kind, Places.of(kind).copy(stopped = true))
            }
        }
    }

    private suspend fun move(kind: PlaceKind) {
        val now = Places.of(kind).now.orEmpty()
        val sources = Places.of(kind).before.filter { Places.isThere(kind, it) }
        if (sources.isEmpty() || !Places.isThere(kind, now)) return
        mutable.update { it + (kind to PlaceMove(true)) }
        var left = 0
        var failures = 0
        var problem: String? = null
        try {
            BusyWork.keep(
                BusyKind.Moving,
                { mutable.value[kind]?.let { it.done to it.total } },
                { stop(kind) },
            ) {
                for (source in sources) {
                    val units = placeUnits(kind, source, now)
                    mutable.update { it + (kind to PlaceMove(true, 0, units.size, left)) }
                    for (unit in units) {
                        coroutineContext.ensureActive()
                        try {
                            if (!moveUnit(kind, unit)) left++
                            failures = 0
                        } catch (error: IOException) {
                            // One file may have a name the new drive does not take, and the others still move.
                            AppLog.warn("places", "${unit.from.name} did not move, ${error.message}")
                            problem = error.message ?: error.toString()
                            if (++failures == MostFailures) throw error
                        }
                        change(kind) { it.copy(done = it.done + 1, left = left) }
                    }
                    clearEmpty(kind, source)
                    if (placeUnits(kind, source, now).isEmpty() && !SavingParts.anyIn(Places.homesAt(kind, source))) {
                        Places.forget(kind, source)
                    }
                }
            }
            change(kind) { it.copy(running = false, problem = problem) }
            AppLog.info("places", "the ${kind.id} are in ${Places.folder(kind, "any.db")}, $left stayed behind")
        } catch (stopped: CancellationException) {
            change(kind) { it.copy(running = false) }
            throw stopped
        } catch (error: Throwable) {
            AppLog.error("places", "moving the ${kind.id} stopped", error)
            change(kind) { it.copy(running = false, problem = error.message ?: error.toString()) }
        }
    }

    private fun change(kind: PlaceKind, edit: (PlaceMove) -> PlaceMove) =
        mutable.update { all -> all + (kind to edit(all[kind] ?: PlaceMove(false))) }

    // Gives false when the thing stays where it was, since the new place has something else by its name.
    private suspend fun moveUnit(kind: PlaceKind, unit: PlaceUnit): Boolean {
        if (!PlaceFiles.exists(unit.from)) return true
        if (PlaceFiles.exists(unit.to)) {
            // A chapter in the new place was saved after the move began, or was moved just before a stop, so it is the one to keep.
            if (kind != PlaceKind.Downloads && !same(unit.from, unit.to)) return false
            PlaceFiles.deleteRecursively(unit.from)
            return true
        }
        val folder = unit.to.parent!!
        PlaceFiles.createDirectories(folder)
        if (runCatching { PlaceFiles.atomicMove(unit.from, unit.to) }.isSuccess) return true
        val part = folder / ".${unit.to.name}.moving"
        PlaceFiles.deleteRecursively(part)
        try {
            if (kind.folderName == null && isFolder(unit.from) && isSharedPlace(unit.to.toString())) {
                // The folder is the person's own, so only the title that moves in is kept out of the gallery.
                PlaceFiles.createDirectories(part)
                PlaceFiles.write(part / NoGallery) { }
            }
            copyChecked(unit.from, part)
            // It may have been deleted while it was copied, and then it must not come back.
            if (!PlaceFiles.exists(unit.from)) return true
            PlaceFiles.atomicMove(part, unit.to)
        } finally {
            quietly { PlaceFiles.deleteRecursively(part) }
        }
        PlaceFiles.deleteRecursively(unit.from)
        return true
    }
}

// Copies a file or folder and reads the copy again, and fails when a file is not the same.
internal suspend fun copyChecked(from: Path, to: Path, copied: (Long) -> Unit = {}) {
    coroutineContext.ensureActive()
    if (PlaceFiles.metadata(from).isDirectory) {
        PlaceFiles.createDirectories(to)
        for (child in PlaceFiles.list(from)) copyChecked(child, to / child.name, copied)
        return
    }
    val sink = HashingSink.sha256(PlaceFiles.sink(to))
    val bytes = PlaceFiles.source(from).use { source -> sink.buffer().use { it.writeAll(source) } }
    if (sink.hash != hashOf(to)) throw IOException("The copy of ${from.name} was not the same as the file")
    keepTime(from, to)
    copied(bytes)
}

private fun hashOf(path: Path) = HashingSource.sha256(PlaceFiles.source(path)).use { source ->
    source.buffer().use { it.readAll(blackholeSink()) }
    source.hash
}

private fun same(one: Path, two: Path): Boolean {
    val first = PlaceFiles.metadata(one)
    val second = PlaceFiles.metadata(two)
    if (first.isDirectory != second.isDirectory) return false
    if (!first.isDirectory) return first.size == second.size && hashOf(one) == hashOf(two)
    val names = PlaceFiles.list(one).map { it.name } - NoGallery
    return names.toSet() == (PlaceFiles.list(two).map { it.name } - NoGallery).toSet() &&
        names.all { same(one / it, two / it) }
}

// Everything a place holds of a kind and where each goes in another place.
internal fun placeUnits(kind: PlaceKind, from: String, to: String): List<PlaceUnit> {
    val (oldMain, oldProfiles) = Places.homesAt(kind, from)
    val (newMain, newProfiles) = Places.homesAt(kind, to)
    if (kind.folderName == null) return children(oldMain).map { PlaceUnit(it, newMain / it.name) }
    val owners = listOf(oldMain to newMain) +
        children(oldProfiles).filter { it != oldMain && isFolder(it) }.map { it to newProfiles / it.name }
    return owners.flatMap { (old, new) ->
        if (kind == PlaceKind.Backups) {
            children(old).filter { !isFolder(it) }.map { PlaceUnit(it, new / it.name) }
        } else {
            children(old).filter { it.name.toLongOrNull() != null }.flatMap { title ->
                children(title)
                    .filter { it.name.toLongOrNull() != null }
                    .map { PlaceUnit(it, new / title.name / it.name) }
            }
        }
    }
}

private fun isFolder(path: Path) = PlaceFiles.metadataOrNull(path)?.isDirectory == true

private fun children(folder: Path): List<Path> =
    PlaceFiles.listOrNull(folder).orEmpty().filter { !it.name.startsWith(".") }

// Removes the folders a move left empty, and the halves of chapters that nothing is saving any more.
private fun clearEmpty(kind: PlaceKind, address: String) {
    if (kind.folderName == null) return
    val (main, profiles) = Places.homesAt(kind, address)
    for (owner in children(profiles).filter { it != main && isFolder(it) } + main) {
        if (kind == PlaceKind.Downloads) {
            for (title in children(owner).filter { it.name.toLongOrNull() != null }) {
                children(title)
                    .filter { it.name.endsWith(".part") && !SavingParts.has(it) }
                    .forEach { quietly { PlaceFiles.deleteRecursively(it) } }
                if (children(title).isEmpty()) quietly { PlaceFiles.delete(title) }
            }
        }
        if (PlaceFiles.listOrNull(owner)?.isEmpty() == true) quietly { PlaceFiles.delete(owner) }
    }
}
