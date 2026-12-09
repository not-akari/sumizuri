@file:OptIn(ExperimentalForeignApi::class)

package com.sumizuri.app.playback

import com.sumizuri.app.data.model.player.SubtitleBackground
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFAudio.*
import platform.AVFoundation.*
import platform.CoreMedia.*
import platform.Foundation.*
import kotlin.time.Duration.Companion.milliseconds

private const val PollMs = 250L

// How often the line of a subtitle file is looked up, finer than the rest so a line does not show late.
private const val CueMs = 100L

// The start of the id of a subtitle or a sound that is inside the video, then its place in the list the system gives.
private const val InsideSubtitle = "in:s:"
private const val InsideAudio = "in:a:"

// Plays a video with AVPlayer of the system. It plays what the system can play, which is the streams and files of the usual kinds. The subtitles and sounds in the video are chosen with the system, and the subtitle files of a source are read here and drawn by the screen.
class AvEngine : PlayerEngine {
    private val mutable = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = mutable

    val player = AVPlayer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var speed = 1f

    // The line of a subtitle file that shows now, which the screen draws over the picture, and how it looks and how high it stands.
    private val shown = MutableStateFlow<String?>(null)
    val cue: StateFlow<String?> = shown
    private val looks = MutableStateFlow(SubtitleStyle())
    val style: StateFlow<SubtitleStyle> = looks
    private val raised = MutableStateFlow(0f)
    val lift: StateFlow<Float> = raised

    private var media: PlayerMedia? = null
    private var cues: List<SubtitleCue> = emptyList()
    private var cueLoad: Job? = null
    private var sidecar: String? = null

    // The subtitle and sound choices inside the video, read once the video is ready.
    private var readTracks = false
    private var legible: AVMediaSelectionGroup? = null
    private var audible: AVMediaSelectionGroup? = null
    private var inSubtitles: List<AVMediaSelectionOption> = emptyList()
    private var inAudios: List<AVMediaSelectionOption> = emptyList()

    init {
        wakeSound()
        scope.launch {
            while (isActive) {
                refresh()
                delay(PollMs.milliseconds)
            }
        }
        scope.launch {
            while (isActive) {
                val now = (CMTimeGetSeconds(player.currentTime()).takeIf { it.isFinite() } ?: 0.0) * 1000
                val text = if (cues.isEmpty()) null else SubtitleParser.at(cues, now.toLong()).ifEmpty { null }
                if (shown.value != text) shown.value = text
                delay(CueMs.milliseconds)
            }
        }
    }

    override fun open(media: PlayerMedia, startMs: Long, play: Boolean) {
        val address = NSURL.URLWithString(media.url)
        if (address == null) {
            mutable.update {
                it.copy(
                    problem = PlayerProblem.Failed,
                    message = "The address of the video is not valid",
                )
            }
            return
        }
        // The headers a site wants with its video go in an option the system reads, though it is not documented.
        val asset = AVURLAsset(uRL = address, options = mapOf("AVURLAssetHTTPHeaderFieldsKey" to media.headers))
        val item = AVPlayerItem(asset = asset)
        item.textStyleRules = textRules(looks.value)
        player.replaceCurrentItemWithPlayerItem(item)
        resetTracks(media)
        mutable.update {
            PlayerState(
                speed = speed,
                volume = it.volume,
                subtitles = media.subtitles.filter { track ->
                    track.url !=
                        null
                },
            )
        }
        if (startMs > 0) seekTo(startMs)
        if (play) play()
    }

    override fun play() {
        wakeSound()
        player.playImmediatelyAtRate(speed)
    }

