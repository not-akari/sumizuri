package com.sumizuri.app.feature.browse.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.local.LocalSources
import com.sumizuri.app.data.net.siteNameOf
import com.sumizuri.app.feature.browse.manage.SourceMenu
import com.sumizuri.app.feature.browse.manage.onRightClick
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_turn_on
import com.sumizuri.app.shared.resources.local_on_device
import com.sumizuri.app.shared.resources.more
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.card.softPress
import com.sumizuri.app.ui.kit.cover.SourceRing
import com.sumizuri.app.ui.kit.cover.shownName
import com.sumizuri.app.ui.motion.entrance
import org.jetbrains.compose.resources.stringResource

// The narrowest a tile gets in a panel, and the space between tiles.
private val TileMin = 260.dp
private val TileGap = 10.dp

// A soft panel that holds one part of the page, such as a repo: its heading on top and its tiles under it.
@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    Column(
        modifier
            .fillMaxWidth()
            .background(scheme.surfaceContainerLow.copy(alpha = 0.55f), shape)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.25f), shape)
            .padding(start = 16.dp, end = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

// Tiles in as many columns as fit, each column as wide as the others, so a wide window has more and a phone has one.
@Composable
internal fun <T> TileGrid(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    // The narrowest a tile gets, so smaller tiles fit more in a line.
    min: Dp = TileMin,
    tile: @Composable (T, Modifier) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth().padding(end = 8.dp)) {
        val columns = ((maxWidth + TileGap) / (min + TileGap)).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(TileGap)) {
            for (line in items.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                    for (item in line) key(key(item)) { tile(item, Modifier.weight(1f)) }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// Whether tiles are being picked, which ones are, and the ways to start picking and to change the picks.
@Stable
internal class PickTiles(
    val on: Boolean,
    val picked: Set<String>,
    val onStart: (String) -> Unit,
    val onSet: (Set<String>) -> Unit,
) {
    fun toggle(id: String) = onSet(if (id in picked) picked - id else picked + id)

    // Picks all of these, or lets them all go when they are all picked already.
    fun all(ids: List<String>) = onSet(if (picked.containsAll(ids)) picked - ids.toSet() else picked + ids)
}

// One installed source as a tile: its icon, its name with a pin when it is pinned, its site or that it is off, and its menu. A tap opens it, or turns on one that is off, and a long press or a right click opens the menu too.
@Composable
internal fun SourceTile(
    source: InstalledSource,
    pinned: Boolean,
    calls: ReposCalls,
    modifier: Modifier,
    pick: PickTiles,
) {
    var open by remember { mutableStateOf(false) }
    val off = !source.enabled
    val chosen = pick.on && source.id in pick.picked
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .entrance()
            .then(if (chosen) Modifier.border(2.dp, scheme.primary, MaterialTheme.shapes.small) else Modifier)
            .softPress(
                {
                    when {
                        pick.on -> pick.toggle(source.id)
                        off -> calls.source.onEnabled(source, true)
                        else -> calls.onOpenSource(source)
                    }
                },
                onLongClick = { if (pick.on) pick.toggle(source.id) else pick.onStart(source.id) },
            ).onRightClick { open = true }
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            SourceRing(source.iconUrl, source.id, Modifier.alpha(if (off) 0.45f else 1f), size = 34.dp)
            if (chosen) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    null,
                    Modifier.align(Alignment.BottomEnd).size(18.dp).background(scheme.surface, CircleShape),
                    tint = scheme.primary,
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    source.shownName(),
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (off) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (pinned) {
                    Icon(Icons.Outlined.PushPin, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            val under = when {
                off -> stringResource(Res.string.browse_turn_on)
                LocalSources.isLocal(source.id) -> stringResource(Res.string.local_on_device)
                else -> siteNameOf(source.baseUrl)
            }
            if (under.isNotBlank()) {
                Text(
                    under,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (off) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton({ open = true }) {
                Icon(Icons.Outlined.MoreVert, stringResource(Res.string.more), tint = MaterialTheme.colorScheme.outline)
            }
            SourceMenu(source, pinned, open, { open = false }, calls.source)
        }
    }
}
