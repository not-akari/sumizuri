package com.sumizuri.app.data.nearby

import com.sumizuri.app.core.quietly
import com.sumizuri.sync.core.DeviceType
import com.sumizuri.sync.core.SyncCrypto

// This device as it names itself to others.
class NearbySelf(val id: String, val name: String, val type: DeviceType)

// A connection that went through: the locked channel, and who is on the other end.
class NearbyLink(val channel: NearbyChannel, val peer: NearbyHello)

// A new pairing whose keys are agreed: the link, the number both screens show, and the secret both keep once it is allowed.
class NearbyPending(val link: NearbyLink, val number: String, val secret: ByteArray)

// How two devices start a connection. A paired device proves it holds the secret of the pairing. A new pairing agrees on keys and shows both people the same number, where a device that took a promise of the nonce of the other first cannot pick its keys to make the numbers match. A pairing by code mixes the code into the key, so a device without the code cannot read a frame.
object NearbyHandshake {
    suspend fun openKnown(pipe: NearbyPipe, me: NearbySelf, secret: ByteArray): NearbyLink {
        val mine = nonce()
        pipe.sendPlain(NearbyHello.serializer(), hello(HelloMode.Known, me, nonce = mine))
        val answer = answered(pipe.receivePlain(NearbyHello.serializer()), HelloMode.Known)
        val key = sessionKey(secret, mine, answer.nonce ?: throw NearbyProblem(NearbyFault.Broken))
        return NearbyLink(NearbyChannel(pipe, key, opener = true), answer)
    }

    suspend fun answerKnown(pipe: NearbyPipe, me: NearbySelf, asked: NearbyHello, secret: ByteArray): NearbyLink {
        val mine = nonce()
        pipe.sendPlain(NearbyHello.serializer(), hello(HelloMode.Known, me, nonce = mine))
        val key = sessionKey(secret, asked.nonce ?: throw NearbyProblem(NearbyFault.Broken), mine)
        return NearbyLink(NearbyChannel(pipe, key, opener = false), asked)
    }

    suspend fun openPair(pipe: NearbyPipe, me: NearbySelf): NearbyPending {
        val keys = NearbyKeys.make()
        val myKey = base64(keys.public)
        pipe.sendPlain(NearbyHello.serializer(), hello(HelloMode.Pair, me, key = myKey))
        val answer = answered(pipe.receivePlain(NearbyHello.serializer()), HelloMode.Pair)
        val theirKey = answer.key ?: throw NearbyProblem(NearbyFault.Broken)
        val promise = answer.commit ?: throw NearbyProblem(NearbyFault.Broken)
        val mine = nonce()
        pipe.sendPlain(NearbyNonce.serializer(), NearbyNonce(mine))
        val theirs = pipe.receivePlain(NearbyNonce.serializer()).nonce
        if (commit(theirKey, myKey, theirs) != promise) throw NearbyProblem(NearbyFault.Broken)
        return pending(pipe, keys, answer, Transcript(myKey, theirKey, mine, theirs), opener = true)
    }

    suspend fun answerPair(pipe: NearbyPipe, me: NearbySelf, asked: NearbyHello): NearbyPending {
        val keys = NearbyKeys.make()
        val myKey = base64(keys.public)
        val theirKey = asked.key ?: throw NearbyProblem(NearbyFault.Broken)
        val mine = nonce()
        pipe.sendPlain(
            NearbyHello.serializer(),
            hello(HelloMode.Pair, me, key = myKey, commit = commit(myKey, theirKey, mine)),
        )
        val theirs = pipe.receivePlain(NearbyNonce.serializer()).nonce
        pipe.sendPlain(NearbyNonce.serializer(), NearbyNonce(mine))
        return pending(pipe, keys, asked, Transcript(theirKey, myKey, theirs, mine), opener = false)
    }

    // Pairs with the device of a code, and gives the link with the secret to keep.
    suspend fun openCode(pipe: NearbyPipe, me: NearbySelf, pin: Int): Pair<NearbyLink, ByteArray> {
        val keys = NearbyKeys.make()
        val myKey = base64(keys.public)
        val mine = nonce()
        pipe.sendPlain(NearbyHello.serializer(), hello(HelloMode.Code, me, key = myKey, nonce = mine))
        val answer = answered(pipe.receivePlain(NearbyHello.serializer()), HelloMode.Code)
        val talk = Transcript(myKey, answer.key ?: throw NearbyProblem(NearbyFault.Broken), mine, answer.nonce ?: "")
        val key = codeKey(keys, talk, answer.key, pin)
        val channel = NearbyChannel(pipe, key, opener = true)
        channel.send(NearbyChoice.serializer(), NearbyChoice(true))
        // The other device closes at once when the code did not fit, so nothing that comes back counts as a wrong code.
        val back = runCatching { channel.receive(NearbyChoice.serializer()) }.getOrNull()
        if (back?.yes != true) throw NearbyProblem(NearbyFault.WrongCode)
        return NearbyLink(channel, answer) to secretOf(key)
    }

