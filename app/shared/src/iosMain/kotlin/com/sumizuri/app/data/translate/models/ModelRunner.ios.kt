package com.sumizuri.app.data.translate.models

import okio.Path

// The library that runs the models is not in the app for iPhone yet, so what needs them stays hidden there.
actual val CanRunModels: Boolean = false

actual fun openModelRunner(folder: Path): ModelRunner = error("The models do not run on this device")
