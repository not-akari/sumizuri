package com.sumizuri.app.data.storage.places

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.quietly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val NoteName = "library-place.json"

// The mark of a folder a library is being copied into, so a copy that was cut short is known and made anew.
private const val CopyMark = ".sumizuri-copying"

// What belongs to one run of the app and not to the library.
private val RunFiles = setOf(NoteName, CopyMark, "instance.port", "build.port", "in-use.txt")

// What the app keeps in its folder. Only these leave a folder that may hold other things too.
private val OwnItems = setOf(
    "profiles", "backups", "browser", "browser-edge", "covers", "downloads", "local", "logs", "models", "pages",
    "avatars", "profiles.json", "places.json", "sync.json", "network.json", "nearby.json", "profile-pins.json",
    "anilist-season-covers.json", "tvmaze-season-covers.json", "start-color.txt", "build-links.args",
    "start-tries.txt", "safe-next.txt", "crash.txt", "crash-last.txt",
)

// The note in the usual folder: where the library is now, where it goes at the next start, and the folder it left that still has to be cleared. An empty next is the usual folder.
@Serializable
private data class HomeNote(
    val now: String? = null,
    val next: String? = null,
    val opens: Boolean = false,
    val leftover: String? = null,
    val problem: String? = null,
)

// Where the library of this computer is. The usual folder keeps a small note of the place it was moved to, which each start reads first.
object LibraryHome : LibraryPlace {
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var base: File
    private lateinit var open: File
    private val mutablePlan = MutableStateFlow(LibraryPlan())
    override val plan: StateFlow<LibraryPlan> = mutablePlan
    override val folder: String get() = open.absolutePath
    override val isUsual: Boolean get() = open == base

    // Whether the app has told where its library is, which the setup and the tools of the build do not.
    val isKnown: Boolean get() = ::open.isInitialized

    private fun noteOf(usual: File): HomeNote = runCatching {
        json.decodeFromString(HomeNote.serializer(), File(usual, NoteName).readText())
    }.getOrDefault(HomeNote())

