package com.sumizuri.app.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.playback.holdLandscape
import com.sumizuri.app.playback.landscapeLockable
import kotlinx.coroutines.launch

// Whether the screen is held on its side for videos, and the press of the button that changes it.
internal class LandscapeLock(val held: Boolean, val onToggle: () -> Unit)

// The hold of the screen on its side, where the player offers it. The choice is kept for the next videos, and leaving the player lets the screen turn freely again.
@Composable
internal fun rememberLandscapeLock(): LandscapeLock? {
    if (!landscapeLockable) return null
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val held by remember(container) { container.settings.flag(SettingKey.PlayerLandscapeLock, false) }
        .collectAsStateWithLifecycle(false)
    DisposableEffect(held) {
        holdLandscape(held)
        onDispose { holdLandscape(false) }
    }
    return LandscapeLock(held) { scope.launch { container.settings.setFlag(SettingKey.PlayerLandscapeLock, !held) } }
}
