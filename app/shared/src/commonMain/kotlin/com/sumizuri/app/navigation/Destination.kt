package com.sumizuri.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.ui.graphics.vector.ImageVector
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.nav_browse
import com.sumizuri.app.shared.resources.nav_downloads
import com.sumizuri.app.shared.resources.nav_history
import com.sumizuri.app.shared.resources.nav_library
import com.sumizuri.app.shared.resources.nav_lists
import com.sumizuri.app.shared.resources.nav_manga
import com.sumizuri.app.shared.resources.nav_novels
import com.sumizuri.app.shared.resources.nav_profile
import com.sumizuri.app.shared.resources.nav_search
import com.sumizuri.app.shared.resources.nav_settings
import com.sumizuri.app.shared.resources.nav_shelves
import com.sumizuri.app.shared.resources.nav_sources
import com.sumizuri.app.shared.resources.nav_sync
import com.sumizuri.app.shared.resources.nav_trackers
import com.sumizuri.app.shared.resources.nav_updates
import com.sumizuri.app.shared.resources.nav_video
import org.jetbrains.compose.resources.StringResource

// The tabs of the app. The library is one tab, or one tab for each kind while the person splits it. Then come the usual ones, and the rest are pages a person may add as tabs of their own.
enum class Destination(val label: StringResource, val icon: ImageVector, val selectedIcon: ImageVector) {
    Library(Res.string.nav_library, Icons.Outlined.CollectionsBookmark, Icons.Filled.CollectionsBookmark),
    Manga(Res.string.nav_manga, Icons.Outlined.AutoStories, Icons.Filled.AutoStories),
    Novels(Res.string.nav_novels, Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
    Video(Res.string.nav_video, Icons.Outlined.Movie, Icons.Filled.Movie),
    Updates(Res.string.nav_updates, Icons.Outlined.NewReleases, Icons.Filled.NewReleases),
    History(Res.string.nav_history, Icons.Outlined.History, Icons.Filled.History),
    Browse(Res.string.nav_browse, Icons.Outlined.Explore, Icons.Filled.Explore),
    Profile(Res.string.nav_profile, Icons.Outlined.AccountCircle, Icons.Filled.AccountCircle),
    Search(Res.string.nav_search, Icons.Outlined.Search, Icons.Filled.Search),
    Lists(
        Res.string.nav_lists,
        Icons.AutoMirrored.Outlined.FormatListBulleted,
        Icons.AutoMirrored.Filled.FormatListBulleted,
    ),
    Sources(Res.string.nav_sources, Icons.Outlined.Extension, Icons.Filled.Extension),
    Shelves(Res.string.nav_shelves, Icons.Outlined.Bookmarks, Icons.Filled.Bookmarks),
    Downloads(Res.string.nav_downloads, Icons.Outlined.Download, Icons.Filled.Download),
    Trackers(Res.string.nav_trackers, Icons.Outlined.Insights, Icons.Filled.Insights),
    Sync(Res.string.nav_sync, Icons.Outlined.Sync, Icons.Filled.Sync),
    Settings(Res.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
}

// The kind a tab of a split library shows, or null for every other tab.
val Destination.libraryKind: Kind?
    get() = when (this) {
        Destination.Manga -> Kind.Manga
        Destination.Novels -> Kind.Novel
        Destination.Video -> Kind.Anime
        else -> null
    }
