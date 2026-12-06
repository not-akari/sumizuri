package com.sumizuri.app.feature.settings.look

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.library.LibraryPrefs
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.navigation.Destination
import com.sumizuri.app.navigation.NavTabs
import com.sumizuri.app.navigation.navTabs
import com.sumizuri.app.navigation.setNavTabs
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.display_drag
import com.sumizuri.app.shared.resources.nav_tab_add
import com.sumizuri.app.shared.resources.nav_tab_remove
import com.sumizuri.app.shared.resources.nav_tabs_add
import com.sumizuri.app.shared.resources.nav_tabs_all_in
import com.sumizuri.app.shared.resources.nav_tabs_bar_hint
import com.sumizuri.app.shared.resources.nav_tabs_in_bar
import com.sumizuri.app.shared.resources.nav_tabs_in_library
import com.sumizuri.app.shared.resources.nav_tabs_many
import com.sumizuri.app.shared.resources.nav_tabs_opens_first
import com.sumizuri.app.shared.resources.nav_tabs_split
import com.sumizuri.app.shared.resources.nav_tabs_split_hint
import com.sumizuri.app.shared.resources.nav_tabs_start
import com.sumizuri.app.shared.resources.nav_tabs_subtitle
import com.sumizuri.app.shared.resources.nav_tabs_title
import com.sumizuri.app.ui.kit.card.AppCard
import com.sumizuri.app.ui.kit.scroll.DragReorderColumn
import com.sumizuri.app.ui.kit.setting.ChoiceSetting
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.kit.setting.SettingsHeading
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import com.sumizuri.app.ui.kit.text.NoteText
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// More tabs than this make each tab of a phone bar small.
private const val RoomyTabs = 6

