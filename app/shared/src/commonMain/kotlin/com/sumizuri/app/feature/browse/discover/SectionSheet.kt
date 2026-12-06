package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewQuilt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.browse.BrowseSection
import com.sumizuri.app.data.browse.CoverSize
import com.sumizuri.app.data.browse.SectionContent
import com.sumizuri.app.data.browse.SectionStyle
import com.sumizuri.app.data.browse.fromSources
import com.sumizuri.app.data.browse.stylesFor
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_add_section
import com.sumizuri.app.shared.resources.browse_add_section_hint
import com.sumizuri.app.shared.resources.browse_mix
import com.sumizuri.app.shared.resources.browse_mix_hint
import com.sumizuri.app.shared.resources.browse_section_count
import com.sumizuri.app.shared.resources.browse_section_count_all
import com.sumizuri.app.shared.resources.browse_section_follow_strip
import com.sumizuri.app.shared.resources.browse_section_from_top
import com.sumizuri.app.shared.resources.browse_section_from_top_hint
import com.sumizuri.app.shared.resources.browse_section_note
import com.sumizuri.app.shared.resources.browse_section_remove
import com.sumizuri.app.shared.resources.browse_section_shows
import com.sumizuri.app.shared.resources.browse_section_size
import com.sumizuri.app.shared.resources.browse_section_source
import com.sumizuri.app.shared.resources.browse_section_sources
import com.sumizuri.app.shared.resources.browse_section_style
import com.sumizuri.app.shared.resources.browse_section_title
import com.sumizuri.app.shared.resources.browse_section_title_hint
import com.sumizuri.app.shared.resources.browse_section_word
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.card.softPress
import com.sumizuri.app.ui.kit.input.AppTextField
import com.sumizuri.app.ui.kit.page.AppSheet
import com.sumizuri.app.ui.kit.setting.ChoiceSetting
import com.sumizuri.app.ui.kit.setting.SliderSetting
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

// How long the typing of a search word must rest before it is kept.
private const val WordRestMs = 700L

// The sheet that changes one part: what it shows and from which source, the word it searches, its style, its title, how many titles, the size of the covers, and what is written with them. Each change shows on the page at once.
@Composable
internal fun SectionSheet(
    section: BrowseSection,
    sources: List<InstalledSource>,
    // How many sources All mixes and the way to change it, which the strip offers.
    mix: Pair<Int, (Int) -> Unit>,
    onChange: (BrowseSection) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppSheet(onDismiss, title = section.title.ifBlank { stringResource(section.content.label()) }) {
        if (section.content != SectionContent.Strip) {
            ChoiceSetting(
                stringResource(Res.string.browse_section_shows),
                SectionContent.entries.filter { it != SectionContent.Strip },
                section.content,
                { stringResource(it.label()) },
                icon = Icons.Outlined.Widgets,
                optionIcon = { it.icon() },
            ) { content ->
                val styles = stylesFor(content)
                onChange(
                    section.copy(content = content, style = section.style.takeIf { it in styles } ?: styles.first()),
                )
            }
        }
        if (section.content == SectionContent.Strip) {
            SliderSetting(
                stringResource(Res.string.browse_mix),
                mix.first.toFloat(),
                1f..10f,
                { it.roundToInt().toString() },
                hint = stringResource(Res.string.browse_mix_hint),
                icon = Icons.Outlined.Layers,
                steps = 8,
            ) { mix.second(it.roundToInt()) }
        }
        if (section.content.fromSources) {
            val follow = stringResource(Res.string.browse_section_follow_strip)
            ChoiceSetting(
                stringResource(Res.string.browse_section_source),
                listOf<String?>(null) + sources.map { it.id },
                section.source,
                { id -> id?.let { sources.firstOrNull { it.id == id }?.name } ?: follow },
                icon = Icons.Outlined.Storefront,
            ) { onChange(section.copy(source = it)) }
        }
        if (section.content == SectionContent.Search) {
            var word by remember(section.id) { mutableStateOf(section.query) }
            val now by rememberUpdatedState(section)
            // The word is kept once the typing rests, so the sources are not asked again for each key.
            LaunchedEffect(word) {
                if (word == now.query) return@LaunchedEffect
                delay(WordRestMs.milliseconds)
                onChange(now.copy(query = word))
            }
            AppTextField(
                word,
                { word = it },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(Res.string.browse_section_word)) },
                singleLine = true,
            )
        }
        val styles = stylesFor(section.content)
        if (styles.size > 1) {
            ChoiceSetting(
                stringResource(Res.string.browse_section_style),
                styles,
                section.style,
                { it.label() },
                icon = Icons.AutoMirrored.Outlined.ViewQuilt,
                optionIcon = { it.icon() },
            ) { onChange(section.copy(style = it)) }
        }
        if (section.style != SectionStyle.Strip) Details(section, onChange)
        InkOutlinedButton(onRemove, Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
            Text(
                stringResource(Res.string.browse_section_remove),
                Modifier.padding(start = 8.dp),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

// The title, the count, the size and the words with the covers of a part.
@Composable
private fun Details(section: BrowseSection, onChange: (BrowseSection) -> Unit) {
    var title by remember(section.id) { mutableStateOf(section.title) }
    AppTextField(
        title,
        {
            title = it
            onChange(section.copy(title = it))
        },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(Res.string.browse_section_title)) },
        placeholder = { Text(stringResource(Res.string.browse_section_title_hint)) },
        singleLine = true,
    )
    run {
        val range = section.style.countRange()
        val all = stringResource(Res.string.browse_section_count_all)
        SliderSetting(
            stringResource(Res.string.browse_section_count),
            (section.shownCount() ?: 0).toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            range.first.toFloat()..range.last.toFloat(),
            { if (it.roundToInt() == 0) all else it.roundToInt().toString() },
            icon = Icons.Outlined.Numbers,
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        ) { onChange(section.copy(count = it.roundToInt(), endless = false)) }
    }
    if (section.style == SectionStyle.Row || section.style == SectionStyle.Grid) {
        ChoiceSetting(
            stringResource(Res.string.browse_section_size),
            CoverSize.entries,
            section.size,
            { it.label() },
            icon = Icons.Outlined.FormatSize,
        ) { onChange(section.copy(size = it)) }
    }
    if (section.content.fromSources && section.style != SectionStyle.Chart) {
        SwitchSetting(
            stringResource(Res.string.browse_section_from_top),
            section.fromTop,
            { onChange(section.copy(fromTop = it)) },
            hint = stringResource(Res.string.browse_section_from_top_hint),
        )
    }
    SwitchSetting(stringResource(Res.string.browse_section_note), section.showNote, {
        onChange(section.copy(showNote = it))
    })
    SwitchSetting(stringResource(Res.string.browse_section_sources), section.showSource, {
        onChange(section.copy(showSource = it))
    })
}

// The sheet that adds a part: each thing a part can show with a line on what it is. The strip is offered only while the page has none.
@Composable
internal fun AddSectionSheet(hasStrip: Boolean, onPick: (SectionContent) -> Unit, onDismiss: () -> Unit) {
    AppSheet(onDismiss, spacing = 8.dp, title = stringResource(Res.string.browse_add_section)) {
        Text(
            stringResource(Res.string.browse_add_section_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        for (content in SectionContent.entries) {
            if (content == SectionContent.Strip && hasStrip) continue
            Row(
                Modifier.fillMaxWidth().softPress({ onPick(content) }).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        content.icon(),
                        null,
                        Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(content.label()),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(content.hint()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
