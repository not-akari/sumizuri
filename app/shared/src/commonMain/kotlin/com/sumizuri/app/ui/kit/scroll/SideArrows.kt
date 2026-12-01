package com.sumizuri.app.ui.kit.scroll

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs
import kotlinx.coroutines.launch

// How big the arrows are, how far in from the ends of the row they sit, and how much of the row one press moves.
private val ArrowSize = 40.dp
private val ArrowInset = 16.dp
private const val PageShare = 0.8f

// A row that scrolls sideways with a round arrow at each end while a mouse is over it, which moves it a page at a time. An arrow only shows while the row can go that way, and a finger never sees them.
@Composable
fun SideArrows(
    canBack: Boolean,
    canForward: Boolean,
    onStep: suspend (forward: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hover: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit,
) {
    val hovered by hover.collectIsHoveredAsState()
    val scope = rememberCoroutineScope()
    Box(modifier.hoverable(hover)) {
        content()
        Arrow(hovered && canBack, false, Modifier.align(Alignment.CenterStart).padding(start = ArrowInset)) {
            scope.launch { onStep(false) }
        }
        Arrow(hovered && canForward, true, Modifier.align(Alignment.CenterEnd).padding(end = ArrowInset)) {
            scope.launch { onStep(true) }
        }
    }
}

@Composable
private fun Arrow(shown: Boolean, forward: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ms = motionMs(AppMotion.Fast)
    AnimatedVisibility(
        shown,
        modifier,
        enter = fadeIn(tween(ms)) + scaleIn(tween(ms, easing = AppMotion.Entrance), initialScale = 0.8f),
        exit = fadeOut(tween(ms)) + scaleOut(tween(ms), targetScale = 0.8f),
    ) {
        val scheme = MaterialTheme.colorScheme
        FilledIconButton(
            onClick,
            Modifier
                .size(ArrowSize)
                .shadow(8.dp, CircleShape)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), CircleShape),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = scheme.surfaceContainerHighest.copy(alpha = 0.92f),
                contentColor = scheme.onSurface,
            ),
        ) {
            Icon(
                if (forward) Icons.AutoMirrored.Rounded.KeyboardArrowRight else Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                null,
            )
        }
    }
}

// Moves a sideways list by most of what it shows, so the next covers come in with a few of the last still in sight.
suspend fun LazyListState.stepPage(forward: Boolean) {
    val info = layoutInfo
    val room = (info.viewportSize.width - info.beforeContentPadding - info.afterContentPadding).coerceAtLeast(1)
    animateScrollBy(room * PageShare * if (forward) 1f else -1f)
}
