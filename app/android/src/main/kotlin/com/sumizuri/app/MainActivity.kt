package com.sumizuri.app

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.sumizuri.app.core.log.CrashReport
import com.sumizuri.app.data.AppIcons
import com.sumizuri.app.data.resetWhileHidden
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.navigation.Destination
import com.sumizuri.app.navigation.requestedTabOf
import com.sumizuri.app.playback.LocalMiniPlayer
import com.sumizuri.app.playback.MiniPlayerControl
import com.sumizuri.app.playback.PlayingNow
import com.sumizuri.app.ui.requestMaxRefreshRate
import com.sumizuri.app.widget.Widgets
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    // The tab a shortcut of the launcher asked for, until the app has opened it.
    private var requestedTab by mutableStateOf<Destination?>(null)

    // Whether the video shows small in picture in picture, which hides the controls of the player.
    private var inPicture by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The splash screen stays until the first page has drawn in the colors of the person, or a few seconds at most.
        val opened = SystemClock.uptimeMillis()
        installSplashScreen().setKeepOnScreenCondition {
            !AppStart.drawn.value &&
                SystemClock.uptimeMillis() - opened < SplashMostMs
        }
        StartLook.load(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val profiles = (application as SumizuriApplication).profiles
        // A shortcut asks again only when the app is started by it, not when it comes back after a turn of the screen.
        if (savedInstanceState == null) requestedTab = requestedTabOf(intent.getStringExtra("tab"))
        // A link the app was first opened with is not opened again when the app comes back from the recent apps.
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) openStart(intent)
        setContent {
            val mini = MiniPlayerControl(inPicture, enter = ::enterPicture, exit = {})
            CompositionLocalProvider(LocalMiniPlayer provides mini) {
                App(profiles, requestedTab = requestedTab, onTabOpened = { requestedTab = null })
            }
        }
        requestMaxRefreshRate()
        lifecycleScope.launch { StartLook.keep(this@MainActivity) }
    }

    // While the app is on screen, an end that comes without leaving it is reported on the next start.
    override fun onResume() {
        super.onResume()
        requestMaxRefreshRate()
        CrashReport.inUse(true)
    }

    override fun onPause() {
        super.onPause()
        CrashReport.inUse(false)
    }

    // The lock counts the time the app is away. A turn of the screen stops the page too, but the app never left.
    override fun onStart() {
        super.onStart()
        (application as SumizuriApplication)
            .profiles.container.value.lock
            .onBack()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            // Done while the app is away, since changing the icon while it is open can close it on some phones.
            AppIcons.resetWhileHidden()
            (application as SumizuriApplication)
                .profiles.container.value.lock
                .onAway()
            // The widgets show what was read and the look in use once the person is back on the home screen.
            Widgets.keepLook(this, AppStart.look)
            Widgets.refresh(this)
            Widgets.keepPreviews(this)
        }
    }

    fun enterPicture(aspect: Float) {
        val params = pictureParams(aspect) ?: return
        runCatching { enterPictureInPictureMode(params) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        PlayingNow.aspect?.let(::enterPicture)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPicture = isInPictureInPictureMode
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requestedTabOf(intent.getStringExtra("tab"))?.let { requestedTab = it }
        openStart(intent)
    }

    // Opens what the app was started with: a sumizuri link, or a file another app opened or shared with it.
    private fun openStart(intent: Intent) {
        if (AppLinks.open(intent.dataString)) return
        val uri = openedUriOf(intent) ?: return
        lifecycleScope.launch { openFile(applicationContext, uri) }
    }
}

// Leaving the app while a video plays keeps it playing small in a corner.
private fun MainActivity.pictureParams(aspect: Float): PictureInPictureParams? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    // Android takes shapes from 1 in 2.39 to 2.39 in 1.
    val shape = aspect.coerceIn(0.42f, 2.39f)
    return PictureInPictureParams.Builder().setAspectRatio(Rational((shape * 1000).toInt(), 1000)).build()
}

// The longest the splash screen waits for the first page, so a slow start still opens.
private const val SplashMostMs = 3000L
