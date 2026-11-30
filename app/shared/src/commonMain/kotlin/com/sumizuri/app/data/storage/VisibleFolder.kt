package com.sumizuri.app.data.storage

import okio.Path

// The folder of the device the person sees in its files app, where the local files and the backups go, or null when the folder of the app is already in reach, as on Android and the desktop.
expect fun visibleFolder(): Path?
