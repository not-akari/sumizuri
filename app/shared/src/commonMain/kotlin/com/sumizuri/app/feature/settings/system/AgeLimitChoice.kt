package com.sumizuri.app.feature.settings.system

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explicit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.hide_age_rated
import com.sumizuri.app.shared.resources.hide_age_rated_hint
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// Hides the titles and sources for adults everywhere they show. It is one setting, offered in Security, in the display of the library and in the bars of Browse.
@Composable
fun AgeLimitChoice() {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val chosen by remember(container) {
        container.settings.number(SettingKey.HideFromAge, 0)
    }.collectAsStateWithLifecycle(0)
    SwitchSetting(Res.string.hide_age_rated, chosen > 0, { on ->
        scope.launch { container.settings.setNumber(SettingKey.HideFromAge, if (on) AdultAge else 0) }
    }, Res.string.hide_age_rated_hint)
}

// The age titles for adults are rated for.
private const val AdultAge = 18

// The same setting as a button in the bar of Browse: the sign of adult content, lit while titles for adults are hidden, with its name shown when the pointer rests on it.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgeLimitButton() {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val chosen by remember(container) {
        container.settings.number(SettingKey.HideFromAge, 0)
    }.collectAsStateWithLifecycle(0)
    val hiding = chosen > 0
    val name = stringResource(Res.string.hide_age_rated)
    val colors = MaterialTheme.colorScheme
    TooltipBox(
        TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        { PlainTooltip { Text(name) } },
        rememberTooltipState(),
    ) {
        IconButton(
            { scope.launch { container.settings.setNumber(SettingKey.HideFromAge, if (hiding) 0 else AdultAge) } },
            Modifier.semantics { toggleableState = ToggleableState(hiding) },
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = if (hiding) colors.primaryContainer else Color.Transparent,
                contentColor = if (hiding) colors.onPrimaryContainer else LocalContentColor.current,
            ),
        ) {
            Icon(Icons.Outlined.Explicit, name)
        }
    }
}
