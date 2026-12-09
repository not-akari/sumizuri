package com.sumizuri.app.core

// The view controller that would hide the bars and hold the screen turn is not written yet, and iOS gives apps no volume keys.
actual object DeviceFeatures {
    actual val systemBars: Boolean = false
    actual val screenTurn: Boolean = false
    actual val keepAwake: Boolean = true
    actual val volumeKeys: Boolean = false
    actual val touch: Boolean = true
}
