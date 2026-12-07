package com.sumizuri.app.feature.settings.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.JoinInner
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.library.ShowRules
import com.sumizuri.app.data.library.plainLines
import com.sumizuri.app.data.library.showName
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.show_rules_cuts
import com.sumizuri.app.shared.resources.show_rules_cuts_hint
import com.sumizuri.app.shared.resources.show_rules_group_cuts
import com.sumizuri.app.shared.resources.show_rules_group_join
import com.sumizuri.app.shared.resources.show_rules_group_own
import com.sumizuri.app.shared.resources.show_rules_group_try
import com.sumizuri.app.shared.resources.show_rules_hint
import com.sumizuri.app.shared.resources.show_rules_kinds
import com.sumizuri.app.shared.resources.show_rules_never
import com.sumizuri.app.shared.resources.show_rules_never_hint
import com.sumizuri.app.shared.resources.show_rules_notes
import com.sumizuri.app.shared.resources.show_rules_notes_hint
import com.sumizuri.app.shared.resources.show_rules_on
import com.sumizuri.app.shared.resources.show_rules_on_hint
import com.sumizuri.app.shared.resources.show_rules_parts
import com.sumizuri.app.shared.resources.show_rules_parts_hint
import com.sumizuri.app.shared.resources.show_rules_plain
import com.sumizuri.app.shared.resources.show_rules_roman
import com.sumizuri.app.shared.resources.show_rules_roman_hint
import com.sumizuri.app.shared.resources.show_rules_seasons
import com.sumizuri.app.shared.resources.show_rules_seasons_hint
import com.sumizuri.app.shared.resources.show_rules_shortest
import com.sumizuri.app.shared.resources.show_rules_shortest_hint
import com.sumizuri.app.shared.resources.show_rules_subtitles
import com.sumizuri.app.shared.resources.show_rules_subtitles_hint
import com.sumizuri.app.shared.resources.show_rules_title
import com.sumizuri.app.shared.resources.show_rules_try
import com.sumizuri.app.shared.resources.show_rules_try_off
import com.sumizuri.app.shared.resources.show_rules_try_result
import com.sumizuri.app.shared.resources.show_rules_words
import com.sumizuri.app.shared.resources.show_rules_words_hint
import com.sumizuri.app.shared.resources.show_rules_years
import com.sumizuri.app.shared.resources.show_rules_years_hint
import com.sumizuri.app.ui.kit.input.AppTextField
import com.sumizuri.app.ui.kit.setting.ChipsSetting
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SliderSetting
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// How long typing rests before a list is saved, so Browse is not asked again on every key.
private const val SaveAfterMs = 700L

