package com.sumizuri.app.ui.kit.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.kit.card.softFill
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs

// A small pill with the chosen value on it, which opens a menu of the others. The chosen one is lit and checked in the menu.
@Composable
fun <T> MenuButton(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    // The menu opens under the pill, so the two are together in one box.
    Box(modifier) {
        SelectButton(label(selected), open) { open = true }
        AppMenu(open, { open = false }) {
            for (option in options) {
                val chosen = option == selected
                AppMenuItem(
                    {
                        Text(
                            label(option),
                            color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    },
                    {
                        open = false
                        onSelect(option)
                    },
                    modifier = if (chosen) Modifier.clip(MaterialTheme.shapes.small).background(softFill()) else Modifier,
                    trailingIcon = if (chosen) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary) }) else null,
                )
            }
        }
    }
}

// The pill a menu opens from: the value in strong letters and a small up and down mark, a deeper wash under the mouse and an edge while open.
@Composable
fun SelectButton(text: String, open: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val hovered by press.collectIsHoveredAsState()
    val ms = motionMs(AppMotion.Fast)
    val fill by animateColorAsState(if (open || hovered) softFill(strong = true) else softFill(), tween(ms), label = "select fill")
    val edge by animateColorAsState(if (open) colors.primary.copy(alpha = 0.8f) else Color.Transparent, tween(ms), label = "select edge")
    Row(
        modifier
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, edge, CircleShape)
            .clickable(press, ripple(), role = Role.DropdownList, onClick = onClick)
            .padding(start = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text,
            Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(Icons.Filled.UnfoldMore, null, Modifier.size(18.dp), tint = colors.primary)
    }
}
