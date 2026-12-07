package com.sumizuri.app.data.nearby

// Nearby sync is for Android and computers only, so an iPhone or iPad shows none of it and syncs through a server.
actual val nearbySupported: Boolean = false

actual fun openNearbyNet(): NearbyNet? = null

actual fun holdBeacons(): () -> Unit = {}

actual object NearbyKeys {
    actual fun make(): NearbyKeyPair = throw NearbyProblem(NearbyFault.Unsupported)

    actual fun agree(private: ByteArray, otherPublic: ByteArray): ByteArray? = null
}
