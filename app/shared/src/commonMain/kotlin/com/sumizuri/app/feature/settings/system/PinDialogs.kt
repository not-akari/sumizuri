package com.sumizuri.app.feature.settings.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.profile.PinAnswer
import com.sumizuri.app.data.profile.ProfileLock
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.cancel
import com.sumizuri.app.shared.resources.lock_pin_mismatch
import com.sumizuri.app.shared.resources.lock_pin_new
import com.sumizuri.app.shared.resources.lock_pin_repeat
import com.sumizuri.app.shared.resources.lock_pin_set
import com.sumizuri.app.shared.resources.lock_pin_short
import com.sumizuri.app.shared.resources.profile_pin_current
import com.sumizuri.app.shared.resources.profile_pin_next
import com.sumizuri.app.shared.resources.save
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.input.AppTextField
import com.sumizuri.app.ui.security.PinEntry
import com.sumizuri.app.ui.security.PinMaxLength
import com.sumizuri.app.ui.security.PinMinLength
import com.sumizuri.app.ui.security.pinDigits
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Asks for a new PIN twice. It takes digits only, at least four of them, and both must match.
@Composable
internal fun PinDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    val problem = when {
        pin.length < PinMinLength -> Res.string.lock_pin_short
        pin != again -> Res.string.lock_pin_mismatch
        else -> null
    }
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.lock_pin_set)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PinField(pin, Res.string.lock_pin_new) { pin = it }
                PinField(again, Res.string.lock_pin_repeat) { again = it }
                if (tried &&
                    problem != null
                ) {
                    Text(
                        stringResource(problem),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            InkButton({
                if (problem ==
                    null
                ) {
                    onSet(pin)
                } else {
                    tried = true
                }
            }) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = { InkOutlinedButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun PinField(value: String, label: StringResource, onChange: (String) -> Unit) {
    AppTextField(
        value,
        { typed -> onChange(typed.filter(Char::isDigit).take(PinMaxLength)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        secret = true,
        allowed = pinDigits,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    )
}

// Asks for the PIN a profile has now, before it is changed or taken away.
@Composable
internal fun CurrentPinDialog(lock: ProfileLock, onDismiss: () -> Unit, onRight: () -> Unit) {
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.profile_pin_current)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                PinEntry(stringResource(Res.string.profile_pin_next), waitLeft = lock::waitLeft) { pin ->
                    lock.check(pin).also { if (it == PinAnswer.Right) onRight() }
                }
            }
        },
        dismissButton = { InkOutlinedButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
