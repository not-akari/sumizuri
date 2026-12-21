package com.sumizuri.app.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.lock_pin_erase
import com.sumizuri.app.ui.security.PinMaxLength
import org.jetbrains.compose.resources.stringResource

private val KeyWidth = 84.dp
private val KeyHeight = 50.dp
private val KeyGap = 10.dp

// The digits of a PIN to press with the remote, as the keyboard of a TV is slow to type on. A dot shows for each digit pressed, and the digits are gone once they were handed over.
@Composable
internal fun TvPinPad(problem: String?, action: String, enabled: Boolean, onDone: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.takeFocusSoon() }
    val press = { digit: Char -> if (enabled && pin.length < PinMaxLength) pin += digit }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        Row(
            Modifier.height(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(pin.length) {
                Box(Modifier.size(12.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            }
        }
        Text(
            problem.orEmpty(),
            Modifier.heightIn(min = 22.dp),
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.error,
        )
        for (line in listOf("123", "456", "789")) {
            Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                for (digit in line) {
                    Digit(digit, if (digit == '1') Modifier.focusRequester(first) else Modifier) { press(digit) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
            Key({ pin = pin.dropLast(1) }) {
                Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(Res.string.lock_pin_erase))
            }
            Digit('0') { press('0') }
            Key({
                if (enabled && pin.isNotEmpty()) {
                    onDone(pin)
                    pin = ""
                }
            }) { Text(action, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

@Composable
private fun Digit(digit: Char, modifier: Modifier = Modifier, onClick: () -> Unit) = Key(onClick, modifier) {
    Text(digit.toString(), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Key(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.width(KeyWidth).height(KeyHeight).tvCard(onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
