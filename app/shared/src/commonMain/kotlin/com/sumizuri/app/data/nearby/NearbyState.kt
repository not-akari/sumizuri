package com.sumizuri.app.data.nearby

import com.sumizuri.sync.core.DeviceType

// A device heard on the network: who it is, where it listens, whether it takes new pairings now, and when it was last heard.
data class NearbyPeer(
    val id: String,
    val name: String,
    val type: DeviceType,
    val address: String,
    val open: Boolean,
    val heardAt: Long,
)

// How looking for nearby devices stands: not running, looking, with no home network, or not on this kind of device.
enum class NearbyStatus { Off, Looking, NoNetwork, Unsupported }

// How far a pairing has got.
enum class PairStage {
    // Reaching the other device and agreeing on keys.
    Connecting,

    // Both screens show the same number, and this person allows it or not.
    Confirm,

    // This person allowed it, and the other has not yet.
    Waiting,

    // Both allowed it, or the code fit, and the first sync runs.
    Paired,

    Failed,
}

// A pairing that runs, with the device on the other end, whether that device asked, the number to compare, and why it failed.
data class NearbyPairing(
    val name: String,
    val type: DeviceType?,
    val incoming: Boolean,
    val stage: PairStage,
    val number: String? = null,
    val fault: NearbyFault? = null,
    val byCode: Boolean = false,
)

// How the sync with one device went last while the app was open.
sealed interface PeerRun {
    data object Syncing : PeerRun

    data class Done(val result: NearbyResult, val at: Long) : PeerRun

    data class Failed(val fault: NearbyFault) : PeerRun
}

// The code this device shows, and whether someone tried a wrong code on it, which stops it.
data class ShownCode(val code: NearbyCode, val spent: Boolean = false)
