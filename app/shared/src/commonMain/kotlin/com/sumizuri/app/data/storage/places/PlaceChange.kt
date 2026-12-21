package com.sumizuri.app.data.storage.places

import com.sumizuri.app.core.quietly
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.Path

// Room that is left free on a drive files are moved to.
internal const val SpareBytes = 100L * 1024 * 1024

// What the app found out about a place before anything is changed.
sealed interface PlaceLook {
    // It is the place in use already.
    data object Same : PlaceLook

    // It is in a folder the app uses, or holds one, so the files would get mixed up.
    data object Overlaps : PlaceLook

    // The app cannot write there.
    data object NotWritable : PlaceLook

    // The place can be used. The files and bytes are those that would move, and room says whether they fit. A place in use that is not there now keeps its files.
    data class Good(
        val kind: PlaceKind,
        val address: String,
        val files: Int,
        val bytes: Long,
        val free: Long?,
        val fits: Boolean,
        val shared: Boolean,
        val oldMissing: Boolean,
    ) : PlaceLook
}

// Looks at a place without changing anything. A picked folder gets a folder of the app inside it, for the kinds that need one of their own. An empty address is the usual place.
suspend fun lookAtPlace(kind: PlaceKind, picked: String): PlaceLook = withContext(Dispatchers.IO) {
    val now = Places.of(kind)
    val address = if (picked.isEmpty()) "" else runCatching { ownFolder(kind, picked) }.getOrNull()
    if (address == null) return@withContext PlaceLook.NotWritable
    if (address == now.now.orEmpty()) return@withContext PlaceLook.Same
    if (address.isNotEmpty()) {
        if (overlaps(kind, address)) return@withContext PlaceLook.Overlaps
        if (!canWrite(Places.pathOf(picked))) return@withContext PlaceLook.NotWritable
    }
    val sources = (listOf(now.now.orEmpty()) + now.before).filter { it != address && Places.isThere(kind, it) }
    val target = if (address.isEmpty()) Places.homesAt(kind, "").first else Places.pathOf(address)
    val sizes = sources.flatMap { source -> placeUnits(kind, source, address) }.map { sizeOf(it.from) }
    val bytes = sizes.sumOf { it.second }
    val free = freeAt(if (address.isEmpty()) target else Places.pathOf(picked))
    val instant = sources.all { sameDrive(Places.homesAt(kind, it).first, target) }
    PlaceLook.Good(
        kind,
        address,
        sizes.sumOf { it.first },
        bytes,
        free,
        instant || free == null || free > bytes + SpareBytes,
        address.isNotEmpty() && isSharedPlace(address),
        !Places.isThere(kind),
    )
}

// Starts using a place that was looked at. New files go there at once, and the ones the old place holds are moved after, read from where they are until then. Without moving, the old files stay where they are and are not looked at any more, which only local files may do.
suspend fun usePlace(look: PlaceLook.Good, moves: Boolean = true) = withContext(Dispatchers.IO) {
    val kind = look.kind
    if (look.address.isNotEmpty()) Places.mark(kind, look.address)
    val now = Places.of(kind)
    val old = now.now.orEmpty()
    Places.remember(kind, old)
    Places.set(
        kind,
        PlaceSetting(
            look.address.ifEmpty { null },
            (now.before + listOf(old).filter { moves }).distinct() - look.address -
                if (moves) emptySet() else setOf(old),
        ),
    )
    PlaceMoves.start(kind)
}

// The address of the folder the app uses in a picked one: its own from before, or a new one whose name is free.
private fun ownFolder(kind: PlaceKind, picked: String): String {
    val name = kind.folderName ?: return picked
    if (Places.isOurs(Places.pathOf(picked))) return picked
    val names = generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }
    val free = names.first { candidate ->
        val folder = Places.pathOf(picked) / candidate
        !PlaceFiles.exists(folder) || Places.isOurs(folder)
    }
    return if (picked.startsWith(FilesAppMark)) "$picked/$free" else (Places.pathOf(picked) / free).toString()
}

// Whether a folder is in one that is used for something else, or has one of those in it.
private fun overlaps(kind: PlaceKind, address: String): Boolean {
    val folder = Places.pathOf(address)
    val used = PlaceKind.entries.flatMap { other ->
        val setting = Places.of(other)
        (setting.before + setting.now.orEmpty())
            .filter { !(other == kind && it == address) }
            .flatMap { it ->
                if (it.isEmpty()) Places.homesAt(other, it).toList() else listOf(Places.pathOf(it))
            }
    } + listOfNotNull(Places.home.takeIf { !address.startsWith(FilesAppMark) })
    return used.any {
        isInside(folder, it) || isInside(it, folder) || pickedInside(folder, it) ||
            pickedInside(it, folder)
    }
}

// The same for folders picked on a phone, whose paths do not say that one is in the other, but the words for them do.
private fun pickedInside(path: Path, folder: Path): Boolean {
    val (inner, outer) = placeText(path.toString()) to placeText(folder.toString())
    if (inner == path.toString() || outer == folder.toString()) return false
    return outer.isEmpty() || "$inner/".startsWith("$outer/")
}

// Whether a path is a folder or is somewhere in it. The case of letters is not told apart, as on Windows and Mac.
fun isInside(path: Path, folder: Path): Boolean {
    fun text(of: Path) = of
        .toString()
        .replace('\\', '/')
        .trimEnd('/')
        .lowercase() + "/"
    return text(path).startsWith(text(folder))
}

private fun canWrite(folder: Path): Boolean = runCatching {
    PlaceFiles.createDirectories(folder)
    val test = folder / ".sumizuri-test"
    PlaceFiles.write(test) { writeUtf8("test") }
    PlaceFiles.delete(test)
}.isSuccess

// Whether a file can go from one folder to the other without being copied, which takes no room.
private fun sameDrive(from: Path, to: Path): Boolean = runCatching {
    val start = nearest(from) / ".sumizuri-test"
    val end = nearest(to) / ".sumizuri-test-moved"
    PlaceFiles.write(start) { writeUtf8("test") }
    try {
        PlaceFiles.atomicMove(start, end)
        PlaceFiles.delete(end)
    } finally {
        quietly { PlaceFiles.delete(start, mustExist = false) }
    }
}.isSuccess

private fun nearest(path: Path): Path = generateSequence(path) { it.parent }.first { PlaceFiles.exists(it) }

// How many files a file or folder has in it and how many bytes they take.
internal fun sizeOf(path: Path): Pair<Int, Long> {
    val facts = PlaceFiles.metadataOrNull(path) ?: return 0 to 0L
    if (!facts.isDirectory) return 1 to (facts.size ?: 0)
    return PlaceFiles.list(path).map(::sizeOf).fold(0 to 0L) { sum, one ->
        sum.first + one.first to sum.second + one.second
    }
}
