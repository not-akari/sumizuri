package com.sumizuri.app.data.library

import androidx.room3.withWriteTransaction
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.chapter.ChapterEntity
import com.sumizuri.app.data.db.progress.ProgressEntity
import com.sumizuri.app.data.db.setting.SettingEntity
import com.sumizuri.app.data.download.SavedChapterMoves
import com.sumizuri.app.data.download.SavedMove
import com.sumizuri.app.data.migration.matchChapters
import com.sumizuri.app.data.text.nowMillis
import com.sumizuri.app.source.model.SourceChapter

// How many rows one statement takes at most.
private const val Chunk = 500

private fun key(titleId: Long) = "chapters.carried.$titleId"

// The chapters a title brought with it when it came from a backup or moved to another source. Only the ones with something of the person's are brought: a read mark, a place, a bookmark, saved pages, or a late chapter taken off the updates page. They hold those until the source of the title lists its own chapters, which is asked when the title is opened or the library is checked, so nothing is read from the source while importing or moving. Then each mark and bookmark goes to the chapter of the source that is the same one, and the brought chapters that found theirs are let go.
class ChapterCarry(private val db: AppDatabase, private val saved: SavedChapterMoves) {
    // Says that the chapters of a title are brought ones, to be settled the next time its source lists its chapters.
    suspend fun mark(titleId: Long) = db.settings().put(SettingEntity(key(titleId), "1"))

    // Copies the chapters of one title that hold a mark, a bookmark or saved pages onto another, with their marks, and says they are brought. Only those asked for are brought when they are named, and the saved pages go along when the old title does not stay. Gives the saved chapters whose files are to be moved.
    suspend fun bring(from: Long, to: Long, only: Set<Long>? = null, withSaved: Boolean = true): List<SavedMove> {
        val marks = db.progress().allOf(from)
        val taken = db.progress().allOf(to).mapTo(HashSet()) { it.chapterId }
        val marked = marks.mapTo(HashSet()) { it.chapterId }
        val onDevice = if (withSaved) db.downloads().savedIdsOf(from).toHashSet() else emptySet()
        val newsFrom = nowMillis() - NewsWindow.inWholeMilliseconds
        val kept = db.chapters().allOf(from).filter {
            (only == null || it.id in only) &&
                (
                    it.id in marked || it.bookmarked || it.id in onDevice ||
                        (it.updateCleared && it.publishedAt >= newsFrom)
                    )
        }
        if (kept.isEmpty()) return emptyList()
        for (part in kept.chunked(
            Chunk,
        )) {
            db.chapters().insertAll(part.map { it.copy(id = 0, titleId = to, sourceOrder = -1) })
        }
        val idByUrl = db.chapters().allOf(to).associate { it.url to it.id }
        val pairs = kept.mapNotNull { chapter -> idByUrl[chapter.url]?.let { chapter.id to it } }.toMap()
        db.progress().putAll(marks.movedTo(to, pairs, taken))
        mark(to)
        return if (onDevice.isEmpty()) emptyList() else saved.rows(pairs, to)
    }

    // Whether the source of the title has listed its chapters before. Until then its list is the past of the title and no news. It is asked before the listed ones are saved.
    suspend fun isListed(titleId: Long): Boolean = db.chapters().isListed(titleId)

    // Whether the title still holds chapters brought from a backup or another source, whose places the chapters of the source take.
    suspend fun waiting(titleId: Long): Boolean = db.settings().get(key(titleId)) != null