    // Sound plays as in a video app, even with the silent switch on. The session is set and turned on before each play, as nothing else turns it on and another part of the system may change it.
    private fun wakeSound() {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionModeMoviePlayback, 0uL, null)
        session.setActive(true, null)
    }

    override fun pause() {
        player.pause()
    }

    override fun seekTo(positionMs: Long) {
        player.seekToTime(CMTimeMakeWithSeconds(positionMs / 1000.0, 600))
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed
        if (player.rate > 0f) player.rate = speed
        mutable.update { it.copy(speed = speed) }
    }

    override fun setVolume(percent: Int) {
        player.volume = (percent / 100f).coerceIn(0f, 1f)
        mutable.update { it.copy(volume = percent) }
    }

    override fun selectSubtitle(id: String?) {
        cueLoad?.cancel()
        cues = emptyList()
        sidecar = null
        val item = player.currentItem
        val group = legible
        val inside = id?.takeIf { it.startsWith(InsideSubtitle) }?.removePrefix(InsideSubtitle)?.toIntOrNull()
        when {
            // A track in the video is chosen with the system, which draws it.
            inside != null -> if (item != null &&
                group != null
            ) {
                item.selectMediaOption(inSubtitles.getOrNull(inside), group)
            }

            // A file of the source is read here, and the system shows none meanwhile.
            else -> {
                if (item != null && group != null) item.selectMediaOption(null, group)
                if (id != null) {
                    sidecar = id
                    loadCues(id)
                }
            }
        }
        mutable.update { it.copy(subtitle = id) }
    }

    override fun selectAudio(id: String) {
        val item = player.currentItem ?: return
        val group = audible ?: return
        val at = id.removePrefix(InsideAudio).toIntOrNull() ?: return
        val option = inAudios.getOrNull(at) ?: return
        item.selectMediaOption(option, group)
        mutable.update { it.copy(audio = id) }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        looks.value = style
        player.currentItem?.textStyleRules = textRules(style)
    }

    // The system draws the subtitles of the video itself, so only the subtitle files of a source are lifted.
    override fun setSubtitleLift(share: Float) {
        raised.value = share
    }

    override fun release() {
        cueLoad?.cancel()
        scope.cancel()
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
    }

    // Forgets the subtitles of the video before it, and keeps the files the new one comes with.
    private fun resetTracks(next: PlayerMedia) {
        media = next
        cueLoad?.cancel()
        cues = emptyList()
        sidecar = null
        shown.value = null
        readTracks = false
        legible = null
        audible = null
        inSubtitles = emptyList()
        inAudios = emptyList()
    }

    // Reads the subtitle file at the address of a track and keeps its lines to draw.
    private fun loadCues(id: String) {
        val current = media ?: return
        val track = current.subtitles.firstOrNull { it.id == id } ?: return
        val address = track.url ?: return
        cueLoad = scope.launch {
            val bytes = withContext(Dispatchers.Default) { fetchBytes(address, current.headers) }
            if (sidecar != id) return@launch
            cues = bytes?.let { SubtitleParser.parse(it.decodeToString()) }.orEmpty()
        }
    }

    // How the system draws the subtitles of the video: size, color, bold, and the edge or the box behind the letters.
    private fun textRules(style: SubtitleStyle): List<AVTextStyleRule> {
        fun channel(shift: Int) = ((style.color shr shift) and 0xFF) / 255.0
        val marks = mutableMapOf<Any?, Any?>(
            "ForegroundColorARGB" to listOf(channel(24), channel(16), channel(8), channel(0)),
            "BaseFontSizePercentageRelativeToVideoHeight" to style.sizeSp * 0.26,
            "BoldStyle" to style.bold,
        )
        when (style.background) {
            SubtitleBackground.Box -> marks["CharacterBackgroundColorARGB"] = listOf(0.7, 0.0, 0.0, 0.0)
            SubtitleBackground.Outline -> marks["EdgeStyle"] = "Uniform"
            SubtitleBackground.None -> marks["EdgeStyle"] = "None"
        }
        return listOfNotNull(AVTextStyleRule.textStyleRuleWithTextMarkupAttributes(marks))
    }

    // Reads the subtitles and sounds inside the video the first time it is ready, and which of them the system chose.
    private fun readInside(item: AVPlayerItem) {
        if (item.status != AVPlayerItemStatusReadyToPlay) return
        if (!readTracks) {
            readTracks = true
            val asset = item.asset
            legible = AVMediaCharacteristicLegible?.let { asset.mediaSelectionGroupForMediaCharacteristic(it) }
            audible = AVMediaCharacteristicAudible?.let { asset.mediaSelectionGroupForMediaCharacteristic(it) }
            inSubtitles = legible?.options.orEmpty().filterIsInstance<AVMediaSelectionOption>()
            inAudios = audible?.options.orEmpty().filterIsInstance<AVMediaSelectionOption>()
        }
        val files = media?.subtitles.orEmpty().filter { it.url != null }
        val subtitles =
            files + inSubtitles.mapIndexed { index, option -> named("$InsideSubtitle$index", option, index) }
        val audios = inAudios.mapIndexed { index, option -> named("$InsideAudio$index", option, index) }
        val selection = item.currentMediaSelection
        val picked = legible?.let { selection.selectedMediaOptionInMediaSelectionGroup(it) }
        val subtitle = sidecar ?: inSubtitles.indexOf(picked).takeIf { it >= 0 }?.let { "$InsideSubtitle$it" }
        val spoken = audible?.let { selection.selectedMediaOptionInMediaSelectionGroup(it) }
        val audio = inAudios.indexOf(spoken).takeIf { it >= 0 }?.let { "$InsideAudio$it" }
        mutable.update { it.copy(subtitles = subtitles, audios = audios, subtitle = subtitle, audio = audio) }
    }

    private fun named(id: String, option: AVMediaSelectionOption, index: Int): PlayerTrack {
        val tag = option.extendedLanguageTag
        return PlayerTrack(
            id,
            TrackNames.label(option.displayName, tag),
            tag?.substringBefore('-'),
            ordinal = index + 1,
        )
    }

    // Reads how the player is doing and puts it in the state.
    private fun refresh() {
        val item = player.currentItem ?: return
        val seconds = CMTimeGetSeconds(player.currentTime())
        val total = CMTimeGetSeconds(item.duration)
        val position = if (seconds.isFinite()) (seconds * 1000).toLong() else 0L
        val length = if (total.isFinite()) (total * 1000).toLong() else 0L
        val size = item.presentationSize.useContents { width.toInt() to height.toInt() }
        val failed = item.status == AVPlayerItemStatusFailed
        readInside(item)
        mutable.update {
            it.copy(
                ready = length > 0,
                playing = player.rate > 0f,
                buffering = player.timeControlStatus == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate,
                ended = length > 0 && position >= length - 500,
                positionMs = position,
                durationMs = length,
                videoWidth = size.first,
                videoHeight = size.second,
                problem = if (failed) PlayerProblem.Failed else null,
                message = if (failed) item.error?.localizedDescription else null,
            )
        }
    }
}
