package com.sumizuri.app.data.nearby

import kotlinx.coroutines.flow.Flow

// The port every Sumizuri listens on for the beacons of other devices on the home network.
const val BeaconPort = 47913

// A beacon heard on the network, with the address of the device that sent it.
class HeardBeacon(val host: String, val bytes: ByteArray)

// A connection to another device that carries whole frames of bytes each way.
interface NearbyPipe {
    // The address of the other device, without its port.
    val host: String

    suspend fun send(frame: ByteArray)

    // The next frame, which throws when the other device is gone, stays quiet too long or sends more than max bytes.
    suspend fun receive(max: Int): ByteArray

    fun close()
}

// This device on the home network: where it listens for other devices to connect, and its beacons.
interface NearbyNet {
    // Where another device on the same network reaches this one, as an address and a port.
    val address: String

    // The beacons other devices send, as they come.
    val heard: Flow<HeardBeacon>

    // Waits for the next device that connects.
    suspend fun accept(): NearbyPipe

    // Connects to a device at an address with its port, or throws when it cannot be reached.
    suspend fun connect(address: String): NearbyPipe

    // Sends a beacon to every device on the network, and to the hosts given, for networks that keep broadcasts back.
    suspend fun announce(beacon: ByteArray, hosts: Collection<String>)

    // The other addresses of the home network around this device, for a router that drops broadcasts between wireless devices but passes beacons sent to one of them.
    val neighbors: List<String>

    fun close()
}

// Whether this kind of device can sync with nearby devices at all.
expect val nearbySupported: Boolean

// Starts listening on the home network, or gives null where that cannot be done, such as with no network.
expect fun openNearbyNet(): NearbyNet?

// Keeps the system passing on the beacons of the network while held, which a phone drops to save power. Gives what lets go of it.
expect fun holdBeacons(): () -> Unit

// The pair of keys of one pairing: the private key as the system encodes it, and the public key to send.
class NearbyKeyPair(val private: ByteArray, val public: ByteArray)

// Elliptic curve keys, for two devices to agree on a secret that nobody who listens in learns.
expect object NearbyKeys {
    fun make(): NearbyKeyPair

    // The secret both devices get, or null when the key of the other is not a valid one.
    fun agree(private: ByteArray, otherPublic: ByteArray): ByteArray?
}