    // Lets the chapters the source listed take the place of the brought ones, once they are saved. A title that brought none is left as it is. Each mark and bookmark goes to the chapter of the source that is the same one, and the brought chapter goes. A brought chapter that holds a mark or a bookmark and finds no chapter stays, so nothing read is lost to a list that numbers its chapters another way, and it is tried again the next time the source lists its chapters.
    suspend fun settle(titleId: Long, listed: List<SourceChapter>) {
        if (listed.isEmpty() || db.settings().get(key(titleId)) == null) return
        val moves = db.withWriteTransaction {
            val urls = listed.mapTo(HashSet()) { it.url }
            val (fresh, brought) = db.chapters().allOf(titleId).partition { it.url in urls }
            val pairs = matchChapters(brought, fresh)
            val marks = db.progress().allOf(titleId)
            val broughtIds = brought.mapTo(HashSet()) { it.id }
            // A chapter of the source that has a mark of its own keeps it.
            val taken = marks.filter { it.chapterId !in broughtIds }.mapTo(HashSet()) { it.chapterId }
            db.progress().putAll(marks.movedTo(titleId, pairs, taken))
            val bookmarked = brought.filter(ChapterEntity::bookmarked).mapNotNull { pairs[it.id] }
            for (part in bookmarked.chunked(Chunk)) db.chapters().setBookmarkedMany(part, true)
            keepCleared(brought, pairs)
            val moves = saved.rows(pairs, titleId)
            // The brought chapters that found theirs go, with their marks, and so do the ones that hold nothing.
            val held = marks.mapTo(HashSet()) { it.chapterId }
            held += db.downloads().savedIdsOf(titleId)
            val (gone, kept) = brought.partition { it.id in pairs || (it.id !in held && !it.bookmarked) }
            for (part in gone.map { it.id }.chunked(Chunk)) db.chapters().deleteMany(part)
            if (kept.isEmpty()) {
                db.settings().delete(key(titleId))
                if (gone.isNotEmpty()) {
                    AppLog.info(
                        "library",
                        "title $titleId settled ${brought.size} brought chapters, ${pairs.size} found their chapter",
                    )
                }
                return@withWriteTransaction moves
            }
            // What a kept one and the source call their chapters, so the log shows why they did not pair.
            val example = kept.first().let { "\"${it.name.orEmpty()}\" ${it.number}" }
            val numbers = fresh.map { it.number }
            val range = if (numbers.isEmpty()) "" else " from ${numbers.min()} to ${numbers.max()}"
            AppLog.warn(
                "library",
                "title $titleId settled ${gone.size} of ${brought.size} brought chapters, ${kept.size} with a mark found no chapter and stay, such as $example, while the source lists ${fresh.size}$range",
            )
            moves
        }
        saved.files(moves)
    }

    // Whether the source lists none of the chapters a title has, which happens when the site gave all of its chapters new addresses. It is asked before the listed ones are saved.
    suspend fun allMoved(titleId: Long, listed: List<SourceChapter>): Boolean {
        val saved = db.chapters().placesOf(titleId)
        if (saved.isEmpty() || listed.isEmpty()) return false
        val urls = listed.mapTo(HashSet()) { it.url }
        return saved.none { it.url in urls }
    }

    // Moves what the person did with chapters the source no longer lists to the ones it lists in their place, once those are saved, so a site that gives its chapters new addresses does not make read ones look unread. The pages saved on the device go along and the old copy goes. When all of them moved, the ones that hold nothing go too.
    suspend fun follow(titleId: Long, listed: List<SourceChapter>, allMoved: Boolean) {
        val urls = listed.mapTo(HashSet()) { it.url }
        val moves = db.withWriteTransaction {
            val (fresh, gone) = db.chapters().allOf(titleId).partition { it.url in urls }
            if (gone.isEmpty() || fresh.isEmpty()) return@withWriteTransaction emptyList()
            val marks = db.progress().allOf(titleId)
            val held = marks.mapTo(HashSet()) { it.chapterId }
            val onDevice = db.downloads().savedIdsOf(titleId).toHashSet()
            val wanted = gone.filter { allMoved || it.id in held || it.bookmarked || it.id in onDevice }
            val pairs = matchChapters(wanted, fresh)
            if (pairs.isEmpty()) return@withWriteTransaction emptyList()
            val freshIds = fresh.mapTo(HashSet()) { it.id }
            val taken = held.filterTo(HashSet()) { it in freshIds }
            // Of two old copies of one chapter the read one counts, so it is written last.
            db.progress().putAll(marks.sortedBy { it.read }.movedTo(titleId, pairs, taken))
            val bookmarked = gone.filter { it.bookmarked }.mapNotNull { pairs[it.id] }
            for (part in bookmarked.chunked(Chunk)) db.chapters().setBookmarkedMany(part, true)
            val moves = saved.rows(pairs, titleId)
            keepCleared(gone, pairs)
            for (part in pairs.keys.chunked(Chunk)) db.chapters().deleteMany(part)
            AppLog.info(
                "library",
                "title $titleId has ${pairs.size} chapters at new addresses, their marks moved along",
            )
            moves
        }
        saved.files(moves)
    }

    // What was taken off the updates page stays off it under its new chapter.
    suspend fun keepCleared(old: List<ChapterEntity>, pairs: Map<Long, Long>) {
        val cleared = old.filter { it.updateCleared }.mapNotNull { pairs[it.id] }
        for (part in cleared.chunked(Chunk)) db.chapters().setUpdateCleared(part, true)
    }

    // Forgets that a title has brought chapters, for a title that is removed.
    suspend fun forget(titleId: Long) = db.settings().delete(key(titleId))
}

// The marks on the chapters that take the place of the old ones, by the pairs of both. A chapter with a mark of its own already is left out.
internal fun List<ProgressEntity>.movedTo(
    titleId: Long,
    pairs: Map<Long, Long>,
    taken: Set<Long>,
): List<ProgressEntity> = mapNotNull { mark ->
    pairs[mark.chapterId]?.takeIf { it !in taken }?.let { mark.copy(chapterId = it, titleId = titleId) }
}
