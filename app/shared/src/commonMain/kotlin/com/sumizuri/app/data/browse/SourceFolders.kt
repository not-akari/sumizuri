package com.sumizuri.app.data.browse

import com.sumizuri.app.data.settings.SessionRepository
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.repo.SourceCategory
import com.sumizuri.app.source.repo.categoryOf
import com.sumizuri.app.source.repo.repoKey
import com.sumizuri.app.source.repo.sameRepo
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlin.random.Random

// The folders of the sources. A source sits in the folder its repo gave it, or in a folder of its repo when it gave none, unless the person moved it. A folder of their own that was deleted sends its sources back.

// A folder the person made on this device.
@Serializable
data class OwnFolder(val id: String, val name: String)

sealed interface FolderKey {
    data class Factory(val category: SourceCategory) : FolderKey
    data class Own(val id: String) : FolderKey

    // The sources of one repo that gave them no category, by the address of the repo. Two ways to write the address of one repo make the same folder.
    class Repo(val url: String) : FolderKey {
        val key: String = repoKey(url)

        override fun equals(other: Any?): Boolean = other is Repo && other.key == key

        override fun hashCode(): Int = key.hashCode()
    }

    // Sources with no repo at all, such as ones added from a file.
    data object None : FolderKey
}

private const val FactoryMark = "cat:"
private const val OwnMark = "own:"
private const val RepoMark = "repo:"

// How a folder is kept in the settings.
fun FolderKey.text(): String = when (this) {
    is FolderKey.Factory -> FactoryMark + category.key
    is FolderKey.Own -> OwnMark + id
    is FolderKey.Repo -> RepoMark + url
    FolderKey.None -> ""
}

fun folderKeyOf(text: String): FolderKey? = when {
    text.startsWith(FactoryMark) -> SourceCategory.ofKey(text.removePrefix(FactoryMark))?.let { FolderKey.Factory(it) }
    text.startsWith(OwnMark) -> FolderKey.Own(text.removePrefix(OwnMark))
    text.startsWith(RepoMark) -> FolderKey.Repo(text.removePrefix(RepoMark))
    else -> null
}

// The sources of one folder. The folders of the person and of a repo have a name here, the others are named by their category.
data class SourceFolder(val key: FolderKey, val name: String?, val sources: List<InstalledSource>)

// Where the repo puts the source, before anything the person moved.
fun factoryFolderOf(source: InstalledSource): FolderKey = categoryOf(source)?.let { FolderKey.Factory(it) }
    ?: source.repoUrl?.takeIf { it.isNotBlank() }?.let { FolderKey.Repo(it) }
    ?: FolderKey.None

fun folderOf(source: InstalledSource, own: List<OwnFolder>, moved: Map<String, String>): FolderKey {
    val chosen = moved[source.id]?.let(::folderKeyOf)
    if (chosen is FolderKey.Factory) return chosen
    if (chosen is FolderKey.Own && own.any { it.id == chosen.id }) return chosen
    return factoryFolderOf(source)
}

// The person's folders by name, then the folders in the order of the table of categories, then one for each repo in the order the repos were added, then the sources with no repo. A folder of a repo with nothing in it is left out, one of the person's is not. A repo that was removed is named by its site.
fun foldersOf(
    shown: List<InstalledSource>,
    own: List<OwnFolder>,
    moved: Map<String, String>,
    // The names of the repos by their address, in the order they were added.
    repos: Map<String, String> = emptyMap(),
): List<SourceFolder> {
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
    val order = repos.keys.withIndex().associate { (index, url) -> repoKey(url) to index }
    val names = repos.mapKeys { repoKey(it.key) }
    val ofRepos = inFolder.keys
        .filterIsInstance<FolderKey.Repo>()
        .sortedWith(compareBy<FolderKey.Repo> { order[it.key] ?: Int.MAX_VALUE }.thenBy { it.url })
        .map { key -> SourceFolder(key, names[key.key], inFolder.getValue(key)) }
    val none = inFolder[FolderKey.None]?.let { listOf(SourceFolder(FolderKey.None, null, it)) }.orEmpty()
    return mine + factory + ofRepos + none
}

// The folders a source can be moved to, with their names: the category folders of its kind, the person's, and the folder of its repo or no folder when its repo gives it no category, so it can go back there.
fun moveChoices(
    source: InstalledSource,
    own: List<OwnFolder>,
    repos: Map<String, String> = emptyMap(),
): List<Pair<FolderKey, String?>> {
    val home = factoryFolderOf(source)
    val back = when (home) {
        is FolderKey.Repo -> home to repos.entries.firstOrNull { sameRepo(it.key, home.url) }?.value
        FolderKey.None -> home to null
        else -> null
    }
    return SourceCategory.entries.filter { it.kind == source.kind }.map { FolderKey.Factory(it) to null } +
        own.sortedBy { it.name.lowercase() }.map { FolderKey.Own(it.id) to it.name } +
        listOfNotNull(back)
}

// Where the sources were moved after one more is moved. Back to the folder of its repo, it is no longer moved at all, so a later change of the repo reaches it.
fun moved(before: Map<String, String>, sourceId: String, to: FolderKey, factory: FolderKey): Map<String, String> =
    if (to == factory || to is FolderKey.Repo ||
        to == FolderKey.None
    ) {
        before - sourceId
    } else {
        before + (sourceId to to.text())
    }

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
