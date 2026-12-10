package com.sumizuri.app.data.nearby

import com.sumizuri.app.core.quietly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

// How long each person has to allow a pairing.
private val AllowWait = 120.seconds

// How long a device that connected may take to say who it is.
private val HelloWait = 15.seconds

// Pairs with a device in the list, which shows both people the same number to allow.
fun NearbyHub.pairWith(peer: NearbyPeer) {
    pairJob?.cancel()
    mutablePairing.value = NearbyPairing(peer.name, peer.type, incoming = false, stage = PairStage.Connecting)
    pairJob = launch {
        val net = net.value ?: return@launch pairingFailed(NearbyFault.Unreachable)
        if (!session.tryLock()) return@launch pairingFailed(NearbyFault.Busy)
        try {
            val pipe = net.connect(peer.address)
            try {
                val pending = NearbyHandshake.openPair(pipe, self())
                allow(pending, incoming = false)
                saveDevice(pending.link.peer, pending.secret, peer.address)
                mutablePairing.update { it?.copy(stage = PairStage.Paired) }
                firstSync(pending.link, asker = true)
            } finally {
                pipe.close()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            pairingFailed(faultOf(error, "pairing with ${peer.name}"))
        } finally {
            session.unlock()
        }
    }
}

// Pairs with the device of a code typed or read from a QR code. Gives false when the code is not one.
fun NearbyHub.useCode(text: String): Boolean {
    val code = NearbyCode.read(text) ?: return false
    pairJob?.cancel()
    mutablePairing.value =
        NearbyPairing(
            code.address.substringBefore(':'),
            null,
            incoming = false,
            stage = PairStage.Connecting,
            byCode = true,
        )
    pairJob = launch {
        // The page may have only just opened from the link, so the network gets a moment to start.
        val net = withTimeoutOrNull(10.seconds) { net.filterNotNull().first() }
            ?: return@launch pairingFailed(NearbyFault.Unreachable)
        if (!session.tryLock()) return@launch pairingFailed(NearbyFault.Busy)
        try {
            val pipe = net.connect(code.address)
            try {
                val (link, secret) = NearbyHandshake.openCode(pipe, self(), code.pin)
                saveDevice(link.peer, secret, code.address)
                mutablePairing.value =
                    NearbyPairing(link.peer.name.take(64), link.peer.type, false, PairStage.Paired, byCode = true)
                firstSync(link, asker = true)
            } finally {
                pipe.close()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            pairingFailed(faultOf(error, "pairing by code"))
        } finally {
            session.unlock()
        }
    }
    return true
}

// Shows a code for another device to type or scan, with a fresh number.
fun NearbyHub.showCode() {
    val address = net.value?.address ?: return
    mutableShown.value = NearbyCode.make(address)?.let { ShownCode(it) }
}

fun NearbyHub.hideCode() {
    mutableShown.value = null
}

// This person allowed the pairing on the screen, or said no.
fun NearbyHub.decide(yes: Boolean) {
    decision?.complete(yes)
}

// Closes the window of the pairing, which says no to one that still waits.
fun NearbyHub.closePairing() {
    decision?.complete(false)
    if (pairing.value?.stage == PairStage.Connecting) pairJob?.cancel()
    mutablePairing.value = null
}

// Answers a device that connected: a paired one syncs, a new one pairs by number while the page is open, and one with the code this device shows pairs by code.
internal suspend fun NearbyHub.serve(pipe: NearbyPipe) {
    try {
        val hello = withTimeoutOrNull(HelloWait) { pipe.receivePlain(NearbyHello.serializer()) } ?: return
        val me = self()
        if (hello.version != NearbyVersion) return NearbyHandshake.refuse(pipe, me, HelloMode.Closed)
        if (!session.tryLock()) return NearbyHandshake.refuse(pipe, me, HelloMode.Busy)
        try {
            when (hello.mode) {
                HelloMode.Known -> {
                    val device = book.value.devices.firstOrNull { it.id == hello.id }
                        ?: return NearbyHandshake.refuse(pipe, me, HelloMode.Unknown)
                    try {
                        syncOver(
                            NearbyHandshake.answerKnown(pipe, me, hello, fromBase64(device.secret)),
                            device.id,
                            asker = false,
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        failed(device.id, faultOf(error, "sync with ${device.name}"))
                    }
                }

                HelloMode.Pair -> if (pageOpen) {
                    answerPairing(
                        pipe,
                        me,
                        hello,
                    )
                } else {
                    NearbyHandshake.refuse(pipe, me, HelloMode.Closed)
                }

                HelloMode.Code -> {
                    val shown = mutableShown.value
                    if (shown == null ||
                        shown.spent
                    ) {
                        NearbyHandshake.refuse(pipe, me, HelloMode.Closed)
                    } else {
                        answerCode(pipe, me, hello, shown)
                    }
                }

                else -> pipe.close()
            }
        } finally {
            session.unlock()
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        faultOf(error, "a connection from ${pipe.host}")
    } finally {
        pipe.close()
    }
}

private suspend fun NearbyHub.answerPairing(pipe: NearbyPipe, me: NearbySelf, hello: NearbyHello) {
    mutablePairing.value = NearbyPairing(hello.name.take(64), hello.type, incoming = true, stage = PairStage.Connecting)
    val link = try {
        val pending = NearbyHandshake.answerPair(pipe, me, hello)
        allow(pending, incoming = true)
        saveDevice(hello, pending.secret, peers.value[hello.id]?.address)
        mutablePairing.update { it?.copy(stage = PairStage.Paired) }
        pending.link
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        return pairingFailed(faultOf(error, "pairing with ${hello.name}"))
    }
    firstSync(link, asker = false)
}

private suspend fun NearbyHub.answerCode(pipe: NearbyPipe, me: NearbySelf, hello: NearbyHello, shown: ShownCode) {
    val (link, secret) = try {
        NearbyHandshake.answerCode(pipe, me, hello, shown.code.pin)
    } catch (error: Throwable) {
        // A wrong code stops this one, so nobody can try code after code. The person shows a new one to try again.
        if ((error as? NearbyProblem)?.fault == NearbyFault.WrongCode) mutableShown.value = shown.copy(spent = true)
        throw error
    }
    mutableShown.value = null
    saveDevice(hello, secret, peers.value[hello.id]?.address)
    mutablePairing.value =
        NearbyPairing(hello.name.take(64), hello.type, incoming = true, stage = PairStage.Paired, byCode = true)
    firstSync(link, asker = false)
}

// Shows both people the number and waits for both to allow it. A device that says no ends the wait on the other at once.
private suspend fun NearbyHub.allow(pending: NearbyPending, incoming: Boolean) {
    val channel = pending.link.channel
    val mine = CompletableDeferred<Boolean>()
    val theirs = CompletableDeferred<Boolean>()
    decision = mine
    mutablePairing.value = NearbyPairing(
        pending.link.peer.name
            .take(64),
        pending.link.peer.type,
        incoming,
        PairStage.Confirm,
        pending.number,
    )
    val reader = launch {
        val yes = runCatching { channel.receive(NearbyChoice.serializer()).yes }.getOrDefault(false)
        theirs.complete(yes)
        if (!yes) mine.complete(false)
    }
    try {
        val yes = withTimeoutOrNull(AllowWait) { mine.await() } ?: false
        decision = null
        quietly { channel.send(NearbyChoice.serializer(), NearbyChoice(yes)) }
        if (!yes) throw NearbyProblem(NearbyFault.Refused)
        mutablePairing.update { it?.copy(stage = PairStage.Waiting) }
        if (withTimeoutOrNull(AllowWait) { theirs.await() } != true) throw NearbyProblem(NearbyFault.Refused)
    } catch (error: Throwable) {
        channel.close()
        reader.cancel()
        throw error
    } finally {
        decision = null
    }
}

// The first sync right after a pairing. A failure shows on the row of the device, as the pairing itself went through.
private suspend fun NearbyHub.firstSync(link: NearbyLink, asker: Boolean) {
    try {
        syncOver(link, link.peer.id, asker)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        failed(link.peer.id, faultOf(error, "the first sync with ${link.peer.name}"))
    }
}

// A pairing the person already closed stays closed, so their own no or a page they left never comes back as a failure.
private fun NearbyHub.pairingFailed(fault: NearbyFault) {
    mutablePairing.update { it?.copy(stage = PairStage.Failed, fault = fault) }
}
