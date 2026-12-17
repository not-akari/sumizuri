package com.sumizuri.app.feature.migration.single

import com.sumizuri.app.data.migration.MigrationPlan
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource

// A result whose name is at least this close to the name of the title counts as the same name, the way the move of many titles tells a clear match.
private const val SameName = 0.85

// How many results of a source without the same name show before the rest is asked for.
private const val FirstShown = 3

// An entry a source found, how alike it and the title are by their names, from 0 to 1, and whether the library has it already.
data class MigrateHit(val entry: SourceEntry, val fit: Double, val saved: Boolean = false) {
    val sameName: Boolean get() = fit >= SameName
}

// What one source found for the name that is searched, the closest first.
data class MigrateResult(
    val source: InstalledSource,
    val hits: List<MigrateHit> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
) {
    // The results that show at first: the ones with the same name, or else the few closest.
    val first: List<MigrateHit> get() = hits.filter { it.sameName }.ifEmpty { hits.take(FirstShown) }
}

// An entry the person picked, with what moving to it would carry over once its chapters are read.
data class MigrateChoice(
    val source: InstalledSource,
    val entry: SourceEntry,
    val plan: MigrationPlan? = null,
    // Whether the library has this entry too, so the two become one title.
    val joins: Boolean = false,
    val error: String? = null,
)

data class MigrateState(
    val loaded: Boolean = false,
    // The title that moves, or null when it is gone.
    val title: Title? = null,
    // The name of the source it comes from, as far as that is known.
    val from: String = "",
    val query: String = "",
    // The installed sources of the same kind that can be searched, and the ones that are ticked.
    val candidates: List<InstalledSource> = emptyList(),
    val chosen: Set<String> = emptySet(),
    val results: List<MigrateResult> = emptyList(),
    val picked: MigrateChoice? = null,
    val keepOld: Boolean = false,
    val working: Boolean = false,
    val problem: String? = null,
) {
    val searching: Boolean get() = results.any { it.loading }
}
