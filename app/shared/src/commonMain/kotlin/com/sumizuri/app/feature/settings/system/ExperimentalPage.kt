package com.sumizuri.app.feature.settings.system

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.data.translate.models.CanRunModels
import com.sumizuri.app.data.translate.models.ModelState
import com.sumizuri.app.data.translate.models.ModelStore
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.experimental_models
import com.sumizuri.app.shared.resources.experimental_models_failed
import com.sumizuri.app.shared.resources.experimental_models_fetching
import com.sumizuri.app.shared.resources.experimental_models_get
import com.sumizuri.app.shared.resources.experimental_models_missing
import com.sumizuri.app.shared.resources.experimental_models_ready
import com.sumizuri.app.shared.resources.experimental_models_stop
import com.sumizuri.app.shared.resources.experimental_pages
import com.sumizuri.app.shared.resources.experimental_pages_hint
import com.sumizuri.app.shared.resources.experimental_pages_note
import com.sumizuri.app.shared.resources.remove
import com.sumizuri.app.shared.resources.settings_experimental
import com.sumizuri.app.shared.resources.settings_experimental_hint
import com.sumizuri.app.ui.kit.art.InkLinearProgressIndicator
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.setting.SettingIcon
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// Whether any feature is being tried out on this kind of device. While none is, the switch and the page stay out of the settings.
val HasExperiments: Boolean get() = CanRunModels

private const val Megabyte = 1_000_000L

// The page of features still being tried out. Each is off until the person turns it on, and the page itself only shows once it is turned on in Advanced.
@Composable
fun ExperimentalRoute(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val pages by remember(container) { container.settings.flag(SettingKey.PageTranslation, false) }
        .collectAsStateWithLifecycle(false)
    SettingsPageFrame(Res.string.settings_experimental, onBack, subtitle = Res.string.settings_experimental_hint) {
        // Manga pages put in the language of the app, with the models that read them.
        SettingsSection(null, Res.string.experimental_pages_note) {
            padded {
                SwitchSetting(
                    Res.string.experimental_pages,
                    pages,
                    { on -> scope.launch { container.settings.setFlag(SettingKey.PageTranslation, on) } },
                    Res.string.experimental_pages_hint,
                    icon = Icons.Outlined.Translate,
                )
            }
            if (pages) row { ModelsRow(container.pageModels) }
        }
    }
}

// Whether the models are on this device, with the button that gets them, stops that or takes them away.
@Composable
private fun ModelsRow(store: ModelStore) {
    val state by store.state.collectAsStateWithLifecycle()
    val size = (store.pack.size / Megabyte).toInt()
    val now = state
    SettingRow(
        stringResource(Res.string.experimental_models),
        subtitle = when (now) {
            ModelState.Missing -> stringResource(Res.string.experimental_models_missing, size)

            is ModelState.Fetching -> stringResource(
                Res.string.experimental_models_fetching,
                (now.done / Megabyte).toInt(),
                size,
            )

            ModelState.Ready -> stringResource(Res.string.experimental_models_ready, size)

            ModelState.Failed -> stringResource(Res.string.experimental_models_failed)
        },
        leading = { SettingIcon(Icons.Outlined.Memory) },
        trailing = {
            val (label, action) = when (now) {
                is ModelState.Fetching -> Res.string.experimental_models_stop to store::stop
                ModelState.Ready -> Res.string.remove to store::remove
                else -> Res.string.experimental_models_get to store::fetch
            }
            InkTextButton({ action() }) { Text(stringResource(label)) }
        },
    )
    if (now is ModelState.Fetching) {
        InkLinearProgressIndicator(
            { now.done.toFloat() / store.pack.size },
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        )
    }
}
