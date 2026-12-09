package com.sumizuri.app.feature.nearby

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumizuri.app.data.nearby.NearbyPairing
import com.sumizuri.app.data.nearby.PairStage
import com.sumizuri.app.data.nearby.PairedDevice
import com.sumizuri.app.data.nearby.PeerRun
import com.sumizuri.app.data.nearby.ShownCode
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.nearby_allow
import com.sumizuri.app.shared.resources.nearby_code_bad
import com.sumizuri.app.shared.resources.nearby_code_field
import com.sumizuri.app.shared.resources.nearby_code_how
import com.sumizuri.app.shared.resources.nearby_code_new
import com.sumizuri.app.shared.resources.nearby_code_spent
import com.sumizuri.app.shared.resources.nearby_connect
import com.sumizuri.app.shared.resources.nearby_device_name
import com.sumizuri.app.shared.resources.nearby_device_paired_on
import com.sumizuri.app.shared.resources.nearby_device_profile
import com.sumizuri.app.shared.resources.nearby_done
import com.sumizuri.app.shared.resources.nearby_enter_code
import com.sumizuri.app.shared.resources.nearby_enter_code_how
import com.sumizuri.app.shared.resources.nearby_forget
import com.sumizuri.app.shared.resources.nearby_forget_message
import com.sumizuri.app.shared.resources.nearby_forget_title
import com.sumizuri.app.shared.resources.nearby_no
import com.sumizuri.app.shared.resources.nearby_pair_check
import com.sumizuri.app.shared.resources.nearby_pair_connecting
import com.sumizuri.app.shared.resources.nearby_pair_failed
import com.sumizuri.app.shared.resources.nearby_pair_title
import com.sumizuri.app.shared.resources.nearby_pair_waiting
import com.sumizuri.app.shared.resources.nearby_paired_title
import com.sumizuri.app.shared.resources.nearby_paired_what
import com.sumizuri.app.shared.resources.nearby_qr
import com.sumizuri.app.shared.resources.nearby_rename
import com.sumizuri.app.shared.resources.nearby_show_code
import com.sumizuri.app.shared.resources.nearby_sync
import com.sumizuri.app.shared.resources.nearby_this_code
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkCircularProgressIndicator
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.kit.dialog.ConfirmDialog
import com.sumizuri.app.ui.kit.input.AppTextField
import com.sumizuri.app.ui.text.agoText
import io.github.alexzhirkevich.qrose.rememberQrCodePainter
import org.jetbrains.compose.resources.stringResource

