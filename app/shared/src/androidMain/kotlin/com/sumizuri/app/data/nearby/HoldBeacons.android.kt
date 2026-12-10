package com.sumizuri.app.data.nearby

import android.content.Context
import android.net.wifi.WifiManager
import com.sumizuri.app.AndroidApp
import com.sumizuri.app.core.quietly

// A phone drops broadcasts on wireless networks to save power unless an app holds this lock, so it is held only while nearby devices are looked for.
actual fun holdBeacons(): () -> Unit {
    val wifi = AndroidApp.context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return {}
    val lock = runCatching {
        wifi.createMulticastLock("sumizuri-nearby").apply {
            setReferenceCounted(false)
            acquire()
        }
    }.getOrNull() ?: return {}
    return { quietly { lock.release() } }
}
