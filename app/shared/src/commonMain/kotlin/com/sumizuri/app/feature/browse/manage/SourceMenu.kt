package com.sumizuri.app.feature.browse.manage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.local.LocalSources
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_pin
import com.sumizuri.app.shared.resources.browse_turn_off
import com.sumizuri.app.shared.resources.browse_turn_on
import com.sumizuri.app.shared.resources.browse_unpin
import com.sumizuri.app.shared.resources.discover_bring_back
import com.sumizuri.app.shared.resources.discover_send_hidden
import com.sumizuri.app.shared.resources.ext_edit_open_code
import com.sumizuri.app.shared.resources.folder_move
import com.sumizuri.app.shared.resources.source_migrate_titles
import com.sumizuri.app.shared.resources.source_remove_menu
import com.sumizuri.app.shared.resources.title_action_web
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import com.sumizuri.app.ui.kit.web.LocalOpenSite
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// What the menu of a source can ask for.
@Immutable
internal class SourceCalls(
    val onPin: (InstalledSource) -> Unit,
    val onEnabled: (InstalledSource, Boolean) -> Unit,
    val onEditCode: (InstalledSource) -> Unit,
    val onRemove: (InstalledSource) -> Unit,
    // Moves the titles of the library that came from a source to other sources, where the page offers it.
    val onMigrate: ((InstalledSource) -> Unit)? = null,
    // Sends a source to Hidden on Browse or brings it back, where the page offers it.
    val onHide: ((InstalledSource, Boolean) -> Unit)? = null,
    // Moves a source to another folder, where the page offers it.
    val onMove: ((InstalledSource) -> Unit)? = null,
)

// The menu of an installed source: pin it, turn it off or on, open its site, open its code, and remove it. The source for the files on the device is part of the app, so it keeps only the pin.
@Composable
internal fun SourceMenu(
    source: InstalledSource,
    pinned: Boolean,
    open: Boolean,
    onDismiss: () -> Unit,
    calls: SourceCalls,
    hidden: Boolean = false,
) {
    val openSite = LocalOpenSite.current
    val local = LocalSources.isLocal(source.id)
    AppMenu(open, onDismiss) {
        Item(if (pinned) Res.string.browse_unpin else Res.string.browse_pin, Icons.Outlined.PushPin) {
            onDismiss()
            calls.onPin(source)
        }
        calls.onHide?.let { hide ->
            Item(
                if (hidden) Res.string.discover_bring_back else Res.string.discover_send_hidden,
                if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
            ) {
                onDismiss()
                hide(source, !hidden)
            }
        }
        calls.onMigrate?.let { migrate ->
            Item(Res.string.source_migrate_titles, Icons.Outlined.SwapHoriz) {
                onDismiss()
                migrate(source)
            }
        }
        if (local) return@AppMenu
        calls.onMove?.let { move ->
            Item(Res.string.folder_move, Icons.AutoMirrored.Outlined.DriveFileMove) {
                onDismiss()
                move(source)
            }
        }
        if (source.baseUrl.isNotBlank()) {
            Item(Res.string.title_action_web, Icons.Outlined.Public) {
                onDismiss()
                openSite(source.baseUrl)
            }
        }
        Item(Res.string.ext_edit_open_code, Icons.Outlined.Code) {
            onDismiss()
            calls.onEditCode(source)
        }
        Item(
            if (source.enabled) Res.string.browse_turn_off else Res.string.browse_turn_on,
            Icons.Outlined.PowerSettingsNew,
        ) {
            onDismiss()
            calls.onEnabled(source, !source.enabled)
        }
        Item(Res.string.source_remove_menu, Icons.Outlined.DeleteOutline, MaterialTheme.colorScheme.error) {
            onDismiss()
            calls.onRemove(source)
        }
    }
}

@Composable
private fun Item(label: StringResource, icon: ImageVector, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val tint = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color
    AppMenuItem(
        text = { Text(stringResource(label), color = color) },
        leadingIcon = { Icon(icon, null, Modifier.size(20.dp), tint = tint) },
        onClick = onClick,
    )
}

// The small mark of a pinned source on its round icon.
@Composable
internal fun PinBadge(modifier: Modifier) {
    Icon(
        Icons.Outlined.PushPin,
        null,
        modifier.size(16.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(3.dp),
        tint = MaterialTheme.colorScheme.onPrimary,
    )
}
