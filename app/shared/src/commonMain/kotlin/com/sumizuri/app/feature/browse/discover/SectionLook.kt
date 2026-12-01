package com.sumizuri.app.feature.browse.discover

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.MarkunreadMailbox
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.sumizuri.app.data.browse.BrowseSection
import com.sumizuri.app.data.browse.CoverSize
import com.sumizuri.app.data.browse.SectionContent
import com.sumizuri.app.data.browse.SectionStyle
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_content_added
import com.sumizuri.app.shared.resources.browse_content_added_hint
import com.sumizuri.app.shared.resources.browse_content_favorites
import com.sumizuri.app.shared.resources.browse_content_favorites_hint
import com.sumizuri.app.shared.resources.browse_content_for_you
import com.sumizuri.app.shared.resources.browse_content_for_you_hint
import com.sumizuri.app.shared.resources.browse_content_latest
import com.sumizuri.app.shared.resources.browse_content_latest_hint
import com.sumizuri.app.shared.resources.browse_content_popular
import com.sumizuri.app.shared.resources.browse_content_popular_hint
import com.sumizuri.app.shared.resources.browse_content_reading
import com.sumizuri.app.shared.resources.browse_content_reading_hint
import com.sumizuri.app.shared.resources.browse_content_search
import com.sumizuri.app.shared.resources.browse_content_search_hint
import com.sumizuri.app.shared.resources.browse_content_strip
import com.sumizuri.app.shared.resources.browse_content_strip_hint
import com.sumizuri.app.shared.resources.browse_content_unread
import com.sumizuri.app.shared.resources.browse_content_unread_hint
import com.sumizuri.app.shared.resources.browse_size_large
import com.sumizuri.app.shared.resources.browse_size_medium
import com.sumizuri.app.shared.resources.browse_size_small
import com.sumizuri.app.shared.resources.browse_style_chart
import com.sumizuri.app.shared.resources.browse_style_grid
import com.sumizuri.app.shared.resources.browse_style_list
import com.sumizuri.app.shared.resources.browse_style_row
import com.sumizuri.app.shared.resources.browse_style_spotlight
import com.sumizuri.app.shared.resources.browse_style_strip
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The name of what a part shows, and the line that tells what it is when one is added.
internal fun SectionContent.label(): StringResource = when (this) {
    SectionContent.Strip -> Res.string.browse_content_strip
    SectionContent.Popular -> Res.string.browse_content_popular
    SectionContent.Latest -> Res.string.browse_content_latest
    SectionContent.ForYou -> Res.string.browse_content_for_you
    SectionContent.Search -> Res.string.browse_content_search
    SectionContent.Reading -> Res.string.browse_content_reading
    SectionContent.Added -> Res.string.browse_content_added
    SectionContent.Unread -> Res.string.browse_content_unread
    SectionContent.Favorites -> Res.string.browse_content_favorites
}

internal fun SectionContent.hint(): StringResource = when (this) {
    SectionContent.Strip -> Res.string.browse_content_strip_hint
    SectionContent.Popular -> Res.string.browse_content_popular_hint
    SectionContent.Latest -> Res.string.browse_content_latest_hint
    SectionContent.ForYou -> Res.string.browse_content_for_you_hint
    SectionContent.Search -> Res.string.browse_content_search_hint
    SectionContent.Reading -> Res.string.browse_content_reading_hint
    SectionContent.Added -> Res.string.browse_content_added_hint
    SectionContent.Unread -> Res.string.browse_content_unread_hint
    SectionContent.Favorites -> Res.string.browse_content_favorites_hint
}

internal fun SectionContent.icon(): ImageVector = when (this) {
    SectionContent.Strip -> Icons.Outlined.Workspaces
    SectionContent.Popular -> Icons.AutoMirrored.Outlined.TrendingUp
    SectionContent.Latest -> Icons.Outlined.NewReleases
    SectionContent.ForYou -> Icons.Outlined.AutoAwesome
    SectionContent.Search -> Icons.Outlined.Search
    SectionContent.Reading -> Icons.Outlined.History
    SectionContent.Added -> Icons.Outlined.LibraryAdd
    SectionContent.Unread -> Icons.Outlined.MarkunreadMailbox
    SectionContent.Favorites -> Icons.Outlined.Favorite
}

@Composable
internal fun SectionStyle.label(): String = stringResource(
    when (this) {
        SectionStyle.Strip -> Res.string.browse_style_strip
        SectionStyle.Spotlight -> Res.string.browse_style_spotlight
        SectionStyle.Chart -> Res.string.browse_style_chart
        SectionStyle.List -> Res.string.browse_style_list
        SectionStyle.Row -> Res.string.browse_style_row
        SectionStyle.Grid -> Res.string.browse_style_grid
    },
)

internal fun SectionStyle.icon(): ImageVector = when (this) {
    SectionStyle.Strip -> Icons.Outlined.Workspaces
    SectionStyle.Spotlight -> Icons.Outlined.ViewCarousel
    SectionStyle.Chart -> Icons.Outlined.Leaderboard
    SectionStyle.List -> Icons.AutoMirrored.Outlined.ViewList
    SectionStyle.Row -> Icons.Outlined.ViewColumn
    SectionStyle.Grid -> Icons.Outlined.GridView
}

@Composable
internal fun CoverSize.label(): String = stringResource(
    when (this) {
        CoverSize.Small -> Res.string.browse_size_small
        CoverSize.Medium -> Res.string.browse_size_medium
        CoverSize.Large -> Res.string.browse_size_large
    },
)

// How much bigger or smaller a cover is than the cells of the library.
internal val CoverSize.factor: Float
    get() = when (this) {
        CoverSize.Small -> 0.75f
        CoverSize.Medium -> 1f
        CoverSize.Large -> 1.4f
    }

// How many titles a part shows, or null when it takes the rest of its list: the count set, or the usual one of the style. A row with no count goes on as it is scrolled, and so does an endless grid.
internal fun BrowseSection.shownCount(): Int? = when {
    // A grid set to all, or one saved as endless by an older version, takes the rest of its list as the page scrolls.
    style == SectionStyle.Grid && (endless || count == 0) -> null

    count > 0 -> count

    else -> when (style) {
        SectionStyle.Spotlight -> SpotlightCount
        SectionStyle.Chart -> 15
        SectionStyle.List -> 10
        else -> null
    }
}

// How many titles a part that would take the rest shows when a later part uses the same list, so that one still gets titles.
internal fun SectionStyle.restCount(): Int = if (this == SectionStyle.Grid) 18 else 20

// The range and the step of the count of each style, where 0 on a row means all of them.
internal fun SectionStyle.countRange(): IntRange = when (this) {
    SectionStyle.Spotlight -> 1..10
    SectionStyle.Chart -> 5..50
    SectionStyle.List -> 3..30
    SectionStyle.Row -> 0..60
    SectionStyle.Grid -> 0..90
    SectionStyle.Strip -> 0..0
}

// A new part of the content, in the style it fits best.
internal fun newSection(id: String, content: SectionContent): BrowseSection {
    val style = when (content) {
        SectionContent.Strip -> SectionStyle.Strip
        SectionContent.Popular -> SectionStyle.Spotlight
        else -> SectionStyle.Row
    }
    return BrowseSection(id, content, style)
}
