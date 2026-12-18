package com.sumizuri.app.feature.reader.translate.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.data.translate.models.CanRunModels
import com.sumizuri.app.data.translate.models.ModelState
import com.sumizuri.app.feature.reader.ReaderState
import com.sumizuri.app.feature.reader.translate.ReaderTranslator
import com.sumizuri.app.feature.reader.translate.TranslateStatus
import com.sumizuri.app.feature.reader.translate.page.read.openPageReader
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.experimental_models_get
import com.sumizuri.app.shared.resources.reader_pages_setup
import com.sumizuri.app.shared.resources.reader_pages_setup_hint
import com.sumizuri.app.ui.kit.dialog.ConfirmDialog
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val Megabyte = 1_000_000L

// Stands behind the translate button while pages cannot be translated yet, and asks whether to get what is missing.
class PageTranslateSetup(private val models: ModelState, private val ready: () -> Unit) : ReaderTranslator {
    var asking by mutableStateOf(false)

    override val status: TranslateStatus
        get() = when (models) {
            is ModelState.Fetching -> TranslateStatus.Working
            ModelState.Failed -> TranslateStatus.Failed
            else -> TranslateStatus.Off
        }

    override fun toggle() {
        when (models) {
            is ModelState.Fetching -> Unit
            ModelState.Ready -> ready()
            else -> asking = true
        }
    }
}

// The translator of a chapter of pictures, or what sets it up while its switch is off or its models are not on the device. Null when the person has not asked to see the early features.
@Composable
fun rememberPageTranslator(state: ReaderState): ReaderTranslator? {
    if (!CanRunModels || state.isText) return null
    val container = LocalAppContainer.current
    val wanted by remember(container) { container.settings.flag(SettingKey.PageTranslation, false) }
        .collectAsStateWithLifecycle(false)
    val shown by remember(container) { container.settings.flag(SettingKey.ShowExperimental, false) }
        .collectAsStateWithLifecycle(false)
    val models by container.pageModels.state.collectAsStateWithLifecycle()
    if (!wanted && !shown) return null
    if (wanted && models == ModelState.Ready) {
        val translator = remember {
            PageTranslator { openPageReader(container.pageModels.folder) }
        }
        DisposableEffect(translator) { onDispose { translator.close() } }
        return translator
    }
    // The translation starts by itself as soon as everything is there.
    val scope = rememberCoroutineScope()
    val turnOn: () -> Unit = {
        PagesLeftOn.on = true
        scope.launch { container.settings.setFlag(SettingKey.PageTranslation, true) }
    }
    val setup = remember(models) { PageTranslateSetup(models, turnOn) }
    if (setup.asking) {
        ConfirmDialog(
            stringResource(Res.string.reader_pages_setup),
            stringResource(
                Res.string.reader_pages_setup_hint,
                remember { container.pageModels.left / Megabyte }.toInt(),
            ),
            stringResource(Res.string.experimental_models_get),
            {
                setup.asking = false
                turnOn()
                container.pageModels.fetch()
            },
            { setup.asking = false },
        )
    }
    return setup
}
