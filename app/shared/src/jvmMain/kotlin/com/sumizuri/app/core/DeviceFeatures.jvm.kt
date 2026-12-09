package com.sumizuri.app.core

// A computer window has no system bars, no screen turn and no volume keys, and it is left to its own sleep.
actual object DeviceFeatures {
    actual val systemBars: Boolean = false
    actual val screenTurn: Boolean = false
    actual val keepAwake: Boolean = false
    actual val volumeKeys: Boolean = false
    actual val touch: Boolean = false
}
