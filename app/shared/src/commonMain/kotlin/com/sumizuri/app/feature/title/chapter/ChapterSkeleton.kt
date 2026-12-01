package com.sumizuri.app.feature.title.chapter

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.theme.LocalReduceMotion

private const val Rows = 6

// Grey bars that pulse where the chapters will be, while the source is still answering. The pulse is read while drawing, so it never builds the bars again, and it rests when motion is turned down.
@Composable
internal fun ChapterSkeleton() {
    val pulse: State<Float> = if (LocalReduceMotion.current) {
        remember { mutableFloatStateOf(0.6f) }
    } else {
        rememberInfiniteTransition().animateFloat(
            initialValue = 0.35f,
            targetValue = 0.8f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        )
    }
    Column(Modifier.graphicsLayer { alpha = pulse.value }) {
        repeat(Rows) {
            Spacer(
                Modifier
                    .padding(vertical = 3.dp)
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
    }
}
