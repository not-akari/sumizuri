package com.sumizuri.app.ui.kit.image

import coil3.PlatformContext
import com.sumizuri.app.core.perf.memoryUse
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

// An iPhone keeps the share it had, as some still have little memory.
actual fun coverMemoryBaseMb(context: PlatformContext): Int = memoryUse().maxMb

// The temporary folder of an iPhone may be emptied while the app is closed, which made covers come down again, so the picture caches go to the cache folder of the app.
actual fun imageCacheRoot(): Path =
    (NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String)?.toPath()
        ?: FileSystem.SYSTEM_TEMPORARY_DIRECTORY
