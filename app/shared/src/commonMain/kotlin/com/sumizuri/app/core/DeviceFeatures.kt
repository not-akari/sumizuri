package com.sumizuri.app.core

// What this kind of device can do, so the settings hide the ones that would do nothing here.
expect object DeviceFeatures {
    // The reader can hide the status and gesture bars of the system.
    val systemBars: Boolean

    // The reader can hold the screen upright or sideways.
    val screenTurn: Boolean

    // The reader can keep the screen from going dark.
    val keepAwake: Boolean

    // The volume keys can turn pages.
    val volumeKeys: Boolean

    // Fingers are the main way in, so swipes, double taps and holds have settings.
    val touch: Boolean
}
