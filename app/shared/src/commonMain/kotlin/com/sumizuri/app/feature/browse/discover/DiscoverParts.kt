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
            SuggestionCover(pick, owned, showSource, onOpen, Modifier.animateItem().width(cover))
        }
        // The places have no key, so covers that arrive in front of them do not move the row.
        if (loading) items(if (picks.isEmpty()) 6 else 2) { CoverPlace(Modifier.width(cover)) }
    }
}

// One title of a row or a grid: its cover, marked when the library has it, with the name of its source under it when the list mixes sources. A long press or the right button offers to hide it.
@Composable
internal fun SuggestionCover(
    pick: Shown,
    owned: Set<String>,
    showSource: Boolean,
    onOpen: (Shown) -> Unit,
    modifier: Modifier,
) {
    val hide = hideOf(pick)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        CoverTile(
            pick.title,
            { onOpen(pick) },
            Modifier.menuPress(hide),
            saved = pick is Pick && pick.name in owned,
            showUnread = false,
            onLongClick = hide,
        )
        if (showSource) SourceLabel(pick)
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
