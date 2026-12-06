package com.sumizuri.app.data.nearby

import com.sumizuri.app.data.pair.VirtualNames
import com.sumizuri.app.data.pair.homeAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyAgreement

// How long a device may take to connect.
private const val ConnectMs = 8_000

// How long a connection may stay quiet, which covers a person who takes a while to allow a pairing.
private const val QuietMs = 150_000

// How often the waits look up to see whether they should stop.
private const val TickMs = 1_000

// The largest beacon read.
private const val BeaconBytes = 2048

actual val nearbySupported: Boolean = true

// Listens for devices on a free port, and for beacons on the shared port when no other app holds it.
actual fun openNearbyNet(): NearbyNet? = runCatching {
    val here = homeAddress() ?: return null
    val server = ServerSocket()
    server.bind(InetSocketAddress(0))
    server.soTimeout = TickMs
    val beacons = runCatching {
        DatagramSocket(null).apply {
            reuseAddress = true
            broadcast = true
            soTimeout = TickMs
            bind(InetSocketAddress(BeaconPort))
        }
    }.getOrNull()
    SocketNet(
        server,
        beacons ?: DatagramSocket().apply { broadcast = true },
        beacons != null,
        "$here:${server.localPort}",
    )
}.getOrNull()

private class SocketNet(
    private val server: ServerSocket,
    private val beacons: DatagramSocket,
    private val hears: Boolean,
    override val address: String,
) : NearbyNet {
    override val heard: Flow<HeardBeacon> = flow {
        if (!hears) return@flow
        val buffer = ByteArray(BeaconBytes)
        while (true) {
            currentCoroutineContext().ensureActive()
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                beacons.receive(packet)
            } catch (_: SocketTimeoutException) {
                continue
            } catch (error: SocketException) {
                // Closing the network ends the wait for a beacon, which is how listening stops.
                if (beacons.isClosed) return@flow else throw error
            }
            val host = packet.address?.hostAddress ?: continue
            emit(HeardBeacon(host, packet.data.copyOfRange(packet.offset, packet.offset + packet.length)))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun accept(): NearbyPipe = withContext(Dispatchers.IO) {
        var socket: Socket? = null
        while (socket == null) {
            ensureActive()
            socket = try {
                server.accept()
            } catch (_: SocketTimeoutException) {
                null
            }
        }
        SocketPipe(socket)
    }

    override suspend fun connect(address: String): NearbyPipe = withContext(Dispatchers.IO) {
        val socket = Socket()
        try {
            socket.connect(
                InetSocketAddress(address.substringBefore(':'), address.substringAfter(':').toInt()),
                ConnectMs,
            )
        } catch (error: Throwable) {
            socket.close()
            throw error
        }
        SocketPipe(socket)
    }

    override suspend fun announce(beacon: ByteArray, hosts: Collection<String>) = withContext(Dispatchers.IO) {
        for (target in (broadcastAddresses() + "255.255.255.255" + hosts).distinct()) {
            runCatching {
                beacons.send(DatagramPacket(beacon, beacon.size, InetAddress.getByName(target), BeaconPort))
            }
        }
    }

    override fun close() {
        runCatching { server.close() }
        runCatching { beacons.close() }
    }
}

// The broadcast address of each real network this device is on, such as 192.168.1.255.
private fun broadcastAddresses(): List<String> = runCatching {
    NetworkInterface
        .getNetworkInterfaces()
        .toList()
        .filter { face ->
            val name = (face.name + " " + face.displayName.orEmpty()).lowercase()
            face.isUp && !face.isLoopback && !face.isVirtual && VirtualNames.none { it in name }
        }.flatMap { face -> face.interfaceAddresses.mapNotNull { it.broadcast?.hostAddress } }
}.getOrDefault(emptyList())

// Frames on a socket, each its length in four bytes and then its bytes.
private class SocketPipe(private val socket: Socket) : NearbyPipe {
    override val host: String = socket.inetAddress?.hostAddress.orEmpty()
    private val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
    private val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
    private val writing = Mutex()

    init {
        socket.soTimeout = QuietMs
        socket.tcpNoDelay = true
        socket.keepAlive = true
    }

    override suspend fun send(frame: ByteArray) = writing.withLock {
        withContext(Dispatchers.IO) {
            output.writeInt(frame.size)
            output.write(frame)
            output.flush()
        }
    }

    override suspend fun receive(max: Int): ByteArray = withContext(Dispatchers.IO) {
        val size = input.readInt()
        if (size !in 0..max) throw NearbyProblem(NearbyFault.Broken)
        ByteArray(size).also { input.readFully(it) }
    }

    override fun close() {
        runCatching { socket.close() }
    }
}

actual object NearbyKeys {
    actual fun make(): NearbyKeyPair {
        val maker = KeyPairGenerator.getInstance("EC")
        maker.initialize(ECGenParameterSpec("secp256r1"))
        val pair = maker.generateKeyPair()
        return NearbyKeyPair(pair.private.encoded, pair.public.encoded)
    }

    actual fun agree(private: ByteArray, otherPublic: ByteArray): ByteArray? = runCatching {
        val factory = KeyFactory.getInstance("EC")
        val mine = factory.generatePrivate(PKCS8EncodedKeySpec(private))
        val theirs = factory.generatePublic(X509EncodedKeySpec(otherPublic))
        KeyAgreement
            .getInstance("ECDH")
            .apply {
                init(mine)
                doPhase(theirs, true)
            }.generateSecret()
    }.getOrNull()
}
