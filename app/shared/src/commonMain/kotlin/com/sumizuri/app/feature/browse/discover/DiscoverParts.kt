package com.sumizuri.app.feature.browse.discover

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.browse.text
import com.sumizuri.app.feature.browse.extensions.folderIcon
import com.sumizuri.app.feature.browse.extensions.folderTitle
import com.sumizuri.app.feature.browse.manage.PinBadge
import com.sumizuri.app.feature.browse.manage.SourceMenu
import com.sumizuri.app.feature.browse.manage.onRightClick
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_add_sources
import com.sumizuri.app.shared.resources.browse_all
import com.sumizuri.app.shared.resources.browse_feed_end
import com.sumizuri.app.shared.resources.browse_none_hint
import com.sumizuri.app.shared.resources.browse_none_title
import com.sumizuri.app.shared.resources.browse_retry
import com.sumizuri.app.shared.resources.browse_row_empty
import com.sumizuri.app.shared.resources.discover_hidden
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.card.softCard
import com.sumizuri.app.ui.kit.cover.CoverTile
import com.sumizuri.app.ui.kit.cover.SourceMark
import com.sumizuri.app.ui.kit.page.EdgeRow
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.motion.entrance
import com.sumizuri.app.ui.theme.LocalReduceMotion
import com.sumizuri.app.ui.theme.LocalThemeSpec
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil

// How wide a cover is in a row unless the page says, and how close to the end of a row the next page is asked for.
private val RowCover = 124.dp
private const val RowMoreWithin = 4

// How wide a cover in a row is and the space between them, which the page sets to match its grid.
@Immutable
internal class RowLook(val cover: Dp, val gap: Dp)

internal val LocalRowLook = staticCompositionLocalOf { RowLook(RowCover, 12.dp) }

// The size the grid of a page this wide gives each cell, so the rows above it have covers just as big.
internal fun rowLook(width: Dp, cell: Dp, gap: Dp): RowLook {
    val room = (width - PageGutter * 2).coerceAtLeast(cell)
    val columns = ceil(room / (cell + gap)).toInt().coerceAtLeast(1)
    return RowLook((room - gap * (columns - 1)) / columns, gap)
}

// The sources of the kind as round icons, all of them mixed first and the pinned ones next with a pin on them. When the sources sit in two or more folders, each folder follows as a circle that opens its sources in place. The ones sent to Hidden wait behind a circle at the end that opens them the same way, and one circle is open at a time. The one chosen is ringed in ink with a stroke of the brush under it, and the rest step back. It scrolls sideways to the edges of the page.
@Composable
internal fun SourceStrip(state: DiscoverState, calls: DiscoverCalls) {
    val list = rememberLazyListState()
    var open by remember(state.kind) { mutableStateOf<String?>(null) }
    val chosen = state.chosen?.id
    val byFolder = state.folders.size > 1
    EdgeRow(list, 6.dp) {
        item("all") {
            StripItem(
                stringResource(Res.string.browse_all),
                chosen == null,
                { calls.onSource(null) },
            ) { MixedMark() }
        }
        if (byFolder) {
            items(state.strip.filter { it.id in state.pinned }, key = { "pin/" + it.id }) {
                StripSource(it, state, calls, hidden = false)
            }
            for (folder in state.folders) {
                val key = "folder:" + folder.key.text()
                val opened = open == key
                item(key) {
                    StripItem(
                        folderTitle(folder.key, folder.name),
                        opened || folder.sources.any { it.id == chosen },
                        { open = if (opened) null else key },
                    ) { FolderMark(folderIcon(folder.key)) }
                }
                if (opened) {
                    items(folder.sources, key = { "$key/${it.id}" }) { StripSource(it, state, calls, hidden = false) }
                }
            }
        } else {
            items(state.strip, key = { it.id }) { StripSource(it, state, calls, hidden = false) }
        }
        if (state.hiddenSources.isEmpty()) return@EdgeRow
        val hiddenOpen = open == HiddenKey
        item(HiddenKey) {
            StripItem(
                stringResource(Res.string.discover_hidden),
                hiddenOpen || state.hiddenSources.any { it.id == chosen },
                { open = if (hiddenOpen) null else HiddenKey },
            ) { HiddenMark() }
        }
        if (hiddenOpen) {
            items(
                state.hiddenSources,
                key = { "hidden/" + it.id },
            ) { StripSource(it, state, calls, hidden = true) }
        }
    }
}

// One source of the strip, with its menu.
@Composable
private fun StripSource(source: InstalledSource, state: DiscoverState, calls: DiscoverCalls, hidden: Boolean) {
    val pinned = source.id in state.pinned
    StripItem(
        source.name,
        state.chosen?.id == source.id,
        { calls.onSource(source.id) },
        pinned,
        { open, dismiss -> SourceMenu(source, pinned, open, dismiss, calls.source, hidden) },
    ) {
        SourceMark(source.iconUrl, Modifier.clip(CircleShape), size = StripPicture, sourceId = source.id)
    }
}

