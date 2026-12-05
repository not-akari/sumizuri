package com.sumizuri.app.ui.kit.image

import coil3.PlatformContext
import coil3.SingletonImageLoader

// Lets go of the covers kept in memory, which come back from the disk when they are shown again.
fun forgetCoversInMemory() {
    SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache?.clear()
}
