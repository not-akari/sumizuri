package com.sumizuri.app.data.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.sumizuri.app.AndroidApp
import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.library.youngestAge
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.SourceState
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.library.LibraryEntry
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.data.text.numberText
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.chapter_number
import com.sumizuri.app.shared.resources.episode_number
import com.sumizuri.app.shared.resources.history_empty
import com.sumizuri.app.shared.resources.library_continue
import com.sumizuri.app.shared.resources.lock_title
import com.sumizuri.app.shared.resources.nav_updates
import com.sumizuri.app.shared.resources.notice_checking
import com.sumizuri.app.shared.resources.shortcut_refresh
import com.sumizuri.app.shared.resources.widget_new
import com.sumizuri.app.shared.resources.widget_no_news
import com.sumizuri.app.ui.kit.image.coverImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

// One title on a widget: its name, a short line under it, its cover, the link a tap opens, and a short mark for the compact list such as 3 new.
data class WidgetTitle(
    val id: Long,
    val name: String,
    val line: String,
    val cover: Bitmap?,
    val link: String,
    val badge: String = "",
)

// What the Continue widget shows: the titles read last, or a note when there are none or the app is locked.
data class ContinueFeed(val locked: Boolean, val head: String, val note: String, val items: List<WidgetTitle>)

// What the New chapters widget shows: the titles with chapters not read yet and how many there are in all.
data class NewsFeed(
    val locked: Boolean,
    val head: String,
    val note: String,
    val count: Int,
    val check: String,
    val busy: String,
    val items: List<WidgetTitle>,
)

// Covers on a widget travel to the home screen app in one parcel, which breaks when it gets too big, so they are small and have no see-through part.
private const val ContinueCoverWidth = 144
private const val NewsCoverWidth = 96

// Reads what the widgets show from the open profile, with the same hiding the app does: nothing while it is locked, and no titles for adults while they are hidden.
object WidgetFeed {
    suspend fun continueFeed(context: Context, most: Int): ContinueFeed = withContext(Dispatchers.IO) {
        val container = AndroidApp.profiles().container.value
        val head = getString(Res.string.library_continue)
        if (locked(
                container,
            )
        ) {
            return@withContext ContinueFeed(true, head, getString(Res.string.lock_title), emptyList())
        }
        val gate = AgeGate.of(container)
        val (rows, titles) = container.library.readingTitles.first()
        val byId = titles.associateBy { it.id }
        val picked = rows
            .distinctBy { it.titleId }
            .mapNotNull { row -> byId[row.titleId]?.takeUnless(gate::hides)?.let { it to row } }
            .take(most)
        val items = picked.map { (title, row) ->
            val line = if (row.number >= 0) numbered(title.kind, row.number) else row.name.orEmpty()
            WidgetTitle(
                title.id,
                title.name,
                line,
                coverOf(context, container, title.coverUrl, ContinueCoverWidth),
                AppLinks.titleLink(title.id, read = true),
            )
        }
        ContinueFeed(false, head, if (items.isEmpty()) getString(Res.string.history_empty) else "", items)
    }

