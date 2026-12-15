package com.sumizuri.app.data.library

import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.setting.SettingEntity
import com.sumizuri.app.data.model.AltName
import com.sumizuri.app.data.model.AltNames
import com.sumizuri.app.data.model.Status
import com.sumizuri.app.data.text.nowMillis
import com.sumizuri.app.data.text.statusFromText
import com.sumizuri.app.source.model.CastMember
import com.sumizuri.app.source.model.SourceEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

// The parts of a title the person can write over by hand. A part written over is not replaced when the source says otherwise.
enum class EditedPart { Name, Author, Summary, Status, Genres }

// What the person wrote for a title.
data class DetailsEdit(
    val name: String,
    val author: String,
    val summary: String,
    val status: Status,
    val genres: List<String>,
)

// What the person changed on a title by hand, its details and its cover, and the source's say over the rest. The marks are kept with the settings, so the title table needs nothing new.
class TitleEdits(private val db: AppDatabase) {
    private fun editedKey(titleId: Long) = "title.edited.$titleId"

    private fun nameKey(titleId: Long) = "title.sourceName.$titleId"

    private fun customCoverKey(titleId: Long) = "cover.custom.$titleId"

    // The people of a title are kept with the notes of the device, as the source gives them again and a backup does not need them.
    private fun castKey(titleId: Long) = "memo.cast.$titleId"

    fun observeCast(titleId: Long): Flow<List<CastMember>> = db.settings().observe(castKey(titleId)).map { text ->
        text?.let { runCatching { Json.decodeFromString<List<CastMember>>(it) }.getOrNull() }.orEmpty()
    }

    suspend fun saveCast(titleId: Long, cast: List<CastMember>) {
        if (cast.isEmpty()) {
            db.settings().delete(castKey(titleId))
        } else {
            db.settings().put(SettingEntity(castKey(titleId), Json.encodeToString(cast)))
        }
    }

    private fun partsOf(value: String?): Set<EditedPart> = value
        .orEmpty()
        .split(',')
        .mapNotNull { name -> EditedPart.entries.firstOrNull { it.name == name } }
        .toSet()

    fun observeEdited(titleId: Long): Flow<Set<EditedPart>> = db.settings().observe(editedKey(titleId)).map(::partsOf)

    fun observeCustomCover(titleId: Long): Flow<Boolean> = db.settings().observe(customCoverKey(titleId)).map {
        it ==
            "true"
    }

    // Saves the details. A part that differs from what is saved now is kept from then on.
    suspend fun save(titleId: Long, edit: DetailsEdit) {
        val now = db.titles().get(titleId) ?: return
        val genres = edit.genres.map(String::trim).filter(String::isNotEmpty)
        val changed = buildSet {
            if (edit.name.trim() != now.name) add(EditedPart.Name)
            if (edit.author.trim() != now.author) add(EditedPart.Author)
            if (edit.summary.trim() != now.summary) add(EditedPart.Summary)
            if (edit.status.code != now.status) add(EditedPart.Status)
            if (genres.joinToString("\n") != now.genres) add(EditedPart.Genres)
        }
        if (changed.isEmpty()) return
        // The name the source gave is kept once, so a reset can put it back. The source never says the name again.
        if (EditedPart.Name in changed && db.settings().get(nameKey(titleId)) == null) {
            db.settings().put(SettingEntity(nameKey(titleId), now.name))
        }
        if (EditedPart.Name in changed) keepAltName(titleId, now.name)
        db.titles().setDetails(
            id = titleId,
            name = edit.name.trim().ifEmpty { now.name },
            author = edit.author.trim(),
            summary = edit.summary.trim(),
            status = edit.status.code,
            genres = genres.joinToString("\n"),
            now = nowMillis(),
        )
        val parts = partsOf(db.settings().get(editedKey(titleId))) + changed
        db.settings().put(SettingEntity(editedKey(titleId), parts.joinToString(",") { it.name }))
    }

    // Gives the source its say again. The name it gave comes back at once, and the rest with the next look at the source.
    suspend fun reset(titleId: Long) {
        db.settings().get(nameKey(titleId))?.let { name ->
            val now = db.titles().get(titleId)
            if (now !=
                null
            ) {
                db.titles().setDetails(titleId, name, now.author, now.summary, now.status, now.genres, nowMillis())
            }
        }
        db.settings().delete(nameKey(titleId))
        db.settings().delete(editedKey(titleId))
    }

