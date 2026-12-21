package com.sumizuri.app.feature.browse.source

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.Status
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_show_tags
import com.sumizuri.app.shared.resources.display_style
import com.sumizuri.app.shared.resources.shelf_style_cards
import com.sumizuri.app.shared.resources.shelf_style_grid
import com.sumizuri.app.shared.resources.shelf_style_list
import com.sumizuri.app.ui.kit.card.softPress
import com.sumizuri.app.ui.kit.cover.CoverArt
import com.sumizuri.app.ui.kit.cover.CoverBlock
import com.sumizuri.app.ui.kit.cover.PlaceGroup
import com.sumizuri.app.ui.kit.cover.PlaceLine
import com.sumizuri.app.ui.kit.cover.TilePlace
import com.sumizuri.app.ui.kit.cover.badge.SavedBadge
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuDivider
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import com.sumizuri.app.ui.text.displayName
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// How the entries of a source are laid out: a grid of covers, thin rows, or cards that also show the start of the description. No cell is wider than its width, so a wide window puts rows and cards side by side.
enum class BrowseStyle(val label: StringResource, val icon: ImageVector, val cell: Dp) {
    Grid(Res.string.shelf_style_grid, Icons.Outlined.GridView, 156.dp),
    List(Res.string.shelf_style_list, Icons.AutoMirrored.Outlined.ViewList, 520.dp),
    Cards(Res.string.shelf_style_cards, Icons.Outlined.ViewAgenda, 560.dp),
}

// How many tags a cover of the grid and a row show, the ones a source lists first.
internal const val GridTags = 2
private const val LineTags = 3

// The button in the bar that shows the style in use and opens a menu of the others, and under them the choice to show the tags of the entries.
@Composable
internal fun BrowseStyleButton(
    style: BrowseStyle,
    onStyle: (BrowseStyle) -> Unit,
    tags: Boolean,
    onTags: (Boolean) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Icon(style.icon, stringResource(Res.string.display_style)) }
        AppMenu(open, { open = false }) {
            for (choice in BrowseStyle.entries) {
                AppMenuItem(
                    text = { Text(stringResource(choice.label)) },
                    leadingIcon = { Icon(choice.icon, null, Modifier.size(20.dp)) },
                    trailingIcon = { if (choice == style) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) },
                    onClick = {
                        open = false
                        onStyle(choice)
                    },
                )
            }
            // Cards show the tags already, so the choice is only offered for the other styles.
            if (style != BrowseStyle.Cards) {
                AppMenuDivider()
                AppMenuItem(
                    text = { Text(stringResource(Res.string.browse_show_tags)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(20.dp)) },
                    trailingIcon = { if (tags) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) },
                    onClick = {
                        open = false
                        onTags(!tags)
                    },
                )
            }
        }
    }
}

// An entry as a row: a small cover, the name, and under it the author and the status, and the first tags when they are shown.
@Composable
internal fun BrowseLine(
    title: Title,
    saved: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tags: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().softPress(onClick, onLongClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EntryCover(title, saved, 52.dp, letterSize = 14)
        Column(Modifier.weight(1f)) {
            Text(
                title.displayName(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            EntryFacts(title)
            if (tags) EntryTags(title.genres.take(LineTags))
        }
    }
}

// An entry as a card: a bigger cover, the name, the author and the status, the first genres and the start of the description.
@Composable
internal fun BrowseCard(
    title: Title,
    saved: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().softPress(onClick, onLongClick).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        EntryCover(title, saved, 96.dp, letterSize = 24)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title.displayName(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            EntryFacts(title)
            EntryTags(title.genres.take(4))
            if (title.summary.isNotBlank()) {
                Text(
                    title.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// A cover of the given width with the mark of an entry already in the library.
@Composable
private fun EntryCover(title: Title, saved: Boolean, width: Dp, letterSize: Int) {
    Box(Modifier.width(width)) {
        CoverArt(title, Modifier.fillMaxWidth(), letterSize = letterSize)
        if (saved) SavedBadge(Modifier.align(Alignment.TopStart).padding(4.dp))
    }
}

// The place of an entry still on its way, in the shape of the style, breathing with the others under one glow.
@Composable
internal fun EntryPlace(style: BrowseStyle, glow: State<Float>) {
    PlaceGroup(glow = glow) {
        when (style) {
            BrowseStyle.Grid -> TilePlace()

            BrowseStyle.List -> Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CoverBlock(Modifier.width(52.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlaceLine(0.7f, 14.dp)
                    PlaceLine(0.4f, 10.dp)
                }
            }

            BrowseStyle.Cards -> Row(
                Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CoverBlock(Modifier.width(96.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaceLine(0.8f, 16.dp)
                    PlaceLine(0.5f, 11.dp)
                    PlaceLine(0.9f, 10.dp)
                    PlaceLine(0.7f, 10.dp)
                }
            }
        }
    }
}

// The author and the status, which a list of a source often leaves out, so the line is left out with them.
@Composable
private fun EntryFacts(title: Title) {
    val status = if (title.status == Status.Unknown) null else stringResource(title.status.label)
    val facts = listOfNotNull(title.author.takeIf { it.isNotBlank() }, status)
    if (facts.isNotEmpty()) {
        Text(
            facts.joinToString(", "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// The tags of an entry on one line in the accent color, left out when the source gave none.
@Composable
private fun EntryTags(tags: List<String>) {
    if (tags.isEmpty()) return
    Text(
        tags.joinToString(" · "),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
