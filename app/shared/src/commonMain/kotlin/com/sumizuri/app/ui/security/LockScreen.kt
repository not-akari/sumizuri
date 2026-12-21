package com.sumizuri.app.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.sumizuri.app.data.profile.PinAnswer
import com.sumizuri.app.data.profile.ProfileLock
import com.sumizuri.app.data.security.AppLock
import com.sumizuri.app.data.security.DeviceUnlock
import com.sumizuri.app.data.security.LockPrefs
import com.sumizuri.app.data.security.SecureScreen
import com.sumizuri.app.data.settings.ReaderSettingsRepository
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.lock_prompt
import com.sumizuri.app.shared.resources.lock_title
import com.sumizuri.app.shared.resources.lock_unlock
import com.sumizuri.app.ui.kit.art.InkButton
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource

// What guards the app over everything else: the screen hidden from screenshots when the person chose so, always or while reading incognito, the lock of the app, and after it the lock of the profile, which the caller draws.
@Composable
fun AppGuard(lock: AppLock, reading: ReaderSettingsRepository, profileLock: @Composable (ProfileLock) -> Unit) {
    val prefs by lock.prefs.collectAsStateWithLifecycle(LockPrefs())
    val incognito by remember(reading) {
        reading.observe(AnyTitle).map { it.incognito }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(false)
    SecureWindow(
        when (prefs.secureScreen) {
            SecureScreen.Always -> true
            SecureScreen.Incognito -> incognito
            SecureScreen.Off -> false
        },
    )
    LockGate(lock, profileLock)
}

// Incognito is the same for every title, so any number reads it.
private const val AnyTitle = 0L

// Whether the app shows nothing of the profile: the lock of the app or the one of the profile is closed. Null until that is known.
@Composable
fun AppLock.closed(): Boolean? {
    val app by locked.collectAsStateWithLifecycle()
    val own = profile?.locked?.collectAsStateWithLifecycle()?.value ?: false
    return app?.let { it || own }
}

// Drawn over the whole app: nothing while the lock is open, a plain cover while the choices are read, and the lock while it is closed. Where a window losing the focus means the app is away, it is watched here.
@Composable
private fun LockGate(lock: AppLock, profileLock: @Composable (ProfileLock) -> Unit) {
    val locked by lock.locked.collectAsStateWithLifecycle()
    if (DeviceUnlock.awayOnBlur) {
        val focused = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(focused) { if (focused) lock.onBack() else lock.onAway() }
    }
    when (locked) {
        null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
        true -> LockScreen(lock)
        false -> lock.profile?.let { if (it.locked.collectAsStateWithLifecycle().value) profileLock(it) }
    }
}

// The lock: the mark of the app and the way to open it, with the lock of the system, which is asked for at once, or with the PIN of the app. Nothing under it can be seen or touched, and back does nothing.
@Composable
private fun LockScreen(lock: AppLock) {
    val prompt = stringResource(Res.string.lock_prompt)
    val ask = rememberSystemUnlock(prompt) { lock.unlock() }
    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(backState, isBackEnabled = true) {}
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 360.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    Modifier
                        .size(
                            72.dp,
                        ).background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.extraLarge),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Lock,
                        null,
                        Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    stringResource(Res.string.lock_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                if (DeviceUnlock.usesSystem) {
                    val open = {
                        lock.onPrompt()
                        ask()
                    }
                    LaunchedEffect(Unit) { open() }
                    InkButton(open) { Text(stringResource(Res.string.lock_unlock)) }
                } else {
                    PinEntry { pin ->
                        if (lock.checkPin(pin)) {
                            lock.unlock()
                            PinAnswer.Right
                        } else {
                            PinAnswer.Wrong
                        }
                    }
                }
            }
        }
    }
}
