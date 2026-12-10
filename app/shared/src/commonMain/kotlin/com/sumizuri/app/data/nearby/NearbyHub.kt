package com.sumizuri.app.data.nearby

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.account.SyncWhy
import com.sumizuri.app.data.account.thisDevice
import com.sumizuri.app.data.pair.isHomeAddress
import com.sumizuri.app.data.text.nowMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

// How often a device sends its beacon while its page of nearby devices is open, and while it only waits for paired devices.
private const val OpenBeaconMs = 2_000L
private const val QuietBeaconMs = 20_000L

// How many beacons of an open page go by between two that also go to each address around.
private const val SweepEvery = 5

// How long a device stays in the list after its last beacon, by how often it sends them.
private const val OpenStaleMs = 8_000L
private const val QuietStaleMs = 50_000L

// Paired devices that both have the app open sync this often by themselves.
private const val AutoEveryMs = 5 * 60_000L

// A sync that failed by itself waits this long before it is tried again.
private const val AutoRetryMs = 2 * 60_000L

// Syncs with devices on the same home network with no server. It runs only while the app is on screen, when the page of nearby devices is open, where new devices can pair, or when paired devices sync by themselves. One connection runs at a time.
class NearbyHub(
    private val store: NearbyStore,
    private val containers: StateFlow<AppContainer>,
    private val profileName: () -> String,
) {
    // A failure no part caught is written to the log and never ends the app.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, error -> AppLog.error("nearby", "nearby sync stopped on an error", error) },
    )
    val book: StateFlow<NearbyBook> = store.book

    private val heardPeers = MutableStateFlow<Map<String, NearbyPeer>>(emptyMap())

    // The devices heard on the network now, by id.
    val peers: StateFlow<Map<String, NearbyPeer>> = heardPeers
    private val mutableStatus = MutableStateFlow(if (nearbySupported) NearbyStatus.Off else NearbyStatus.Unsupported)
    val status: StateFlow<NearbyStatus> = mutableStatus
    internal val mutablePairing = MutableStateFlow<NearbyPairing?>(null)

    // The pairing that runs, for the window that shows its number.
    val pairing: StateFlow<NearbyPairing?> = mutablePairing
    internal val mutableRuns = MutableStateFlow<Map<String, PeerRun>>(emptyMap())

    // How the sync with each paired device went while the app was open, by id.
    val runs: StateFlow<Map<String, PeerRun>> = mutableRuns
    internal val mutableShown = MutableStateFlow<ShownCode?>(null)

    // The code this device shows, while it shows one.
    val shown: StateFlow<ShownCode?> = mutableShown
    private val pages = MutableStateFlow(0)
    private val front = MutableStateFlow(false)
    internal val net = MutableStateFlow<NearbyNet?>(null)
    internal val session = Mutex()
    internal var decision: CompletableDeferred<Boolean>? = null
    internal var pairJob: Job? = null

    init {
        scope.launch {
            combine(pages, front, store.book) { open, inFront, book ->
                nearbySupported && inFront && (open > 0 || (book.auto && book.devices.isNotEmpty()))
            }.distinctUntilChanged().collectLatest { on -> if (on) run() }
        }
    }

    // The page of nearby devices is open, which lets new devices pair. Gives what to call once it closes.
    fun pageOpened(): () -> Unit {
        pages.update { it + 1 }
        return {
            pages.update { it - 1 }
            // The code and a pairing that waits for this person go with the page, as nobody sees them any more.
            if (pages.value == 0) {
                mutableShown.value = null
                decision?.complete(false)
            }
        }
    }

    // Whether the app is in front, which is when paired devices sync by themselves.
    fun setInFront(on: Boolean) {
        front.value = on
    }

    internal val pageOpen: Boolean get() = pages.value > 0

    internal fun self(): NearbySelf = thisDevice().let { NearbySelf(book.value.selfId, it.name, it.type) }

    private suspend fun run() {
        while (true) {
            val opened = withContext(Dispatchers.IO) { openNearbyNet() }
            if (opened == null) {
                mutableStatus.value = NearbyStatus.NoNetwork
                delay(5.seconds)
                continue
            }
            val release = holdBeacons()
            net.value = opened
            mutableStatus.value = NearbyStatus.Looking
            AppLog.info("nearby", "looking for nearby devices at ${opened.address}")
            try {
                supervisorScope {
                    launch { acceptAll(opened) }
                    launch { opened.heard.collect { heard(opened, it) } }
                    launch { beacons(opened) }
                    launch { prune() }
                    launch { autoSyncs() }
                    try {
                        awaitCancellation()
                    } finally {
                        opened.close()
                    }
                }
            } finally {
                net.value = null
                release()
                heardPeers.value = emptyMap()
                mutableStatus.value = NearbyStatus.Off
                mutableShown.value = null
            }
        }
    }

    private suspend fun beacons(net: NearbyNet) {
        var round = 0
        var wasOpen = false
        while (true) {
            val open = pageOpen
            // While the page is open the beacon also goes to each address around, now and then, for routers that drop broadcasts between phones.
            round = if (open && !wasOpen) 0 else round + 1
            wasOpen = open
            val sweep = open && round % SweepEvery == 0
            quietly { net.announce(beacon(net), if (sweep) knownHosts() + net.neighbors else knownHosts()) }
            // A page that opens or closes sends a beacon at once, so the other devices see the change.
            withTimeoutOrNull(if (open) OpenBeaconMs else QuietBeaconMs) { pages.first { (it > 0) != open } }
        }
    }

    private fun beacon(net: NearbyNet): ByteArray {
        val me = self()
        val port = net.address.substringAfter(':').toInt()
        return NearbyJson
            .encodeToString(
                NearbyBeacon.serializer(),
                NearbyBeacon(id = me.id, name = me.name, type = me.type, port = port, open = pageOpen),
            ).encodeToByteArray()
    }

    private fun knownHosts(): List<String> = book.value.devices.mapNotNull { it.address?.substringBefore(':') }

    private suspend fun heard(net: NearbyNet, heard: HeardBeacon) {
        val beacon =
            runCatching {
                NearbyJson.decodeFromString(
                    NearbyBeacon.serializer(),
                    heard.bytes.decodeToString(),
                )
            }.getOrNull()
                ?: return
        if (beacon.app != BeaconApp || beacon.version != NearbyVersion || beacon.id == book.value.selfId) return
        val address = "${heard.host}:${beacon.port}"
        if (!isHomeAddress(address)) return
        val now = nowMillis()
        val was = heardPeers.value[beacon.id]
        if (was == null) AppLog.info("nearby", "heard a ${beacon.type} device at $address")
        heardPeers.update {
            it + (beacon.id to NearbyPeer(beacon.id, beacon.name.take(64), beacon.type, address, beacon.open, now))
        }
        val paired = book.value.devices.firstOrNull { it.id == beacon.id }
        if (paired != null && (paired.address != address || (!paired.renamed && paired.name != beacon.name.take(64)))) {
            store.device(
                beacon.id,
            ) { it.copy(address = address, name = if (it.renamed) it.name else beacon.name.take(64)) }
        }
        // A device heard for the first time gets a beacon straight back, so it sees this one at once, and a paired one syncs.
        if (was == null || was.open != beacon.open) quietly { net.announce(beacon(net), listOf(heard.host)) }
        if (was == null && paired != null) autoSync(beacon.id, fresh = true)
    }

    private suspend fun prune() {
        while (true) {
            delay(2.seconds)
            val now = nowMillis()
            heardPeers.update { all ->
                all.filterValues { now - it.heardAt < if (it.open) OpenStaleMs else QuietStaleMs }
            }
        }
    }

    private suspend fun autoSyncs() {
        while (true) {
            delay(60.seconds)
            for (id in heardPeers.value.keys) autoSync(id, fresh = false)
        }
    }

    // Syncs with a paired device by itself when it is due. Of two devices only the one with the lower id starts, so they never both start at once.
    private fun autoSync(id: String, fresh: Boolean) {
        val book = book.value
        val device = book.devices.firstOrNull { it.id == id } ?: return
        if (!book.auto || book.selfId > id || mutableRuns.value[id] == PeerRun.Syncing) return
        val now = nowMillis()
        if (device.lastProblemAt?.let { now - it < AutoRetryMs } == true) return
        val due = fresh || device.lastSyncAt == null || now - device.lastSyncAt > AutoEveryMs
        if (due) scope.launch { syncWith(id) }
    }

    // Syncs with a paired device now.
    fun syncNow(id: String) {
        scope.launch { syncWith(id) }
    }

    // Syncs with every paired device heard now.
    fun syncAll() {
        for (id in heardPeers.value.keys) if (book.value.devices.any { it.id == id }) syncNow(id)
    }

    private suspend fun syncWith(id: String) {
        val device = book.value.devices.firstOrNull { it.id == id } ?: return
        val address = heardPeers.value[id]?.address ?: device.address
        val net = net.value
        if (address == null || net == null) return failed(id, NearbyFault.Unreachable)
        if (!session.tryLock()) return
        try {
            mutableRuns.update { it + (id to PeerRun.Syncing) }
            val pipe = net.connect(address)
            try {
                val link = NearbyHandshake.openKnown(pipe, self(), fromBase64(device.secret))
                syncOver(link, id, asker = true)
            } finally {
                pipe.close()
            }
        } catch (error: CancellationException) {
            mutableRuns.update { it - id }
            throw error
        } catch (error: Throwable) {
            failed(id, faultOf(error, "sync with ${device.name}"))
        } finally {
            session.unlock()
        }
    }

    // Runs one sync over a link that went through, and keeps how it went.
    internal suspend fun syncOver(link: NearbyLink, id: String, asker: Boolean) {
        val container = containers.value
        val exchange = NearbyExchange(container, profileName())
        mutableRuns.update { it + (id to PeerRun.Syncing) }
        val started = nowMillis()
        val result = if (asker) exchange.ask(link.channel, id) else exchange.answer(link.channel, id)
        val at = nowMillis()
        mutableRuns.update { it + (id to PeerRun.Done(result, at)) }
        store.device(id) {
            it.copy(
                name = if (it.renamed) {
                    it.name
                } else {
                    link.peer.name
                        .take(64)
                        .ifEmpty { it.name }
                },
                lastSyncAt = at,
                changedHere = if (result.skipped) it.changedHere else result.here.titleCount,
                changedThere = if (result.skipped) it.changedThere else result.there,
                lastProblem = null,
                lastProblemAt = null,
                profile = result.profile.ifEmpty { null },
            )
        }
        AppLog.info(
            "nearby",
            if (result.skipped) {
                "synced with ${link.peer.name}, nothing changed on either side"
            } else {
                "synced with ${link.peer.name} in ${at - started} ms, ${result.here.titleCount} titles changed here, ${result.there} there"
            },
        )
        // What came from the other device goes on to the server too.
        if (!result.here.empty && container.librarySync.ready()) {
            scope.launch { quietly { container.librarySync.syncAuto(SyncWhy.OtherDevice) } }
        }
    }

    internal suspend fun failed(id: String, fault: NearbyFault) {
        mutableRuns.update { it + (id to PeerRun.Failed(fault)) }
        store.device(id) { it.copy(lastProblem = fault, lastProblemAt = nowMillis()) }
    }

    // Forgets a paired device, with what this profile agreed on with it. That device is told it was forgotten the next time it connects.
    fun forget(id: String) {
        scope.launch {
            store.update { book -> book.copy(devices = book.devices.filter { it.id != id }) }
            NearbyExchange(containers.value, profileName()).forget(id)
            mutableRuns.update { it - id }
        }
    }

    fun rename(id: String, name: String) {
        val clean = name.trim().take(64).ifEmpty { return }
        scope.launch { store.device(id) { it.copy(name = clean, renamed = true) } }
    }

    fun setAuto(on: Boolean) {
        scope.launch { store.update { it.copy(auto = on) } }
    }

    internal fun launch(block: suspend () -> Unit): Job = scope.launch { block() }

    private suspend fun acceptAll(net: NearbyNet) = supervisorScope {
        while (true) {
            val pipe = try {
                net.accept()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                delay(1.seconds)
                continue
            }
            launch { serve(pipe) }
        }
    }

    internal suspend fun saveDevice(peer: NearbyHello, secret: ByteArray, address: String?) {
        val device = PairedDevice(peer.id, peer.name.take(64), peer.type, base64(secret), nowMillis(), address)
        store.update { book -> book.copy(devices = book.devices.filter { it.id != peer.id } + device) }
        AppLog.info("nearby", "paired with ${device.name}")
    }
}

// The reason a connection went wrong, where anything that is not one of ours means the device could not be reached or went away.
internal fun faultOf(error: Throwable, what: String): NearbyFault {
    val fault = (error as? NearbyProblem)?.fault ?: NearbyFault.Unreachable
    AppLog.warn("nearby", "$what failed, ${fault.name}: ${error.message}")
    return fault
}