// A pairing as it goes: reaching the device, the number both screens show with Allow, waiting for the other person, paired, or why it failed.
@Composable
internal fun PairDialog(pairing: NearbyPairing, onAllow: () -> Unit, onDeny: () -> Unit, onClose: () -> Unit) {
    val name = pairing.name
    AppDialog(
        onDismissRequest = { if (pairing.stage != PairStage.Confirm) onClose() },
        title = {
            Text(
                when (pairing.stage) {
                    PairStage.Paired -> stringResource(Res.string.nearby_paired_title, name)
                    PairStage.Failed -> stringResource(Res.string.nearby_pair_failed)
                    else -> stringResource(Res.string.nearby_pair_title, name)
                },
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (pairing.stage) {
                    PairStage.Connecting -> Working(stringResource(Res.string.nearby_pair_connecting, name))

                    PairStage.Confirm, PairStage.Waiting -> {
                        Text(stringResource(Res.string.nearby_pair_check, name))
                        Number(pairing.number.orEmpty())
                        if (pairing.stage ==
                            PairStage.Waiting
                        ) {
                            Working(stringResource(Res.string.nearby_pair_waiting, name))
                        }
                    }

                    PairStage.Paired -> Text(stringResource(Res.string.nearby_paired_what, name))

                    PairStage.Failed -> Text(
                        stringResource(faultText(pairing.fault ?: return@Column)),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            when (pairing.stage) {
                PairStage.Confirm -> InkButton(onAllow) { Text(stringResource(Res.string.nearby_allow)) }

                PairStage.Paired, PairStage.Failed -> InkButton(
                    onClose,
                ) { Text(stringResource(Res.string.nearby_done)) }

                else -> Unit
            }
        },
        dismissButton = {
            when (pairing.stage) {
                PairStage.Confirm -> InkOutlinedButton(onDeny) { Text(stringResource(Res.string.nearby_no)) }
                PairStage.Connecting, PairStage.Waiting -> CancelButton(onClose)
                else -> Unit
            }
        },
    )
}

// The number both screens show, in two groups of three so it is easy to compare.
@Composable
private fun Number(number: String) {
    Text(
        number.chunked(3).joinToString(" "),
        Modifier.fillMaxWidth(),
        fontSize = 40.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 2.sp,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Working(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        InkCircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// The code of this device as a QR code for a phone to scan and as text to type, while this device waits. A wrong try stops the code, and a new one can be made.
@Composable
internal fun ShowCodeDialog(shown: ShownCode, onNew: () -> Unit, onClose: () -> Unit) {
    AppDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(Res.string.nearby_show_code)) },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (shown.spent) {
                    Text(stringResource(Res.string.nearby_code_spent), color = MaterialTheme.colorScheme.error)
                } else {
                    Box(Modifier.background(Color.White, RoundedCornerShape(14.dp)).padding(12.dp)) {
                        Image(
                            rememberQrCodePainter(shown.code.link),
                            stringResource(Res.string.nearby_qr),
                            Modifier.size(200.dp),
                        )
                    }
                    Text(stringResource(Res.string.nearby_this_code), style = MaterialTheme.typography.labelMedium)
                    Text(
                        shown.code.text,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(Res.string.nearby_code_how),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        confirmButton = {
            if (shown.spent) {
                InkButton(onNew) { Text(stringResource(Res.string.nearby_code_new)) }
            } else {
                InkButton(onClose) { Text(stringResource(Res.string.nearby_done)) }
            }
        },
        dismissButton = { if (shown.spent) CancelButton(onClose) },
    )
}

// A field for the code another device shows. A code that does not read is told at once, before anything is sent.
@Composable
internal fun EnterCodeDialog(onUse: (String) -> Boolean, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    val use = {
        if (onUse(text)) onClose() else bad = true
    }
    AppDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(Res.string.nearby_enter_code)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.nearby_enter_code_how))
                AppTextField(
                    text,
                    {
                        text = it.uppercase().take(24)
                        bad = false
                    },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.nearby_code_field)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { use() }),
                )
                if (bad) Text(stringResource(Res.string.nearby_code_bad), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            InkButton(
                use,
                enabled = text.count {
                    it.isLetterOrDigit()
                } >= 16,
            ) { Text(stringResource(Res.string.nearby_connect)) }
        },
        dismissButton = { CancelButton(onClose) },
    )
}

// One paired device: how it stands, when it was paired, the profile open on it at the last sync, and the ways to sync now, rename it or forget it.
@Composable
internal fun DeviceDialog(
    device: PairedDevice,
    here: Boolean,
    run: PeerRun?,
    onSync: () -> Unit,
    onRename: (String) -> Unit,
    onForget: () -> Unit,
    onClose: () -> Unit,
) {
    var forgetting by remember { mutableStateOf(false) }
    var name by remember(device.id) { mutableStateOf(device.name) }
    AppDialog(
        onDismissRequest = onClose,
        title = { Text(device.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(deviceLine(device, here, run))
                Text(
                    stringResource(Res.string.nearby_device_paired_on, agoText(device.pairedAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                device.profile?.let {
                    Text(
                        stringResource(Res.string.nearby_device_profile, it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppTextField(
                    name,
                    { name = it.take(64) },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(Res.string.nearby_device_name)) },
                    trailingIcon = {
                        if (name.trim() != device.name && name.isNotBlank()) {
                            InkTextButton({ onRename(name) }) { Text(stringResource(Res.string.nearby_rename)) }
                        }
                    },
                )
                InkTextButton({ forgetting = true }) {
                    Text(stringResource(Res.string.nearby_forget), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            InkButton(onSync, enabled = here && run != PeerRun.Syncing) { Text(stringResource(Res.string.nearby_sync)) }
        },
        dismissButton = { InkOutlinedButton(onClose) { Text(stringResource(Res.string.nearby_done)) } },
    )
    if (forgetting) {
        ConfirmDialog(
            stringResource(Res.string.nearby_forget_title, device.name),
            stringResource(Res.string.nearby_forget_message, device.name),
            stringResource(Res.string.nearby_forget),
            onConfirm = {
                forgetting = false
                onForget()
            },
            onDismiss = { forgetting = false },
        )
    }
}
