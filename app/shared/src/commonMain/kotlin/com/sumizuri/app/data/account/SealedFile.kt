package com.sumizuri.app.data.account

import com.sumizuri.sync.core.SyncCrypto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.FileSystem
import okio.Path

// The field of a sealed file.
private const val SealedField = "sealed"

// A small file of JSON that belongs to the device. Where the system can, it is sealed with a key of the system. It is written to a second file first and moved over, so a crash never leaves half a file.
class SealedFile(private val file: Path, private val system: FileSystem = FileSystem.SYSTEM) {
    // What the file holds, or null when there is none or this system cannot open its seal.
    fun read(): String? = runCatching {
        if (!system.exists(file)) return null
        val text = system.read(file) { readUtf8() }
        val sealed = (Json.parseToJsonElement(text) as? JsonObject)?.get(SealedField)?.jsonPrimitive?.content
        if (sealed != null) DeviceSecret.open(SyncCrypto.fromBase64(sealed))?.decodeToString() else text
    }.getOrNull()

    fun write(text: String) {
        val sealed = DeviceSecret.seal(text.encodeToByteArray())
        val kept = sealed?.let { buildJsonObject { put(SealedField, SyncCrypto.base64(it)) }.toString() } ?: text
        val folder = file.parent!!
        system.createDirectories(folder)
        val temporary = folder / "${file.name}.tmp"
        system.write(temporary) { writeUtf8(kept) }
        DeviceSecret.keepPrivate(temporary.toString())
        system.atomicMove(temporary, file)
    }
}
