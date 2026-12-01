package com.sumizuri.app.data.account

import com.sumizuri.app.data.backup.BackupPart
import com.sumizuri.app.data.backup.BackupWriter
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.FileSystem
import okio.Path

private val json = Json { ignoreUnknownKeys = true }

// A profile as a backup, with sources and settings when they sync. Sign ins never go.
internal suspend fun packLibrary(writer: BackupWriter, withSources: Boolean, withSettings: Boolean): String {
    val parts = buildSet {
        if (withSources) addAll(listOf(BackupPart.Sources, BackupPart.SourceSettings))
        if (withSettings) add(BackupPart.Settings)
    }
    return Buffer().also { writer.write(it, parts, { _, _ -> }, { false }) }.readUtf8()
}

// A short print of the packed library that leaves out the time it was packed, so the same library always gives the same print. It is worked out over the text as it is, so no copy of a large library is made.
internal fun printOf(text: String): Long {
    val at = text.indexOf("\"createdAt\"")
    val until = if (at < 0) -1 else text.indexOf('"', text.indexOf('"', text.indexOf(':', at)) + 1)
    var hash = -3750763034362895579L
    for (i in text.indices) {
        if (i in at..until) continue
        hash = (hash xor text[i].code.toLong()) * 1099511628211L
    }
    return hash
}

// What this device and the server agreed on in the older way of syncing, or nothing when it is not there or cannot be read.
internal fun readOldBase(path: Path): SyncState = runCatching {
    if (!FileSystem.SYSTEM.exists(
            path,
        )
    ) {
        SyncState()
    } else {
        json.decodeFromString(
            SyncState.serializer(),
            FileSystem.SYSTEM.read(path) {
                readUtf8()
            },
        )
    }
}.getOrElse { SyncState() }
