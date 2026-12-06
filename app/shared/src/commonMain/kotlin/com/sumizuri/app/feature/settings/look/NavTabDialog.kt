package com.sumizuri.app.feature.settings.look

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.navigation.Destination
import com.sumizuri.app.navigation.NavTabs
import com.sumizuri.app.navigation.bar.NavGlyph
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.nav_tab_icon
import com.sumizuri.app.shared.resources.nav_tab_name
import com.sumizuri.app.shared.resources.nav_tab_reset
import com.sumizuri.app.shared.resources.save
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.kit.input.ActionButton
import com.sumizuri.app.ui.kit.input.AppTextField
import org.jetbrains.compose.resources.stringResource

// The name and the icon of one tab. An empty name and the reset button give the tab its own back.
@Composable
internal fun NavTabDialog(tab: Destination, tabs: NavTabs, onDone: () -> Unit, onSave: (String, NavGlyph?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(tabs.names[tab].orEmpty()) }
    var icon by remember { mutableStateOf(tabs.icons[tab]) }
    AppDialog(
        onDismissRequest = onDone,
        title = { Text(tabs.names[tab] ?: stringResource(tab.label)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AppTextField(
                    name,
                    { name = it.take(MaxName) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(Res.string.nav_tab_name)) },
                    placeholder = { Text(stringResource(tab.label)) },
                    singleLine = true,
                )
                Text(stringResource(Res.string.nav_tab_icon), style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val current = icon
                    for (glyph in NavGlyph.entries) {
                        val picked = glyph == current || (current == null && glyph.outlined == tab.icon)
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(
                                    if (picked) colors.primary else colors.surfaceContainerHighest,
                                    MaterialTheme.shapes.small,
                                ).clickable { icon = glyph },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (picked) glyph.filled else glyph.outlined,
                                glyph.name,
                                Modifier.size(20.dp),
                                tint = if (picked) colors.onPrimary else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(Res.string.nav_tab_reset, {
                    onSave("", null)
                    onDone()
                })
                CancelButton(onDone)
            }
        },
        confirmButton = {
            InkButton({
                onSave(name, icon)
                onDone()
            }) { Text(stringResource(Res.string.save)) }
        },
    )
}

// A tab name stays short, as a bar has little room for it.
private const val MaxName = 20
