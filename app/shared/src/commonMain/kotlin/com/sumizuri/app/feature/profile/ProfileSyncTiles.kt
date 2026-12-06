package com.sumizuri.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.account.LibrarySyncer
import com.sumizuri.app.data.account.SyncRun
import com.sumizuri.app.data.nearby.nearbySupported
import com.sumizuri.app.data.profile.LocalProfiles
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.lists_count
import com.sumizuri.app.shared.resources.lists_row_hint
import com.sumizuri.app.shared.resources.lists_title
import com.sumizuri.app.shared.resources.nearby_paired_count
import com.sumizuri.app.shared.resources.nearby_tile_hint
import com.sumizuri.app.shared.resources.nearby_title
import com.sumizuri.app.shared.resources.sync_hint
import com.sumizuri.app.shared.resources.sync_last_at
import com.sumizuri.app.shared.resources.sync_state_failed
import com.sumizuri.app.shared.resources.sync_state_never
import com.sumizuri.app.shared.resources.sync_state_ok
import com.sumizuri.app.shared.resources.sync_state_running
import com.sumizuri.app.shared.resources.sync_state_unlinked
import com.sumizuri.app.shared.resources.sync_title
import com.sumizuri.app.shared.resources.trackers_hint
import com.sumizuri.app.shared.resources.trackers_title
import com.sumizuri.app.ui.kit.card.PageTile
import com.sumizuri.app.ui.text.agoText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The ways to sync, the trackers, the lists and the nearby devices, as tiles. The sync tile says how the sync of this profile stands, the trackers tile who is signed in where, the lists tile how many lists there are, and the nearby tile how many devices are paired.
@Composable
internal fun SyncEntry(calls: ProfileCalls, wide: Boolean) {
    val syncTile = @Composable { modifier: Modifier ->
        PageTile(Icons.Outlined.Sync, stringResource(Res.string.sync_title), syncSummary(), calls.onOpenSync, modifier)
    }
    val container = LocalAppContainer.current
    val tracked by remember(container) { container.trackers.signedIn }.collectAsStateWithLifecycle(emptyMap())
    val trackers = if (tracked.isEmpty()) {
        stringResource(Res.string.trackers_hint)
    } else {
        tracked.entries.joinToString(" · ") { (tracker, account) -> tracker.label + ": " + account.name }
    }
    val trackersTile = @Composable { modifier: Modifier ->
        PageTile(
            Icons.Outlined.Checklist,
            stringResource(Res.string.trackers_title),
            trackers,
            calls.onOpenTrackers,
            modifier,
        )
    }
    val lists by remember(container) { container.lists.lists }.collectAsStateWithLifecycle(null)
    val count = lists?.size ?: 0
    val listsSummary = if (count == 0) {
        stringResource(Res.string.lists_row_hint)
    } else {
        pluralStringResource(Res.plurals.lists_count, count, count)
    }
    val listsTile = @Composable { modifier: Modifier ->
        PageTile(
            Icons.AutoMirrored.Outlined.FormatListBulleted,
            stringResource(Res.string.lists_title),
            listsSummary,
            calls.onOpenLists,
            modifier,
        )
    }
    val book by LocalProfiles.current.nearby.book
        .collectAsStateWithLifecycle()
    val paired = book.devices.size
    val nearbySummary = if (paired == 0) {
        stringResource(Res.string.nearby_tile_hint)
    } else {
        pluralStringResource(Res.plurals.nearby_paired_count, paired, paired)
    }
    val nearbyTile = @Composable { modifier: Modifier ->
        PageTile(
            Icons.Outlined.Devices,
            stringResource(Res.string.nearby_title),
            nearbySummary,
            calls.onOpenNearby,
            modifier,
        )
    }
    // A wide window has the tiles in one row, and a phone has them two by two. An iPhone has no nearby sync yet, so it keeps three.
    val tiles = listOfNotNull(syncTile, trackersTile, listsTile, nearbyTile.takeIf { nearbySupported })
    val rows = if (wide) listOf(tiles) else tiles.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in rows) {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (tile in row) tile(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

// How the sync of this profile stands, or what sync is while it is not set up. Once signed in, a sync that did not finish shows without opening the page.
@Composable
private fun syncSummary(): String {
    val account by LocalProfiles.current.syncAccounts.account
        .collectAsStateWithLifecycle()
    val container = LocalAppContainer.current
    val run by container.librarySync.run.collectAsStateWithLifecycle()
    val lastAt by remember(
        container,
    ) { container.settings.text(LibrarySyncer.LastAtKey) }.collectAsStateWithLifecycle(null)
    val linked by remember(container) {
        container.settings.text(SettingKey.SyncLibraryId)
    }.collectAsStateWithLifecycle(null)
    return when {
        account == null -> stringResource(Res.string.sync_hint)

        linked == null -> stringResource(Res.string.sync_state_unlinked)

        run == SyncRun.Running -> stringResource(Res.string.sync_state_running)

        run is SyncRun.Failed -> stringResource(Res.string.sync_state_failed)

        else -> {
            val at = (run as? SyncRun.Done)?.at ?: lastAt?.toLongOrNull()
            if (at == null) {
                stringResource(Res.string.sync_state_never)
            } else {
                stringResource(Res.string.sync_state_ok) + " · " + stringResource(Res.string.sync_last_at, agoText(at))
            }
        }
    }
}
