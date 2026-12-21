package com.sumizuri.app.data.storage.places

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.backup.backupFolder
import com.sumizuri.app.data.download.downloadFolder
import com.sumizuri.app.data.local.localFolder
import com.sumizuri.app.data.storage.visibleFolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.random.Random

// The kinds of files whose place can be chosen. Downloads and backups are kept apart for each profile in a folder the app makes, and local files are read right from the folder picked.
enum class PlaceKind(val id: String, val folderName: String?) {
    Downloads("downloads", "Sumizuri Downloads"),
    Backups("backups", "Sumizuri Backups"),
    Manga("manga", null),
    Novels("novels", null),
}

// Where a kind of file is kept: the address of the place, null for the usual one, the places before it that still hold files, and whether the person stopped moving those. The usual place is written as an empty address in the list.
@Serializable
data class PlaceSetting(val now: String? = null, val before: List<String> = emptyList(), val stopped: Boolean = false)

@Serializable
private class KeptPlaces(
    val owner: String,
    val places: Map<String, PlaceSetting> = emptyMap(),
    val former: Map<String, List<String>> = emptyMap(),
    val home: String? = null,
)

// The address of a folder the Files app of an iPhone shows starts with this, since the full path there changes with every update of the app.
internal const val FilesAppMark = "files:"

// The file that marks a folder as made by this app on this device. A place without it is not there, such as a drive that was taken out and left an empty folder.
private const val Marker = ".sumizuri-place"

// Android looks for this file and then leaves the pictures of the folder out of the gallery.
internal const val NoGallery = ".nomedia"

// The key the former folders of the whole library are kept under.
private const val Library = "library"

// Where the app keeps the files whose place can be chosen. The choices belong to this device, so they are in a file of their own that no sync and no backup carries.
object Places {
    private val json = Json { ignoreUnknownKeys = true }
    private var file: Path? = null
    private var mainDatabase: Path? = null
    private var profileFolder: Path? = null
    private var owner = ""
    private var former = emptyMap<String, List<String>>()
    private val mutable = MutableStateFlow<Map<PlaceKind, PlaceSetting>>(emptyMap())
    val setting: StateFlow<Map<PlaceKind, PlaceSetting>> = mutable

    // The folder of the app, which no place may be picked inside.
    val home: Path? get() = file?.parent

    // Reads the choices, before any file of a profile is looked for.
    fun load(from: Path, main: Path, profiles: Path) {
        file = from
        mainDatabase = main
        profileFolder = profiles
        val kept = runCatching {
            FileSystem.SYSTEM.read(from) { json.decodeFromString(KeptPlaces.serializer(), readUtf8()) }
        }.getOrNull()
        owner = kept?.owner ?: Random.nextLong().toULong().toString(36)
        former = kept?.former.orEmpty()
        mutable.value = PlaceKind.entries.mapNotNull { kind -> kept?.places?.get(kind.id)?.let { kind to it } }.toMap()
        // A library that was moved while the app was closed is remembered, as titles hold full paths of covers in it.
        val moved = kept?.home?.takeIf { it != from.parent.toString() }
        if (moved != null) former = former + (Library to (former[Library].orEmpty() + moved).distinct())
        if (moved != null || (kept != null && kept.home == null)) save()
    }

    private fun save() {
        val target = file ?: return
        val kept = KeptPlaces(owner, mutable.value.mapKeys { it.key.id }, former, target.parent.toString())
        val part = target.parent!! / "${target.name}.tmp"
        FileSystem.SYSTEM.write(part) { writeUtf8(json.encodeToString(KeptPlaces.serializer(), kept)) }
        FileSystem.SYSTEM.atomicMove(part, target)
    }

    fun of(kind: PlaceKind): PlaceSetting = mutable.value[kind] ?: PlaceSetting()

    internal fun set(kind: PlaceKind, setting: PlaceSetting) {
        mutable.value += kind to setting
        save()
    }

    // The path an address stands for.
    fun pathOf(address: String): Path = if (address.startsWith(FilesAppMark)) {
        (visibleFolder() ?: error("This device has no folder in the Files app")) / address.removePrefix(FilesAppMark)
    } else {
        address.toPath()
    }

    // The folder of a kind for the profile of a database, in the place with the address given.
    private fun folderAt(kind: PlaceKind, address: String, database: String): Path = when {
        address.isEmpty() -> usual(kind, database)
        kind.folderName == null -> pathOf(address)
        isMain(database) -> pathOf(address) / MainName
        else -> pathOf(address) / ProfilesName / database.toPath().name.substringBeforeLast('.')
    }

    private fun usual(kind: PlaceKind, database: String): Path = when (kind) {
        PlaceKind.Downloads -> downloadFolder(database)
        PlaceKind.Backups -> backupFolder(database)
        PlaceKind.Manga -> localFolder(mainDatabase?.toString().orEmpty()) / "Manga"
        PlaceKind.Novels -> localFolder(mainDatabase?.toString().orEmpty()) / "Novels"
    }

    private fun isMain(database: String): Boolean = database.toPath().parent != profileFolder

    // The folders of all profiles in a place: the one of the first profile, and the one that holds a folder for each other profile.
    internal fun homesAt(kind: PlaceKind, address: String): Pair<Path, Path> =
        folderAt(kind, address, mainDatabase.toString()) to
            folderAt(kind, address, (profileFolder!! / "any.db").toString()).parent!!

