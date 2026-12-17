package com.sumizuri.app.data.migration

import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.names
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.model.names

// A title of the work as the library has it now, with what was found for it. A match on a source that was removed since is let go, and the title waits for the next search when that was the one it would move to.
internal fun MigrationItem.refreshed(
    now: Title,
    from: String,
    categories: Set<Long>,
    installed: Set<String>,
): MigrationItem {
    val left = options.filter { it.source.id in installed }
    val lost = status != MigrationStatus.Moved && chosen != null && chosen.source.id !in installed
    val emptied = status == MigrationStatus.Review && left.isEmpty()
    return copy(
        title = now,
        fromName = from,
        shelves = categories,
        options = left,
        chosen = if (lost) null else chosen,
        byHand = byHand && !lost,
        status = if (lost || emptied) MigrationStatus.Queued else status,
    )
}

// The entries a source found with how alike each and the title are by their names, the closest first. What is alike to the name that was typed comes next when the title is not like any.
internal fun rankedByName(
    entries: Collection<SourceEntry>,
    title: Title,
    query: String,
): List<Pair<SourceEntry, Double>> {
    val mine = title.names
    return entries
        .map { it to MatchScoring.nameFit(mine, it.names) }
        .sortedWith(
            compareByDescending<Pair<SourceEntry, Double>> { (_, fit) -> fit }
                .thenByDescending { (entry, _) -> MatchScoring.titleSimilarity(query, entry.title) },
        )
}
