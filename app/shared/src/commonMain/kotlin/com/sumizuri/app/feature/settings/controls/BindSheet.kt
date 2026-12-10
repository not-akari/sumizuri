package com.sumizuri.app.feature.settings.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.model.controls.BindCatalog
import com.sumizuri.app.data.model.controls.KeyBind
import com.sumizuri.app.data.model.controls.KeyBinds
import com.sumizuri.app.data.model.controls.KeyPlace
import com.sumizuri.app.data.model.controls.KeyStep
import com.sumizuri.app.data.model.controls.ValueSpec
import com.sumizuri.app.data.model.controls.ValueUnit
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.bind_add_step
import com.sumizuri.app.shared.resources.bind_delete
import com.sumizuri.app.shared.resources.bind_edit
import com.sumizuri.app.shared.resources.bind_name
import com.sumizuri.app.shared.resources.bind_new
import com.sumizuri.app.shared.resources.bind_press
import com.sumizuri.app.shared.resources.bind_remove_step
import com.sumizuri.app.shared.resources.bind_save
import com.sumizuri.app.shared.resources.bind_steps
import com.sumizuri.app.shared.resources.bind_taken
import com.sumizuri.app.shared.resources.bind_use_setting
import com.sumizuri.app.shared.resources.key_record_need_modifier
import com.sumizuri.app.ui.controls.KeyChord
import com.sumizuri.app.ui.controls.isMouseKey
import com.sumizuri.app.ui.controls.isWheelKey
import com.sumizuri.app.ui.controls.mouseChords
import com.sumizuri.app.ui.controls.toChord
import com.sumizuri.app.ui.controls.valueWords
import com.sumizuri.app.ui.controls.words
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.kit.input.ActionButton
import com.sumizuri.app.ui.kit.input.AppTextField
import com.sumizuri.app.ui.kit.page.AppSheet
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SliderSetting
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import com.sumizuri.app.ui.kit.text.NoteText
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// The sheet that makes or changes a binding: the key or mouse button, pressed in a box, then the actions it runs in turn, each with its own value, and a name the person may give it. A binding of the whole app needs Ctrl, Alt or a function key, so typing in a field is never caught.
@Composable
internal fun BindSheet(
    place: KeyPlace,
    bind: KeyBind?,
    binds: KeyBinds,
    onSave: (KeyBind) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var chord by remember { mutableStateOf(bind?.chord) }
    val steps = remember { mutableStateListOf<KeyStep>().apply { addAll(bind?.steps.orEmpty()) } }
    var name by remember { mutableStateOf(bind?.name.orEmpty()) }
    // The step the picker of actions is open for: its place in the list, or the end of the list for a new step.
    var picking by remember { mutableStateOf<Int?>(if (bind == null) 0 else null) }
    val picked = chord
    val allowed = picked != null && (place != KeyPlace.Everywhere || needsNoTyping(picked))
    val taken = picked?.let { binds.find(place, it) }?.takeIf { it.chord != bind?.chord }
    AppSheet(onDismiss, title = stringResource(if (bind == null) Res.string.bind_new else Res.string.bind_edit)) {
        KeyBox(picked) { chord = it }
        if (picked != null && !allowed) NoteText(stringResource(Res.string.key_record_need_modifier), error = true)
        taken?.let { NoteText(stringResource(Res.string.bind_taken, it.words())) }
        SettingsSection(Res.string.bind_steps) {
            steps.forEachIndexed { at, step ->
                row {
                    StepEditor(step, removable = steps.size > 1, onPick = {
                        picking = at
                    }, onChange = { steps[at] = it }, onRemove = { steps.removeAt(at) })
                }
            }
        }
        ActionButton(Res.string.bind_add_step, { picking = steps.size })
        AppTextField(name, {
            name = it
        }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.bind_name)) }, singleLine = true)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onDelete?.let { ActionButton(Res.string.bind_delete, it) }
            CancelButton(onDismiss)
            InkButton(
                { if (picked != null) onSave(KeyBind(picked, steps.toList(), name.trim().ifBlank { null })) },
                enabled = allowed && steps.isNotEmpty(),
            ) { Text(stringResource(Res.string.bind_save)) }
        }
    }
    picking?.let { at ->
        ActionPicker(
            place,
            onPick = { id ->
                val step = KeyStep(id, BindCatalog.of(id)?.value?.usual)
                if (at < steps.size) steps[at] = step else steps.add(step)
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

// A key held with Ctrl, Alt or Meta, a function key, or a mouse button, which typing never makes. A turn of the wheel needs a key held too, or no page could scroll.
private fun needsNoTyping(chord: KeyChord): Boolean =
    chord.ctrl || chord.alt || chord.meta || (chord.key.startsWith("F") && chord.key.length > 1) ||
        (isMouseKey(chord.key) && !isWheelKey(chord.key))

// The box the key is pressed in. It holds the keys while it has the focus, and a click on it gives it the focus again.
@Composable
private fun KeyBox(chord: KeyChord?, onChord: (KeyChord) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { quietly { focus.requestFocus() } }
    Surface(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable { quietly { focus.requestFocus() } }
            .mouseChords { pressed ->
                onChord(pressed)
                true
            }.focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) event.toChord()?.let(onChord)
                true
            },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (chord == null) {
                Text(stringResource(Res.string.bind_press), color = MaterialTheme.colorScheme.outline)
            } else {
                KeyCaps(chord)
            }
        }
    }
}

// One step: its action, which opens the picker to change it, its value when it has one, and a cross to take it away.
@Composable
private fun StepEditor(
    step: KeyStep,
    removable: Boolean,
    onPick: () -> Unit,
    onChange: (KeyStep) -> Unit,
    onRemove: () -> Unit,
) {
    val action = BindCatalog.of(step.action)
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                action?.let { stringResource(it.label) } ?: step.action,
                Modifier.weight(1f).clickable(onClick = onPick).padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            if (removable) {
                IconButton(onRemove) { Icon(Icons.Outlined.Close, stringResource(Res.string.bind_remove_step)) }
            }
        }
        val spec = action?.value ?: return@Column
        val optional = spec.usual == null
        if (optional) {
            SwitchSetting(Res.string.bind_use_setting, step.value == null, { on ->
                onChange(step.copy(value = if (on) null else startOf(spec)))
            })
        }
        val value = step.value ?: spec.usual
        if (value != null) {
            SliderSetting(action.label, value, spec.range, { valueWords(spec, it) }) { moved ->
                onChange(step.copy(value = ((moved / spec.step).roundToInt() * spec.step).coerceIn(spec.range)))
            }
        }
    }
}

// The value a step starts at when the person stops using the one of the settings.
private fun startOf(spec: ValueSpec): Float = when (spec.unit) {
    ValueUnit.Seconds -> 10f
    ValueUnit.Percent -> 50f
    ValueUnit.Times, ValueUnit.Pages, ValueUnit.Plain -> 1f
}.coerceIn(spec.range)
