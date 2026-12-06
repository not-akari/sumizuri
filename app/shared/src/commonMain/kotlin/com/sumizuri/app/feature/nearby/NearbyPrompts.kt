package com.sumizuri.app.feature.nearby

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.sumizuri.app.data.nearby.nearbySupported
import com.sumizuri.app.data.nearby.useCode
import com.sumizuri.app.data.profile.LocalProfiles
import com.sumizuri.app.feature.settings.SettingsTarget
import com.sumizuri.app.navigation.AppLinks
import kotlinx.coroutines.awaitCancellation

// Tells nearby sync while the app is on screen, which is when paired devices sync by themselves, and opens the page of nearby devices for a code the camera opened in the app, pairing with its device at once.
@Composable
internal fun NearbyPrompts(onOpenSettings: (SettingsTarget) -> Unit) {
    if (!nearbySupported) return
    val hub = LocalProfiles.current.nearby
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(hub, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            hub.setInFront(true)
            try {
                awaitCancellation()
            } finally {
                hub.setInFront(false)
            }
        }
    }
    val code by AppLinks.nearbyCode.collectAsStateWithLifecycle()
    LaunchedEffect(code) {
        val link = code ?: return@LaunchedEffect
        AppLinks.nearbyTaken()
        onOpenSettings(SettingsTarget.Nearby)
        hub.useCode(link)
    }
}
