package com.sumizuri.app.data.nearby

import com.sumizuri.sync.core.Rows
import com.sumizuri.sync.core.SyncCrypto
import kotlinx.serialization.KSerializer

// The largest locked frame, which a packed library of a big profile stays far below.
private const val MostFrame = 256 * 1024 * 1024

// The largest library once unpacked.
private const val MostLibrary = 512 * 1024 * 1024

// The largest plain frame, which only the first small frames are.
private const val MostPlain = 16 * 1024

// Frames locked with the key of one connection. Each is bound to the side that sent it and its place in the order, so nobody in between can send one back, send it twice or move it.
class NearbyChannel(private val pipe: NearbyPipe, private val key: ByteArray, private val opener: Boolean) {
    private var sent = 0L
    private var got = 0L

    suspend fun send(bytes: ByteArray) = pipe.send(SyncCrypto.lock(key, bytes, purpose(opener, sent++)))

    suspend fun receive(): ByteArray {
        val frame = pipe.receive(MostFrame)
        return SyncCrypto.unlock(key, frame, purpose(!opener, got++)) ?: throw NearbyProblem(NearbyFault.Broken)
    }

    suspend fun <T> send(serializer: KSerializer<T>, value: T) =
        send(NearbyJson.encodeToString(serializer, value).encodeToByteArray())

    suspend fun <T> receive(serializer: KSerializer<T>): T = runCatching {
        NearbyJson.decodeFromString(serializer, receive().decodeToString())
    }.getOrElse { if (it is NearbyProblem) throw it else throw NearbyProblem(NearbyFault.Broken) }

    // A library as the text of a backup, packed small on its way.
    suspend fun sendLibrary(text: String) = send(Rows.pack(text.encodeToByteArray()))

    suspend fun receiveLibrary(): String =
        Rows.unpack(receive(), MostLibrary)?.decodeToString() ?: throw NearbyProblem(NearbyFault.Broken)

    fun close() = pipe.close()

    private fun purpose(fromOpener: Boolean, at: Long) = "sumizuri nearby v1 " + (if (fromOpener) "a " else "b ") + at
}

// The first frames, before the two devices share a key.
internal suspend fun <T> NearbyPipe.sendPlain(serializer: KSerializer<T>, value: T) =
    send(NearbyJson.encodeToString(serializer, value).encodeToByteArray())

internal suspend fun <T> NearbyPipe.receivePlain(serializer: KSerializer<T>): T {
    val bytes = receive(MostPlain)
    return runCatching { NearbyJson.decodeFromString(serializer, bytes.decodeToString()) }
        .getOrElse { throw NearbyProblem(NearbyFault.Broken) }
}

internal fun base64(bytes: ByteArray): String = SyncCrypto.base64(bytes)

internal fun fromBase64(text: String?): ByteArray =
    text?.let { runCatching { SyncCrypto.fromBase64(it) }.getOrNull() } ?: throw NearbyProblem(NearbyFault.Broken)
