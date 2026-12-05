package com.sumizuri.app.ui.controls

import androidx.compose.runtime.Composable
import com.sumizuri.app.data.model.controls.BindCatalog
import com.sumizuri.app.data.model.controls.KeyBind
import com.sumizuri.app.data.model.controls.KeyStep
import com.sumizuri.app.data.model.controls.ValueSpec
import com.sumizuri.app.data.model.controls.ValueUnit
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.bind_then
import com.sumizuri.app.shared.resources.bind_value_pages
import com.sumizuri.app.shared.resources.bind_value_percent
import com.sumizuri.app.shared.resources.bind_value_seconds
import com.sumizuri.app.shared.resources.bind_value_setting
import com.sumizuri.app.shared.resources.bind_value_times
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

// What a binding does in words: the name the person gave it, or else each step with its value, one after the other.
@Composable
fun KeyBind.words(): String = name ?: steps.map { it.words() }.joinToString(stringResource(Res.string.bind_then))

@Composable
fun KeyStep.words(): String {
    val action = BindCatalog.of(action) ?: return action
    val label = stringResource(action.label)
    val spec = action.value ?: return label
    return "$label ${valueWords(spec, value)}"
}

// A value as it is shown: seconds, a share, a speed, pages or a plain number, or the words for the value of the settings when none is set.
@Composable
fun valueWords(spec: ValueSpec, value: Float?): String {
    val shown = value ?: spec.usual ?: return stringResource(Res.string.bind_value_setting)
    return when (spec.unit) {
        ValueUnit.Seconds -> stringResource(Res.string.bind_value_seconds, shown.roundToInt())
        ValueUnit.Percent -> stringResource(Res.string.bind_value_percent, shown.roundToInt())
        ValueUnit.Times -> stringResource(Res.string.bind_value_times, ((shown * 100).roundToInt() / 100f).toString())
        ValueUnit.Pages -> stringResource(Res.string.bind_value_pages, shown.roundToInt())
        ValueUnit.Plain -> shown.roundToInt().toString()
    }
}
