package com.sumizuri.app.data.security

import dev.whyoleg.cryptography.BinarySize.Companion.bits
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.PBKDF2
import dev.whyoleg.cryptography.algorithms.SHA256
import dev.whyoleg.cryptography.random.CryptographyRandom

// How hard a PIN is stretched before it is kept, and how long the salt and the kept hash are.
private const val PinIterations = 120_000
private const val SaltBytes = 16
private const val HashBits = 256

// Turns a PIN into what may be kept of it: a random salt and a slow hash, both in hex. The PIN itself is never kept.
internal object PinHash {
    suspend fun of(pin: String): String {
        val salt = CryptographyRandom.nextBytes(SaltBytes)
        return salt.toHexString() + ":" + hash(pin, salt).toHexString()
    }

    suspend fun matches(pin: String, kept: String): Boolean {
        val (salt, hash) = kept.split(':').takeIf { it.size == 2 } ?: return false
        return hash(pin, salt.hexToByteArray()).toHexString() == hash
    }

    @OptIn(DelicateCryptographyApi::class)
    private suspend fun hash(pin: String, salt: ByteArray): ByteArray = CryptographyProvider.Default
        .get(PBKDF2)
        .secretDerivation(SHA256, PinIterations, HashBits.bits, salt)
        .deriveSecretToByteArray(pin.encodeToByteArray())
}