    // The compact list has no covers, so it does not read them.
    suspend fun newsFeed(context: Context, most: Int, covers: Boolean = true): NewsFeed = withContext(Dispatchers.IO) {
        val container = AndroidApp.profiles().container.value
        val head = getString(Res.string.nav_updates)
        val check = getString(Res.string.shortcut_refresh)
        val busy = getString(Res.string.notice_checking)
        if (locked(container)) {
            return@withContext NewsFeed(true, head, getString(Res.string.lock_title), 0, check, busy, emptyList())
        }
        val library = container.library
        val entries = library.entries().first()
        val gate = AgeGate.of(container, entries)
        // Only titles of the library whose source can be reached, as the updates page lists them.
        val titles = entries
            .map { it.title }
            .filter { it.sourceState == SourceState.Ready && !gate.hides(it) }
            .associateBy { it.id }
        val groups = library.unreadUpdates
            .first()
            .filter { it.titleId in titles }
            .groupBy { it.titleId }
        val count = if (gate.active) groups.values.sumOf { it.size } else library.unreadUpdateCount.first()
        val items = groups.entries.take(most).map { (id, rows) ->
            val title = titles.getValue(id)
            val newest = rows.first()
            val fresh = getPluralString(Res.plurals.widget_new, rows.size, rows.size)
            val line = if (newest.number >= 0) "$fresh · ${numbered(title.kind, newest.number)}" else fresh
            WidgetTitle(
                id,
                title.name,
                line,
                if (covers) coverOf(context, container, title.coverUrl, NewsCoverWidth) else null,
                AppLinks.titleLink(id, read = false),
                fresh,
            )
        }
        NewsFeed(
            false,
            head,
            if (items.isEmpty()) getString(Res.string.widget_no_news) else "",
            count,
            check,
            busy,
            items,
        )
    }

    private suspend fun locked(container: AppContainer): Boolean = container.lock.prefs
        .first()
        .on

    private suspend fun numbered(kind: Kind, number: Double): String =
        getString(if (kind == Kind.Anime) Res.string.episode_number else Res.string.chapter_number, number.numberText())

    // The cover cut to a 2 by 3 shape at the given width, through the loader of the app so it comes from its cache when it can.
    private suspend fun coverOf(context: Context, container: AppContainer, url: String?, width: Int): Bitmap? {
        if (url.isNullOrBlank()) return null
        val height = width * 3 / 2
        SingletonImageLoader.setSafe { coverImageLoader(it, container.manager.images) }
        val request = ImageRequest
            .Builder(context)
            .data(url)
            .size(Size(width * 2, height * 2))
            .allowHardware(false)
            .build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull() as? SuccessResult
            ?: return null
        val source = runCatching { result.image.toBitmap() }.getOrNull() ?: return null
        return cropped(source, width, height)
    }

    // Fills the size with the middle of the picture, as a cover in the app does.
    private fun cropped(source: Bitmap, width: Int, height: Int): Bitmap {
        val scale = maxOf(width.toFloat() / source.width, height.toFloat() / source.height)
        val cutWidth = (width / scale).toInt().coerceIn(1, source.width)
        val cutHeight = (height / scale).toInt().coerceIn(1, source.height)
        val left = (source.width - cutWidth) / 2
        val top = (source.height - cutHeight) / 2
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        Canvas(out).drawBitmap(
            source,
            Rect(left, top, left + cutWidth, top + cutHeight),
            Rect(0, 0, width, height),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        return out
    }
}

// The hiding of titles for adults, read from the settings of the profile since the widgets can run while the app is closed.
private class AgeGate(
    val hideFrom: Int,
    private val sourceAges: Map<String, Int>,
    private val adultShelves: Set<Long>,
    private val shelvesOf: Map<Long, Set<Long>>,
) {
    val active: Boolean get() = hideFrom > 0

    fun hides(title: Title): Boolean = active &&
        (
            shelvesOf[title.id].orEmpty().any { it in adultShelves } ||
                title.youngestAge(sourceAges[title.sourceId] ?: 0) >= hideFrom
            )

    companion object {
        // Takes the library when the caller has read it already, so it is not read twice.
        suspend fun of(container: AppContainer, library: List<LibraryEntry>? = null): AgeGate {
            val hideFrom = if (container.settings.number(SettingKey.HideFromAge, 0).first() > 0) 18 else 0
            if (hideFrom == 0) return AgeGate(0, emptyMap(), emptySet(), emptyMap())
            val ages = container.sources.installed
                .first()
                .associate { it.id to it.youngestAge() }
            val adult = container.categories.categories
                .first()
                .filter { it.adult }
                .mapTo(HashSet()) { it.id }
            val shelves = (library ?: container.library.entries().first()).associate { it.title.id to it.categories }
            return AgeGate(hideFrom, ages, adult, shelves)
        }
    }
}
