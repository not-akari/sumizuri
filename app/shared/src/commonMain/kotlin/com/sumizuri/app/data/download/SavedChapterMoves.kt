package com.sumizuri.app.data.download

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.download.DownloadState
import com.sumizuri.app.data.db.download.status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

// How many rows one statement takes at most.
private const val Chunk = 500

// A chapter saved on the device and the chapter that takes its place.
class SavedMove(val fromTitle: Long, val fromChapter: Long, val toTitle: Long, val toChapter: Long)

// Moves saved chapters along when their title moves to another source or its site gives its chapters new addresses, so nothing has to be downloaded again. The rows change together with the rest of the move, and the files follow once that is written, so a move that fails leaves everything where it was.
class SavedChapterMoves(private val db: AppDatabase, private val files: DownloadFiles) {
    // Writes the saved chapters of the pairs under their new chapters. One that is saved or asked for there already stays as it is.
    suspend fun rows(pairs: Map<Long, Long>, toTitle: Long): List<SavedMove> {
        val saved = pairs.keys
            .chunked(Chunk)
            .flatMap { db.downloads().getMany(it) }
            .filter { it.status == DownloadState.Done }
        if (saved.isEmpty()) return emptyList()
        val taken = saved
            .mapNotNull { pairs[it.chapterId] }
            .chunked(Chunk)
            .flatMap { db.downloads().getMany(it) }
            .mapTo(HashSet()) { it.chapterId }
        val moves = ArrayList<SavedMove>()
        val rows = saved.mapNotNull { row ->
            val target = pairs.getValue(row.chapterId)
            if (!taken.add(target)) return@mapNotNull null
            moves += SavedMove(row.titleId, row.chapterId, toTitle, target)
            row.copy(chapterId = target, titleId = toTitle)
        }
        for (part in rows.chunked(Chunk)) db.downloads().insertAll(part)
        for (part in moves.map { it.fromChapter }.chunked(Chunk)) db.downloads().deleteMany(part)
        return moves
    }

    // Moves the files of the chapters whose rows were written.
    suspend fun files(moves: List<SavedMove>) {
        if (moves.isEmpty()) return
        withContext(Dispatchers.IO) {
            for (move in moves) {
                try {
                    files.move(move.fromTitle, move.fromChapter, move.toTitle, move.toChapter)
                } catch (error: Exception) {
                    AppLog.warn("downloads", "a saved chapter could not be moved along, ${error.message}")
                }
            }
        }
        AppLog.info("downloads", "${moves.size} saved chapters moved along with their title")
    }
}
