package com.sumizuri.app.feature.player

import com.sumizuri.app.data.download.fileAddress
import com.sumizuri.app.playback.SubtitleCue
import com.sumizuri.app.playback.SubtitleParser
import com.sumizuri.app.playback.fetchBytes
import com.sumizuri.app.source.model.SourceTrack
import com.sumizuri.app.source.model.SourceVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.FileSystem

// The folder the moved subtitle files are kept in while the app runs.
private val ShiftedFolder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "sumizuri_subtitles"

// A subtitle file a source says runs out of step with the video is read, moved by its offset and kept as a WebVTT file on the device, so every engine shows it in step. A file that cannot be read is left as it was.
internal suspend fun withShiftedSubtitles(videos: List<SourceVideo>): List<SourceVideo> {
    if (videos.none { video -> video.subtitles.any { it.offsetMs != 0L } }) return videos
    val done = HashMap<String, SourceTrack>()
    return videos.map { video ->
        video.copy(
            subtitles = video.subtitles.map { track ->
                if (track.offsetMs ==
                    0L
                ) {
                    track
                } else {
                    done.getOrPut("${track.offsetMs} ${track.url}") {
                        shifted(track, video.headers)
                            ?: track
                    }
                }
            },
        )
    }
}

private suspend fun shifted(track: SourceTrack, headers: Map<String, String>): SourceTrack? {
    val text = fetchBytes(track.url, headers)?.decodeToString() ?: return null
    val cues = SubtitleParser.parse(text).mapNotNull { cue ->
        val start = cue.startMs + track.offsetMs
        val end = cue.endMs + track.offsetMs
        if (end <= 0) null else SubtitleCue(start.coerceAtLeast(0), end, cue.text)
    }
    if (cues.isEmpty()) return null
    val file = ShiftedFolder / "${track.url.hashCode().toUInt()}_${track.offsetMs}.vtt"
    withContext(Dispatchers.Default) {
        FileSystem.SYSTEM.createDirectories(ShiftedFolder)
        FileSystem.SYSTEM.write(file) { writeUtf8(webVtt(cues)) }
    }
    return track.copy(url = fileAddress(file.toString()), format = "vtt", offsetMs = 0)
}

private fun webVtt(cues: List<SubtitleCue>): String = buildString {
    append("WEBVTT\n\n")
    for (cue in cues) {
        append(
            stamp(cue.startMs),
        ).append(" --> ").append(stamp(cue.endMs)).append('\n').append(cue.text).append("\n\n")
    }
}

private fun stamp(ms: Long): String {
    fun two(value: Long) = value.toString().padStart(2, '0')
    return "${two(
        ms / 3_600_000,
    )}:${two(ms / 60_000 % 60)}:${two(ms / 1000 % 60)}.${(ms % 1000).toString().padStart(3, '0')}"
}
