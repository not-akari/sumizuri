package com.sumizuri.app.data.storage.places

import okio.Path
import java.io.File

actual fun keepTime(from: Path, to: Path) {
    val time = PlaceFiles.metadataOrNull(from)?.lastModifiedAtMillis ?: return
    File(to.toString()).setLastModified(time)
}
