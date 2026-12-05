package com.sumizuri.app.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.UIKitViewController
import com.sumizuri.app.IosApp
import com.sumizuri.app.data.model.player.SubtitleBackground
import platform.AVFoundation.*
import platform.AVKit.*
import platform.Foundation.NSNumber
import platform.Foundation.setValue
import platform.UIKit.*

actual val touchPlayer: Boolean = true

actual val keyedPlaylists: Boolean = false

actual val landscapeLockable: Boolean = true

// The sides the screen may take are kept by the app, which the delegate of the app answers iOS with, and the window is asked to turn to them. iOS 16 turns it by its own call, and iOS 15 by setting the side of the device.
actual fun holdLandscape(on: Boolean) {
    val sides = if (on) UIInterfaceOrientationMaskLandscape else IosApp.freeSides
    if (IosApp.screenSides == sides) return
    IosApp.screenSides = sides
    val scene =
        UIApplication.sharedApplication.connectedScenes.firstOrNull { it is UIWindowScene } as? UIWindowScene ?: return
    val major = UIDevice.currentDevice.systemVersion
        .substringBefore('.')
        .toIntOrNull() ?: 0
    if (major >= 16) {
        (scene.windows.firstOrNull() as? UIWindow)?.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations()
        scene.requestGeometryUpdateWithPreferences(
            UIWindowSceneGeometryPreferencesIOS(interfaceOrientations = sides),
            errorHandler = null,
        )
    } else {
        val side = if (on) UIInterfaceOrientationLandscapeRight else UIInterfaceOrientationPortrait
        UIDevice.currentDevice.setValue(NSNumber(long = side), forKey = "orientation")
        UIViewController.attemptRotationToDeviceOrientation()
    }
}

// Turning the screen sideways and hiding the bars are done by the view controller of the app, which is not written yet.
@Composable
actual fun PlayerWindow() = Unit

// The screen stays on while a video plays.
@Composable
actual fun PlayerSystemUi(keepOn: Boolean) {
    DisposableEffect(keepOn) {
        UIApplication.sharedApplication.idleTimerDisabled = keepOn
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

@Composable
actual fun rememberPlayerEngine(style: SubtitleStyle): PlayerEngine {
    val engine = remember { AvEngine() }
    LaunchedEffect(engine, style) { engine.setSubtitleStyle(style) }
    DisposableEffect(engine) { onDispose { engine.release() } }
    return engine
}

// The picture, in the view of the player of the system with its own controls turned off, which the screen of the app draws instead, and the lines of a subtitle file over it.
@Composable
actual fun PlayerSurface(engine: PlayerEngine, aspect: AspectMode, modifier: Modifier) {
    val av = engine as? AvEngine ?: return
    val controller = remember(av) {
        AVPlayerViewController().apply {
            player = av.player
            showsPlaybackControls = false
        }
    }
    val cue by av.cue.collectAsState()
    val style by av.style.collectAsState()
    val lifted by av.lift.collectAsState()
    BoxWithConstraints(modifier) {
        UIKitViewController(
            factory = { controller },
            modifier = Modifier.fillMaxSize(),
            update = {
                it.videoGravity = when (aspect) {
                    AspectMode.Fit -> AVLayerVideoGravityResizeAspect
                    AspectMode.Fill -> AVLayerVideoGravityResizeAspectFill
                    AspectMode.Stretch -> AVLayerVideoGravityResize
                }
            },
        )
        cue?.let { text ->
            val room = SubtitleStyle.RaiseDp[style.raise.coerceIn(0, 2)].dp + maxHeight * lifted
            val box = style.background == SubtitleBackground.Box
            BasicText(
                text = text,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp)
                    .padding(bottom = room)
                    .then(
                        if (box) {
                            Modifier
                                .background(
                                    Color(0xB3000000),
                                    RoundedCornerShape(4.dp),
                                ).padding(6.dp, 2.dp)
                        } else {
                            Modifier
                        },
                    ),
                style = TextStyle(
                    color = Color(style.color),
                    fontSize = style.sizeSp.sp,
                    fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    shadow = if (style.background ==
                        SubtitleBackground.Outline
                    ) {
                        Shadow(Color.Black, Offset.Zero, 8f)
                    } else {
                        null
                    },
                ),
            )
        }
    }
}