    private fun keep(usual: File, note: HomeNote) {
        val target = File(usual, NoteName)
        if (note == HomeNote()) {
            target.delete()
        } else {
            val part = File(usual, "$NoteName.tmp")
            part.writeText(json.encodeToString(HomeNote.serializer(), note))
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        mutablePlan.value = LibraryPlan(note.next, note.opens, note.problem)
    }

    // The folder the library is in, by the note in its usual one.
    fun folderOf(usual: File): File = noteOf(usual).now?.let(::File) ?: usual

    // Whether the folder the library was moved to is there with the library in it.
    fun isThere(usual: File): Boolean = noteOf(usual).now?.let { hasLibrary(File(it)) } ?: true

    // Whether a start has something to do before the library opens.
    fun hasWork(usual: File): Boolean = noteOf(usual).let { it.next != null || it.leftover != null }

    // Opens the folder the library is in now, once nothing is left to do.
    fun use(usual: File): File {
        base = usual
        open = folderOf(usual).apply { mkdirs() }
        mutablePlan.value = noteOf(usual).let { LibraryPlan(it.next, it.opens, it.problem) }
        return open
    }

    // Takes a folder as the place of the library from now on, without moving anything. Null is the usual one.
    fun point(usual: File, to: File?) = keep(usual, HomeNote(now = to?.takeIf { it != usual }?.absolutePath))

    // A folder chosen in the setup is final, so a note in it that points elsewhere goes.
    fun settle(chosen: File) {
        if (noteOf(chosen).now != null) quietly { File(chosen, NoteName).delete() }
    }

    fun hasLibrary(folder: File): Boolean =
        !File(folder, CopyMark).exists() && (File(folder, "sumizuri.db").isFile || File(folder, "profiles.json").isFile)

    // Does what the last run planned: copies the library, checks the copy, changes the note, and only then clears the old folder. The library is where it was when any of it fails.
    suspend fun carryOut(usual: File, progress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        clearLeftover(usual)
        val note = noteOf(usual)
        val next = note.next ?: return@withContext
        val from = folderOf(usual)
        val to = if (next.isEmpty()) usual else File(next)
        try {
            if (note.opens) {
                check(hasLibrary(to)) { "There is no library in ${to.absolutePath}" }
                keep(usual, HomeNote(now = next.ifEmpty { null }))
                return@withContext
            }
            copyAll(from, to, progress)
            keep(usual, HomeNote(now = next.ifEmpty { null }, leftover = from.absolutePath))
            clearLeftover(usual)
        } catch (error: Exception) {
            AppLog.error("places", "the library could not be moved", error)
            quietly { if (File(to, CopyMark).exists()) clear(to) }
            keep(usual, note.copy(next = null, opens = false, problem = error.message ?: error.toString()))
        }
    }

    private suspend fun copyAll(from: File, to: File, progress: (Long, Long) -> Unit) {
        check(!hasLibrary(to)) { "There is a library in ${to.absolutePath} already" }
        to.mkdirs()
        if (File(to, CopyMark).exists()) clear(to)
        val items = itemsOf(from)
        // Looked at before the mark, since a marked folder is emptied when the copy fails.
        items.forEach { check(!File(to, it.name).exists()) { "${it.name} is in ${to.absolutePath} already" } }
        File(to, CopyMark).writeText("")
        val total = items.sumOf { sizeOf(it.absolutePath.toPath()).second }
        var done = 0L
        progress(0, total)
        for (item in items) {
            copyChecked(item.absolutePath.toPath(), File(to, item.name).absolutePath.toPath()) {
                done += it
                progress(done, total)
            }
        }
        check(File(to, CopyMark).delete()) { "The copy in ${to.absolutePath} could not be finished" }
    }

    // What of a folder is the library. A folder with the name of the app holds nothing else, so all of it counts there.
    private fun itemsOf(folder: File): List<File> {
        val ownFolder = "sumizuri" in folder.name.lowercase()
        return folder.listFiles().orEmpty().filter {
            it.name !in RunFiles && (ownFolder || it.name in OwnItems || it.name.startsWith("sumizuri.db"))
        }
    }

    private fun clear(folder: File) {
        for (item in itemsOf(folder)) item.deleteRecursively()
        File(folder, CopyMark).delete()
    }

    // Clears the folder the library left. What cannot be deleted now is tried again at the next start.
    private fun clearLeftover(usual: File) {
        val note = noteOf(usual)
        val old = note.leftover?.let(::File) ?: return
        if (old == folderOf(usual)) return keep(usual, note.copy(leftover = null))
        if (old.isDirectory) {
            // Never the only copy: the library must be in its new folder first.
            if (!hasLibrary(folderOf(usual))) return
            clear(old)
            if (old != usual) {
                RunFiles.forEach { File(old, it).delete() }
                if (old.list()?.isEmpty() == true) old.delete()
            }
            if (itemsOf(old).isNotEmpty()) return
        }
        keep(usual, note.copy(leftover = null))
    }

    override suspend fun look(picked: String): LibraryLook = withContext(Dispatchers.IO) {
        // The usual folder may also be picked by hand, where only the note is left in it.
        val chosen = if (picked.isEmpty()) base else File(picked)
        val toUsual = chosen == base
        if (chosen == open) return@withContext LibraryLook.Same
        if (!toUsual && hasLibrary(chosen)) return@withContext LibraryLook.Found(chosen.absolutePath)
        val target = when {
            toUsual || chosen.list()?.isEmpty() == true || chosen.name.equals("Sumizuri", true) -> chosen
            else -> File(chosen, "Sumizuri")
        }
        if (target == open) return@withContext LibraryLook.Same
        if (hasLibrary(target)) return@withContext LibraryLook.Found(if (toUsual) "" else target.absolutePath)
        val path = target.absolutePath.toPath()
        val here = open.absolutePath.toPath()
        // The usual folder may hold the library in a folder inside it, and only what the app put there counts.
        val overlaps = isInside(path, here) || isInside(here, path) ||
            PlaceKind.entries.flatMap { Places.of(it).run { before + now.orEmpty() } }.filter { it.isNotEmpty() }.any {
                isInside(path, Places.pathOf(it)) || isInside(Places.pathOf(it), path)
            }
        if (overlaps) return@withContext LibraryLook.Overlaps
        val test = File(chosen, ".sumizuri-test")
        val writable = runCatching {
            test.writeText("test")
            test.delete()
        }.getOrDefault(false)
        if (!writable ||
            (target.list().orEmpty().isNotEmpty() && target != base)
        ) {
            return@withContext LibraryLook.NotWritable
        }
        val bytes = itemsOf(open).sumOf { sizeOf(it.absolutePath.toPath()).second }
        val free = freeAt(chosen.absolutePath.toPath())
        LibraryLook.Good(
            if (target == base) "" else target.absolutePath,
            bytes,
            free,
            free == null || free > bytes + SpareBytes,
        )
    }

    override suspend fun planNext(address: String, opens: Boolean) = withContext(Dispatchers.IO) {
        keep(base, noteOf(base).copy(next = address, opens = opens, problem = null))
    }

    override suspend fun cancel() = withContext(Dispatchers.IO) {
        keep(base, noteOf(base).copy(next = null, opens = false, problem = null))
    }
}

actual fun libraryPlace(): LibraryPlace? = LibraryHome.takeIf { it.isKnown }
