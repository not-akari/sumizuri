package com.sumizuri.app.feature.settings.look

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.OpeningStyle
import com.sumizuri.app.core.DeviceFeatures
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.TitleNames
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.feature.settings.SettingsViewModel
import com.sumizuri.app.navigation.NavTabs
import com.sumizuri.app.navigation.bar.NavLabels
import com.sumizuri.app.navigation.bar.NavStyle
import com.sumizuri.app.navigation.navTabs
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.layout_group_motion
import com.sumizuri.app.shared.resources.layout_group_navigation
import com.sumizuri.app.shared.resources.layout_group_start
import com.sumizuri.app.shared.resources.layout_group_title
import com.sumizuri.app.shared.resources.nav_tabs_title
import com.sumizuri.app.shared.resources.opening_style
import com.sumizuri.app.shared.resources.page_motion
import com.sumizuri.app.shared.resources.page_stagger
import com.sumizuri.app.shared.resources.page_stagger_hint
import com.sumizuri.app.shared.resources.settings_anilist_names
import com.sumizuri.app.shared.resources.settings_anilist_names_hint
import com.sumizuri.app.shared.resources.settings_compact_lists
import com.sumizuri.app.shared.resources.settings_compact_lists_hint
import com.sumizuri.app.shared.resources.settings_home_parts
import com.sumizuri.app.shared.resources.settings_home_parts_hint
import com.sumizuri.app.shared.resources.settings_language
import com.sumizuri.app.shared.resources.settings_language_system
import com.sumizuri.app.shared.resources.settings_layout
import com.sumizuri.app.shared.resources.settings_layout_hint
import com.sumizuri.app.shared.resources.settings_nav_labels
import com.sumizuri.app.shared.resources.settings_nav_style
import com.sumizuri.app.shared.resources.settings_nav_swipe
import com.sumizuri.app.shared.resources.settings_nav_swipe_hint
import com.sumizuri.app.shared.resources.settings_reduce_motion
import com.sumizuri.app.shared.resources.settings_reduce_motion_hint
import com.sumizuri.app.shared.resources.settings_reopen_place
import com.sumizuri.app.shared.resources.settings_reopen_place_hint
import com.sumizuri.app.shared.resources.settings_title_beside
import com.sumizuri.app.shared.resources.settings_title_beside_full
import com.sumizuri.app.shared.resources.settings_title_beside_hint
import com.sumizuri.app.shared.resources.settings_title_beside_small
import com.sumizuri.app.shared.resources.settings_title_names
import com.sumizuri.app.shared.resources.settings_title_names_hint
import com.sumizuri.app.shared.resources.settings_title_split
import com.sumizuri.app.shared.resources.settings_title_split_hint
import com.sumizuri.app.shared.resources.title_names_english
import com.sumizuri.app.shared.resources.title_names_original
import com.sumizuri.app.shared.resources.title_names_romanized
import com.sumizuri.app.shared.resources.title_names_source
import com.sumizuri.app.shared.resources.web_in_app
import com.sumizuri.app.shared.resources.web_in_app_hint
import com.sumizuri.app.ui.kit.card.ListChevron
import com.sumizuri.app.ui.kit.setting.ChoiceSetting
import com.sumizuri.app.ui.kit.setting.SettingIcon
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import com.sumizuri.app.ui.language.AppLanguage
import com.sumizuri.app.ui.motion.PageMotion
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The page for how the app is laid out and moves: the language, the tabs and the top of the library, how dense lists are and how a title page looks, where the app opens and where sites open, and the motion. The settings a device cannot use are left out on it.
@Composable
fun LayoutRoute(onBack: () -> Unit, onOpenLibraryDisplay: () -> Unit, onOpenTabs: () -> Unit) {
    val container = LocalAppContainer.current
    val settings = viewModel { SettingsViewModel(container.settings) }
    val compact by settings.compactLists.collectAsStateWithLifecycle()
    val motion by settings.reduceMotion.collectAsStateWithLifecycle()
    val nav by settings.navStyle.collectAsStateWithLifecycle()
    val labels by settings.navLabels.collectAsStateWithLifecycle()
    val swipe by settings.navSwipe.collectAsStateWithLifecycle()
    val pageMotion by settings.pageMotion.collectAsStateWithLifecycle()
    val opening by remember(container) { container.settings.text(SettingKey.Opening) }.collectAsStateWithLifecycle(null)
    val stagger by settings.stagger.collectAsStateWithLifecycle()
    val language by settings.language.collectAsStateWithLifecycle()
    val webInApp by remember(container) {
        container.settings.flag(SettingKey.WebInApp, true)
    }.collectAsStateWithLifecycle(true)
    val reopen by remember(container) {
        container.settings.flag(SettingKey.ReopenPlace, false)
    }.collectAsStateWithLifecycle(false)
    val split by remember(container) {
        container.settings.flag(SettingKey.TitleSplit, true)
    }.collectAsStateWithLifecycle(true)
    val beside by remember(container) {
        container.settings.flag(SettingKey.TitleCoverBeside, false)
    }.collectAsStateWithLifecycle(false)
    val navTabs by remember(container) { container.settings.navTabs() }.collectAsStateWithLifecycle(NavTabs())
    val titleNames by remember(container) {
        container.settings.text(SettingKey.TitleNames)
    }.collectAsStateWithLifecycle(null)
    val aniListNames by remember(container) {
        container.settings.flag(SettingKey.AniListNames, true)
    }.collectAsStateWithLifecycle(true)
    val scope = rememberCoroutineScope()
    SettingsPageFrame(Res.string.settings_layout, onBack, subtitle = Res.string.settings_layout_hint, onReset = {
        container.settings.resetInterface()
    }) {
        // The languages need no heading over them, since their own names say it: the one of the app, and the one titles are named in.
        SettingsSection {
            padded {
                ChoiceSetting(Res.string.settings_language, AppLanguage.entries, language, {
                    it.nativeName
                        ?: stringResource(Res.string.settings_language_system)
                }) { settings.onLanguage(it) }
            }
            padded {
                ChoiceSetting(
                    Res.string.settings_title_names,
                    TitleNames.entries,
                    TitleNames.of(titleNames),
                    { stringResource(titleNamesLabel(it)) },
                    hint = Res.string.settings_title_names_hint,
                ) { pick -> scope.launch { container.settings.setText(SettingKey.TitleNames, pick.key) } }
            }
            padded {
                SwitchSetting(Res.string.settings_anilist_names, aniListNames, { on ->
                    scope.launch { container.settings.setFlag(SettingKey.AniListNames, on) }
                }, Res.string.settings_anilist_names_hint)
            }
        }
        // What is around every page: the tabs and the sections at the top of the library.
        SettingsSection(Res.string.layout_group_navigation) {
            padded {
                ChoiceSetting(Res.string.settings_nav_style, NavStyle.entries, nav, {
                    stringResource(it.label)
                }) { settings.onNavStyle(it) }
            }
            padded {
                ChoiceSetting(Res.string.settings_nav_labels, NavLabels.entries, labels, {
                    stringResource(it.label)
                }) { settings.onNavLabels(it) }
            }
            row {
                // The tabs have a page of their own, named here by the tabs in the bar.
                val names = navTabs.shown.map { navTabs.names[it] ?: stringResource(it.label) }
                SettingRow(
                    stringResource(Res.string.nav_tabs_title),
                    leading = { SettingIcon(Icons.Outlined.Tab) },
                    subtitle = names.joinToString(" · "),
                    trailing = { ListChevron() },
                    onClick = onOpenTabs,
                )
            }
            row {
                SettingRow(
                    stringResource(Res.string.settings_home_parts),
                    leading = { SettingIcon(Icons.Outlined.DashboardCustomize) },
                    subtitle = stringResource(Res.string.settings_home_parts_hint),
                    trailing = { ListChevron() },
                    onClick = onOpenLibraryDisplay,
                )
            }
            if (DeviceFeatures.touch) {
                padded {
                    SwitchSetting(
                        Res.string.settings_nav_swipe,
                        swipe,
                        settings::onNavSwipe,
                        Res.string.settings_nav_swipe_hint,
                    )
                }
            }
        }
        // How dense the lists are and how a title page is laid out.
        SettingsSection(Res.string.layout_group_title) {
            padded {
                SwitchSetting(
                    Res.string.settings_compact_lists,
                    compact,
                    settings::onCompactLists,
                    Res.string.settings_compact_lists_hint,
                )
            }
            padded {
                SwitchSetting(Res.string.settings_title_split, split, { on ->
                    scope.launch { container.settings.setFlag(SettingKey.TitleSplit, on) }
                }, Res.string.settings_title_split_hint)
            }
            // Two looks for the phone page, since people like one or the other: the cover filling the top, or a small cover beside the name. A computer never shows the phone page.
            if (DeviceFeatures.touch) {
                padded {
                    ChoiceSetting(Res.string.settings_title_beside, listOf(false, true), beside, {
                        stringResource(
                            if (it) Res.string.settings_title_beside_small else Res.string.settings_title_beside_full,
                        )
                    }, hint = Res.string.settings_title_beside_hint) { on ->
                        scope.launch { container.settings.setFlag(SettingKey.TitleCoverBeside, on) }
                    }
                }
            }
        }
        // Where the app opens, and where sites open from it.
        SettingsSection(Res.string.layout_group_start) {
            padded {
                SwitchSetting(Res.string.settings_reopen_place, reopen, { on ->
                    scope.launch { container.settings.setFlag(SettingKey.ReopenPlace, on) }
                }, Res.string.settings_reopen_place_hint)
            }
            padded {
                SwitchSetting(Res.string.web_in_app, webInApp, { on ->
                    scope.launch { container.settings.setFlag(SettingKey.WebInApp, on) }
                }, Res.string.web_in_app_hint)
            }
        }
        SettingsSection(Res.string.layout_group_motion) {
            padded {
                ChoiceSetting(Res.string.opening_style, OpeningStyle.entries, OpeningStyle.of(opening), {
                    stringResource(it.label)
                }) { scope.launch { container.settings.setText(SettingKey.Opening, it.key) } }
            }
            padded {
                ChoiceSetting(Res.string.page_motion, PageMotion.entries, pageMotion, {
                    stringResource(it.label)
                }) { settings.onPageMotion(it) }
            }
            if (!motion && pageMotion != PageMotion.None) padded { MotionPreview(pageMotion) }
            padded {
                SwitchSetting(
                    Res.string.page_stagger,
                    stagger,
                    settings::onStagger,
                    Res.string.page_stagger_hint,
                )
            }
            padded {
                SwitchSetting(
                    Res.string.settings_reduce_motion,
                    motion,
                    settings::onReduceMotion,
                    Res.string.settings_reduce_motion_hint,
                )
            }
        }
    }
}

// The name of each choice of title names.
private fun titleNamesLabel(names: TitleNames): StringResource = when (names) {
    TitleNames.Source -> Res.string.title_names_source
    TitleNames.English -> Res.string.title_names_english
    TitleNames.Romanized -> Res.string.title_names_romanized
    TitleNames.Original -> Res.string.title_names_original
}
