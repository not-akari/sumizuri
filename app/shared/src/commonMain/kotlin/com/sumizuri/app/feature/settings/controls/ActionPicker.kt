package com.sumizuri.app.feature.settings.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.model.controls.BindCatalog
import com.sumizuri.app.data.model.controls.BindGroup
import com.sumizuri.app.data.model.controls.KeyPlace
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.bind_all_groups
import com.sumizuri.app.shared.resources.bind_pick
import com.sumizuri.app.shared.resources.bind_search_actions
import com.sumizuri.app.shared.resources.keys_nothing_found
import com.sumizuri.app.ui.kit.chips.FilterTabs
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.kit.input.AppSearchBar
import com.sumizuri.app.ui.kit.text.NoteText
import org.jetbrains.compose.resources.stringResource

// Every action of one place under its group, with a search over their names and a row of groups to show only one. A tap picks one.
@Composable
internal fun ActionPicker(place: KeyPlace, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var only by remember { mutableStateOf<BindGroup?>(null) }
    val actions = BindCatalog.of(place).map { it to stringResource(it.label) }
    // A search looks through every group.
    val group = only.takeIf { query.isBlank() }
    val shown = actions.filter { (action, name) ->
        (group == null || action.group == group) &&
            (query.isBlank() || name.contains(query.trim(), ignoreCase = true))
    }
    val tabs = listOf<BindGroup?>(null) + actions.map { it.first.group }.distinct()
    val tabNames = tabs.map {
        it to (
            it?.let {
                stringResource(
                    it.label,
                )
            } ?: stringResource(Res.string.bind_all_groups)
            )
    }
    val groups = shown.groupBy { (action) -> action.group }
    val groupNames = groups.keys.associateWith { stringResource(it.label) }
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.bind_pick)) },
        text = {
            Column {
                AppSearchBar(query, { query = it }, stringResource(Res.string.bind_search_actions))
                FilterTabs(tabNames, group, {
                    only = it
                    query = ""
                }, Modifier.padding(top = 8.dp))
                if (shown.isEmpty()) {
                    NoteText(
                        stringResource(Res.string.keys_nothing_found),
                        Modifier.padding(top = 12.dp),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp)) {
                    for ((group, items) in groups) {
                        item(key = "group:${group.name}") {
                            Text(
                                groupNames.getValue(group),
                                Modifier.padding(top = 12.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        for ((action, name) in items) {
                            item(key = action.id) {
                                Text(
                                    name,
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onPick(
                                                action.id,
                                            )
                                        }.padding(vertical = 10.dp, horizontal = 4.dp),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { CancelButton(onDismiss) },
    )
}
