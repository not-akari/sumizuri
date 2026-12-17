package com.sumizuri.app.data.backup

import androidx.room3.withWriteTransaction
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.title.TitleOrigin
import com.sumizuri.app.data.library.ChapterCarry
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.library.sameTitle
import com.sumizuri.app.data.migration.TitleMigration
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.source.model.SourceEntry

// Gives a title of the library to the source it came from, keeping its row, its shelves, its marks and its bookmarks.
internal class TitleHandover(
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val carry: ChapterCarry,
    private val migration: TitleMigration,
) {
    // Gives the title to the source. One that is saved there already, also under a newer form of its address, takes this one in, so none shows twice.
    suspend fun take(titleId: Long, sourceId: String, found: SourceEntry): Boolean {
        val saved = db.sameTitle(sourceId, found)?.takeIf { it != titleId }
        if (saved != null) return join(titleId, saved)
        adopt(titleId, sourceId, found)
        return true
    }

    // Puts a title into the same one saved already, with its marks and shelves, and lets it go.
    suspend fun join(titleId: Long, savedId: Long): Boolean {
        val saved = db.titles().get(savedId)?.takeIf { it.id != titleId } ?: return false
        val entry = SourceEntry(url = saved.externalId, title = saved.name)
        migration.migrate(titleId, saved.sourceId, Kind.fromCode(saved.kind), entry, chapters = null, keepOld = false)
        return true
    }

    // Puts a title back to where it came from, so it shows among those without a source again.
    suspend fun giveBack(titleId: Long, origin: TitleOrigin) =
        db.titles().setOrigin(titleId, origin.sourceId, origin.externalId)

    // Moves the title to the source at the address the source knows it by, with the details it gave. Its chapters from the backup stay and are marked as brought, so the source's own take their place the first time they are read.
    private suspend fun adopt(titleId: Long, sourceId: String, entry: SourceEntry) = db.withWriteTransaction {
        db.titles().setOrigin(titleId, sourceId, entry.url)
        library.applyDetails(titleId, entry)
        library.learnName(titleId, entry.title)
        carry.mark(titleId)
    }
}
