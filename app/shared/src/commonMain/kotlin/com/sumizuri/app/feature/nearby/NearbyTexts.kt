package com.sumizuri.app.feature.nearby

import androidx.compose.runtime.Composable
import com.sumizuri.app.data.nearby.NearbyFault
import com.sumizuri.app.data.nearby.NearbyStatus
import com.sumizuri.app.data.nearby.PairedDevice
import com.sumizuri.app.data.nearby.PeerRun
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.nearby_changed
import com.sumizuri.app.shared.resources.nearby_fault_broken
import com.sumizuri.app.shared.resources.nearby_fault_busy
import com.sumizuri.app.shared.resources.nearby_fault_closed
import com.sumizuri.app.shared.resources.nearby_fault_forgotten
import com.sumizuri.app.shared.resources.nearby_fault_refused
import com.sumizuri.app.shared.resources.nearby_fault_unreachable
import com.sumizuri.app.shared.resources.nearby_fault_unsupported
import com.sumizuri.app.shared.resources.nearby_fault_version
import com.sumizuri.app.shared.resources.nearby_fault_wrong_code
import com.sumizuri.app.shared.resources.nearby_here
import com.sumizuri.app.shared.resources.nearby_never_synced
import com.sumizuri.app.shared.resources.nearby_no_changes
import com.sumizuri.app.shared.resources.nearby_not_here
import com.sumizuri.app.shared.resources.nearby_synced_at
import com.sumizuri.app.shared.resources.nearby_syncing
import com.sumizuri.app.shared.resources.sync_last_at
import com.sumizuri.app.ui.text.agoText
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Why a connection did not go through, in words.
internal fun faultText(fault: NearbyFault): StringResource = when (fault) {
    NearbyFault.Unreachable -> Res.string.nearby_fault_unreachable
    NearbyFault.Forgotten -> Res.string.nearby_fault_forgotten
    NearbyFault.Closed -> Res.string.nearby_fault_closed
    NearbyFault.Busy -> Res.string.nearby_fault_busy
    NearbyFault.Refused -> Res.string.nearby_fault_refused
    NearbyFault.WrongCode -> Res.string.nearby_fault_wrong_code
    NearbyFault.Broken -> Res.string.nearby_fault_broken
    NearbyFault.Version -> Res.string.nearby_fault_version
    NearbyFault.Unsupported -> Res.string.nearby_fault_unsupported
}

// The line under a paired device: syncing now, or whether it is here with how the last sync went, or why the last one failed.
@Composable
internal fun deviceLine(device: PairedDevice, here: Boolean, run: PeerRun?): String {
    if (run == PeerRun.Syncing) return stringResource(Res.string.nearby_syncing)
    val failed = (run as? PeerRun.Failed)?.fault ?: device.lastProblem
    if (failed != null) return stringResource(faultText(failed))
    val presence = stringResource(if (here) Res.string.nearby_here else Res.string.nearby_not_here)
    val last = device.lastSyncAt ?: return presence + ", " + stringResource(Res.string.nearby_never_synced)
    val changes = if (device.changedHere == 0 && device.changedThere == 0) {
        stringResource(Res.string.nearby_no_changes)
    } else {
        stringResource(Res.string.nearby_changed, device.changedHere, device.changedThere)
    }
    return presence + ", " +
        stringResource(Res.string.nearby_synced_at, agoText(last).replaceFirstChar { it.lowercase() }) +
        ", " +
        changes
}

// When this device last synced with any paired device, for the head of the page.
@Composable
internal fun lastSyncLine(devices: List<PairedDevice>): String? =
    devices.mapNotNull { it.lastSyncAt }.maxOrNull()?.let { stringResource(Res.string.sync_last_at, agoText(it)) }

internal val NearbyStatus.working: Boolean get() = this == NearbyStatus.Looking
