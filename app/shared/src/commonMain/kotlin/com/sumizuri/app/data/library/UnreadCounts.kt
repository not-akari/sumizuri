package com.sumizuri.app.data.library

import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.chapter.UpdateRow
import com.sumizuri.app.data.db.setting.SettingEntity
import com.sumizuri.app.data.db.title.UnreadCount
import com.sumizuri.app.data.migration.numberKey
import com.sumizuri.app.data.model.Facet
import com.sumizuri.app.data.model.chapterTags
import com.sumizuri.app.data.model.facetsFrom
import com.sumizuri.app.data.model.facetsOf
import com.sumizuri.app.data.settings.HiddenFacetsPrefix
import com.sumizuri.app.data.settings.HideDuplicatesKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

// How many titles one question to the database names at most.
private const val Chunk = 500

// How many chapters of each title are not read. The languages, groups and labels a title hides are as good as not there, as on its own page, so they are not counted and not new. Few titles hide any, so the database counts them all and only those few are counted again here.
internal class UnreadCounts(private val db: AppDatabase) {
    private val hidden: Flow<Map<Long, Set<Facet>>> =
        db
            .settings()
            .observeWithPrefix(HiddenFacetsPrefix)
            .distinctUntilChanged()
            .map(::hiddenOf)

    // The counts of the whole library. With repeated chapters hidden, each chapter number counts once, so the numbers on the covers match the list on the title page.
    @OptIn(ExperimentalCoroutinesApi::class)
    val all: Flow<Map<Long, UnreadCount>> =
        db
            .settings()
            .observe(HideDuplicatesKey)
            .map { it == "true" }
            .distinctUntilChanged()
            .flatMapLatest { once ->
                val counts = if (once) db.titles().observeUnreadCountsOnce() else db.titles().observeUnreadCounts()
                combine(counts, hidden) { rows, hiding ->
                    rows.associate { row ->
                        row.titleId to (hiding[row.titleId]?.let { shownCount(row.titleId, it, once) } ?: row)
                    }
                }
            }

    // The count of one title, for its own page.
    fun of(titleId: Long): Flow<UnreadCount> = combine(db.titles().observeUnreadCount(titleId), hidden) { row, hiding ->
        hiding[titleId]?.let { shownCount(titleId, it, once = false) } ?: row
    }

    // New chapters without the ones their titles hide.
    fun shown(rows: Flow<List<UpdateRow>>): Flow<List<UpdateRow>> = combine(rows, hidden) { updates, hiding ->
        val gone = updates
            .mapTo(HashSet()) { it.titleId }
            .flatMapTo(HashSet()) { id -> hiding[id]?.let { hiddenIds(id, it) }.orEmpty() }
        if (gone.isEmpty()) updates else updates.filter { it.id !in gone }
    }

    // The number of new chapters without the ones their titles hide. The kind is the one that was counted, or none for all.
    fun shownNumber(count: Flow<Int>, kind: Int = -1): Flow<Int> = combine(count, hidden) { all, hiding ->
        val gone = hiding.flatMapTo(HashSet()) { (id, facets) -> hiddenIds(id, facets) }
        if (gone.isEmpty()) return@combine all
        all -
            hiding.keys.chunked(Chunk).sumOf { ids -> db.chapters().unreadUpdateIdsOf(ids, kind).count { it in gone } }
    }

    // The titles of the library with a chapter left to read.
    suspend fun withUnread(): List<Long> {
        val hiding = hiddenOf(db.settings().withPrefix(HiddenFacetsPrefix))
        return db.titles().libraryIdsWithUnread().filter { id ->
            hiding[id]?.let { shownCount(id, it, once = false).unread > 0 } ?: true
        }
    }

    private fun hiddenOf(rows: List<SettingEntity>): Map<Long, Set<Facet>> = rows
        .mapNotNull { row ->
            row.name
                .removePrefix(
                    HiddenFacetsPrefix,
                ).toLongOrNull()
                ?.let { it to facetsFrom(row.value) }
        }.filter { (_, facets) -> facets.isNotEmpty() }
        .toMap()

    private suspend fun hiddenIds(titleId: Long, hidden: Set<Facet>): List<Long> = db
        .chapters()
        .slotsOf(titleId)
        .filter { it.hiddenBy(hidden) }
        .map { it.id }

    private suspend fun shownCount(titleId: Long, hidden: Set<Facet>, once: Boolean): UnreadCount {
        val chapters = db.chapters().slotsOf(titleId).filterNot { it.hiddenBy(hidden) }
        val read = db
            .progress()
            .allOf(titleId)
            .filter { it.read }
            .mapTo(HashSet()) { it.chapterId }
        if (!once) return UnreadCount(titleId, chapters.count { it.id !in read }, chapters.size)
        val copies = chapters.groupBy { it.season to numberKey(it.number) }.values
        return UnreadCount(titleId, copies.count { same -> same.none { it.id in read } }, copies.size)
    }
}