    suspend fun answerCode(
        pipe: NearbyPipe,
        me: NearbySelf,
        asked: NearbyHello,
        pin: Int,
    ): Pair<NearbyLink, ByteArray> {
        val keys = NearbyKeys.make()
        val myKey = base64(keys.public)
        val mine = nonce()
        pipe.sendPlain(NearbyHello.serializer(), hello(HelloMode.Code, me, key = myKey, nonce = mine))
        val talk = Transcript(asked.key ?: throw NearbyProblem(NearbyFault.Broken), myKey, asked.nonce ?: "", mine)
        val key = codeKey(keys, talk, asked.key, pin)
        val channel = NearbyChannel(pipe, key, opener = false)
        val first = runCatching { channel.receive(NearbyChoice.serializer()) }.getOrNull()
        if (first?.yes != true) throw NearbyProblem(NearbyFault.WrongCode)
        channel.send(NearbyChoice.serializer(), NearbyChoice(true))
        return NearbyLink(channel, asked) to secretOf(key)
    }

    // Tells a device that asked why this one does not go on, and closes.
    suspend fun refuse(pipe: NearbyPipe, me: NearbySelf, mode: String) {
        quietly { pipe.sendPlain(NearbyHello.serializer(), hello(mode, me)) }
        pipe.close()
    }

    private fun hello(
        mode: String,
        me: NearbySelf,
        key: String? = null,
        nonce: String? = null,
        commit: String? = null,
    ) = NearbyHello(mode, me.id, me.name, me.type, NearbyVersion, key, nonce, commit)

    // The answer of the other device, or the reason it gave for not going on.
    private fun answered(answer: NearbyHello, mode: String): NearbyHello {
        if (answer.version != NearbyVersion) throw NearbyProblem(NearbyFault.Version)
        return when (answer.mode) {
            mode -> answer
            HelloMode.Unknown -> throw NearbyProblem(NearbyFault.Forgotten)
            HelloMode.Closed -> throw NearbyProblem(NearbyFault.Closed)
            HelloMode.Busy -> throw NearbyProblem(NearbyFault.Busy)
            else -> throw NearbyProblem(NearbyFault.Broken)
        }
    }

    private fun pending(
        pipe: NearbyPipe,
        keys: NearbyKeyPair,
        other: NearbyHello,
        talk: Transcript,
        opener: Boolean,
    ): NearbyPending {
        val theirKey = if (opener) talk.answerKey else talk.openerKey
        val shared = NearbyKeys.agree(keys.private, fromBase64(theirKey)) ?: throw NearbyProblem(NearbyFault.Broken)
        val key = SyncCrypto.hmac(shared, "sumizuri nearby pair key ${talk.text}".encodeToByteArray())
        val print = SyncCrypto.hmac(NumberKey, talk.text.encodeToByteArray())
        val value = (
            (print[0].toLong() and 0xff shl 24) or (print[1].toLong() and 0xff shl 16) or
                (print[2].toLong() and 0xff shl 8) or (print[3].toLong() and 0xff)
            ) % 1_000_000
        return NearbyPending(
            NearbyLink(NearbyChannel(pipe, key, opener), other),
            value.toString().padStart(6, '0'),
            secretOf(key),
        )
    }

    private fun codeKey(keys: NearbyKeyPair, talk: Transcript, theirKey: String?, pin: Int): ByteArray {
        val shared = NearbyKeys.agree(keys.private, fromBase64(theirKey)) ?: throw NearbyProblem(NearbyFault.Broken)
        val code = SyncCrypto.hmac(NumberKey, "sumizuri nearby code $pin".encodeToByteArray())
        return SyncCrypto.hmac(code, shared + talk.text.encodeToByteArray())
    }

    private fun sessionKey(secret: ByteArray, openerNonce: String, answerNonce: String): ByteArray =
        SyncCrypto.hmac(secret, "sumizuri nearby session $openerNonce $answerNonce".encodeToByteArray())

    private fun secretOf(key: ByteArray): ByteArray = SyncCrypto.hmac(key, "sumizuri nearby secret".encodeToByteArray())

    private fun commit(key: String, otherKey: String, nonce: String): String =
        base64(SyncCrypto.hmac(NumberKey, "commit $key $otherKey $nonce".encodeToByteArray()))

    private fun nonce(): String = base64(SyncCrypto.randomBytes(16))

    // The fixed key of the hashes that both sides work out the same way.
    private val NumberKey = "sumizuri nearby v1".encodeToByteArray()
}

// What both devices said in a pairing, in the same order on both sides.
private class Transcript(
    val openerKey: String,
    val answerKey: String,
    val openerNonce: String,
    val answerNonce: String,
) {
    val text: String get() = "$openerKey $answerKey $openerNonce $answerNonce"
}
