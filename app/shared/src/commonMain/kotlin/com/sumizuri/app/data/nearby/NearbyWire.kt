package com.sumizuri.app.data.nearby

import com.sumizuri.app.data.account.SyncParts
import com.sumizuri.sync.core.DeviceType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The version of the way nearby devices talk, so an older app can tell it does not know a newer one.
const val NearbyVersion = 1

internal val NearbyJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

// What a device sends on the network every few seconds: who it is, what kind of device, where it listens, and whether it takes new pairings now, which it does while its page of nearby devices is open.
@Serializable
data class NearbyBeacon(
    val app: String = BeaconApp,
    val version: Int = NearbyVersion,
    val id: String,
    val name: String,
    val type: DeviceType,
    val port: Int,
    val open: Boolean,
)

internal const val BeaconApp = "sumizuri"

// How a connection starts, and how the other device answers.
object HelloMode {
    // A device paired before, which proves it holds the secret of that pairing.
    const val Known = "known"

    // A new pairing, which both people allow after they see the same number.
    const val Pair = "pair"

    // A new pairing with the code the other device shows.
    const val Code = "code"

    // The answers that end the connection: the device does not know this one, takes no new pairing now, or is busy with another.
    const val Unknown = "unknown"
    const val Closed = "closed"
    const val Busy = "busy"
}

// The first frame each way, in plain text: who sends it and how it wants to go on, with the public key, the random nonce and the promise of a nonce that the way needs.
@Serializable
data class NearbyHello(
    val mode: String,
    val id: String = "",
    val name: String = "",
    val type: DeviceType = DeviceType.Phone,
    val version: Int = NearbyVersion,
    val key: String? = null,
    val nonce: String? = null,
    val commit: String? = null,
)

// A nonce sent once the other one promised its own, in the pairing by number.
@Serializable
data class NearbyNonce(val nonce: String)

// Whether the person allowed the pairing, or for the pairing by code, a first locked frame that proves both used the same code.
@Serializable
data class NearbyChoice(val yes: Boolean)

// The start of a sync: what the device that asked syncs, whether its library changed since these two last agreed, which agreement that was, and the name of its open profile. Its library follows when it changed.
@Serializable
data class NearbyAsk(val parts: SyncParts, val changed: Boolean, val profile: String, val agreement: String? = null)

// The answer: what both sync, whether nothing changed on either side so nothing more is sent, the name of the open profile, and how many titles the merge changed on this device. A device that lost the last agreement asks for the library first. Unless skipped, the library of this device after the merge follows, with the id of the new agreement.
@Serializable
data class NearbyAnswer(
    val parts: SyncParts,
    val skip: Boolean = false,
    val profile: String = "",
    val need: Boolean = false,
    val changed: Int = 0,
    val agreement: String? = null,
)

// The end of a sync, with how many titles changed on the device that asked.
@Serializable
data class NearbyDone(val changed: Int)

// Why a nearby connection did not go through.
enum class NearbyFault {
    // The device could not be reached, or went away in the middle.
    Unreachable,

    // The other device forgot this one, so they must pair again.
    Forgotten,

    // The other device does not take new pairings now, as its page of nearby devices is closed.
    Closed,

    // The other device is busy with another device.
    Busy,

    // Someone said no, or did not answer in time.
    Refused,

    // The code was wrong, or was used up.
    WrongCode,

    // What came could not be read or opened, such as from a different version of the app or from someone in between.
    Broken,

    // The other device runs a newer version that talks differently.
    Version,

    // This kind of device does not sync with nearby devices.
    Unsupported,
}

class NearbyProblem(val fault: NearbyFault, message: String? = null) : Exception(message ?: fault.name)
