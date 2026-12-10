package com.sumizuri.app.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.account.SyncRun
import com.sumizuri.app.data.profile.LocalProfiles
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.lists_title
import com.sumizuri.app.shared.resources.sync_title
import com.sumizuri.app.shared.resources.trackers_title
import com.sumizuri.app.ui.kit.card.softPress
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Sync, the trackers and the lists, as one slim row of shortcuts under the blocks. Sync shows in the error color when it did not finish, so a problem is seen without opening it. Nearby devices open from the sync page, as both are syncing.
@Composable
internal fun SyncEntry(calls: ProfileCalls) {
    val failed = syncFailed()
    val shortcuts = listOf(
        Shortcut(Icons.Outlined.Sync, Res.string.sync_title, calls.onOpenSync, failed),
        Shortcut(Icons.Outlined.Checklist, Res.string.trackers_title, calls.onOpenTrackers),
        Shortcut(Icons.AutoMirrored.Outlined.FormatListBulleted, Res.string.lists_title, calls.onOpenLists),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (shortcut in shortcuts) ShortcutButton(shortcut, Modifier.weight(1f))
    }
}

private class Shortcut(
    val icon: ImageVector,
    val name: StringResource,
    val onClick: () -> Unit,
    val alert: Boolean = false,
)

// One shortcut: its icon over its name in a small soft card.
@Composable
private fun ShortcutButton(shortcut: Shortcut, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.softPress(shortcut.onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(shortcut.icon, null, Modifier.size(20.dp), tint = if (shortcut.alert) colors.error else colors.primary)
        Text(
            stringResource(shortcut.name),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Whether the sync of this profile is signed in and its last run did not finish.
@Composable
private fun syncFailed(): Boolean {
    val account by LocalProfiles.current.syncAccounts.account
        .collectAsStateWithLifecycle()
    val run by LocalAppContainer.current.librarySync.run
        .collectAsStateWithLifecycle()
    return account != null && run is SyncRun.Failed
}
