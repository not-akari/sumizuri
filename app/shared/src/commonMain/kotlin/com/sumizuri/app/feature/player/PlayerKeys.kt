package com.sumizuri.app.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.sumizuri.app.data.model.controls.KeyBind
import com.sumizuri.app.data.model.controls.KeyPlace
import com.sumizuri.app.data.model.controls.KeyStep
import com.sumizuri.app.data.model.controls.PlayerAction
import com.sumizuri.app.data.model.controls.playerActionOf
import com.sumizuri.app.feature.player.overlay.ActiveMarker
import com.sumizuri.app.feature.player.overlay.PlayerMarkers
import com.sumizuri.app.feature.player.picker.Picker
import com.sumizuri.app.playback.PlayerEngine
import com.sumizuri.app.ui.controls.LocalKeyBinds
import com.sumizuri.app.ui.controls.mouseChords
import com.sumizuri.app.ui.controls.toChord
import kotlin.math.roundToInt

// The slowest and the fastest the keys set the speed to.
private const val SlowestSpeed = 0.25f
private const val FastestSpeed = 4f

// What the screen of the player can do now, given to the keys each time it is drawn.
internal class PlayerKeyScreen(
    val playPause: () -> Unit,
    val seekBy: (Long) -> Unit,
    // A jump by the seconds of the double tap, which the player shows.
    val skip: (forward: Boolean) -> Unit,
    val volumeBy: (Int) -> Unit,
    val onMarker: (ActiveMarker) -> Unit,
    val fit: () -> Unit,
    val back: () -> Unit,
    val show: () -> Unit,
    val toggleControls: () -> Unit,
    val open: (Picker) -> Unit,
    val lock: () -> Unit,
    val toggleLog: () -> Unit,
    val loadSubtitle: () -> Unit,
    // Full screen and the small player, where the window has them.
    val fullscreen: (() -> Unit)?,
    val mini: (() -> Unit)?,
)

// Runs the bindings of the player. It lives as long as the player, so it can remember the subtitle a key turned off.
internal class PlayerKeyCalls(val engine: PlayerEngine, val session: PlayerSession) {
    var screen: PlayerKeyScreen? = null

    // The subtitle that was on before a key turned them off, which the same key turns back on.
    private var lastSubtitle: String? = null

    // Runs the steps of a binding in turn, and says whether any was done.
    fun run(bind: KeyBind?): Boolean {
        val screen = screen ?: return false
        var done = false
        for (step in bind?.steps.orEmpty()) if (screen.run(step)) done = true
        return done
    }

