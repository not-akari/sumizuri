package com.sumizuri.app.ui.kit.input

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

// The slider of the app: a rounded track with the chosen part filled, small dots for the steps when there are steps, and a round knob with a ring. The knob grows while it is held, and a soft glow of the accent shows around it under the mouse or the finger. It works like the slider of Material, keys and screen readers included, and only looks lighter.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InkSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val dragged by source.collectIsDraggedAsState()
    val pressed by source.collectIsPressedAsState()
    val held = dragged || pressed
    val hovered by source.collectIsHoveredAsState()
    val glow by animateDpAsState(
        when {
            held -> 40.dp
            hovered -> 34.dp
            else -> 0.dp
        },
    )
    val knob by animateDpAsState(if (held) 24.dp else 18.dp)
    val thickness by animateDpAsState(if (held) 8.dp else 6.dp)
    val colors = MaterialTheme.colorScheme
    val fill = if (enabled) colors.primary else colors.onSurface.copy(alpha = 0.38f)
    // The state the slider moves, kept in step with the value the caller holds.
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier.hoverable(source, enabled),
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = source,
        thumb = {
            Box(
                Modifier.size(24.dp).drawBehind {
                    if (glow >
                        0.dp
                    ) {
                        drawCircle(fill.copy(alpha = 0.2f), glow.toPx() / 2)
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(knob).background(fill, CircleShape).border(2.dp, colors.surface, CircleShape))
            }
        },
        track = { shown ->
            val share = shown.coercedValueAsFraction
            Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                val middle = size.height / 2
                val width = thickness.toPx()
                drawLine(
                    colors.onSurface.copy(alpha = 0.14f),
                    Offset(0f, middle),
                    Offset(size.width, middle),
                    width,
                    StrokeCap.Round,
                )
                drawLine(fill, Offset(0f, middle), Offset(size.width * share, middle), width, StrokeCap.Round)
                if (shown.steps in 1..40) {
                    for (each in 0..shown.steps + 1) {
                        val at = each.toFloat() / (shown.steps + 1)
                        val dot = if (at <=
                            share
                        ) {
                            colors.onPrimary.copy(alpha = 0.55f)
                        } else {
                            colors.onSurfaceVariant.copy(alpha = 0.5f)
                        }
                        drawCircle(dot, width / 4, Offset(size.width * at, middle))
                    }
                }
            }
        },
    )
}
