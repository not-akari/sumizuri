package com.sumizuri.app.feature.nearby

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.account.thisDevice
import com.sumizuri.app.data.nearby.NearbyStatus
import com.sumizuri.app.data.nearby.PeerRun
import com.sumizuri.app.data.nearby.closePairing
import com.sumizuri.app.data.nearby.decide
import com.sumizuri.app.data.nearby.hideCode
import com.sumizuri.app.data.nearby.pairWith
import com.sumizuri.app.data.nearby.showCode
import com.sumizuri.app.data.nearby.useCode
import com.sumizuri.app.data.profile.LocalProfiles
import com.sumizuri.app.feature.settings.SettingsPageFrame
import com.sumizuri.app.feature.settings.SettingsTarget
import com.sumizuri.app.feature.sync.account.deviceIcon
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.nearby_auto
import com.sumizuri.app.shared.resources.nearby_auto_hint
import com.sumizuri.app.shared.resources.nearby_enter_code
import com.sumizuri.app.shared.resources.nearby_enter_code_hint
import com.sumizuri.app.shared.resources.nearby_found
import com.sumizuri.app.shared.resources.nearby_found_empty
import com.sumizuri.app.shared.resources.nearby_found_hint
import com.sumizuri.app.shared.resources.nearby_hint
import com.sumizuri.app.shared.resources.nearby_looking
import com.sumizuri.app.shared.resources.nearby_no_network
import com.sumizuri.app.shared.resources.nearby_other_ways
import com.sumizuri.app.shared.resources.nearby_other_ways_hint
import com.sumizuri.app.shared.resources.nearby_pair
import com.sumizuri.app.shared.resources.nearby_pair_tap
import com.sumizuri.app.shared.resources.nearby_paired
import com.sumizuri.app.shared.resources.nearby_seen_as
import com.sumizuri.app.shared.resources.nearby_show_code
import com.sumizuri.app.shared.resources.nearby_show_code_hint
import com.sumizuri.app.shared.resources.nearby_sync
import com.sumizuri.app.shared.resources.nearby_sync_options
import com.sumizuri.app.shared.resources.nearby_title
import com.sumizuri.app.shared.resources.nearby_unsupported
import com.sumizuri.app.shared.resources.nearby_what
import com.sumizuri.app.shared.resources.nearby_what_hint
import com.sumizuri.app.shared.resources.nearby_with_here
import com.sumizuri.app.ui.kit.art.InkCircularProgressIndicator
import com.sumizuri.app.ui.kit.art.InkTextButton
import com.sumizuri.app.ui.kit.setting.SettingIcon
import com.sumizuri.app.ui.kit.setting.SettingRow
import com.sumizuri.app.ui.kit.setting.SettingsSection
import com.sumizuri.app.ui.kit.setting.SwitchSetting
import com.sumizuri.app.ui.kit.sync.SyncHeadCard
import com.sumizuri.app.ui.kit.sync.SyncMark
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// The page of nearby devices: how this device shows on the network, the devices it paired with and how each sync went, the devices with this page open that it can pair with, a code for when they do not find each other, and whether paired devices sync by themselves. New devices can pair only while this page is open.
@Composable
internal fun NearbyRoute(onBack: () -> Unit, onOpen: (SettingsTarget) -> Unit) {
    val hub = LocalProfiles.current.nearby
    DisposableEffect(hub) {
        val close = hub.pageOpened()
        onDispose {
            close()
            hub.closePairing()
        }
    }
    val book by hub.book.collectAsStateWithLifecycle()
    val peers by hub.peers.collectAsStateWithLifecycle()
    val status by hub.status.collectAsStateWithLifecycle()
    val runs by hub.runs.collectAsStateWithLifecycle()
    val pairing by hub.pairing.collectAsStateWithLifecycle()
    val shown by hub.shown.collectAsStateWithLifecycle()
    val me = remember { thisDevice() }
    var showing by remember { mutableStateOf(false) }
    var entering by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<String?>(null) }
    val pairedIds = book.devices.map { it.id }.toSet()
    val here = book.devices.count { it.id in peers }
    SettingsPageFrame(Res.string.nearby_title, onBack, subtitle = Res.string.nearby_hint) {
        val title = when {
            status == NearbyStatus.Unsupported -> stringResource(Res.string.nearby_unsupported)
            status == NearbyStatus.NoNetwork -> stringResource(Res.string.nearby_no_network)
            here > 0 -> pluralStringResource(Res.plurals.nearby_with_here, here, here)
            else -> stringResource(Res.string.nearby_looking)
        }
        val mark = when {
            runs.values.any { it == PeerRun.Syncing } -> SyncMark.Running
            status == NearbyStatus.NoNetwork || status == NearbyStatus.Unsupported -> SyncMark.Failed
            else -> SyncMark.Ready
        }
        val line = listOfNotNull(
            stringResource(Res.string.nearby_seen_as, me.name),
            lastSyncLine(book.devices),
        ).joinToString(". ")
        SyncHeadCard(title, line, mark, null, canSync = here > 0, onSync = hub::syncAll)
        if (status == NearbyStatus.Unsupported) return@SettingsPageFrame
        if (book.devices.isNotEmpty()) {
            SettingsSection(Res.string.nearby_paired) {
                for (device in book.devices.sortedByDescending { it.lastSyncAt ?: it.pairedAt }) {
                    val run = runs[device.id]
                    val isHere = device.id in peers
                    row {
                        SettingRow(
                            device.name,
                            subtitle = deviceLine(device, isHere, run),
                            leading = { SettingIcon(deviceIcon(device.type)) },
                            trailing = {
                                if (run == PeerRun.Syncing) {
                                    InkCircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    InkTextButton({ hub.syncNow(device.id) }, enabled = isHere && status.working) {
                                        Text(stringResource(Res.string.nearby_sync))
                                    }
                                }
                            },
                            onClick = { opened = device.id },
                        )
                    }
                }
            }
        }
        val found = peers.values.filter { it.open && it.id !in pairedIds }.sortedBy { it.name }
        SettingsSection(stringResource(Res.string.nearby_found), stringResource(Res.string.nearby_found_hint)) {
            if (found.isEmpty()) {
                padded {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (status.working) InkCircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            stringResource(Res.string.nearby_found_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            for (peer in found) {
                row {
                    SettingRow(
                        peer.name,
                        subtitle = stringResource(Res.string.nearby_pair_tap),
                        leading = { SettingIcon(deviceIcon(peer.type)) },
                        trailing = {
                            InkTextButton(
                                { hub.pairWith(peer) },
                            ) { Text(stringResource(Res.string.nearby_pair)) }
                        },
                        onClick = { hub.pairWith(peer) },
                    )
                }
            }
        }
        SettingsSection(
            stringResource(Res.string.nearby_other_ways),
            stringResource(Res.string.nearby_other_ways_hint),
        ) {
            row {
                SettingRow(
                    stringResource(Res.string.nearby_show_code),
                    subtitle = stringResource(Res.string.nearby_show_code_hint),
                    leading = { SettingIcon(Icons.Outlined.QrCode2) },
                    onClick = if (status.working) {
                        {
                            hub.showCode()
                            showing = true
                        }
                    } else {
                        null
                    },
                )
            }
            row {
                SettingRow(
                    stringResource(Res.string.nearby_enter_code),
                    subtitle = stringResource(Res.string.nearby_enter_code_hint),
                    leading = { SettingIcon(Icons.Outlined.Keyboard) },
                    onClick = { entering = true },
                )
            }
        }
        SettingsSection(Res.string.nearby_sync_options) {
            padded {
                SwitchSetting(
                    Res.string.nearby_auto,
                    book.auto,
                    hub::setAuto,
                    Res.string.nearby_auto_hint,
                    Icons.Outlined.Autorenew,
                )
            }
            row {
                SettingRow(
                    stringResource(Res.string.nearby_what),
                    subtitle = stringResource(Res.string.nearby_what_hint),
                    leading = { SettingIcon(Icons.Outlined.Tune) },
                    onClick = { onOpen(SettingsTarget.SyncWhat) },
                )
            }
        }
    }
    val current = shown
    if (showing && current != null) {
        ShowCodeDialog(current, onNew = hub::showCode) {
            hub.hideCode()
            showing = false
        }
    }
    if (entering) EnterCodeDialog(onUse = hub::useCode) { entering = false }
    book.devices.firstOrNull { it.id == opened }?.let { device ->
        DeviceDialog(
            device,
            here = device.id in peers,
            run = runs[device.id],
            onSync = { hub.syncNow(device.id) },
            onRename = { hub.rename(device.id, it) },
            onForget = {
                hub.forget(device.id)
                opened = null
            },
            onClose = { opened = null },
        )
    }
    pairing?.let { now ->
        // Saying no closes the window here. Only the other device is told the pairing was not allowed.
        PairDialog(now, onAllow = { hub.decide(true) }, onDeny = hub::closePairing, onClose = hub::closePairing)
    }
}
