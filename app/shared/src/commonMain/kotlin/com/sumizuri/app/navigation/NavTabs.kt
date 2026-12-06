package com.sumizuri.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.data.settings.SettingsRepository
import com.sumizuri.app.data.text.enumNamed
import com.sumizuri.app.feature.settings.SettingsTarget
import com.sumizuri.app.navigation.bar.NavGlyph
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.jetbrains.compose.resources.stringResource

// The tabs the person keeps, in the order they chose, the one the app opens on and Back leads to, the names and icons they gave tabs, and whether the library is one tab or one tab for each kind.
data class NavTabs(
    val order: List<Destination> = Destination.entries,
    val hidden: Set<Destination> = Extras,
    val start: Destination = Destination.Library,
    val names: Map<Destination, String> = emptyMap(),
    val icons: Map<Destination, NavGlyph> = emptyMap(),
    val splitLibrary: Boolean = false,
) {
    // The tabs that show, in order. Browse and the profile always show, as some pages are only reached from them, and so does the library, as one tab or as the tabs of its kinds. With every kind taken out the one tab comes back.
    val shown: List<Destination> get() {
        val split = splitLibrary && order.any { it in KindTabs && it !in hidden }
        return order.filter { tab ->
            when {
                tab == Destination.Library -> !split
                tab in KindTabs -> split && tab !in hidden
                else -> tab !in hidden || tab !in Hideable
            }
        }
    }

    // The tabs that can be added to the bar: the ones not in it, without the library tabs of the other way of showing the library.
    val offered: List<Destination> get() {
        val now = shown
        return order.filter { it !in now && if (splitLibrary) it != Destination.Library else it !in KindTabs }
    }

    // The tab the app opens on and Back leads to, among the tabs that show. A start on the library goes to the first tab of the library when it is split, and back to the one tab when it is not.
    fun homeIn(tabs: List<Destination>): Destination =
        start.takeIf { it in tabs } ?: tabs.firstOrNull { start.isLibrary && it.isLibrary } ?: tabs.first()

    fun withSplit(on: Boolean) = copy(splitLibrary = on)

    fun moved(order: List<Destination>) = copy(order = order)

    fun withHidden(tab: Destination, hide: Boolean) = copy(hidden = if (hide) hidden + tab else hidden - tab)

    // A blank name or no icon gives the tab its own back.
    fun withLook(tab: Destination, name: String, icon: NavGlyph?) = copy(
        names = if (name.isBlank()) names - tab else names + (tab to name.trim()),
        icons = if (icon == null) icons - tab else icons + (tab to icon),
    )

    companion object {
        // The pages that may be added as tabs, which start hidden.
        val Extras = setOf(
            Destination.Search,
            Destination.Lists,
            Destination.Sources,
            Destination.Shelves,
            Destination.Downloads,
            Destination.Trackers,
            Destination.Sync,
            Destination.Settings,
        )

        // The tabs of a split library, one for each kind.
        val KindTabs = setOf(Destination.Manga, Destination.Novels, Destination.Video)

        // The tabs that may be hidden. A hidden one still opens as a page from its key or from its part of the library.
        val Hideable = setOf(Destination.Updates, Destination.History) + Extras + KindTabs

        // Reads a kept choice. A tab missing from the saved order, such as one added later, goes at the end, and an added page starts hidden. The tabs of the kinds go right after the library, where they take its place.
        fun of(order: String?, hidden: String?, start: String?, names: String?, icons: String?, split: String?): NavTabs {
            val saved = list(order)
            val missing = Destination.entries.filter { it !in saved }
            val at = saved.indexOf(Destination.Library) + 1
            val all = if (at == 0) {
                saved + missing
            } else {
                saved.take(at) + missing.filter { it in KindTabs } + saved.drop(at) + missing.filterNot { it in KindTabs }
            }
            val off = if (hidden == null) Extras else list(hidden).toSet() + Extras.filter { it !in saved }
            return NavTabs(
                all,
                off,
                enumNamed<Destination>(start) ?: Destination.Library,
                pairs(names).mapNotNull { (tab, name) -> enumNamed<Destination>(tab)?.let { it to name } }.toMap(),
                pairs(icons)
                    .mapNotNull { (tab, icon) ->
                        val glyph = enumNamed<NavGlyph>(icon) ?: return@mapNotNull null
                        enumNamed<Destination>(tab)?.let { it to glyph }
                    }.toMap(),
                split == "true",
            )
        }

        private fun list(text: String?): List<Destination> = text
            .orEmpty()
            .split(',')
            .mapNotNull { enumNamed<Destination>(it.trim()) }
            .distinct()

        // Pairs kept one to a line, the tab and its value split by a tab character, so a name may hold any other sign.
        private fun pairs(text: String?): List<Pair<String, String>> = text.orEmpty().lines().mapNotNull { line ->
            line.split('\t', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
        }

        fun lines(values: Map<Destination, String>): String =
            values.entries.joinToString("\n") { "${it.key.name}\t${it.value.replace('\n', ' ')}" }
    }
}

// The page a tab shows, for a tab that is a page of its own. The usual tabs have their own screens.
fun Destination.page(): Page? = when (this) {
    Destination.Search -> Page.GlobalSearch()
    Destination.Lists -> Page.Lists
    Destination.Sources -> Page.ManageSources
    Destination.Shelves -> Page.Shelves
    Destination.Downloads -> Page.SettingsPage(SettingsTarget.Downloads)
    Destination.Trackers -> Page.SettingsPage(SettingsTarget.Trackers)
    Destination.Sync -> Page.SettingsPage(SettingsTarget.Sync)
    Destination.Settings -> Page.Settings
    Destination.Updates -> Page.Updates
    Destination.History -> Page.History
    Destination.Library, Destination.Manga, Destination.Novels, Destination.Video, Destination.Browse, Destination.Profile -> null
}

// The library tab, or one of the tabs of its kinds.
val Destination.isLibrary: Boolean get() = this == Destination.Library || this in NavTabs.KindTabs

// The tab that shows this page, when the page is one a tab can show.
fun tabOf(page: Page): Destination? = Destination.entries.firstOrNull { it.page() == page }

// The choice of the tabs as the app has it, for the bars to show the names and icons the person gave.
val LocalNavTabs = compositionLocalOf { NavTabs() }

@Composable
fun Destination.title(): String = LocalNavTabs.current.names[this] ?: stringResource(label)

@Composable
fun Destination.glyph(selected: Boolean): ImageVector =
    LocalNavTabs.current.icons[this]?.let { if (selected) it.filled else it.outlined }
        ?: if (selected) selectedIcon else icon

// The kept choice of the tabs, as it changes.
fun SettingsRepository.navTabs(): Flow<NavTabs> = combine(
    text(SettingKey.NavOrder),
    text(SettingKey.NavHidden),
    text(SettingKey.NavStart),
    text(SettingKey.NavNames),
    text(SettingKey.NavIcons),
    text(SettingKey.NavSplitLibrary),
) { kept -> NavTabs.of(kept[0], kept[1], kept[2], kept[3], kept[4], kept[5]) }

suspend fun SettingsRepository.setNavTabs(tabs: NavTabs) = setTexts(
    mapOf(
        SettingKey.NavOrder to tabs.order.joinToString(",") { it.name },
        SettingKey.NavHidden to tabs.hidden.joinToString(",") { it.name },
        SettingKey.NavStart to tabs.start.name,
        SettingKey.NavNames to NavTabs.lines(tabs.names),
        SettingKey.NavIcons to NavTabs.lines(tabs.icons.mapValues { it.value.name }),
        SettingKey.NavSplitLibrary to tabs.splitLibrary.toString(),
    ),
)