    // Whether a place is there and is the one the app made. The usual place always is.
    fun isThere(kind: PlaceKind, address: String = of(kind).now.orEmpty()): Boolean {
        if (address.isEmpty()) return true
        return runCatching {
            val root = pathOf(address)
            if (kind.folderName == null) {
                PlaceFiles.metadataOrNull(root)?.isDirectory == true
            } else {
                PlaceFiles.read(root / Marker) { readUtf8() } == owner
            }
        }.getOrDefault(false)
    }

    // The folder a kind is written to now, whether it is there or not.
    fun folder(kind: PlaceKind, database: String = ""): Path = folderAt(kind, of(kind).now.orEmpty(), database)

    // The folders to look for files in: the one used now, then the ones before it that still hold some. Places that are not there are left out.
    fun folders(kind: PlaceKind, database: String = ""): List<Path> {
        val now = of(kind)
        return (listOf(now.now.orEmpty()) + now.before)
            .filter { isThere(kind, it) }
            .map { folderAt(kind, it, database) }
    }

    // Every folder of a kind for a profile, also those that are not there now.
    fun allFolders(kind: PlaceKind, database: String): List<Path> =
        (listOf(of(kind).now.orEmpty()) + of(kind).before).map { folderAt(kind, it, database) }

    // Whether every place that holds files of profiles is there, so a profile can be renamed with all of them.
    fun allThere(): Boolean = PlaceKind.entries.filter { it.folderName != null }.all { kind ->
        (listOf(of(kind).now.orEmpty()) + of(kind).before).all { isThere(kind, it) }
    }

    // Makes the folder of a place and marks it as made by this app.
    internal fun mark(kind: PlaceKind, address: String) {
        val root = pathOf(address)
        PlaceFiles.createDirectories(root)
        if (kind.folderName == null) return
        PlaceFiles.write(root / Marker) { writeUtf8(owner) }
        quietly { PlaceFiles.write(root / NoGallery) { } }
    }

    // Whether a folder has the mark of this app on this device.
    internal fun isOurs(folder: Path): Boolean =
        runCatching { PlaceFiles.read(folder / Marker) { readUtf8() } == owner }.getOrDefault(false)

    // Keeps where a kind was, so a page that is open and a cover that holds a full path into it are still found.
    internal fun remember(kind: PlaceKind, address: String) {
        val path = if (kind.folderName != null) address else folderAt(kind, address, "").toString()
        former = former + (kind.id to (former[kind.id].orEmpty().filter { it != path } + path))
        save()
    }

    // Takes a place that holds nothing any more off the list, and removes its folder when only the marks of the app are left in it.
    internal fun forget(kind: PlaceKind, address: String) {
        set(kind, of(kind).let { it.copy(before = it.before - address, stopped = false) })
        if (address.isEmpty() || address == of(kind).now) return
        if (kind.folderName != null) {
            quietly {
                val root = pathOf(address)
                for (name in listOf(MainName, ProfilesName)) quietly { PlaceFiles.delete(root / name) }
                if (PlaceFiles.list(root).all { it.name == Marker || it.name == NoGallery }) {
                    PlaceFiles.deleteRecursively(root)
                }
            }
        }
        if (mutable.value.values.none { address == it.now || address in it.before }) letGoOfPlace(address)
        AppLog.info("places", "nothing is left in ${placeText(address)}")
    }

    // The path of a file that may have moved with its folder since the path was kept.
    fun find(path: String): String {
        if (former.isEmpty() || PlaceFiles.exists(path.toPath())) return path
        var tries = setOf(path)
        // A file may have moved with the library first and with its own folder after.
        repeat(2) {
            tries = tries + tries.flatMap(::laterPaths)
            tries.firstOrNull { PlaceFiles.exists(it.toPath()) }?.let { return it }
        }
        return path
    }

    private fun laterPaths(path: String): List<String> = former.flatMap { (id, roots) ->
        val kind = PlaceKind.entries.firstOrNull { it.id == id }
        val moves: List<Pair<String, Path>> = when {
            id == Library -> roots.flatMap { root -> listOfNotNull(home).map { root to it } }
            kind == null -> emptyList()
            kind.folderName == null -> roots.flatMap { root -> folders(kind).map { root to it } }
            else -> roots.flatMap { profileMoves(kind, it) }
        }
        moves.mapNotNull { (root, target) -> restOf(path, root)?.let { "$target/$it".toPath().toString() } }
    }

    // The folders of the profiles in a place, each with the one it has in every place there is now.
    private fun profileMoves(kind: PlaceKind, address: String): List<Pair<String, Path>> {
        val (main, profiles) = homesAt(kind, address)
        return (of(kind).before + of(kind).now.orEmpty()).filter { it != address && isThere(kind, it) }.flatMap {
            val (newMain, newProfiles) = homesAt(kind, it)
            listOf(main.toString() to newMain, profiles.toString() to newProfiles)
        }
    }

    // What of a path comes after a folder, or null when it is not in it.
    private fun restOf(path: String, folder: String): String? {
        val start = folder.replace('\\', '/').trimEnd('/') + "/"
        return path.replace('\\', '/').takeIf { it.startsWith(start) }?.removePrefix(start)
    }

    private const val MainName = "Main"
    private const val ProfilesName = "Profiles"
}
