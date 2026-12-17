package com.sumizuri.app.data.backup

import com.sumizuri.app.core.plainName
import com.sumizuri.app.data.db.title.TitleName
import com.sumizuri.app.data.model.AltNames

// The titles a backup brought that the library has already from their own source, each with the saved one, such as when the same backup was restored before. They are known by their source and their name alone, so only a name that is one title on both sides counts.
internal fun knownTitles(
    candidates: List<SourceCandidate>,
    library: List<TitleName>,
    sourcesOf: (SourceCandidate) -> List<String>,
): Map<Long, Long> {
    val brought = candidates.mapTo(HashSet()) { it.titleId }
    val saved = HashMap<Pair<String, String>, MutableSet<Long>>()
    for (title in library) {
        if (title.id in brought) continue
        for (name in AltNames.namesIn(title.altNames) + title.name) {
            val plain = plainName(name)
            if (plain.isNotEmpty()) saved.getOrPut(title.sourceId to plain) { mutableSetOf() } += title.id
        }
    }
    val names = library.filter { it.id in brought }.associate { it.id to plainName(it.name) }
    val found = candidates.mapNotNull { candidate ->
        val name = names[candidate.titleId] ?: return@mapNotNull null
        val same = sourcesOf(candidate).flatMap { saved[it to name].orEmpty() }.distinct()
        same.singleOrNull()?.let { candidate.titleId to it }
    }
    val claimed = found.groupingBy { it.second }.eachCount()
    return found.filter { claimed[it.second] == 1 }.toMap()
}
