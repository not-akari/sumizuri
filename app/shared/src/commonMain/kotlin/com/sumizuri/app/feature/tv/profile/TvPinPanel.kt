package com.sumizuri.app.feature.tv.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.profile.PinAnswer
import com.sumizuri.app.data.profile.ProfileLock
import com.sumizuri.app.data.security.LockAfterChoices
import com.sumizuri.app.feature.settings.system.lockAfterLabel
import com.sumizuri.app.feature.settings.system.spacedCode
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.lock_after
import com.sumizuri.app.shared.resources.lock_change_pin
import com.sumizuri.app.shared.resources.lock_pin_mismatch
import com.sumizuri.app.shared.resources.lock_pin_new
import com.sumizuri.app.shared.resources.lock_pin_repeat
import com.sumizuri.app.shared.resources.lock_pin_set
import com.sumizuri.app.shared.resources.lock_pin_short
import com.sumizuri.app.shared.resources.profile_pin_current
import com.sumizuri.app.shared.resources.profile_pin_next
import com.sumizuri.app.shared.resources.profile_pin_recovery
import com.sumizuri.app.shared.resources.profile_pin_recovery_hint
import com.sumizuri.app.shared.resources.profile_pin_recovery_saved
import com.sumizuri.app.shared.resources.profile_pin_remove
import com.sumizuri.app.shared.resources.tv_profile_done
import com.sumizuri.app.ui.security.PinEntry
import com.sumizuri.app.ui.security.PinMinLength
import com.sumizuri.app.ui.tv.TvButton
import com.sumizuri.app.ui.tv.TvChoiceRow
import com.sumizuri.app.ui.tv.TvLinkRow
import com.sumizuri.app.ui.tv.TvPinPad
import com.sumizuri.app.ui.tv.takeFocusSoon
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// What the panel shows: what can be done with the PIN, the PIN of now before one of those, or a new PIN twice, then its recovery code.
private enum class Step { Menu, BeforeChange, BeforeRemove, New, Repeat, Code }

// The PIN of the open profile on a TV: setting one, how soon it is asked for again, and changing or removing it, which needs the PIN of now.
@Composable
internal fun TvPinPanel(onClose: () -> Unit) {
    val lock = LocalAppContainer.current.lock.profile ?: return
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(Step.Menu) }
    var typed by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<StringResource?>(null) }
    when (step) {
        Step.Menu -> Menu(lock, onSet = { step = it }, onClose)

        Step.BeforeChange, Step.BeforeRemove -> Asking(Res.string.profile_pin_current) {
            PinEntry(stringResource(Res.string.profile_pin_next), waitLeft = lock::waitLeft) { pin ->
                lock.check(pin).also {
                    if (it == PinAnswer.Right) {
                        if (step == Step.BeforeChange) {
                            step = Step.New
                        } else {
                            lock.removePin()
                            step = Step.Menu
                        }
                    }
                }
            }
        }

        Step.Code -> Code(typed) {
            typed = ""
            step = Step.Menu
        }

        // The pad is made anew for each of the two, so the focus starts at its first digit again.
        Step.New, Step.Repeat -> key(step) {
            Asking(if (step == Step.New) Res.string.lock_pin_new else Res.string.lock_pin_repeat) {
                TvPinPad(
                    problem?.let { stringResource(it) },
                    stringResource(Res.string.profile_pin_next),
                    true,
                ) { pin ->
                    problem = null
                    when {
                        pin.length < PinMinLength -> problem = Res.string.lock_pin_short

                        step == Step.New -> {
                            typed = pin
                            step = Step.Repeat
                        }

                        pin != typed -> {
                            problem = Res.string.lock_pin_mismatch
                            step = Step.New
                        }

                        else -> scope.launch {
                            typed = lock.setPin(pin)
                            step = Step.Code
                        }
                    }
                }
            }
        }
    }
}

// The recovery code of the PIN just set, the one time it is seen.
@Composable
private fun Code(code: String, onSaved: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.takeFocusSoon() }
    Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(Res.string.profile_pin_recovery), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text(stringResource(Res.string.profile_pin_recovery_hint), fontSize = 17.sp, lineHeight = 24.sp)
        Text(spacedCode(code), fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
        TvButton(stringResource(Res.string.profile_pin_recovery_saved), onSaved, Modifier.focusRequester(first))
    }
}

@Composable
private fun Menu(lock: ProfileLock, onSet: (Step) -> Unit, onClose: () -> Unit) {
    val pin by lock.pin.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val now = pin
    LaunchedEffect(now == null) { first.takeFocusSoon() }
    Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (now == null) {
            TvLinkRow(
                stringResource(Res.string.lock_pin_set),
                null,
                { onSet(Step.New) },
                Modifier.focusRequester(first),
            )
        } else {
            TvChoiceRow(
                stringResource(Res.string.lock_after),
                LockAfterChoices,
                now.afterSeconds,
                { lockAfterLabel(it) },
                { scope.launch { lock.setAfter(it) } },
                Modifier.focusRequester(first),
            )
            TvLinkRow(stringResource(Res.string.lock_change_pin), null, { onSet(Step.BeforeChange) })
            TvLinkRow(stringResource(Res.string.profile_pin_remove), null, { onSet(Step.BeforeRemove) })
        }
        TvButton(stringResource(Res.string.tv_profile_done), onClose, main = false)
    }
}

@Composable
private fun Asking(title: StringResource, pad: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(title), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        pad()
    }
}
