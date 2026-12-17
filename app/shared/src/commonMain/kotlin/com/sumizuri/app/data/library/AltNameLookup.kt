package com.sumizuri.app.data.library

import androidx.room3.withWriteTransaction
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.setting.SettingEntity
import com.sumizuri.app.data.model.AltName
import com.sumizuri.app.data.model.AltNames
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.text.nowMillis
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

private const val Tag = "names"

// Noted once the texts of the titles were read for other names.
private const val TextsRead = "memo.names.texts"

// How many titles one request to AniList asks for.
private const val Batch = 6

// The wait between requests while the whole library is looked up, to stay well inside what AniList allows in a minute.
private const val LibraryPauseMs = 3_000L

// How alike a found name must be to the name of the title, both ways, to be the same title.
private const val Alike = 0.8

// The other names of titles from AniList: English, in Latin letters and in the first language, found by the name a title has. Each title is looked up once, and the look is noted on the device.
class AltNameLookup(private val db: AppDatabase, private val edits: TitleEdits) {
    private val http = HttpClient { install(HttpTimeout) { requestTimeoutMillis = 10_000 } }
    private val lock = Mutex()

    private fun lookedKey(titleId: Long) = "memo.names.$titleId"

    // Looks up the titles not looked up yet, a few in each request. A refusal stops the look, and the titles left are tried another time.
    suspend fun fill(ids: List<Long>, pauseMs: Long = 0) {
        for (batch in notLooked(ids).chunked(Batch)) {
            // Only one request is held back at a time, so a title opened while the whole library is looked up gets its names soon.
            if (!lock.withLock { lookUp(notLooked(batch)) }) return
            if (pauseMs > 0) delay(pauseMs)
        }
    }

    private suspend fun notLooked(ids: List<Long>) = ids.filter { db.settings().get(lookedKey(it)) == null }

    // Looks up a few titles in one request and keeps the names found, or says false when AniList could not be asked.
    private suspend fun lookUp(ids: List<Long>): Boolean {
        val titles = ids.mapNotNull { id -> db.titles().get(id) }
        if (titles.isEmpty()) return true
        val found = try {
            ask(titles.map { it.name to Kind.fromCode(it.kind) })
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.info(Tag, "AniList could not be asked for names: ${error.message}")
            return false
        }
        titles.forEachIndexed { index, title ->
            found[index]?.let { edits.mergeAltNames(title.id, it, fromAniList = true) }
            db.settings().put(SettingEntity(lookedKey(title.id), nowMillis().toString()))
        }
        return true
    }

    // Takes the other names out of the texts of the titles that came before the app read them there, once for each profile.
    suspend fun readTexts() {
        if (db.settings().get(TextsRead) != null) return
        val found = db.titles().textsWithoutNames().associate { it.id to AltNames.inText(it.summary) }
        db.withWriteTransaction {
            for ((id, names) in found) {
                if (names.isEmpty()) continue
                db.titles().setAltNames(id, AltNames.write(names.map { it.copy(kept = true) }))
            }
            db.settings().put(SettingEntity(TextsRead, "true"))
        }
        val count = found.count { it.value.isNotEmpty() }
        if (count > 0) AppLog.info(Tag, "other names of $count titles read from their texts")
    }

    // Looks up every title of the library not looked up yet, slowly, for when the names setting asks for a language.
    suspend fun fillLibrary() = fill(db.titles().libraryKeys().map { it.id }, LibraryPauseMs)

    // Asks for all the names at once and gives the names of the title found for each, by its place in the list.
    private suspend fun ask(names: List<Pair<String, Kind>>): Map<Int, List<AltName>> {
        val fields = names.indices.joinToString(" ") { index ->
            val type = if (names[index].second == Kind.Anime) "ANIME" else "MANGA"
            "a$index: Page(perPage: 4) { media(search: \$s$index, type: $type) { title { romaji english native } synonyms countryOfOrigin } }"
        }
        val params = names.indices.joinToString(", ") { "\$s$it: String" }
        val body = buildJsonObject {
            put("query", "query($params) { $fields }")
            put("variables", buildJsonObject { names.forEachIndexed { index, (name, _) -> put("s$index", name) } })
        }
        val answer = http.post("https://graphql.anilist.co") {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        if (!answer.status.isSuccess()) throw IllegalStateException("AniList answered ${answer.status.value}")
        val data = Json.parseToJsonElement(answer.bodyAsText()).jsonObject["data"] as? JsonObject ?: return emptyMap()
        return names.indices
            .mapNotNull { index ->
                namesOf(
                    names[index].first,
                    data["a$index"],
                )?.let { index to it }
            }.toMap()
    }

    // The names of the found title most alike to the name, when one is alike enough.
    private fun namesOf(name: String, answer: Any?): List<AltName>? {
        val media = ((answer as? JsonObject)?.get("media") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val best = media
            .map { it to sameness(name, titlesOf(it)) }
            .filter { it.second >= Alike }
            .maxByOrNull { it.second }
            ?.first ?: return null
        val title = best["title"] as? JsonObject
        fun field(key: String) = (title?.get(key) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val language = when ((best["countryOfOrigin"] as? JsonPrimitive)?.contentOrNull) {
            "KR" -> "ko"
            "CN", "TW", "HK" -> "zh"
            else -> "ja"
        }
        return listOfNotNull(
            field("english")?.let { AltName(it, "en") },
            field("romaji")?.let { AltName(it, "$language-ro") },
            field("native")?.let { AltName(it, language) },
        )
    }

    private fun titlesOf(media: JsonObject): List<String> {
        val title = media["title"] as? JsonObject
        val names = listOf(
            "romaji",
            "english",
            "native",
        ).mapNotNull { (title?.get(it) as? JsonPrimitive)?.contentOrNull }
        val synonyms = (media["synonyms"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return names + synonyms
    }

    // How alike the name is to the closest of the found names, counted both ways, so a short name is not taken for a longer title that holds it.
    private fun sameness(name: String, found: List<String>): Double = found.maxOfOrNull { other ->
        if (other.trim().equals(
                name.trim(),
                ignoreCase = true,
            )
        ) {
            1.0
        } else {
            minOf(likeness(name, listOf(other)), likeness(other, listOf(name)))
        }
    } ?: 0.0
}
