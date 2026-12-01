package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.browse.BrowseSection
import com.sumizuri.app.data.browse.SectionStyle
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_add_section
import com.sumizuri.app.shared.resources.browse_section_change
import com.sumizuri.app.shared.resources.browse_section_down
import com.sumizuri.app.shared.resources.browse_section_drag
import com.sumizuri.app.shared.resources.browse_section_hidden
import com.sumizuri.app.shared.resources.browse_section_hide
import com.sumizuri.app.shared.resources.browse_section_remove
import com.sumizuri.app.shared.resources.browse_section_show
import com.sumizuri.app.shared.resources.browse_section_up
import com.sumizuri.app.ui.kit.card.softPress
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// What the bar of a part can do while the page is changed.
internal class SectionMoves(
    val onUp: (() -> Unit)?,
    val onDown: (() -> Unit)?,
    val onChange: () -> Unit,
    val onHide: () -> Unit,
    val onRemove: () -> Unit,
)

// The bar over a part while the page is changed: what it shows and in which style, and buttons that move it up or down, change it, hide it and remove it. A tap on the bar changes it too.
@Composable
internal fun SectionBar(
    section: BrowseSection,
    moves: SectionMoves,
    modifier: Modifier = Modifier,
    // The handle that drags the part while the parts are arranged.
    handle: Modifier? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .border(1.dp, scheme.primary.copy(alpha = 0.35f), MaterialTheme.shapes.large)
            .softPress(moves.onChange)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (handle != null) {
            Icon(
                Icons.Outlined.DragIndicator,
                stringResource(Res.string.browse_section_drag),
                handle.size(28.dp),
                tint = scheme.onSurfaceVariant,
            )
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(section.content.icon(), null, Modifier.size(18.dp), tint = scheme.onPrimaryContainer) }
        Column(Modifier.weight(1f).alpha(if (section.hidden) 0.55f else 1f)) {
            Text(
                section.title.ifBlank { stringResource(section.content.label()) },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val style = if (section.style == SectionStyle.Strip) null else section.style.label()
            val shows = if (section.title.isBlank()) null else stringResource(section.content.label())
            val hidden = if (section.hidden) stringResource(Res.string.browse_section_hidden) else null
            val line = listOfNotNull(shows, style, hidden).joinToString("  ·  ")
            if (line.isNotEmpty()) {
                Text(
                    line,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BarButton(Icons.Outlined.KeyboardArrowUp, Res.string.browse_section_up, moves.onUp)
        BarButton(Icons.Outlined.KeyboardArrowDown, Res.string.browse_section_down, moves.onDown)
        BarButton(Icons.Outlined.Tune, Res.string.browse_section_change, moves.onChange)
        BarButton(
            if (section.hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            if (section.hidden) Res.string.browse_section_show else Res.string.browse_section_hide,
            moves.onHide,
        )
        BarButton(Icons.Outlined.DeleteOutline, Res.string.browse_section_remove, moves.onRemove)
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: StringResource, onClick: (() -> Unit)?) {
    IconButton({ onClick?.invoke() }, Modifier.size(36.dp), enabled = onClick != null) {
        Icon(icon, stringResource(label), Modifier.size(20.dp))
    }
}

// The button at the end of the page while it is changed, which adds a part.
@Composable
internal fun AddSectionButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .border(1.dp, scheme.primary.copy(alpha = 0.5f), MaterialTheme.shapes.large)
            .softPress(onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        Icon(Icons.Outlined.Add, null, tint = scheme.primary)
        Text(
            stringResource(Res.string.browse_add_section),
            style = MaterialTheme.typography.titleSmall,
            color = scheme.primary,
        )
    }
}

// The parts with one moved up or down by one place.
internal fun List<BrowseSection>.moved(id: String, by: Int): List<BrowseSection> {
    val from = indexOfFirst { it.id == id }
    val to = from + by
    if (from < 0 || to !in indices) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

// The parts with one of them changed.
internal fun List<BrowseSection>.changed(id: String, change: (BrowseSection) -> BrowseSection): List<BrowseSection> =
    map { if (it.id == id) change(it) else it }

// The parts with a new one put in just above the first endless grid, which would never let the page reach a part under it, or at the end when there is none.
internal fun List<BrowseSection>.withNew(made: BrowseSection): List<BrowseSection> {
    val endless = indexOfFirst { it.style == SectionStyle.Grid && it.shownCount() == null && !it.hidden }
    return if (endless < 0) this + made else toMutableList().apply { add(endless, made) }
}
