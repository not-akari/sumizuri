package com.sumizuri.app.feature.settings.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sumizuri.app.data.LocalAppContainer
@Composable
fun ControlsRoute(page: ControlsPage, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val model = viewModel(key = "controls_${page.name}") { ControlsViewModel(container.controls) }
    val reader by model.reader.collectAsStateWithLifecycle()
    val app by model.app.collectAsStateWithLifecycle()
    val binds by model.binds.collectAsStateWithLifecycle()
    when (page) {
        ControlsPage.Keys -> KeysPage(binds, reader, model::onBinds, model::onReader, onBack)
        ControlsPage.TapZones -> TapZonesPage(reader, model::onReader, onBack)
        ControlsPage.Gestures -> GesturesPage(app, model::onApp, onBack)
    }
}
