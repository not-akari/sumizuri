package com.sumizuri.app.data.nearby

import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.account.DeviceSecret
import com.sumizuri.sync.core.DeviceType
import com.sumizuri.sync.core.SyncCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.FileSystem
import okio.Path

// A device this one paired with: who it is, the secret only the two hold, where it was last heard, and how the last sync with it went.
@Serializable
data class PairedDevice(
    val id: String,
    val name: String,
    val type: DeviceType,
    val secret: String,
    val pairedAt: Long,
    val address: String? = null,
    val lastSyncAt: Long? = null,
    // The titles the last sync changed here and on the other device.
    val changedHere: Int = 0,
    val changedThere: Int = 0,
    val lastProblem: NearbyFault? = null,
    val lastProblemAt: Long? = null,
    // The profile that was open on the other device.
    val profile: String? = null,
    // Set once the person gives the device a name of their own, which the name it calls itself then no longer replaces.
    val renamed: Boolean = false,
)

// What this device keeps about nearby sync: its own id, the devices it paired with, and whether paired devices sync by themselves.
@Serializable
data class NearbyBook(val selfId: String = "", val devices: List<PairedDevice> = emptyList(), val auto: Boolean = true)

// The field of a sealed file.
private const val SealedField = "sealed"

// Keeps the book in a small file beside the profiles, since pairing belongs to the device and not to one profile. Where the system can, it is sealed with a key of the system, as the secrets of the pairings are in it.
class NearbyStore(private val file: Path, private val system: FileSystem = FileSystem.SYSTEM) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val lock = Mutex()
    private val mutable = MutableStateFlow(settled(load()))
    val book: StateFlow<NearbyBook> = mutable

    suspend fun update(change: (NearbyBook) -> NearbyBook) = lock.withLock {
        val next = change(mutable.value)
        if (next == mutable.value) return@withLock
        mutable.value = next
        runCatching { write(next) }
    }

    // Changes one paired device, when it is still paired.
    suspend fun device(id: String, change: (PairedDevice) -> PairedDevice) = update { book ->
        book.copy(devices = book.devices.map { if (it.id == id) change(it) else it })
    }

    // A book with an id for this device, which is made once and kept.
    private fun settled(book: NearbyBook?): NearbyBook {
        if (book != null && book.selfId.isNotEmpty()) return book
        val made = (book ?: NearbyBook()).copy(selfId = idOf(SyncCrypto.randomBytes(12)))
        quietly { write(made) }
        return made
    }

    private fun load(): NearbyBook? = runCatching {
        if (!system.exists(file)) return null
        val text = system.read(file) { readUtf8() }
        val sealed = (json.parseToJsonElement(text) as? JsonObject)?.get(SealedField)?.jsonPrimitive?.content
        val plain = if (sealed != null) DeviceSecret.open(SyncCrypto.fromBase64(sealed))?.decodeToString() else text
        plain?.let { json.decodeFromString(NearbyBook.serializer(), it) }
    }.getOrNull()

    private fun write(book: NearbyBook) {
        val plain = json.encodeToString(NearbyBook.serializer(), book)
        val sealed = DeviceSecret.seal(plain.encodeToByteArray())
        val text = sealed?.let { buildJsonObject { put(SealedField, SyncCrypto.base64(it)) }.toString() } ?: plain
        file.parent?.let { system.createDirectories(it) }
        val temporary = file.parent!! / "${file.name}.tmp"
        system.write(temporary) { writeUtf8(text) }
        DeviceSecret.keepPrivate(temporary.toString())
        system.atomicMove(temporary, file)
    }
}

// An id made of letters, digits, dashes and underscores only, so it can be part of a file name.
internal fun idOf(bytes: ByteArray): String = SyncCrypto
    .base64(bytes)
    .replace('+', '-')
    .replace('/', '_')
    .trimEnd('=')
