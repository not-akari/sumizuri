package com.sumizuri.app.data.library

import com.sumizuri.app.core.plainName
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.model.AltNames
import com.sumizuri.app.source.model.SourceEntry
import kotlinx.coroutines.flow.first

// Finds the title of the library a source entry stands for. Some sites write an address as an id and then the name, and change the name part later, so a title saved before would look like a new one with nothing read. An entry with the same id is taken as the same title when the id could not be a word, or when they share a name.
internal suspend fun AppDatabase.sameTitle(sourceId: String, entry: SourceEntry): Long? {
    titles().findId(sourceId, entry.url)?.let { return it }
    val id = idPart(entry) ?: return null
    val names = namesOf(entry.title, entry.altNames.map { it.name })
    return titles()
        .startingWith(sourceId, "$id-", "$id.")
        .firstOrNull { saved ->
            isSurelyId(id) || namesOf(saved.name, AltNames.namesIn(saved.altNames)).any { it in names }
        }?.id
}

// Looks for titles of the library among the entries a source listed, and gives the ones saved under an older form of their address. A site may also list a title under another name than it was saved with, so that name is kept too and the search of the library finds it.
suspend fun LibraryRepository.recognize(sourceId: String, entries: List<SourceEntry>): Set<String> {
    val saved = savedKeys(sourceId).first()
    val ids = saved.mapTo(HashSet()) { it.substringBefore('-') }
    val moved = HashSet<String>()
    for (entry in entries) {
        if (entry.url !in saved && idPart(entry) !in ids) continue
        val titleId = savedId(sourceId, entry, moved = true) ?: continue
        learnName(titleId, entry.title)
        if (entry.url !in saved) moved += entry.url
    }
    return moved
}

// The id an address starts with, or null when it starts with the name itself.
private fun idPart(entry: SourceEntry): String? = entry.url.substringBefore('-', "").takeIf { part ->
    part.length >= 2 && part.all(Char::isLetterOrDigit) && !plainName(entry.title).startsWith(part.lowercase())
}

// Letters and digits mixed in a way no word of a name is, unlike 100th or level99.
internal fun isSurelyId(id: String): Boolean =
    id.length >= 4 && id.any(Char::isDigit) && id.any(Char::isLetter) && !WordWithNumber.matches(id)

private val WordWithNumber = Regex("\\d+[a-z]{0,2}|[a-z]{3,}\\d+", RegexOption.IGNORE_CASE)

private fun namesOf(name: String, others: List<String>): Set<String> =
    (others + name).map(::plainName).filterTo(HashSet()) { it.isNotEmpty() }
