package com.sumizuri.app.feature.reader.translate.page

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.ui.kit.cover.focus.CoverPixels
import com.sumizuri.app.ui.kit.image.imageCacheRoot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8
import okio.Deflater
import okio.DeflaterSink
import okio.FileSystem
import okio.Inflater
import okio.InflaterSource
import okio.buffer
import okio.use

// Goes up whenever pages are read or drawn in a better way, so the ones saved before are made again.
private const val MadeWith = 5

private const val Tag = "pagetranslate"

// How many pages are kept translated in memory, and how many on the drive, the oldest dropped first.
private const val KeepPages = 300
private const val KeepFiles = 4_000

// The words of one page. While the page is not done they are only those that reach into it from the pages next to it.
class KeptPage(val done: Boolean, val words: List<PageWords>)

// What outlives one chapter: the pages translated so far by their address. Pages are also saved beside the pictures of the cache, so a chapter opened again later is there at once.
object KeptPages {
    private var language = ""
    private val pages = mutableStateMapOf<String, KeptPage>()
    private val order = ArrayDeque<String>()
    private val files = FileSystem.SYSTEM
    private val folder by lazy { imageCacheRoot() / "sumizuri_words" }

    operator fun get(key: String): KeptPage? = pages[key]

    // Words in another language are no use once the app speaks a new one.
    fun speak(wanted: String) {
        if (language == wanted) return
        pages.clear()
        order.clear()
        language = wanted
        trim()
    }

    // The page as it was kept, from memory or from the drive.
    fun find(key: String): KeptPage? = pages[key] ?: load(key)?.also { remember(key, it) }

    fun finish(key: String, words: List<PageWords>) = put(key, KeptPage(true, words))

    // Hands a page the words that reach into it from the page next to it, unless it has them.
    fun give(key: String, word: PageWords) {
        val now = find(key)
        if (now != null && now.words.any { it.box.overlaps(word.box) }) return
        put(key, KeptPage(now?.done == true, now?.words.orEmpty() + word))
    }

    private fun put(key: String, page: KeptPage) {
        remember(key, page)
        save(key, page)
    }

    private fun remember(key: String, page: KeptPage) {
        if (key !in pages) order += key
        pages[key] = page
        while (order.size > KeepPages) pages.remove(order.removeFirst())
    }

    private fun fileOf(key: String) = folder / "${"$MadeWith $language $key".encodeUtf8().sha256().hex()}.json"

    private fun load(key: String): KeptPage? = runCatching {
        val file = fileOf(key)
        if (!files.exists(file)) return null
        val saved = Json.decodeFromString<SavedPage>(files.read(file) { readUtf8() })
        KeptPage(saved.done, saved.words.map(SavedWords::open))
    }.getOrNull()

    private fun save(key: String, page: KeptPage) {
        runCatching {
            files.createDirectories(folder)
            val text = Json.encodeToString(SavedPage(page.done, page.words.map(::savedOf)))
            files.write(fileOf(key)) { writeUtf8(text) }
        }.onFailure { AppLog.warn(Tag, "a translated page could not be saved, ${it.message}") }
    }

    private fun trim() {
        runCatching {
            val all = files.listOrNull(folder).orEmpty()
            if (all.size <= KeepFiles) return
            all
                .sortedBy { files.metadataOrNull(it)?.lastModifiedAtMillis ?: 0L }
                .take(all.size - KeepFiles * 3 / 4)
                .forEach { files.delete(it, mustExist = false) }
        }.onFailure { AppLog.warn(Tag, "old translated pages could not be removed, ${it.message}") }
    }

    // Forgets every page, as clearing the picture cache does.
    fun clear() {
        pages.clear()
        order.clear()
        runCatching { files.deleteRecursively(folder, mustExist = false) }
            .onFailure { AppLog.warn(Tag, "the translated pages could not be removed, ${it.message}") }
    }
}

@Serializable
private class SavedPage(val done: Boolean, val words: List<SavedWords>)

// The patch is mostly empty, so it is packed, which leaves a few kilobytes.
@Serializable
private class SavedWords(
    val box: List<Float>,
    val rooms: List<List<Float>>,
    val letter: Float,
    val paper: Int,
    val ink: Int,
    val text: String,
    val patchAt: List<Float>,
    val patchWidth: Int,
    val patch: String,
) {
    fun open(): PageWords {
        val packed = Buffer().write(patch.decodeBase64() ?: error("the patch is broken"))
        val points = InflaterSource(packed, Inflater()).buffer().use { source ->
            IntArray(source.readInt()) { source.readInt() }
        }
        return PageWords(
            box.rect(),
            rooms.map { it.rect() },
            letter,
            Color(paper),
            Color(ink),
            text,
            CoverPixels(patchWidth, points.size / patchWidth, points),
            patchAt.rect(),
        )
    }
}

private fun savedOf(words: PageWords): SavedWords {
    val packed = Buffer()
    DeflaterSink(packed, Deflater()).buffer().use { sink ->
        sink.writeInt(words.patch.argb.size)
        for (point in words.patch.argb) sink.writeInt(point)
    }
    return SavedWords(
        words.box.numbers(),
        words.rooms.map { it.numbers() },
        words.letter,
        words.paper.toArgb(),
        words.ink.toArgb(),
        words.text,
        words.patchAt.numbers(),
        words.patch.width,
        packed.readByteString().base64(),
    )
}

private fun Rect.numbers() = listOf(left, top, right, bottom)

private fun List<Float>.rect() = Rect(this[0], this[1], this[2], this[3])
