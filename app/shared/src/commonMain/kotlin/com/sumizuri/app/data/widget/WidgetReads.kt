package com.sumizuri.app.data.widget

import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.library.youngestAge
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.library.LibraryEntry
import com.sumizuri.app.data.model.stats.ReadingStats
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.data.text.numberText
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.chapter_number
import com.sumizuri.app.shared.resources.episode_number
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString

// A title the person was reading and the short line under it, such as its chapter.
internal data class ReadingTitle(val title: Title, val line: String)

// What the widgets of every platform read from the open profile, with the same hiding the app does.
internal object WidgetReads {
    // The widgets show nothing while the app has a lock or the profile a PIN.
    suspend fun locked(container: AppContainer): Boolean = container.lock.hidesNames ||
        container.lock.prefs
            .first()
            .on

    suspend fun reading(container: AppContainer, most: Int): List<ReadingTitle> {
        val gate = AgeGate.of(container)
        val (rows, titles) = container.library.readingTitles.first()
        val byId = titles.associateBy { it.id }
        return rows
            .distinctBy { it.titleId }
            .mapNotNull { row -> byId[row.titleId]?.takeUnless(gate::hides)?.let { it to row } }
            .take(most)
            .map { (title, row) ->
                ReadingTitle(title, if (row.number >= 0) numbered(title.kind, row.number) else row.name.orEmpty())
            }
    }

    suspend fun stats(container: AppContainer): ReadingStats = container.statistics.reading
        .first()
        .stats

    suspend fun numbered(kind: Kind, number: Double): String =
        getString(if (kind == Kind.Anime) Res.string.episode_number else Res.string.chapter_number, number.numberText())
}

// The hiding of titles for adults, read from the settings of the profile since the widgets can run while the app is closed.
internal class AgeGate(
    private val hideFrom: Int,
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
