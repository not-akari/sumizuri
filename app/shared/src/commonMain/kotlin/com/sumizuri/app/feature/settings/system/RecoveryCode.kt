package com.sumizuri.app.feature.settings.system

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.profile_pin_recovery
import com.sumizuri.app.shared.resources.profile_pin_recovery_copy
import com.sumizuri.app.shared.resources.profile_pin_recovery_hint
import com.sumizuri.app.shared.resources.profile_pin_recovery_saved
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.input.rememberCopyText
import org.jetbrains.compose.resources.stringResource

// Shows the recovery code of a PIN just set, the one time it is seen, so only its button closes it.
@Composable
internal fun RecoveryCodeDialog(code: String, onSaved: () -> Unit) {
    val copy = rememberCopyText()
    AppDialog(
        onDismissRequest = {},
        title = { Text(stringResource(Res.string.profile_pin_recovery)) },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(stringResource(Res.string.profile_pin_recovery_hint))
                SelectionContainer {
                    Text(
                        spacedCode(code),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = { InkButton(onSaved) { Text(stringResource(Res.string.profile_pin_recovery_saved)) } },
        dismissButton = {
            InkOutlinedButton({ copy(code) }) { Text(stringResource(Res.string.profile_pin_recovery_copy)) }
        },
    )
}

// A code in groups of four, which are easier to write down.
internal fun spacedCode(code: String): String = code.chunked(4).joinToString(" ")