// The mark of Hidden: a closed eye on a soft circle.
@Composable
private fun HiddenMark() {
    Box(
        Modifier.size(StripPicture).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Outlined.VisibilityOff,
            null,
            Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

// The mark of a folder: its icon on a soft circle.
@Composable
private fun FolderMark(icon: ImageVector) {
    Box(
        Modifier.size(StripPicture).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
}

// The key of the Hidden circle, which shares the one open circle with the folders.
private const val HiddenKey = "hidden"

// How big the picture of a source is in the strip.
private val StripPicture = 44.dp

// The mark of all the sources mixed: layers of ink on a soft circle.
@Composable
private fun MixedMark() {
    Box(
        Modifier.size(StripPicture).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Layers, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun StripItem(
    name: String,
    chosen: Boolean,
    onClick: () -> Unit,
    pinned: Boolean = false,
    // The menu of the source, which a long press or a right click opens.
    menu: (@Composable (open: Boolean, dismiss: () -> Unit) -> Unit)? = null,
    picture: @Composable () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.primary
    val still = LocalReduceMotion.current
    val ring by animateColorAsState(if (chosen) ink else Color.Transparent, label = "strip ring")
    val shown by animateFloatAsState(if (chosen) 1f else 0.55f, label = "strip shown")
    val stroke by animateDpAsState(
        if (chosen) 22.dp else 0.dp,
        if (still) snap() else spring(0.6f, 400f),
        label = "strip stroke",
    )
    val touch = remember { MutableInteractionSource() }
    Column(
        Modifier
            .combinedClickable(
                touch,
                indication = null,
                role = Role.Tab,
                onLongClick = menu?.let { { open = true } },
                onClick = onClick,
            ).then(if (menu != null) Modifier.onRightClick { open = true } else Modifier)
            .semantics { contentDescription = name }
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(
                Modifier
                    .size(StripPicture + 10.dp)
                    .clip(CircleShape)
                    .indication(touch, ripple())
                    .border(2.dp, ring, CircleShape)
                    .graphicsLayer {
                        alpha = shown
                        // The fade is put on each stroke, so the faded icons need no picture of their own.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                contentAlignment = Alignment.Center,
            ) { picture() }
            if (pinned) PinBadge(Modifier.align(Alignment.TopEnd))
            menu?.invoke(open) { open = false }
        }
        // A short stroke of the brush, thicker at its start, as ink leaves it.
        Box(
            Modifier
                .padding(top = 5.dp)
                .width(stroke)
                .height(4.dp)
                .rotate(-3f)
                .clip(RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 1.dp, bottomEnd = 6.dp))
                .background(ink),
        )
    }
}

// Asks for more once the row is near its end.
@Composable
internal fun MoreNearEnd(list: LazyListState, onMore: () -> Unit) {
    val latest by rememberUpdatedState(onMore)
    LaunchedEffect(list) {
        snapshotFlow {
            val info = list.layoutInfo
            info.totalItemsCount > 0 &&
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - RowMoreWithin
        }.distinctUntilChanged().collect { near -> if (near) latest() }
    }
}

// A row of covers that scrolls sideways to the edges of the page and asks for more as it nears its end.
@Composable
internal fun CoverRow(
    picks: List<Shown>,
    loading: Boolean,
    owned: Set<String>,
    showSource: Boolean,
    cover: Dp,
    onOpen: (Shown) -> Unit,
    onMore: () -> Unit,
) {
    val list = rememberLazyListState()
    val look = LocalRowLook.current
    MoreNearEnd(list, onMore)
    EdgeRow(list, look.gap) {
        items(picks, key = { it.key }) { pick ->
            Column(Modifier.animateItem().width(cover), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CoverTile(
                    pick.title,
                    { onOpen(pick) },
                    Modifier.menuPress(hideOf(pick)),
                    saved = pick is Pick && pick.name in owned,
                    showUnread = false,
                    onLongClick = hideOf(pick),
                )
                if (showSource) SourceLabel(pick)
            }
        }
        // The places have no key, so covers that arrive in front of them do not move the row.
        if (loading) items(if (picks.isEmpty()) 6 else 2) { CoverPlace(Modifier.width(cover)) }
    }
}

// The name of the source under a cover, for lists that mix sources.
@Composable
internal fun SourceLabel(pick: Shown, modifier: Modifier = Modifier) {
    Text(
        pick.from,
        modifier,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.outline,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

// The place of a cover still on its way, which breathes softly unless motion is turned down. Without a shape asked for it has the shape of a cover.
@Composable
internal fun CoverPlace(
    modifier: Modifier = Modifier,
    aspect: Float? = LocalThemeSpec.current.options.covers.aspect.ratio,
) {
    // The glow is read while drawing, so the breathing never builds the place again.
    val glow: State<Float> = if (LocalReduceMotion.current) {
        remember { mutableFloatStateOf(0.6f) }
    } else {
        rememberInfiniteTransition(label = "waiting").animateFloat(
            0.35f,
            0.75f,
            infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "waiting glow",
        )
    }
    Box(
        modifier
            .then(if (aspect != null) Modifier.aspectRatio(aspect) else Modifier)
            .clip(MaterialTheme.shapes.medium)
            .graphicsLayer {
                alpha = glow.value
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }.background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

// The end of a list: nothing came back, with a way to ask again, or a quiet word that there is no more.
@Composable
internal fun FeedEnd(empty: Boolean, onRetry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (empty) Res.string.browse_row_empty else Res.string.browse_feed_end),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (empty) TextButton(onRetry) { Text(stringResource(Res.string.browse_retry)) }
    }
}

// The page with no source at all, which leads to adding some.
@Composable
internal fun NoSources(onManage: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .padding(horizontal = PageGutter)
            .fillMaxWidth()
            .entrance()
            .softCard()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Explore, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(Res.string.browse_none_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(Res.string.browse_none_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        InkButton(onManage) { Text(stringResource(Res.string.browse_add_sources)) }
    }
}
