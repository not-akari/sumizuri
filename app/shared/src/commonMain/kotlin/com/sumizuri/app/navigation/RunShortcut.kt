package com.sumizuri.app.navigation

import com.sumizuri.app.data.model.controls.AppShortcut
import com.sumizuri.app.feature.settings.SettingsTarget
import com.sumizuri.app.feature.settings.controls.ControlsPage
import com.sumizuri.app.ui.kit.input.SearchFocus

// What the app does for the shortcuts that are not a move between tabs.
internal class ShortcutActions(
    val refreshLibrary: () -> Unit,
    val scrollToTop: () -> Unit,
    val showShortcuts: () -> Unit,
    // Back through the same chain as the back of the system, false when nothing listens.
    val goBack: () -> Boolean,
    // Full screen, where the window has it.
    val fullscreen: (() -> Unit)?,
)

// Does a shortcut key of the app, and says whether it did. Going back or forward leaves it to the page when there is nowhere to go.
internal fun runShortcut(
    shortcut: AppShortcut,
    place: NavigationState,
    navigation: NavigationViewModel,
    tabs: List<Destination>,
    actions: ShortcutActions,
): Boolean {
    val at = tabs.indexOf(place.tab).coerceAtLeast(0)
    return when (shortcut) {
        AppShortcut.NextTab -> navigation.select(tabs[(at + 1) % tabs.size]).let { true }
        AppShortcut.PreviousTab -> navigation.select(tabs[(at + tabs.size - 1) % tabs.size]).let { true }
        AppShortcut.GoToLibrary -> goTo(Destination.Library, tabs, navigation)
        AppShortcut.GoToUpdates -> goTo(Destination.Updates, tabs, navigation)
        AppShortcut.GoToHistory -> goTo(Destination.History, tabs, navigation)
        AppShortcut.GoToBrowse -> goTo(Destination.Browse, tabs, navigation)
        AppShortcut.GoToProfile -> goTo(Destination.Profile, tabs, navigation)
        AppShortcut.OpenSettings -> open(Page.Settings, navigation)
        AppShortcut.Search -> SearchFocus.request()
        AppShortcut.ScrollToTop -> actions.scrollToTop().let { true }
        AppShortcut.RefreshLibrary -> actions.refreshLibrary().let { true }
        AppShortcut.ShowShortcuts -> actions.showShortcuts().let { true }
        AppShortcut.GoBack -> actions.goBack()
        AppShortcut.GoForward -> navigation.forward()
        AppShortcut.Fullscreen -> actions.fullscreen?.invoke()?.let { true } ?: false
        AppShortcut.GlobalSearch -> open(Page.GlobalSearch(), navigation)
        AppShortcut.OpenShelves -> open(Page.Shelves, navigation)
        AppShortcut.OpenLists -> open(Page.Lists, navigation)
        AppShortcut.OpenSources -> open(Page.ManageSources, navigation)
        AppShortcut.OpenBackup -> open(Page.Backup, navigation)
        AppShortcut.OpenImport -> open(Page.Import, navigation)
        AppShortcut.OpenLogs -> open(Page.Logs, navigation)
        AppShortcut.OpenKeys -> open(Page.Controls(ControlsPage.Keys), navigation)
        AppShortcut.OpenAppearance -> open(Page.SettingsPage(SettingsTarget.Appearance), navigation)
        AppShortcut.OpenReaderSettings -> open(Page.SettingsPage(SettingsTarget.Reading), navigation)
        AppShortcut.OpenPlayerSettings -> open(Page.SettingsPage(SettingsTarget.Player), navigation)
        AppShortcut.OpenDownloadSettings -> open(Page.SettingsPage(SettingsTarget.Downloads), navigation)
    }
}

// Opens a tab, which also closes the pages over the tabs, or the page of it when the person folded it into the library.
private fun goTo(target: Destination, tabs: List<Destination>, navigation: NavigationViewModel): Boolean {
    if (target in tabs) {
        navigation.select(target)
        return true
    }
    navigation.push(if (target == Destination.Updates) Page.Updates else Page.History)
    return true
}

private fun open(page: Page, navigation: NavigationViewModel): Boolean {
    navigation.push(page)
    return true
}
