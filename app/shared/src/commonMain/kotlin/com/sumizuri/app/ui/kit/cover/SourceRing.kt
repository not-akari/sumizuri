package com.sumizuri.app.ui.kit.cover

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The picture of a source as a round print in a thin ring, as the sources show on Browse and the pages around it. The ring takes the ink of the one chosen.
@Composable
fun SourceRing(
    iconUrl: String,
    sourceId: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    ring: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
) {
    Box(
        modifier.size(size + size / 4).clip(CircleShape).border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) { SourceMark(iconUrl, Modifier.clip(CircleShape), size = size, sourceId = sourceId) }
}
