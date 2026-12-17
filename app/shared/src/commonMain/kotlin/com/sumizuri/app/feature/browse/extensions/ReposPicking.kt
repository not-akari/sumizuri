package com.sumizuri.app.feature.browse.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Upgrade
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.backup.LinkRun
import com.sumizuri.app.data.local.LocalSources
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.sources.UpdatesState
import com.sumizuri.app.feature.browse.manage.ManyRemove
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_pin
import com.sumizuri.app.shared.resources.browse_turn_off
import com.sumizuri.app.shared.resources.browse_turn_on
import com.sumizuri.app.shared.resources.browse_unpin
import com.sumizuri.app.shared.resources.busy_stop
import com.sumizuri.app.shared.resources.missing_added
import com.sumizuri.app.shared.resources.missing_detect
import com.sumizuri.app.shared.resources.missing_detect_done
import com.sumizuri.app.shared.resources.missing_detect_nothing
import com.sumizuri.app.shared.resources.missing_detect_running
import com.sumizuri.app.shared.resources.missing_migrate_all
import com.sumizuri.app.shared.resources.missing_slow
import com.sumizuri.app.shared.resources.missing_summary_body
import com.sumizuri.app.shared.resources.missing_summary_title
import com.sumizuri.app.shared.resources.pick_migrate
import com.sumizuri.app.shared.resources.remove
import com.sumizuri.app.shared.resources.repos_remove_many
import com.sumizuri.app.shared.resources.repos_see_titles
import com.sumizuri.app.shared.resources.source_remove_keep
import com.sumizuri.app.shared.resources.source_remove_message
import com.sumizuri.app.shared.resources.update
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.card.SectionHead
import com.sumizuri.app.ui.kit.dialog.ConfirmDialog
import com.sumizuri.app.ui.kit.dock.DockAction
import com.sumizuri.app.ui.kit.dock.PickDock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// What the page does to many sources at once.
@Immutable
internal class BulkCalls(
    val onPin: (Set<String>, Boolean) -> Unit,
    val onEnabled: (List<InstalledSource>, Boolean) -> Unit,
    val onRemove: (List<InstalledSource>) -> Unit,
    // Moves the titles of the library that came from these sources to other sources.
    val onMigrate: (Set<String>) -> Unit,
)

// The dock of picked sources: how many, all or none, flip, and what can be done to them all. Updates show only when a picked source has one, and the sources of the device are left out of turning off and removing, as they are part of the app.
@Composable
internal fun SourcePickDock(
    picked: Set<String>,
    shown: List<InstalledSource>,
    pinned: Set<String>,
    updates: UpdatesState,
    calls: ReposCalls,
    onPicked: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ids = shown.map { it.id }.toSet()
    val chosen = shown.filter { it.id in picked }
    val changeable = chosen.filter { !LocalSources.isLocal(it.id) }
    val waiting = updates.updates.filter { it.installedId in picked && it.installedId !in updates.busy }
    val bulk = calls.bulk
    PickDock(
        picked.size,
        picked.containsAll(ids) && ids.isNotEmpty(),
        { onPicked(if (picked.containsAll(ids)) emptySet() else ids) },
        { onPicked(emptySet()) },
        modifier,
        onInvert = { onPicked(ids - picked) },
    ) {
        if (waiting.isNotEmpty()) {
            DockAction(
                Icons.Outlined.Upgrade,
                stringResource(Res.string.update),
                false,
                { waiting.forEach(calls.onUpdate) },
            )
        }
        val allPinned = chosen.isNotEmpty() && chosen.all { it.id in pinned }
        DockAction(
            Icons.Outlined.PushPin,
            stringResource(if (allPinned) Res.string.browse_unpin else Res.string.browse_pin),
            allPinned,
            { bulk.onPin(chosen.map { it.id }.toSet(), !allPinned) },
            enabled = chosen.isNotEmpty(),
        )
        val allOn = changeable.isNotEmpty() && changeable.all { it.enabled }
        DockAction(
            Icons.Outlined.PowerSettingsNew,
            stringResource(if (allOn) Res.string.browse_turn_off else Res.string.browse_turn_on),
            false,
            { bulk.onEnabled(changeable, !allOn) },
            enabled = changeable.isNotEmpty(),
        )
        DockAction(
            Icons.Outlined.SwapHoriz,
            stringResource(Res.string.pick_migrate),
            false,
            { bulk.onMigrate(chosen.map { it.id }.toSet()) },
            enabled = chosen.isNotEmpty(),
        )
        DockAction(Icons.Outlined.DeleteOutline, stringResource(Res.string.remove), false, {
            bulk.onRemove(changeable)
            onPicked(emptySet())
        }, enabled = changeable.isNotEmpty())
    }
}

// Asks once before many sources are removed while saved titles still came from them.
@Composable
internal fun ManyRemoveDialog(prompt: ManyRemove, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        pluralStringResource(Res.plurals.repos_remove_many, prompt.ids.size, prompt.ids.size),
        pluralStringResource(Res.plurals.source_remove_message, prompt.titles, prompt.titles),
        stringResource(Res.string.source_remove_keep),
        onConfirm,
        onDismiss,
    )
}

// The titles of the library whose source is not installed or is off, with the ways to mend them all: link them to the same source when it is installed, move them all to other sources, or see each one.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MissingPanel(missing: List<Title>, run: LinkRun, calls: ReposCalls, modifier: Modifier = Modifier) {
    Panel(modifier) {
        SectionHead(
            pluralStringResource(Res.plurals.missing_summary_title, missing.size, missing.size),
            note = stringResource(Res.string.missing_summary_body),
            action = stringResource(Res.string.repos_see_titles),
            onAction = calls.onOpenMissing,
        )
        val checking = run.checking
        linkStatus(
            run,
        )?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        SlowSources(run.slow)
        AddedSources(run.added)
        FlowRow(
            Modifier.fillMaxWidth().padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InkButton(
                { if (checking == null) calls.onLinkMissing(missing) else calls.onStopLinking() },
                Modifier.height(40.dp),
            ) { Text(stringResource(if (checking == null) Res.string.missing_detect else Res.string.busy_stop)) }
            InkOutlinedButton(
                { calls.onMigrate(missing.map { it.id }) },
                Modifier.height(40.dp),
                enabled = checking == null,
            ) {
                Icon(Icons.Outlined.SwapHoriz, null, Modifier.padding(end = 8.dp))
                Text(pluralStringResource(Res.plurals.missing_migrate_all, missing.size, missing.size))
            }
        }
    }
}

// How far the look for sources is, or how it ended.
@Composable
internal fun linkStatus(run: LinkRun): String? {
    run.checking?.let { (done, total) ->
        return stringResource(Res.string.missing_detect_running, done, total, run.linked)
    }
    val (hits, total) = run.found ?: return null
    return if (hits == 0) {
        stringResource(Res.string.missing_detect_nothing, total)
    } else {
        stringResource(Res.string.missing_detect_done, hits, total)
    }
}

// The sources a look waits for, so a slow site does not look like a stuck app.
@Composable
internal fun SlowSources(names: List<String>, modifier: Modifier = Modifier) {
    if (names.isEmpty()) return
    Text(
        stringResource(Res.string.missing_slow, names.joinToString(", ")),
        modifier,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// The sources a look for missing sources installed, by name.
@Composable
internal fun AddedSources(names: List<String>) {
    if (names.isEmpty()) return
    Text(
        stringResource(Res.string.missing_added, names.joinToString(", ")),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
