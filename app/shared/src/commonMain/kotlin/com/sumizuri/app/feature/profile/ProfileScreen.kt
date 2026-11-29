package com.sumizuri.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.account.LibrarySyncer
import com.sumizuri.app.data.account.SyncRun
import com.sumizuri.app.data.profile.LocalProfiles
import com.sumizuri.app.data.profile.Profile
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.feature.profile.blocks.BlockEnv
import com.sumizuri.app.feature.profile.blocks.BlockGrid
import com.sumizuri.app.feature.settings.PageRow
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.blocks_edit
import com.sumizuri.app.shared.resources.blocks_layouts
import com.sumizuri.app.shared.resources.lists_count
import com.sumizuri.app.shared.resources.lists_row_hint
import com.sumizuri.app.shared.resources.lists_title
import com.sumizuri.app.shared.resources.nav_settings
import com.sumizuri.app.shared.resources.profile_title
import com.sumizuri.app.shared.resources.settings_missing_sources
import com.sumizuri.app.shared.resources.sync_hint
import com.sumizuri.app.shared.resources.sync_last_at
import com.sumizuri.app.shared.resources.sync_state_failed
import com.sumizuri.app.shared.resources.sync_state_never
import com.sumizuri.app.shared.resources.sync_state_ok
import com.sumizuri.app.shared.resources.sync_state_running
import com.sumizuri.app.shared.resources.sync_state_unlinked
import com.sumizuri.app.shared.resources.sync_title
import com.sumizuri.app.shared.resources.titles_count
import com.sumizuri.app.shared.resources.trackers_hint
import com.sumizuri.app.shared.resources.trackers_title
import com.sumizuri.app.ui.kit.card.PageTile
import com.sumizuri.app.ui.kit.page.HidingBarFrame
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.pageScroll
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.text.agoText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The windows the page can open over itself. Editing carries the profile being edited, and null makes a new one.
private sealed interface Window {
    data object None : Window
    data object Switch : Window
    data class Form(val profile: Profile?) : Window
}

// The profile page: the reader's picture and name, a word when titles have lost their source, and under them the blocks the reader laid out, each made by a short script of JSON and formulas. At the top right are the layouts to start from, the page where the blocks are put in order, sized, added and removed, and the settings.
@Composable
internal fun ProfileScreen(state: ProfileState, calls: ProfileCalls) {
    var window by remember { mutableStateOf<Window>(Window.None) }
    // The banner of covers is still being tried out, so it shows only when turned on in the experimental settings.
    val settings = LocalAppContainer.current.settings
    val banner by remember(
        settings,
    ) { settings.flag(SettingKey.ProfileBanner, false) }.collectAsStateWithLifecycle(false)
    val active = state.active
    val bar: @Composable () -> Unit = {
        PageTopBar(stringResource(Res.string.profile_title)) {
            IconButton(
                calls.onLayouts,
            ) { Icon(Icons.Outlined.AutoAwesomeMosaic, stringResource(Res.string.blocks_layouts)) }
            IconButton(
                calls.onArrange,
            ) { Icon(Icons.Outlined.DashboardCustomize, stringResource(Res.string.blocks_edit)) }
            IconButton(
                calls.onOpenSettings,
            ) { Icon(Icons.Outlined.Settings, stringResource(Res.string.nav_settings)) }
        }
    }
    // With the banner on, the bar sits on its top and scrolls with it. Without it, the bar lies over the content and slides away as it scrolls.
    val barOnBanner = banner && active != null
    HidingBarFrame(top = {
        if (!barOnBanner) {
            // Centered with the content on a wide window.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = ContentWidth).fillMaxWidth()) { bar() }
            }
        }
    }) {
        if (active != null) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= WideBreakpoint
                Column(Modifier.fillMaxSize().pageScroll(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(
                        Modifier
                            .widthIn(max = ContentWidth)
                            .fillMaxWidth()
                            .padding(horizontal = PageGutter)
                            .padding(top = if (barOnBanner) 0.dp else 4.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        ProfileHeader(active, state.stats, state.recent, banner = banner, onSwitch = {
                            window = Window.Switch
                        }, onEdit = {
                            window =
                                Window.Form(active)
                        }, bar = bar.takeIf { barOnBanner })
                        SyncEntry(calls.onOpenSync, calls.onOpenTrackers, calls.onOpenLists, wide)
                        if (state.unreachable > 0) Missing(state.unreachable, calls.onOpenMissing)
                        BlockGrid(
                            state.blocks,
                            BlockEnv(state.stats, state.recent, wide, calls.onOpenTitle),
                            onAdd = calls.onArrange,
                        )
                    }
                }
            }
        }
    }
    val close = { window = Window.None }
    when (val open = window) {
        Window.None -> Unit

        Window.Switch -> ProfileSwitchSheet(
            state.profiles,
            active,
            onSwitch = calls.onSwitch,
            onEdit = { window = Window.Form(it) },
            onNew = { window = Window.Form(null) },
            onDismiss = close,
        )

        is Window.Form -> ProfileFormSheet(open.profile, open.profile?.id == active?.id, calls, close)
    }
}

