package com.sumizuri.app.ui.kit.image

import coil3.PlatformContext
import com.sumizuri.app.core.perf.memoryUse
import okio.FileSystem
import okio.Path

// A computer keeps covers in the heap, so the share is of the heap.
actual fun coverMemoryBaseMb(context: PlatformContext): Int = memoryUse().maxMb

// A computer keeps the picture caches in its temporary folder, as before.
actual fun imageCacheRoot(): Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY
