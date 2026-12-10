package com.sumizuri.app.ui.kit.input

import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextFieldLabelScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.sumizuri.app.ui.kit.card.softFill

// The keyboard of a secret field that names no other: one for a password, with no guesses that would learn what is typed.
private val SecretKeys = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false)

// The field to type in with a label, in the soft look of the cards: a light wash of the accent with no outline, a little lighter while it is typed in, and a red line under it when what is in it is wrong. It takes what the outlined field of Material takes, in the same order. A secret field, for a password or a PIN, shows dots unless shown is on, and keeps what is typed out of the clipboard.
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    secret: Boolean = false,
    shown: Boolean = false,
    // What a secret field lets in, such as only digits for a PIN.
    allowed: InputTransformation? = null,
) {
    if (secret) {
        val secretLabel: (@Composable TextFieldLabelScope.() -> Unit)? = label?.let { content -> { content() } }
        SecureTextField(
            rememberTypedState(value, onValueChange),
            modifier,
            enabled = enabled,
            textStyle = textStyle,
            label = secretLabel,
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            prefix = prefix,
            suffix = suffix,
            supportingText = supportingText,
            isError = isError,
            inputTransformation = allowed,
            textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            keyboardOptions = if (keyboardOptions == KeyboardOptions.Default) SecretKeys else keyboardOptions,
            onKeyboardAction = keyboardActions.handler(),
            shape = MaterialTheme.shapes.small,
            colors = fieldColors(),
        )
        return
    }
    TextField(
        value,
        onValueChange,
        modifier,
        enabled,
        readOnly,
        textStyle,
        label,
        placeholder,
        leadingIcon,
        trailingIcon,
        prefix,
        suffix,
        supportingText,
        isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = MaterialTheme.shapes.small,
        colors = fieldColors(),
    )
}

// The same for a value that also holds where the cursor is, for a field whose text is also changed from outside, such as by keys that add a piece at its end.
@Composable
fun AppTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = LocalTextStyle.current,
    singleLine: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    TextField(
        value,
        onValueChange,
        modifier,
        textStyle = textStyle,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = MaterialTheme.shapes.small,
        colors = fieldColors(),
    )
}

// The step a secret field takes when the key that ends the line is pressed: the one the caller gave for it, or the usual one when it gave none.
private fun KeyboardActions.handler(): KeyboardActionHandler? {
    val step = onDone ?: onGo ?: onSearch ?: onSend ?: return null
    return KeyboardActionHandler { step(NoDefault) }
}

// The scope a step runs in, for a step that asks for nothing more.
private object NoDefault : KeyboardActionScope {
    override fun defaultKeyboardAction(imeAction: ImeAction) = Unit
}

// The colors of the field: a wash of the accent with no line, lighter while typed in, and a red line when it is wrong.
@Composable
private fun fieldColors(): TextFieldColors {
    val rest = softFill()
    return TextFieldDefaults.colors(
        focusedContainerColor = softFill(lit = true),
        unfocusedContainerColor = rest,
        disabledContainerColor = rest.copy(alpha = rest.alpha / 2),
        errorContainerColor = rest,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = MaterialTheme.colorScheme.error,
    )
}
