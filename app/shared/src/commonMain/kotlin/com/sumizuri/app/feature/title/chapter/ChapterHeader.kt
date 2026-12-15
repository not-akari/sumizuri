package com.sumizuri.app.feature.title.chapter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextOverflow
import com.sumizuri.app.data.model.Facet
import com.sumizuri.app.feature.title.FacetGroup
import com.sumizuri.app.shared.resources.chapter_all_languages
import com.sumizuri.app.ui.kit.chips.SoftChip
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import com.sumizuri.app.ui.text.languageName
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CopyAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.feature.title.TitleCallbacks
import com.sumizuri.app.feature.title.TitleState
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.chapters_duplicates
import com.sumizuri.app.shared.resources.chapters_hide_duplicates
import com.sumizuri.app.shared.resources.chapters_show_duplicates
import com.sumizuri.app.shared.resources.title_newest_first
import com.sumizuri.app.shared.resources.title_oldest_first
import com.sumizuri.app.shared.resources.title_view_chapters
import com.sumizuri.app.shared.resources.title_view_volumes
import com.sumizuri.app.ui.kit.chips.ChoiceChip
import com.sumizuri.app.ui.kit.chips.SortChip
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// One line over the chapters: the switch between chapters and volumes, the order as a chip that turns it around, and the language. It wraps on a narrow screen. The buttons for the options, asking the source again and the menu are in the bar at the top. The count is left out, since the page already says it.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChapterHeader(state: TitleState, calls: TitleCallbacks) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        // A source that lists the title both by chapter and by volume gets a switch between the two, set apart from the rest by a thin line.
        state.volumeSwitch?.let { onVolumes ->
            ChoiceChip(stringResource(Res.string.title_view_chapters), !onVolumes) { if (onVolumes) calls.onSwitchVolumes() }
            ChoiceChip(stringResource(Res.string.title_view_volumes), onVolumes) { if (!onVolumes) calls.onSwitchVolumes() }
            Box(Modifier.padding(horizontal = 4.dp).size(width = 1.dp, height = 20.dp).background(MaterialTheme.colorScheme.outlineVariant))
        }
        SortChip(stringResource(if (state.oldestFirst) Res.string.title_oldest_first else Res.string.title_newest_first), state.oldestFirst, calls.onToggleSort)
        state.facets.firstOrNull { it.kind == Facet.Language }?.let { LanguageChip(it, state.hidden, calls.onHideFacets) }
    }
}

// The languages the chapters come in, as a chip beside the order that keeps one of them or all, like the language switch of a site. The options sheet still picks several.
@Composable
private fun LanguageChip(group: FacetGroup, hidden: Set<Facet>, onHide: (Set<Facet>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val all = group.values.map { Facet(Facet.Language, it) }
    val shown = all.filter { it !in hidden }
    val label = if (shown.size == all.size || shown.isEmpty()) {
        stringResource(Res.string.chapter_all_languages)
    } else {
        val names = ArrayList<String>(shown.size)
        for (facet in shown) names += languageName(facet.value)
        names.joinToString(", ")
    }
    Box {
        SoftChip(
            selected = shown.size < all.size,
            onClick = { open = true },
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.widthIn(max = 260.dp),
            leadingIcon = { Icon(Icons.Outlined.Translate, null, Modifier.size(16.dp)) },
            trailingIcon = { Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp)) },
        )
        AppMenu(open, { open = false }) {
            AppMenuItem(stringResource(Res.string.chapter_all_languages), Icons.Outlined.Language, {
                onHide(hidden - all.toSet())
                open = false
            }, chosen = shown.size == all.size)
            for (facet in all) {
                AppMenuItem(facetText(facet), null, {
                    onHide(hidden - all.toSet() + (all - facet))
                    open = false
                }, chosen = shown == listOf(facet))
            }
        }
    }
}

// Says how many chapters are listed twice, and turns showing them on or off.
@Composable
internal fun DuplicatesBanner(count: Int, hiding: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.CopyAll, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
        Text(
            pluralStringResource(Res.plurals.chapters_duplicates, count, count),
            Modifier.weight(1f).padding(start = 8.dp),
            style = MaterialTheme.typography.bodySmall,
        )
        TextButton(onToggle) { Text(stringResource(if (hiding) Res.string.chapters_show_duplicates else Res.string.chapters_hide_duplicates)) }
    }
}
