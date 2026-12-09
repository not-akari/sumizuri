package com.sumizuri.app.ui.kit.input

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.kit.card.softFill
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs
import com.sumizuri.app.ui.theme.LocalThemeSpec
import kotlin.math.roundToInt

// The size of the switch, the room inside its track and the biggest its knob gets.
private val TrackWidth = 46.dp
private val TrackHeight = 26.dp
private val TrackInset = 3.dp
private val KnobMost = 20.dp

// The switch of the app: a slim pill that fills with the accent when it is on, and a knob that slides over and grows. Off, the track is a soft wash with a thin edge and a small knob. A held knob grows a little, and the edge lights under the mouse. The knob has a check when it is on, if the theme asks for icons in switches.
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val icons = LocalThemeSpec.current.options.controls.switchIcons
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val ms = motionMs(AppMotion.Fast)
    val shift by animateFloatAsState(if (checked) 1f else 0f, tween(ms), label = "switch")
    val knob by animateDpAsState(
        when {
            pressed -> KnobMost + 2.dp
            checked -> KnobMost
            else -> 14.dp
        },
        tween(ms),
        label = "switch knob",
    )
    val track by animateColorAsState(
        if (checked) colors.primary else softFill(strong = hovered),
        tween(ms),
        label = "switch track",
    )
    val thumb by animateColorAsState(
        if (checked) colors.onPrimary else colors.onSurfaceVariant,
        tween(ms),
        label = "switch thumb",
    )
    val edge by animateColorAsState(
        when {
            checked -> Color.Transparent
            hovered -> colors.primary.copy(alpha = 0.7f)
            else -> colors.outline.copy(alpha = 0.6f)
        },
        tween(ms),
        label = "switch edge",
    )
    // A switch inside a row that takes the tap itself only follows it, and still lights under the mouse.
    val touch = if (onCheckedChange != null) {
        Modifier.toggleable(checked, source, null, enabled, Role.Switch, onCheckedChange)
    } else {
        Modifier.hoverable(source, enabled)
    }
    Box(
        modifier
            .size(TrackWidth, TrackHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .then(touch)
            .clip(CircleShape)
            .background(track)
            .border(1.5.dp, edge, CircleShape)
            .padding(TrackInset),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset {
                    val travel = (TrackWidth - TrackInset * 2 - KnobMost).toPx()
                    val center = (KnobMost - knob).toPx() / 2
                    IntOffset((travel * shift + center).roundToInt(), 0)
                }.size(knob)
                .background(thumb, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (icons && checked &&
                knob >= 16.dp
            ) {
                Icon(Icons.Rounded.Check, null, Modifier.size(13.dp), tint = colors.primary)
            }
        }
    }
}
