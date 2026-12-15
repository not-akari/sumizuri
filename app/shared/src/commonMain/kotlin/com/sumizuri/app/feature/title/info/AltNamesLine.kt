package com.sumizuri.app.feature.title.info

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.library.EditedPart
import com.sumizuri.app.data.model.AltName
import com.sumizuri.app.data.model.AltNames
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.alt_names_follow
import com.sumizuri.app.shared.resources.alt_names_from_anilist
import com.sumizuri.app.shared.resources.alt_names_hint
import com.sumizuri.app.shared.resources.alt_names_latin
import com.sumizuri.app.shared.resources.alt_names_saved
import com.sumizuri.app.shared.resources.alt_names_title
import com.sumizuri.app.ui.kit.dialog.AppDialog
import com.sumizuri.app.ui.kit.dialog.CancelButton
import com.sumizuri.app.ui.text.languageName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

// The other names of a title in one quiet line under its name, with a globe in front. A tap opens them all, and picking one shows it as the name of this title.
@Composable
internal fun AltNamesLine(title: Title, color: Color, glow: Shadow?) {
    var open by remember { mutableStateOf(false) }
    // The picks run here and not in the dialog, which closes at once and would stop them halfway.
    val scope = rememberCoroutineScope()
    val others = AltNames.distinct(title.altNames + AltName(title.savedName), besides = title.name)
    if (others.isEmpty()) return
    Row(
        Modifier.clip(MaterialTheme.shapes.small).clickable { open = true }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.Language, null, Modifier.size(14.dp), tint = color)
        Text(
            others.joinToString(" · ") { it.name },
            Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodySmall.copy(shadow = glow),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp), tint = color)
    }
    if (open) AltNamesDialog(title, scope, onDismiss = { open = false })
}

// Every name of the title with its language. The one shown has a check, and a tap on another shows that one for this title. A title given a name this way can follow the names setting again.
@Composable
private fun AltNamesDialog(title: Title, scope: CoroutineScope, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val edited by remember(title.id) {
        container.library.edits.observeEdited(title.id)
    }.collectAsStateWithLifecycle(emptySet())
    val names = AltNames.distinct(listOf(AltName(title.savedName)) + title.altNames, besides = "")
    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.alt_names_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(Res.string.alt_names_hint),
                    Modifier.padding(bottom = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                names.forEachIndexed { index, name ->
                    NameRow(name, saved = index == 0, shown = name.name == title.name) {
                        if (title.id > 0) scope.launch { container.library.edits.rename(title.id, name.name) }
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {
            if (EditedPart.Name in edited) {
                TextButton({
                    scope.launch { container.library.edits.resetPart(title.id, EditedPart.Name) }
                    onDismiss()
                }) { Text(stringResource(Res.string.alt_names_follow)) }
            }
        },
        dismissButton = { CancelButton(onDismiss) },
    )
}

@Composable
private fun NameRow(name: AltName, saved: Boolean, shown: Boolean, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(
                MaterialTheme.shapes.medium,
            ).clickable(onClick = onPick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name.name, style = MaterialTheme.typography.bodyLarge)
            val about = listOfNotNull(
                when {
                    saved -> stringResource(Res.string.alt_names_saved)
                    name.romanized -> stringResource(Res.string.alt_names_latin, languageName(name.language))
                    name.language.isNotEmpty() -> languageName(name.language)
                    else -> null
                },
                if (name.fromAniList) stringResource(Res.string.alt_names_from_anilist) else null,
            )
            if (about.isNotEmpty()) {
                Text(
                    about.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (shown) Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = colors.primary)
    }
}
