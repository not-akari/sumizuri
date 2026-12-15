package com.sumizuri.app.feature.title.info

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextOverflow
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.less
import com.sumizuri.app.shared.resources.more
import org.jetbrains.compose.resources.stringResource

private const val ShortLines = 3

// Two or more line breaks with only spaces between them.
private val Gaps = Regex("\\s*\\n\\s*\\n\\s*")

// The description cut to a few lines. A tap opens it in full, or when onMore is given, goes to where the whole description is.
@Composable
internal fun TitleSummary(
    text: String,
    modifier: Modifier = Modifier,
    lines: Int = ShortLines,
    onMore: (() -> Unit)? = null,
    overCover: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Whether the short view cuts anything off, so the word to open it only shows when there is more to read.
    var cut by remember(text) { mutableStateOf(false) }
    // Sources often leave runs of empty lines between parts. The full text keeps one empty line there and the short one none, so its few lines hold words.
    val full = remember(text) { text.trim().replace(Gaps, "\n\n") }
    val short = remember(full) { full.replace(Gaps, "\n") }
    val colors = MaterialTheme.colorScheme
    // Over the cover the text is a step brighter with a glow of the page colour, so a busy picture does not swallow it.
    val glow = if (overCover) Shadow(colors.background, blurRadius = 24f) else null
    Column(modifier.clickable { if (onMore != null) onMore() else open = !open }.animateContentSize()) {
        Text(
            if (open) full else short,
            style = MaterialTheme.typography.bodyMedium.copy(shadow = glow),
            color = if (overCover) colors.onSurface.copy(alpha = 0.9f) else colors.onSurfaceVariant,
            maxLines = if (open) Int.MAX_VALUE else lines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) cut = it.hasVisualOverflow },
        )
        if (open || cut || onMore != null) {
            Text(
                if (open) stringResource(Res.string.less) else stringResource(Res.string.more),
                style = MaterialTheme.typography.labelMedium.copy(shadow = glow),
                color = colors.primary,
            )
        }
    }
}