// The ways to sync and to the trackers, as two tiles side by side. The first says how the sync of this profile stands, or what sync is while it is not set up, and the second who is signed in to which tracker.
@Composable
private fun SyncEntry(onOpen: () -> Unit, onOpenTrackers: () -> Unit, onOpenLists: () -> Unit, wide: Boolean) {
    val account by LocalProfiles.current.syncAccounts.account
        .collectAsStateWithLifecycle()
    // Once signed in the row says how the sync stands, so a sync that did not finish shows without opening the page.
    val container = LocalAppContainer.current
    val run by container.librarySync.run.collectAsStateWithLifecycle()
    val lastAt by remember(
        container,
    ) { container.settings.text(LibrarySyncer.LastAtKey) }.collectAsStateWithLifecycle(null)
    val linked by remember(container) {
        container.settings.text(SettingKey.SyncLibraryId)
    }.collectAsStateWithLifecycle(null)
    val summary = when {
        account == null -> stringResource(Res.string.sync_hint)

        linked == null -> stringResource(Res.string.sync_state_unlinked)

        run == SyncRun.Running -> stringResource(Res.string.sync_state_running)

        run is SyncRun.Failed -> stringResource(Res.string.sync_state_failed)

        else -> {
            val at = (run as? SyncRun.Done)?.at ?: lastAt?.toLongOrNull()
            if (at ==
                null
            ) {
                stringResource(Res.string.sync_state_never)
            } else {
                stringResource(Res.string.sync_state_ok) + " · " +
                    stringResource(Res.string.sync_last_at, agoText(at))
            }
        }
    }
    // The trackers sit under sync, and say who is signed in where.
    val tracked by remember(container) { container.trackers.signedIn }.collectAsStateWithLifecycle(emptyMap())
    val trackers = if (tracked.isEmpty()) {
        stringResource(Res.string.trackers_hint)
    } else {
        tracked.entries.joinToString(" · ") { (tracker, account) -> tracker.label + ": " + account.name }
    }
    // The lists sit beside them, and say how many there are.
    val lists by remember(container) { container.lists.lists }.collectAsStateWithLifecycle(null)
    val count = lists?.size ?: 0
    val listsSummary = if (count == 0) {
        stringResource(Res.string.lists_row_hint)
    } else {
        pluralStringResource(Res.plurals.lists_count, count, count)
    }
    val syncTile = @Composable { modifier: Modifier ->
        PageTile(Icons.Outlined.Sync, stringResource(Res.string.sync_title), summary, onOpen, modifier)
    }
    val trackersTile = @Composable { modifier: Modifier ->
        PageTile(
            Icons.Outlined.Checklist,
            stringResource(Res.string.trackers_title),
            trackers,
            onOpenTrackers,
            modifier,
        )
    }
    val listsTile = @Composable { modifier: Modifier ->
        PageTile(
            Icons.AutoMirrored.Outlined.FormatListBulleted,
            stringResource(Res.string.lists_title),
            listsSummary,
            onOpenLists,
            modifier,
        )
    }
    // A wide window has the three in one row, and a phone has the lists under the other two.
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            syncTile(Modifier.weight(1f).fillMaxHeight())
            trackersTile(Modifier.weight(1f).fillMaxHeight())
            if (wide) listsTile(Modifier.weight(1f).fillMaxHeight())
        }
        if (!wide) listsTile(Modifier.fillMaxWidth())
    }
}

// The titles whose source is missing or off need a hand, so the way to them shows while there are any.
@Composable
private fun Missing(count: Int, onOpen: () -> Unit) {
    val missing = stringResource(Res.string.settings_missing_sources)
    val titles = pluralStringResource(Res.plurals.titles_count, count, count)
    SettingsSection {
        row { PageRow(Icons.Outlined.LinkOff, missing, titles, onOpen) }
    }
}

// Wide enough to put the statistics in two columns.
private val WideBreakpoint = 900.dp

// The widest the content grows before it is centered.
private val ContentWidth = 1100.dp
