package com.sumizuri.app.data.library

import com.sumizuri.app.core.plainName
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
        resetName(titleId)
        db.settings().delete(editedKey(titleId))
    }

    private suspend fun resetName(titleId: Long) {
        val name = db.settings().get(nameKey(titleId)) ?: return
        db.titles().get(titleId)?.let { now ->
            db.titles().setDetails(titleId, name, now.author, now.summary, now.status, now.genres, nowMillis())
        }
        db.settings().delete(nameKey(titleId))
    }

    // Gives the source its say again over one part. The name it gave comes back at once, and the rest with the next look at the source.
    suspend fun resetPart(titleId: Long, part: EditedPart) {
        if (part == EditedPart.Name) resetName(titleId)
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
        val others = AltNames.of(entry.altNames, entry.description)
        val given = listOfNotNull(entry.title.takeIf { it.isNotBlank() }?.let(::AltName)) + others
        if (others.isNotEmpty() || EditedPart.Name in edited) mergeAltNames(titleId, given, fromAniList = false)
    }

    // Keeps a name the source lists a title under, when the title is not known by it yet.
    suspend fun learnName(titleId: Long, name: String) {
        if (name.isNotBlank() &&
            plainName(name) != plainName(db.titles().nameOf(titleId).orEmpty())
        ) {
            keepAltName(titleId, name)
        }
    }

    private suspend fun keepAltName(titleId: Long, name: String) = keepNames(titleId, listOf(AltName(name)))

    // Keeps names among the other names whatever the source says later, such as the one a title had before it was given another or moved.
    suspend fun keepNames(titleId: Long, names: List<AltName>) {
        val now = AltNames.read(db.titles().altNamesOf(titleId))
        val known = now.mapTo(HashSet()) { it.name.trim().lowercase() }
        val fresh = names
            .filter { it.name.isNotBlank() && known.add(it.name.trim().lowercase()) }
            .map { it.copy(kept = !it.fromAniList) }
        if (fresh.isNotEmpty()) db.titles().setAltNames(titleId, AltNames.write(fresh + now))
    }

    // Puts in the other names one place found, in place of what that place said before, and keeps those of the other place and the ones to keep.
    suspend fun mergeAltNames(titleId: Long, names: List<AltName>, fromAniList: Boolean) {
        val now = AltNames.read(db.titles().altNamesOf(titleId))
        val given = names.map { it.copy(fromAniList = fromAniList) }
        val kept = now.filter { it.kept || it.fromAniList != fromAniList }
        val merged = if (fromAniList) kept + given else given + kept
        val lasting = now.filter { it.kept }.mapTo(HashSet()) { it.name.trim().lowercase() }
        val names = AltNames.distinct(merged, besides = "").map {
            if (it.name.trim().lowercase() in
                lasting
            ) {
                it.copy(kept = true)
            } else {
                it
            }
        }
        db.titles().setAltNames(titleId, AltNames.write(names))
    }

    // Gives what the person wrote and chose for a title to the one that takes its place, with every name it was known by. What was written for the other one by hand stays.
    suspend fun carryOver(from: Long, to: Long, forget: Boolean) {
        val old = db.titles().get(from) ?: return
        val now = db.titles().get(to) ?: return
        val theirs = partsOf(db.settings().get(editedKey(to)))
        val parts = partsOf(db.settings().get(editedKey(from))) - theirs
        if (parts.isNotEmpty()) {
            if (EditedPart.Name in parts) db.settings().put(SettingEntity(nameKey(to), now.name))
            db.titles().setDetails(
                id = to,
                name = if (EditedPart.Name in parts) old.name else now.name,
                author = if (EditedPart.Author in parts) old.author else now.author,
                summary = if (EditedPart.Summary in parts) old.summary else now.summary,
                status = if (EditedPart.Status in parts) old.status else now.status,
                genres = if (EditedPart.Genres in parts) old.genres else now.genres,
                now = nowMillis(),
            )
            db.settings().put(SettingEntity(editedKey(to), (theirs + parts).joinToString(",") { it.name }))
        }
        val cover = old.coverUrl
        // A picture from the device is a file of the one title, so it goes along only when that title goes away.
        val shareable = forget || cover?.startsWith("http") == true
        if (cover != null && shareable && db.settings().get(customCoverKey(from)) == "true" &&
            db.settings().get(customCoverKey(to)) != "true"
        ) {
            setCustomCover(to, cover)
        }
        val before = listOfNotNull(old.name, db.settings().get(nameKey(from))).map { AltName(it) }
        keepNames(to, before + AltNames.read(old.altNames))
        // The details show at once and not only after the new source is asked.
        db.titles().addMissing(to, old.status, old.summary, old.author, old.genres, altNames = "")
        if (!forget) return
        for (key in listOf(
            editedKey(from),
            nameKey(from),
            customCoverKey(from),
            castKey(from),
        )) {
            db.settings().delete(key)
        }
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
