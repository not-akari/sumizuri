package com.sumizuri.app.feature.settings.system

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.experimental_empty
import com.sumizuri.app.shared.resources.settings_experimental
import com.sumizuri.app.shared.resources.settings_experimental_hint
import org.jetbrains.compose.resources.stringResource

// Whether any feature is being tried out. While none is, the switch and the page stay out of the settings.
const val HasExperiments = false

// The page of features still being tried out. Each is off until the person turns it on, and the page itself only shows once it is turned on in Advanced. When nothing is being tried out it says so.
@Composable
fun ExperimentalRoute(onBack: () -> Unit) {
    SettingsPageFrame(Res.string.settings_experimental, onBack, subtitle = Res.string.settings_experimental_hint) {
        Text(
            stringResource(Res.string.experimental_empty),
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
