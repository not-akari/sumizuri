package com.sumizuri.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Settings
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
import com.sumizuri.app.data.blocks.ProfileTop
import com.sumizuri.app.data.profile.Profile
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.feature.profile.blocks.BlockEnv
import com.sumizuri.app.feature.profile.blocks.BlockGrid
import com.sumizuri.app.feature.settings.PageRow
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.blocks_edit
import com.sumizuri.app.shared.resources.blocks_layouts
import com.sumizuri.app.shared.resources.nav_settings
import com.sumizuri.app.shared.resources.profile_title
import com.sumizuri.app.shared.resources.settings_missing_sources
import com.sumizuri.app.shared.resources.titles_count
import com.sumizuri.app.ui.kit.page.HidingBarFrame
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.pageScroll
import com.sumizuri.app.ui.kit.setting.SettingsSection
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The windows the page can open over itself. Editing carries the profile being edited, and null makes a new one.
private sealed interface Window {
    data object None : Window
    data object Switch : Window
    data class Form(val profile: Profile?) : Window
}

// The profile page: a card with the reader's picture and name, a word when titles have lost their source, then the blocks the reader laid out, each made by a short script of JSON and formulas. Under the blocks are the ways to sync. At the top right are the layouts to start from, the page where the blocks are put in order, sized, added and removed, and the settings.
@Composable
internal fun ProfileScreen(state: ProfileState, calls: ProfileCalls) {
    var window by remember { mutableStateOf<Window>(Window.None) }
    // Whether the banner was turned on while it was being tried out, for a layout saved before the page had tops.
    val settings = LocalAppContainer.current.settings
    val banner by remember(
        settings,
    ) { settings.flag(SettingKey.ProfileBanner, false) }.collectAsStateWithLifecycle(false)
    val active = state.active
    val top = shownTop(state.top, banner)
    val barOnBanner = top == ProfileTop.Banner && active != null
    // On the banner the bar keeps only its buttons, since the name of the profile shows right under it.
    val bar: @Composable () -> Unit = {
        PageTopBar(if (barOnBanner) "" else stringResource(Res.string.profile_title)) {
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
                        ProfileHeader(
                            active,
                            state.profiles.size,
                            state.covers,
                            top,
                            onSwitch = { window = Window.Switch },
                            onEdit = { window = Window.Form(active) },
                            bar = bar.takeIf { barOnBanner },
                        )
                        if (state.unreachable > 0) Missing(state.unreachable, calls.onOpenMissing)
                        BlockGrid(
                            state.blocks,
                            BlockEnv(state.stats, state.recent, wide, calls.onOpenTitle),
                            onAdd = calls.onArrange,
                            alwaysAdd = true,
                        )
                        SyncEntry(calls)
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
