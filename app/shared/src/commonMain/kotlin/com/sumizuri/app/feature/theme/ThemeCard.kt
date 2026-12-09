package com.sumizuri.app.feature.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sumizuri.app.feature.theme.panel.CardAction
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import com.sumizuri.app.ui.motion.feedbackScale
import com.sumizuri.app.ui.theme.colorScheme
import com.sumizuri.app.ui.theme.spec.AppThemeSpec
import org.jetbrains.compose.resources.stringResource

// A theme in the gallery: a small drawing of a page in its colors and corners, its name and who made it, a mark when it is the one in use and a menu of what can be done with it.
@Composable
internal fun ThemeCard(
    spec: AppThemeSpec,
    dark: Boolean,
    selected: Boolean,
    actions: List<CardAction>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = remember(spec, dark) { spec.colorScheme(dark) }
    val outline = MaterialTheme.colorScheme.outlineVariant
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.feedbackScale(source).clickable(interactionSource = source, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(spec.shapes.card.toShape())
                .background(scheme.surface)
                .border(
                    if (selected) 2.dp else spec.shapes.borderWidth.dp,
                    if (selected) MaterialTheme.colorScheme.primary else outline,
                    spec.shapes.card.toShape(),
                ),
        ) {
            MiniPage(spec, scheme)
            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    null,
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp),
                    tint = scheme.primary,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    spec.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (spec.author.isNotBlank()) {
                    Text(
                        spec.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (actions.isNotEmpty()) CardMenu(actions)
        }
    }
}

@Composable
private fun CardMenu(actions: List<CardAction>) {
    var open by remember { mutableStateOf(false) }
    // The menu opens under its button, so the two are in one box.
    Box {
        IconButton({ open = true }, Modifier.size(32.dp)) { Icon(Icons.Outlined.MoreVert, null, Modifier.size(18.dp)) }
        AppMenu(open, { open = false }) {
            for (action in actions) {
                AppMenuItem({ Text(stringResource(action.label)) }, {
                    open = false
                    action.run()
                })
            }
        }
    }
}

// The drawing on a theme card: a title with a cover beside it, a row with a button in the corners of the theme and a strip of its colors. Plain lines and blocks, so only the theme's own corners show.
@Composable
private fun MiniPage(spec: AppThemeSpec, scheme: ColorScheme) {
    // The corners are cut down with the drawing, so a small piece keeps the look of the big one.
    val item = spec.shapes.item
        .scaled(0.5f)
        .toShape()
    val line = RoundedCornerShape(2.dp)
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(22.dp, 30.dp)
                    .clip(
                        spec.shapes.cover
                            .scaled(0.4f)
                            .toShape(),
                    ).background(scheme.primaryContainer),
            )
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    Modifier
                        .width(56.dp)
                        .height(6.dp)
                        .clip(line)
                        .background(scheme.onSurface),
                )
                Box(
                    Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(line)
                        .background(scheme.outline),
                )
                Box(
                    Modifier
                        .width(48.dp)
                        .height(4.dp)
                        .clip(line)
                        .background(scheme.outline.copy(alpha = 0.6f)),
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clip(item)
                .background(scheme.surfaceContainerHigh)
                .border(spec.shapes.borderWidth.dp, scheme.outlineVariant, item)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
                    .height(4.dp)
                    .clip(line)
                    .background(scheme.onSurfaceVariant),
            )
            Box(
                Modifier
                    .width(26.dp)
                    .height(13.dp)
                    .clip(
                        spec.shapes.button
                            .scaled(0.4f)
                            .toShape(),
                    ).background(scheme.primary),
            )
        }
        Row(Modifier.fillMaxWidth().height(6.dp).clip(line)) {
            for (color in listOf(scheme.primary, scheme.secondary, scheme.tertiary)) {
                Box(Modifier.weight(1f).height(6.dp).background(color))
            }
        }
    }
}