// The page for how Browse finds the seasons, parts and cuts of one show to be one: each cut on or off, the kinds it joins, the person's own words, and a field to try a name.
@Composable
fun ShowRulesRoute(onBack: () -> Unit) {
    val store = LocalAppContainer.current.showRules
    val rules by remember(store) { store.rules }.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    val change: ((ShowRules) -> ShowRules) -> Unit = { edit -> scope.launch { store.update(edit) } }
    SettingsPageFrame(Res.string.show_rules_title, onBack, subtitle = Res.string.show_rules_hint, onReset = {
        store.reset()
    }) {
        val now = rules ?: return@SettingsPageFrame
        SettingsSection(Res.string.show_rules_group_join) {
            padded {
                SwitchSetting(Res.string.show_rules_on, now.on, { on ->
                    change {
                        it.copy(on = on)
                    }
                }, Res.string.show_rules_on_hint, Icons.Outlined.JoinInner)
            }
            if (now.on) {
                padded {
                    ChipsSetting(
                        stringResource(Res.string.show_rules_kinds),
                        Kind.entries.map { it.name to stringResource(it.label) },
                        now.kinds.mapTo(HashSet()) { it.name },
                        { name ->
                            val kind = Kind.valueOf(name)
                            change { it.copy(kinds = if (kind in it.kinds) it.kinds - kind else it.kinds + kind) }
                        },
                        icon = Icons.Outlined.Layers,
                    )
                }
            }
        }
        if (now.on) {
            SettingsSection(Res.string.show_rules_group_cuts) {
                padded {
                    SwitchSetting(Res.string.show_rules_notes, now.notes, { on ->
                        change {
                            it.copy(notes = on)
                        }
                    }, Res.string.show_rules_notes_hint, Icons.Outlined.Subtitles)
                }
                padded {
                    SwitchSetting(Res.string.show_rules_years, now.years, { on ->
                        change {
                            it.copy(years = on)
                        }
                    }, Res.string.show_rules_years_hint, Icons.Outlined.CalendarToday)
                }
                padded {
                    SwitchSetting(Res.string.show_rules_subtitles, now.subtitles, { on ->
                        change {
                            it.copy(subtitles = on)
                        }
                    }, Res.string.show_rules_subtitles_hint, Icons.AutoMirrored.Outlined.WrapText)
                }
                if (now.subtitles) {
                    padded {
                        val range = ShowRules.ShortestRange
                        SliderSetting(
                            Res.string.show_rules_shortest,
                            now.shortest.toFloat(),
                            range.first.toFloat()..range.last.toFloat(),
                            { it.roundToInt().toString() },
                            hint = Res.string.show_rules_shortest_hint,
                            icon = Icons.Outlined.FormatSize,
                            steps = range.last - range.first - 1,
                        ) { value -> change { it.copy(shortest = value.roundToInt()) } }
                    }
                }
                padded {
                    SwitchSetting(Res.string.show_rules_seasons, now.seasons, { on ->
                        change {
                            it.copy(seasons = on)
                        }
                    }, Res.string.show_rules_seasons_hint, Icons.Outlined.LiveTv)
                }
                padded {
                    SwitchSetting(Res.string.show_rules_parts, now.parts, { on ->
                        change {
                            it.copy(parts = on)
                        }
                    }, Res.string.show_rules_parts_hint, Icons.Outlined.FormatListNumbered)
                }
                padded {
                    SwitchSetting(Res.string.show_rules_roman, now.roman, { on ->
                        change {
                            it.copy(roman = on)
                        }
                    }, Res.string.show_rules_roman_hint, Icons.Outlined.Numbers)
                }
            }
            SettingsSection(Res.string.show_rules_group_own) {
                padded {
                    LinesField(
                        Res.string.show_rules_words,
                        Res.string.show_rules_words_hint,
                        now.seasonWords,
                    ) { lines ->
                        change {
                            it.copy(seasonWords = lines)
                        }
                    }
                }
                padded {
                    LinesField(
                        Res.string.show_rules_cuts,
                        Res.string.show_rules_cuts_hint,
                        now.cuts,
                        patterns = true,
                    ) { lines ->
                        change {
                            it.copy(cuts = lines)
                        }
                    }
                }
                padded {
                    LinesField(
                        Res.string.show_rules_never,
                        Res.string.show_rules_never_hint,
                        now.never,
                    ) { lines ->
                        change {
                            it.copy(never = lines)
                        }
                    }
                }
            }
        }
        SettingsSection(Res.string.show_rules_group_try) {
            padded { TryName(now) }
        }
    }
}

// A field of one entry per line, saved once typing rests. A field of patterns names the lines that are not one.
@Composable
private fun LinesField(
    label: StringResource,
    hint: StringResource,
    saved: List<String>,
    patterns: Boolean = false,
    onSave: (List<String>) -> Unit,
) {
    var typed by remember { mutableStateOf<String?>(null) }
    val text = typed ?: saved.joinToString("\n")
    LaunchedEffect(typed) {
        val now = typed ?: return@LaunchedEffect
        delay(SaveAfterMs)
        onSave(now.split('\n').map { it.trim() }.filter { it.isNotEmpty() })
    }
    val plain = if (patterns) plainLines(text.split('\n')) else emptyList()
    AppTextField(
        text,
        { typed = it },
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        label = { Text(stringResource(label)) },
        supportingText = {
            Text(
                if (plain.isEmpty()) {
                    stringResource(
                        hint,
                    )
                } else {
                    stringResource(Res.string.show_rules_plain, plain.joinToString(", "))
                },
            )
        },
        minLines = 2,
    )
}

// A name to try the rules on, with the name of the show it gives.
@Composable
private fun TryName(rules: ShowRules) {
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AppTextField(name, {
            name = it
        }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.show_rules_try)) }, singleLine = true)
        val words = when {
            !rules.on -> stringResource(Res.string.show_rules_try_off)
            name.isBlank() -> null
            else -> stringResource(Res.string.show_rules_try_result, showName(name, rules))
        }
        if (words !=
            null
        ) {
            Text(words, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}
