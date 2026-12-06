package com.sumizuri.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.library.LibrarySection
import com.sumizuri.app.feature.browse.discover.DiscoverRoute
import com.sumizuri.app.feature.history.HistoryRoute
import com.sumizuri.app.feature.library.LibraryRoute
import com.sumizuri.app.feature.profile.ProfileRoute
import com.sumizuri.app.feature.settings.SettingsTarget
import com.sumizuri.app.feature.tv.browse.TvBrowseRoute
import com.sumizuri.app.feature.tv.feed.TvHistoryRoute
import com.sumizuri.app.feature.tv.feed.TvUpdatesRoute
import com.sumizuri.app.feature.tv.library.TvLibraryRoute
import com.sumizuri.app.feature.tv.profile.TvProfileRoute
import com.sumizuri.app.feature.updates.UpdatesRoute
import com.sumizuri.app.navigation.Destination
import com.sumizuri.app.navigation.NavigationViewModel
import com.sumizuri.app.navigation.Page
import com.sumizuri.app.navigation.PageHost
import com.sumizuri.app.navigation.libraryKind
import com.sumizuri.app.navigation.page
import com.sumizuri.app.ui.kit.page.LocalHideBack
import com.sumizuri.app.ui.tv.LocalTv

// The page of each tab of the app, with where each of its links leads.
@Composable
internal fun AppTab(tab: Destination, tabs: List<Destination>, navigation: NavigationViewModel) {
    val tv = LocalTv.current
    when (tab) {
        // A TV has a library of its own, videos only and moved with the remote.
        Destination.Library -> if (tv) {
            TvLibraryRoute(
                onOpenTitle = { navigation.push(Page.Saved(it)) },
                onPlay = { navigation.push(Page.Reader(it)) },
                onBrowse = { navigation.select(Destination.Browse) },
                onOpenFound = { navigation.push(Page.Preview(it.source, it.entry)) },
            )
        } else {
            LibraryTab(null, tabs, navigation)
        }

        // A tab of a split library is the library of one kind.
        Destination.Manga, Destination.Novels, Destination.Video -> LibraryTab(tab.libraryKind, tabs, navigation)

        // A TV has the new and the watched episodes as rows of cards, played with OK.
        Destination.Updates -> if (tv) {
            TvUpdatesRoute({ navigation.push(Page.Reader(it)) }, { navigation.push(Page.Saved(it)) })
        } else {
            UpdatesRoute({
                navigation.push(Page.Saved(it))
            }, { navigation.push(Page.SettingsPage(SettingsTarget.MissingSources)) })
        }

        Destination.History -> if (tv) {
            TvHistoryRoute({ navigation.push(Page.Reader(it)) }, { navigation.push(Page.Saved(it)) })
        } else {
            HistoryRoute { navigation.push(Page.Saved(it)) }
        }

        // A TV has a Browse of its own, with the video sources and the repos made for the remote.
        Destination.Browse -> if (tv) {
            TvBrowseRoute(onOpenSource = {
                navigation.push(Page.Source(it))
            }, onOpenRepo = { navigation.push(Page.RepoSources(it)) })
        } else {
            DiscoverRoute(
                onOpenSource = { navigation.push(Page.Source(it)) },
                onOpenEntry = { source, entry -> navigation.push(Page.Preview(source, entry)) },
                onSearch = { kind -> navigation.push(Page.GlobalSearch("", kind?.code)) },
                onManage = {
                    if (navigation.state.value.top !=
                        Page.ManageSources
                    ) {
                        navigation.push(Page.ManageSources)
                    }
                },
                onEditSource = { navigation.push(Page.ExtensionEditor(it.id)) },
                onOpenSaved = { navigation.push(Page.Saved(it)) },
            )
        }

        // A TV has a profile of its own, with the profiles to switch between and what is set from the remote.
        Destination.Profile -> if (tv) {
            TvProfileRoute(
                onOpenTrackers = { navigation.push(Page.SettingsPage(SettingsTarget.Trackers)) },
                onOpenSettings = { navigation.push(Page.Settings) },
                onOpenPage = { navigation.push(Page.SettingsPage(it)) },
            )
        } else {
            ProfileRoute(
                onOpenSettings = { navigation.push(Page.Settings) },
                onOpenSync = { navigation.push(Page.SettingsPage(SettingsTarget.Sync)) },
                onOpenTrackers = { navigation.push(Page.SettingsPage(SettingsTarget.Trackers)) },
                onOpenLists = { navigation.push(Page.Lists) },
                onOpenNearby = { navigation.push(Page.SettingsPage(SettingsTarget.Nearby)) },
                onArrange = { navigation.push(Page.ArrangeBlocks) },
                onLayouts = { navigation.push(Page.ProfileLayouts) },
                onOpenMissing = { navigation.push(Page.SettingsPage(SettingsTarget.MissingSources)) },
                onOpenTitle = { navigation.push(Page.Saved(it)) },
            )
        }

        // A page the person added as a tab is drawn as it is, without the back arrow it has when opened over another page.
        else -> tab.page()?.let { page ->
            CompositionLocalProvider(
                LocalHideBack provides true,
            ) { PageHost(page, navigation) }
        }
    }
}

// The library page, of every kind or of one kind, with where each of its links leads.
@Composable
private fun LibraryTab(kind: Kind?, tabs: List<Destination>, navigation: NavigationViewModel) {
    LibraryRoute(
        kind,
        onOpenTitle = { navigation.push(Page.Saved(it)) },
        onOpenChapter = { navigation.push(Page.Reader(it)) },
        onOpenShelves = { navigation.push(Page.Shelves) },
        onMove = { navigation.push(Page.Migrate(it)) },
        onMigrate = { navigation.push(Page.Migration(it)) },
        onSeeAll = { section ->
            val target = if (section == LibrarySection.Updates) Destination.Updates else Destination.History
            if (target in
                tabs
            ) {
                navigation.select(target)
            } else {
                navigation.push(
                    if (target ==
                        Destination.Updates
                    ) {
                        Page.Updates
                    } else {
                        Page.History
                    },
                )
            }
        },
        onOpenMissing = { navigation.push(Page.SettingsPage(SettingsTarget.MissingSources)) },
        onOpenDownloads = { navigation.push(Page.SettingsPage(SettingsTarget.Downloads)) },
        onSearchSources = { navigation.push(Page.GlobalSearch(it)) },
    )
}