    // Gives the source its say again over one part. The name it gave comes back at once, and the rest with the next look at the source.
    suspend fun resetPart(titleId: Long, part: EditedPart) {
        if (part == EditedPart.Name) {
            db.settings().get(nameKey(titleId))?.let { name ->
                val now = db.titles().get(titleId)
                if (now !=
                    null
                ) {
                    db.titles().setDetails(
                        titleId,
                        name,
                        now.author,
                        now.summary,
                        now.status,
                        now.genres,
                        nowMillis(),
                    )
                }
            }
            db.settings().delete(nameKey(titleId))
        }
        val left = partsOf(db.settings().get(editedKey(titleId))) - part
        if (left.isEmpty()) {
            db.settings().delete(editedKey(titleId))
        } else {
            db.settings().put(SettingEntity(editedKey(titleId), left.joinToString(",") { it.name }))
        }
    }

    // Makes a picture the cover of a title, and keeps it there when the source says its own cover again.
    suspend fun setCustomCover(titleId: Long, url: String) {
        db.titles().setCover(titleId, url, nowMillis())
        db.settings().put(SettingEntity(customCoverKey(titleId), "true"))
    }

    // Lets the source give the cover again, from the next look at it.
    suspend fun clearCustomCover(titleId: Long) = db.settings().delete(customCoverKey(titleId))

    // Takes in what a source says about a title it already has. A cover the person chose and the parts they wrote are not replaced.
    suspend fun applyDetails(titleId: Long, entry: SourceEntry) {
        val edited = partsOf(db.settings().get(editedKey(titleId)))
        db.titles().updateDetails(
            id = titleId,
            coverUrl = if (db.settings().get(customCoverKey(titleId)) == "true") null else entry.coverUrl,
            status = if (EditedPart.Status in edited) 0 else statusFromText(entry.status).code,
            summary = if (EditedPart.Summary in edited) "" else entry.description.orEmpty(),
            author = if (EditedPart.Author in edited) "" else entry.author.orEmpty(),
            genres = if (EditedPart.Genres in edited) "" else entry.genres.joinToString("\n"),
            rating = entry.rating,
            webUrl = entry.webUrl,
            volumesId = entry.volumesId,
            ageRating = entry.ageRating,
            now = nowMillis(),
        )
        saveCast(titleId, entry.cast)
        // The name the source gives is one of the names too, so it stays in the list once the title shows another.
        val given = listOfNotNull(entry.title.takeIf { it.isNotBlank() }?.let(::AltName)) + entry.altNames
        if (entry.altNames.isNotEmpty() || EditedPart.Name in edited) mergeAltNames(titleId, given, fromAniList = false)
    }

    // Keeps a name among the other names, for the name a title had before it was given another.
    private suspend fun keepAltName(titleId: Long, name: String) {
        val now = AltNames.read(db.titles().altNamesOf(titleId))
        if (now.none { it.name.equals(name, ignoreCase = true) }) {
            db.titles().setAltNames(titleId, AltNames.write(listOf(AltName(name)) + now))
        }
    }

    // Puts in the other names one place found, in place of what that place said before, and keeps those of the other place.
    suspend fun mergeAltNames(titleId: Long, names: List<AltName>, fromAniList: Boolean) {
        val now = AltNames.read(db.titles().altNamesOf(titleId))
        val given = names.map { it.copy(fromAniList = fromAniList) }
        val kept = now.filter { it.fromAniList != fromAniList }
        val merged = if (fromAniList) kept + given else given + kept
        db.titles().setAltNames(titleId, AltNames.write(AltNames.distinct(merged, besides = "")))
    }

    // Shows one of the other names as the name of the title, marked as written by hand so a change of the names setting leaves it as it is.
    suspend fun rename(titleId: Long, name: String) {
        val now = db.titles().get(titleId) ?: return
        if (name.trim() == now.name) {
            // The saved name itself is kept as it is, and only marked, so the names setting stops changing it.
            val parts = partsOf(db.settings().get(editedKey(titleId))) + EditedPart.Name
            db.settings().put(SettingEntity(editedKey(titleId), parts.joinToString(",") { it.name }))
            return
        }
        save(
            titleId,
            DetailsEdit(
                name,
                now.author,
                now.summary,
                Status.fromCode(
                    now.status,
                ),
                now.genres.split("\n").filter {
                    it.isNotBlank()
                },
            ),
        )
    }
}
