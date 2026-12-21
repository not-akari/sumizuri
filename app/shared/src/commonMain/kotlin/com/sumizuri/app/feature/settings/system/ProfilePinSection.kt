package com.sumizuri.app.feature.settings.system

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Password
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.profile.ProfileLock
import com.sumizuri.app.data.security.LockAfterChoices
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.lock_after
import com.sumizuri.app.shared.resources.lock_change_pin
import com.sumizuri.app.shared.resources.lock_now
import com.sumizuri.app.shared.resources.lock_pin_set
import com.sumizuri.app.shared.resources.profile_pin
import com.sumizuri.app.shared.resources.profile_pin_covers
import com.sumizuri.app.shared.resources.profile_pin_now_hint
import com.sumizuri.app.shared.resources.profile_pin_remove
import com.sumizuri.app.shared.resources.profile_pin_set_hint
import com.sumizuri.app.ui.kit.setting.ChoiceSetting
import com.sumizuri.app.ui.kit.setting.SettingIcon
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.kit.setting.SettingsSection
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// What the person is asked for: a new PIN, or the PIN of now before it is changed or taken away.
private enum class PinStep { None, New, BeforeChange, BeforeRemove }

// The PIN of the open profile: setting one, how soon it is asked for again, and changing or removing it, which needs the PIN of now. The words under it say what a PIN does not keep safe.
@Composable
internal fun ProfilePinSection(lock: ProfileLock) {
    val pin by lock.pin.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(PinStep.None) }
    // The recovery code of a PIN just set, until the person saved it, also when the phone is turned meanwhile.
    var code by rememberSaveable { mutableStateOf<String?>(null) }
    SettingsSection(Res.string.profile_pin, hint = Res.string.profile_pin_covers) {
        val now = pin
        if (now == null) {
            row {
                SettingRow(
                    stringResource(Res.string.lock_pin_set),
                    subtitle = stringResource(Res.string.profile_pin_set_hint),
                    leading = { SettingIcon(Icons.Outlined.Password) },
                    onClick = { step = PinStep.New },
                )
            }
        } else {
            padded {
                ChoiceSetting(Res.string.lock_after, LockAfterChoices, now.afterSeconds, { lockAfterLabel(it) }) {
                    scope.launch { lock.setAfter(it) }
                }
            }
            row {
                SettingRow(
                    stringResource(Res.string.lock_change_pin),
                    leading = { SettingIcon(Icons.Outlined.Password) },
                    onClick = { step = PinStep.BeforeChange },
                )
            }
            row {
                SettingRow(
                    stringResource(Res.string.profile_pin_remove),
                    leading = { SettingIcon(Icons.Outlined.LockOpen) },
                    onClick = { step = PinStep.BeforeRemove },
                )
            }
            row {
                SettingRow(
                    stringResource(Res.string.lock_now),
                    subtitle = stringResource(Res.string.profile_pin_now_hint),
                    leading = { SettingIcon(Icons.Outlined.LockClock) },
                    onClick = lock::lockNow,
                )
            }
        }
    }
    code?.let { shown -> RecoveryCodeDialog(shown) { code = null } }
    val close = { step = PinStep.None }
    when (step) {
        PinStep.None -> Unit

        PinStep.New -> PinDialog(close) {
            close()
            scope.launch { code = lock.setPin(it) }
        }

        PinStep.BeforeChange -> CurrentPinDialog(lock, close) { step = PinStep.New }

        PinStep.BeforeRemove -> CurrentPinDialog(lock, close) {
            close()
            scope.launch { lock.removePin() }
        }
    }
}
