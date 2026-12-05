package com.sumizuri.app.feature.settings.controls

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.controls.KeyChord
import com.sumizuri.app.ui.controls.text

// A key as the caps of a keyboard, one for each modifier held and one for the key, the way they are pressed together.
@Composable
internal fun KeyCaps(chord: KeyChord, modifier: Modifier = Modifier) {
    val parts = chord.text().split(" + ")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { at, part ->
            if (at >
                0
            ) {
                Text("+", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            KeyCap(part)
        }
    }
}

@Composable
private fun KeyCap(text: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = colors.surfaceContainerHighest,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