// The page of the tabs: the bar as it looks now on top, the tabs in it to drag, rename or take out, the pages that can be added as tabs, and the tab the app opens on.
@Composable
internal fun NavTabsRoute(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val saved by remember(container) { container.settings.navTabs() }.collectAsStateWithLifecycle(null)
    val prefs by container.libraryPrefs.prefs.collectAsStateWithLifecycle(LibraryPrefs())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Destination?>(null) }
    SettingsPageFrame(Res.string.nav_tabs_title, onBack, subtitle = Res.string.nav_tabs_subtitle, onReset = {
        container.settings.resetNames(
            SettingKey.NavOrder,
            SettingKey.NavHidden,
            SettingKey.NavStart,
            SettingKey.NavNames,
            SettingKey.NavIcons,
            SettingKey.NavSplitLibrary,
        )
    }) {
        val tabs = saved ?: return@SettingsPageFrame
        val change: (NavTabs) -> Unit = { scope.launch { container.settings.setNavTabs(it) } }
        // The updates and the history leave the bar while their part shows at the top of the library.
        val folded = buildSet {
            if (!prefs.showUpdatesTab) add(Destination.Updates)
            if (!prefs.showHistoryTab) add(Destination.History)
        }
        val inBar = tabs.shown.filter { it !in folded }
        // The tabs that can come in, with the folded ones, which are listed but come in from the library page.
        val left = tabs.order.filter { it !in inBar && (it in folded || it in tabs.offered) }
        val home = tabs.homeIn(inBar)
        BarPreview(tabs, inBar, home)
        SettingsSection(null as String?) {
            padded {
                SwitchSetting(Res.string.nav_tabs_split, tabs.splitLibrary, {
                    change(tabs.withSplit(it))
                }, Res.string.nav_tabs_split_hint)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsHeading(stringResource(Res.string.nav_tabs_in_bar))
            NoteText(stringResource(Res.string.nav_tabs_bar_hint))
            DragReorderColumn(
                inBar,
                { it },
                { moved -> change(tabs.moved(moved + tabs.order.filter { it !in moved })) },
            ) { tab, lifted, handle, rowModifier ->
                BarCard(
                    tab,
                    tabs,
                    tab == home,
                    lifted,
                    handle,
                    rowModifier,
                    { editing = tab },
                ) { change(tabs.withHidden(tab, true)) }
            }
            if (inBar.size > RoomyTabs) NoteText(stringResource(Res.string.nav_tabs_many))
        }
        SettingsSection(Res.string.nav_tabs_add) {
            if (left.isEmpty()) {
                padded { NoteText(stringResource(Res.string.nav_tabs_all_in)) }
            }
            for (tab in left) {
                row {
                    val isFolded = tab in folded
                    // An added tab goes at the end of the bar.
                    val add = {
                        change(
                            tabs.withHidden(tab, false).moved(inBar + tab + (tabs.order - inBar.toSet() - tab)),
                        )
                    }
                    SettingRow(
                        tabs.names[tab] ?: stringResource(tab.label),
                        subtitle = if (isFolded) stringResource(Res.string.nav_tabs_in_library) else null,
                        leading = { TabTile(tab, tabs) },
                        trailing = {
                            if (!isFolded) {
                                IconButton(add) {
                                    Icon(
                                        Icons.Outlined.AddCircleOutline,
                                        stringResource(Res.string.nav_tab_add),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        },
                        onClick = if (isFolded) null else add,
                    )
                }
            }
        }
        SettingsSection(null as String?) {
            padded {
                ChoiceSetting(Res.string.nav_tabs_start, inBar, home, {
                    tabs.names[it] ?: stringResource(it.label)
                }) { change(tabs.copy(start = it)) }
            }
        }
    }
    val tabs = saved
    val tab = editing
    if (tabs != null && tab != null) {
        NavTabDialog(tab, tabs, { editing = null }) { name, icon ->
            scope.launch { container.settings.setNavTabs(tabs.withLook(tab, name, icon)) }
        }
    }
}

// The bar as it shows now, with the tab the app opens on lit, so a change is seen at once.
@Composable
private fun BarPreview(tabs: NavTabs, inBar: List<Destination>, home: Destination) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .shadow(8.dp, RoundedCornerShape(28.dp))
                .background(colors.surfaceContainerHigh, RoundedCornerShape(28.dp))
                .horizontalScroll(rememberScrollState())
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (tab in inBar) {
                val lit = tab == home
                Column(
                    Modifier
                        .widthIn(min = 56.dp)
                        .background(
                            if (lit) colors.primary.copy(alpha = 0.16f) else colors.surfaceContainerHigh,
                            RoundedCornerShape(22.dp),
                        ).padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        tabs.icons[tab]?.let { if (lit) it.filled else it.outlined }
                            ?: if (lit) tab.selectedIcon else tab.icon,
                        null,
                        Modifier.size(22.dp),
                        tint = if (lit) colors.primary else colors.onSurfaceVariant,
                    )
                    Text(
                        tabs.names[tab] ?: stringResource(tab.label),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lit) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// One tab in the bar: its icon and name, a mark on the one the app opens on, a button to take it out when it may be, and a handle to drag it by. A tap renames it or changes its icon.
@Composable
private fun BarCard(
    tab: Destination,
    tabs: NavTabs,
    opensFirst: Boolean,
    lifted: Boolean,
    handle: Modifier,
    modifier: Modifier,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AppCard(modifier.fillMaxWidth().shadow(if (lifted) 6.dp else 0.dp, MaterialTheme.shapes.medium), onClick = onEdit) {
        Row(
            Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TabTile(tab, tabs)
            Column(Modifier.weight(1f)) {
                Text(
                    tabs.names[tab] ?: stringResource(tab.label),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (opensFirst) {
                    Text(
                        stringResource(Res.string.nav_tabs_opens_first),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.outline,
                    )
                }
            }
            if (tab in NavTabs.Hideable) {
                IconButton(onRemove) {
                    Icon(
                        Icons.Outlined.RemoveCircleOutline,
                        stringResource(Res.string.nav_tab_remove),
                        tint = colors.outline,
                    )
                }
            }
            Box(Modifier.padding(8.dp).then(handle)) {
                Icon(Icons.Filled.DragHandle, stringResource(Res.string.display_drag), tint = colors.outline)
            }
        }
    }
}

// The icon of a tab in a small square, the one the person picked or its own.
@Composable
internal fun TabTile(tab: Destination, tabs: NavTabs) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(40.dp)
            .background(colors.surfaceContainerHighest, MaterialTheme.shapes.small)
            .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center,
    ) { Icon(tabs.icons[tab]?.outlined ?: tab.icon, null, Modifier.size(19.dp), tint = colors.onSurfaceVariant) }
}
