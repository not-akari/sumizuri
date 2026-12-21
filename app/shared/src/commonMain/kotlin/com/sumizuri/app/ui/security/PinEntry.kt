package com.sumizuri.app.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.profile.PinAnswer
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.lock_pin
import com.sumizuri.app.shared.resources.lock_pin_wait
import com.sumizuri.app.shared.resources.lock_pin_wrong
import com.sumizuri.app.shared.resources.lock_unlock
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.input.AppTextField
import com.sumizuri.app.ui.tv.LocalTv
import com.sumizuri.app.ui.tv.TvPinPad
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// The shortest and the longest a PIN may be.
internal const val PinMinLength = 4
internal const val PinMaxLength = 12

// What a PIN field lets in: digits only, up to the longest a PIN may be.
internal val pinDigits = InputTransformation.maxLengthTrim(PinMaxLength).then {
    if (!asCharSequence().all(Char::isDigit)) revertAllChanges()
}

// Asks for a PIN and says what was wrong with it. After too many wrong tries it takes none and counts down until it does again. On a TV the digits are pressed on the screen.
@Composable
internal fun PinEntry(
    action: String = stringResource(Res.string.lock_unlock),
    label: StringResource = Res.string.lock_pin,
    wrongText: StringResource = Res.string.lock_pin_wrong,
    waitLeft: () -> Duration = { Duration.ZERO },
    onTry: suspend (String) -> PinAnswer,
) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    var wait by remember { mutableStateOf(waitLeft()) }
    val waiting = wait > Duration.ZERO
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(waiting) {
        if (!waiting) quietly { focus.requestFocus() }
        while (wait > Duration.ZERO) {
            delay(1.seconds)
            wait = waitLeft()
        }
    }
    val check: (String) -> Unit = { typed ->
        if (!looking && !waiting && typed.isNotEmpty()) {
            looking = true
            scope.launch {
                val answer = onTry(typed)
                pin = ""
                wrong = answer == PinAnswer.Wrong
                if (answer is PinAnswer.Wait) wait = answer.left
                looking = false
                // A press of the button took the focus, and the next try is typed at once.
                if (wrong) quietly { focus.requestFocus() }
            }
        }
    }
    val problem = when {
        waiting -> stringResource(Res.string.lock_pin_wait, clockText(wait))
        wrong -> stringResource(wrongText)
        else -> null
    }
    if (LocalTv.current) {
        TvPinPad(problem, action, enabled = !waiting && !looking, onDone = check)
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AppTextField(
            pin,
            { typed ->
                pin = typed.filter(Char::isDigit).take(PinMaxLength)
                wrong = false
            },
            Modifier.focusRequester(focus),
            enabled = !waiting,
            label = { Text(stringResource(label)) },
            isError = problem != null,
            supportingText = problem?.let { { Text(it) } },
            singleLine = true,
            secret = true,
            allowed = pinDigits,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { check(pin) }),
        )
        InkButton({ check(pin) }, enabled = pin.isNotEmpty() && !waiting && !looking) { Text(action) }
    }
}

// A wait as minutes and seconds.
private fun clockText(left: Duration): String {
    val seconds = left.inWholeSeconds + 1
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
