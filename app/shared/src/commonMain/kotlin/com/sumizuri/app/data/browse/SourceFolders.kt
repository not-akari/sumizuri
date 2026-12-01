package com.sumizuri.app.data.browse

import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.repo.SourceCategory
import com.sumizuri.app.source.repo.categoryOf
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlin.random.Random

// The folders of the sources. A source sits in the folder its repo gave it, unless the person moved it, and a folder of their own that was deleted sends its sources back.

// A folder the person made on this device.
@Serializable
data class OwnFolder(val id: String, val name: String)

sealed interface FolderKey {
    data class Factory(val category: SourceCategory) : FolderKey
    data class Own(val id: String) : FolderKey

    // Sources with no category, such as the ones of other repos.
    data object None : FolderKey
}

private const val FactoryMark = "cat:"
private const val OwnMark = "own:"

// How a folder is kept in the settings.
fun FolderKey.text(): String = when (this) {
    is FolderKey.Factory -> FactoryMark + category.key
    is FolderKey.Own -> OwnMark + id
    FolderKey.None -> ""
}

fun folderKeyOf(text: String): FolderKey? = when {
    text.startsWith(FactoryMark) -> SourceCategory.ofKey(text.removePrefix(FactoryMark))?.let { FolderKey.Factory(it) }
    text.startsWith(OwnMark) -> FolderKey.Own(text.removePrefix(OwnMark))
    else -> null
}

// The sources of one folder. Only the folders of the person have a name here, the others are named by their category.
data class SourceFolder(val key: FolderKey, val name: String?, val sources: List<InstalledSource>)

// Where the repo puts the source, before anything the person moved.
fun factoryFolderOf(source: InstalledSource): FolderKey =
    categoryOf(source)?.let { FolderKey.Factory(it) } ?: FolderKey.None

fun folderOf(source: InstalledSource, own: List<OwnFolder>, moved: Map<String, String>): FolderKey {
    val chosen = moved[source.id]?.let(::folderKeyOf)
    if (chosen is FolderKey.Factory) return chosen
    if (chosen is FolderKey.Own && own.any { it.id == chosen.id }) return chosen
    return factoryFolderOf(source)
}

// The folders in the order of the table of categories, then the person's by name, then the sources with no folder. A folder of the repo with nothing in it is left out, one of the person's is not.
fun foldersOf(shown: List<InstalledSource>, own: List<OwnFolder>, moved: Map<String, String>): List<SourceFolder> {
    val byName = compareBy<InstalledSource> { it.name.lowercase() }
    val inFolder = shown.groupBy { folderOf(it, own, moved) }.mapValues { (_, list) -> list.sortedWith(byName) }
    val factory = SourceCategory.entries.mapNotNull { category ->
        val key = FolderKey.Factory(category)
        inFolder[key]?.let { SourceFolder(key, null, it) }
    }
    val mine = own.sortedBy { it.name.lowercase() }.map { folder ->
        val key = FolderKey.Own(folder.id)
        SourceFolder(key, folder.name, inFolder[key].orEmpty())
    }
    val none = inFolder[FolderKey.None]?.let { listOf(SourceFolder(FolderKey.None, null, it)) }.orEmpty()
    return factory + mine + none
}

// The folders a source can be moved to, with the name of the person's: the repo folders of its kind, the person's, and no folder when its repo gives it none, so it can go back there.
fun moveChoices(source: InstalledSource, own: List<OwnFolder>): List<Pair<FolderKey, String?>> =
    SourceCategory.entries.filter { it.kind == source.kind }.map { FolderKey.Factory(it) to null } +
        own.sortedBy { it.name.lowercase() }.map { FolderKey.Own(it.id) to it.name } +
        listOfNotNull((FolderKey.None to null).takeIf { factoryFolderOf(source) == FolderKey.None })

// Where the sources were moved after one more is moved. Back to the folder of its repo, it is no longer moved at all, so a later change of the repo reaches it.
fun moved(before: Map<String, String>, sourceId: String, to: FolderKey, factory: FolderKey): Map<String, String> =
    if (to == factory || to == FolderKey.None) before - sourceId else before + (sourceId to to.text())

// What was moved after a folder of the person is deleted: its sources go back to the folder of their repo.
fun withoutFolder(before: Map<String, String>, folderId: String): Map<String, String> =
    before.filterValues { it != FolderKey.Own(folderId).text() }

// Saving what the person does. It is kept on this device, as the session is not synced.
suspend fun SessionRepository.moveSource(source: InstalledSource, to: FolderKey) =
    setBrowseFolderOf(moved(browseFolderOf().first(), source.id, to, factoryFolderOf(source)))

suspend fun SessionRepository.addBrowseFolder(name: String): FolderKey {
    val folders = browseFolders().first()
    // A folder of the same name is the one meant, so no two folders share a name.
    folders.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return FolderKey.Own(it.id) }
    val id = Random.nextLong().toULong().toString(36)
    setBrowseFolders(folders + OwnFolder(id, name))
    return FolderKey.Own(id)
}

// A new name for a folder of the person. A name another folder has already is left alone, as no two folders share one.
suspend fun SessionRepository.renameBrowseFolder(id: String, name: String) {
    val folders = browseFolders().first()
    if (folders.any { it.id != id && it.name.equals(name, ignoreCase = true) }) return
    setBrowseFolders(folders.map { if (it.id == id) it.copy(name = name) else it })
}
