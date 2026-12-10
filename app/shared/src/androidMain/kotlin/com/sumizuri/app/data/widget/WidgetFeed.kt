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
import com.sumizuri.app.core.log.StartGuard
import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.model.SourceState
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.day_this_week
import com.sumizuri.app.shared.resources.history_empty
import com.sumizuri.app.shared.resources.library_continue
import com.sumizuri.app.shared.resources.lock_title
import com.sumizuri.app.shared.resources.nav_updates
import com.sumizuri.app.shared.resources.notice_checking
import com.sumizuri.app.shared.resources.shortcut_refresh
import com.sumizuri.app.shared.resources.stats_current_streak
import com.sumizuri.app.shared.resources.stats_longest_streak
import com.sumizuri.app.shared.resources.stats_today
import com.sumizuri.app.shared.resources.widget_new
import com.sumizuri.app.shared.resources.widget_no_news
import com.sumizuri.app.ui.kit.image.coverImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

// One title on a widget: its name, a short line under it, its cover, the link a tap opens, a short mark for the compact list such as 3 new, and for the first title read a larger cover that a small widget fills itself with.
data class WidgetTitle(
    val id: Long,
    val name: String,
    val line: String,
    val cover: Bitmap?,
    val link: String,
    val badge: String = "",
    val poster: Bitmap? = null,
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

// One number of the Reading year widget with the word under it.
data class YearFigure(val value: Int, val label: String)

// What the Reading year widget shows: the streak and today first, then this week and the longest streak where there is room, and the chapters read on each day.
data class YearFeed(
    val locked: Boolean,
    val note: String,
    val figures: List<YearFigure>,
    val daily: Map<Long, Int>,
    val day: Long,
)

// Covers on a widget travel to the home screen app in one parcel, which breaks when it gets too big, so they are small and are read without a see-through part.
private const val ContinueCoverWidth = 144
private const val NewsCoverWidth = 96
private const val PosterCoverWidth = 360

// The open profile, or none while safe mode keeps the library closed, which the widgets then show as locked.
private fun openLibrary(): AppContainer? = if (StartGuard.holding.value) null else AndroidApp.profiles().container.value

// Reads what the widgets show from the open profile, with the same hiding the app does: nothing while it is locked, and no titles for adults while they are hidden.
object WidgetFeed {
    // Whether the app is locked, which the previews of the widgets follow too.
    suspend fun locked(): Boolean = withContext(Dispatchers.IO) {
        openLibrary()?.let { WidgetReads.locked(it) } ?: true
    }

    suspend fun continueFeed(context: Context, most: Int): ContinueFeed = withContext(Dispatchers.IO) {
        val container = openLibrary()
        val head = getString(Res.string.library_continue)
        if (container == null || WidgetReads.locked(container)) {
            return@withContext ContinueFeed(true, head, getString(Res.string.lock_title), emptyList())
        }
        val items = WidgetReads.reading(container, most).mapIndexed { index, (title, line) ->
            // The first cover is read large once, and the small one is made from it.
            val poster = if (index == 0) coverOf(context, container, title.coverUrl, PosterCoverWidth) else null
            val cover =
                poster?.let { Bitmap.createScaledBitmap(it, ContinueCoverWidth, ContinueCoverWidth * 3 / 2, true) }
                    ?: coverOf(context, container, title.coverUrl, ContinueCoverWidth)
            WidgetTitle(title.id, title.name, line, cover, AppLinks.titleLink(title.id, read = true), poster = poster)
        }
        ContinueFeed(false, head, if (items.isEmpty()) getString(Res.string.history_empty) else "", items)
    }

    suspend fun yearFeed(): YearFeed = withContext(Dispatchers.IO) {
        val container = openLibrary()
        if (container == null || WidgetReads.locked(container)) {
            return@withContext YearFeed(true, getString(Res.string.lock_title), emptyList(), emptyMap(), 0)
        }
        val stats = WidgetReads.stats(container)
        val figures = listOf(
            YearFigure(stats.currentStreak, getString(Res.string.stats_current_streak)),
            YearFigure(stats.chaptersToday, getString(Res.string.stats_today)),
            YearFigure(stats.chaptersThisWeek, getString(Res.string.day_this_week)),
            YearFigure(stats.longestStreak, getString(Res.string.stats_longest_streak)),
        )
        YearFeed(false, "", figures, stats.daily, stats.today)
    }

    // The compact list has no covers, so it does not read them.
    suspend fun newsFeed(context: Context, most: Int, covers: Boolean = true): NewsFeed = withContext(Dispatchers.IO) {
        val container = openLibrary()
        val head = getString(Res.string.nav_updates)
        val check = getString(Res.string.shortcut_refresh)
        val busy = getString(Res.string.notice_checking)
        if (container == null || WidgetReads.locked(container)) {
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
            val line = if (newest.number >= 0) "$fresh · ${WidgetReads.numbered(title.kind, newest.number)}" else fresh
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
