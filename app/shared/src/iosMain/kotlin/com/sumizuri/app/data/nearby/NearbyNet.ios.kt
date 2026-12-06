package com.sumizuri.app.data.nearby

// An iPhone does not sync with nearby devices yet.
actual val nearbySupported: Boolean = false

actual fun openNearbyNet(): NearbyNet? = null

actual fun holdBeacons(): () -> Unit = {}

actual object NearbyKeys {
    actual fun make(): NearbyKeyPair = throw NearbyProblem(NearbyFault.Unsupported)

    actual fun agree(private: ByteArray, otherPublic: ByteArray): ByteArray? = null
}
