package com.sumizuri.app.feature.migration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.sumizuri.app.core.plainName
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.names
import com.sumizuri.app.ui.kit.chips.ChoiceChip

// A name longer than this is cut short on its chip.
private const val LongestChip = 32

// The names a title is known by as chips, as a source may know it by another one. A tap searches for that name.
@Composable
internal fun NameChips(title: Title, query: String, onPick: (String) -> Unit) {
    val names = remember(title) { title.names.distinctBy { plainName(it).ifEmpty { it } } }
    if (names.size < 2) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(names) { name ->
            val label = if (name.length > LongestChip) name.take(LongestChip).trim() + "…" else name
            ChoiceChip(label, query == name, { onPick(name) })
        }
    }
}
