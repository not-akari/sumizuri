package com.sumizuri.app.ui.kit.image

import coil3.PlatformContext
import okio.Path

// The memory, in megabytes, that the share of the cover cache is taken from. Where covers are kept on the graphics side and not in the heap of the app, this is more than the heap.
expect fun coverMemoryBaseMb(context: PlatformContext): Int

// The folder the disk caches of pictures live in, which the system may clear when space runs low.
expect fun imageCacheRoot(): Path