    private fun PlayerKeyScreen.run(step: KeyStep): Boolean {
        val action = playerActionOf(step.action) ?: return false
        // The value of the key, or the usual one of the action when the key set none.
        val amount = step.value ?: action.value?.usual ?: 0f
        val now = engine.state.value
        when (action) {
            PlayerAction.PlayPause -> playPause()
            PlayerAction.Play -> engine.play().also { show() }
            PlayerAction.Pause -> engine.pause().also { show() }
            PlayerAction.JumpBack -> step.value?.let { seekBy(-(it * 1000).toLong()) } ?: skip(false)
            PlayerAction.JumpOn -> step.value?.let { seekBy((it * 1000).toLong()) } ?: skip(true)
            PlayerAction.Restart -> engine.seekTo(0).also { show() }
            PlayerAction.SeekTo -> if (now.durationMs > 0) {
                engine.seekTo((now.durationMs * amount / 100f).toLong())
                show()
            } else {
                return false
            }
            PlayerAction.SkipMarker -> return skipMarker()
            PlayerAction.VolumeUp -> volumeBy(amount.roundToInt())
            PlayerAction.VolumeDown -> volumeBy(-amount.roundToInt())
            PlayerAction.SetVolume -> engine.setVolume(amount.roundToInt().coerceIn(0, 100)).also { show() }
            PlayerAction.Mute -> engine.setVolume(if (now.volume > 0) 0 else 100)
            PlayerAction.Faster -> speed(now.speed + amount)
            PlayerAction.Slower -> speed(now.speed - amount)
            PlayerAction.SetSpeed -> speed(amount)
            PlayerAction.Subtitles -> return subtitlesOnOff()
            PlayerAction.NextSubtitle -> return stepSubtitle(forward = true)
            PlayerAction.PreviousSubtitle -> return stepSubtitle(forward = false)
            PlayerAction.NextAudio -> return stepAudio(forward = true)
            PlayerAction.PreviousAudio -> return stepAudio(forward = false)
            PlayerAction.LoadSubtitle -> loadSubtitle()
            PlayerAction.Fullscreen -> fullscreen?.invoke() ?: return false
            PlayerAction.MiniPlayer -> mini?.invoke() ?: return false
            PlayerAction.Fit -> fit()
            PlayerAction.NextEpisode -> if (session.state.value.hasNext) session.nextEpisode() else return false
            PlayerAction.PreviousEpisode -> if (session.state.value.hasPrevious) session.previousEpisode() else return false
            PlayerAction.Close -> back()
            PlayerAction.ToggleControls -> toggleControls()
            PlayerAction.Lock -> lock()
            PlayerAction.ToggleLog -> toggleLog()
            PlayerAction.OpenEpisodes -> open(Picker.Episodes)
            PlayerAction.OpenSpeed -> open(Picker.Speed)
            PlayerAction.OpenQuality -> open(Picker.Quality)
            PlayerAction.OpenSubtitles -> open(Picker.Subtitles)
            PlayerAction.OpenAudio -> open(Picker.Audio)
            PlayerAction.OpenOptions -> open(Picker.Settings)
        }
        return true
    }

    // Skips the intro or the ending that plays now, and says whether one did.
    private fun PlayerKeyScreen.skipMarker(): Boolean {
        val now = engine.state.value
        val video = session.state.value.current
        val marker = PlayerMarkers.active(now.positionMs, video?.intro, video?.outro, now.durationMs) ?: return false
        onMarker(marker)
        return true
    }

    private fun PlayerKeyScreen.speed(to: Float) {
        engine.setSpeed(((to * 100).roundToInt() / 100f).coerceIn(SlowestSpeed, FastestSpeed))
        show()
    }

    private fun PlayerKeyScreen.subtitlesOnOff(): Boolean {
        val now = engine.state.value
        val on = now.subtitle
        if (on != null) {
            lastSubtitle = on
            engine.selectSubtitle(null)
        } else {
            val pick =
                lastSubtitle?.takeIf { id -> now.subtitles.any { it.id == id } } ?: now.subtitles.firstOrNull()?.id
                    ?: return false
            engine.selectSubtitle(pick)
        }
        show()
        return true
    }

    // The next or the previous subtitle in the list, with off between the last and the first.
    private fun PlayerKeyScreen.stepSubtitle(forward: Boolean): Boolean {
        val now = engine.state.value
        val ids = listOf<String?>(null) + now.subtitles.map { it.id }
        if (ids.size < 2) return false
        val at = ids.indexOf(now.subtitle).coerceAtLeast(0)
        engine.selectSubtitle(ids[(at + if (forward) 1 else ids.size - 1) % ids.size])
        show()
        return true
    }

    private fun PlayerKeyScreen.stepAudio(forward: Boolean): Boolean {
        val now = engine.state.value
        if (now.audios.size < 2) return false
        val at = now.audios.indexOfFirst { it.id == now.audio }.coerceAtLeast(0)
        engine.selectAudio(now.audios[(at + if (forward) 1 else now.audios.size - 1) % now.audios.size].id)
        show()
        return true
    }
}

// Runs the bindings of the player for the keys and the mouse buttons pressed over it.
@Composable
internal fun Modifier.playerKeys(calls: PlayerKeyCalls): Modifier {
    val binds by rememberUpdatedState(LocalKeyBinds.current)
    return this
        .mouseChords { chord -> calls.run(binds.find(KeyPlace.Player, chord)) }
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            calls.run(event.toChord()?.let { binds.find(KeyPlace.Player, it) })
        }
}
