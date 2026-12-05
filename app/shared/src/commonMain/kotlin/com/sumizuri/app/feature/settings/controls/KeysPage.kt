package com.sumizuri.app.feature.settings.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.controls.BindCatalog
import com.sumizuri.app.data.model.controls.BindGroup
import com.sumizuri.app.data.model.controls.KeyBind
import com.sumizuri.app.data.model.controls.KeyBinds
import com.sumizuri.app.data.model.controls.KeyPlace
import com.sumizuri.app.data.model.controls.ReaderControls
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.keys_add
import com.sumizuri.app.shared.resources.keys_nothing_found
import com.sumizuri.app.shared.resources.keys_place_everywhere
import com.sumizuri.app.shared.resources.keys_place_player
import com.sumizuri.app.shared.resources.keys_place_reader
import com.sumizuri.app.shared.resources.keys_reset_tab
import com.sumizuri.app.shared.resources.keys_reset_tab_text
import com.sumizuri.app.shared.resources.keys_reset_tab_title
import com.sumizuri.app.shared.resources.keys_search
import com.sumizuri.app.ui.controls.text
import com.sumizuri.app.ui.controls.words
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.chips.FilterTabs
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.kit.input.ActionButton
import com.sumizuri.app.ui.kit.input.AppSearchBar
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.text.NoteText
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val KeyPlace.label: StringResource
    get() = when (this) {
        KeyPlace.Reader -> Res.string.keys_place_reader
        KeyPlace.Player -> Res.string.keys_place_player
        KeyPlace.Everywhere -> Res.string.keys_place_everywhere
    }

// A binding being changed, or a new one when there is none yet.
internal class Editing(val place: KeyPlace, val bind: KeyBind?)

// Every binding of keys and mouse buttons on one page: a tab for the reader, one for the player and one for the whole app, a search over what they do and their keys, and the bindings of the tab under the group of their first action. A binding opens to be changed, and a new one is added under the list.
@Composable
internal fun KeysPage(
    binds: KeyBinds,
    reader: ReaderControls,
    onBinds: ((KeyBinds) -> KeyBinds) -> Unit,
    onReader: ((ReaderControls) -> ReaderControls) -> Unit,
    onBack: () -> Unit,
) {
    var place by rememberSaveable { mutableStateOf(KeyPlace.Reader) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var resetting by remember { mutableStateOf(false) }
    ControlsFrame(ControlsPage.Keys, onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppSearchBar(query, { query = it }, stringResource(Res.string.keys_search))
            FilterTabs(KeyPlace.entries.map { it to stringResource(it.label) }, place, { place = it })
            // What each binding does and its key in words, which the search looks in.
            val shown = binds.of(place).map { Triple(it, it.words(), it.chord.text()) }.filter { (_, words, key) ->
                query.isBlank() || words.contains(query.trim(), ignoreCase = true) ||
                    key.contains(query.trim(), ignoreCase = true)
            }
            val groups = shown.groupBy { (bind) ->
                bind.steps.firstOrNull()?.let { BindCatalog.of(it.action)?.group }
                    ?: BindGroup.App
            }
            for (group in BindGroup.entries) {
                val rows = groups[group] ?: continue
                SettingsSection(group.label) {
                    for ((bind, words) in rows) row { BindRow(bind, words) { editing = Editing(place, bind) } }
                }
            }
            if (shown.isEmpty()) {
                NoteText(
                    stringResource(Res.string.keys_nothing_found),
                    Modifier.padding(horizontal = 4.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(Res.string.keys_add, { editing = Editing(place, null) })
                ActionButton(Res.string.keys_reset_tab, { resetting = true })
            }
            if (place == KeyPlace.Reader) ReaderKeyOptions(reader, onReader)
        }
    }
    editing?.let { now ->
        BindSheet(
            place = now.place,
            bind = now.bind,
            binds = binds,
            onSave = { made ->
                onBinds { it.with(now.place, made, replacing = now.bind?.chord) }
                editing = null
            },
            onDelete = now.bind?.let { old ->
                {
                    onBinds { it.without(now.place, old.chord) }
                    editing = null
                }
            },
            onDismiss = { editing = null },
        )
    }
    if (resetting) {
        AppDialog(
            onDismissRequest = { resetting = false },
            title = { Text(stringResource(Res.string.keys_reset_tab_title)) },
            text = { Text(stringResource(Res.string.keys_reset_tab_text, stringResource(place.label))) },
            confirmButton = {
                InkButton({
                    onBinds { it.reset(place) }
                    resetting = false
                }) { Text(stringResource(Res.string.keys_reset_tab)) }
            },
            dismissButton = { CancelButton({ resetting = false }) },
        )
    }
}

// One binding: what it does on the left, its key on the right. A tap opens it to be changed.
@Composable
private fun BindRow(bind: KeyBind, words: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            words,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        KeyCaps(bind.chord)
    }
}
