package com.sumizuri.app.source.model

import kotlinx.serialization.Serializable

data class SourceVideo(
    val url: String,
    val quality: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SourceTrack> = emptyList(),
    val audioTracks: List<SourceTrack> = emptyList(),
    val intro: TimeRange? = null,
    val outro: TimeRange? = null,
    // The sound that goes with this video when it is kept in a playlist of its own, as an HLS quality often has it.
    val pairedAudio: SourceTrack? = null,
    // "embed" for the address of a player page that has to be opened to find the stream, null for a stream.
    val type: String? = null,
    // The name of the server or host the video comes from, when the source says it.
    val server: String? = null,
    // The AES-128 key of an HLS stream as 32 hex characters, for a site that serves its key wrapped. The player is given this key in place of the one at the address.
    val hlsKey: String? = null,
)

// One page of a manga, or one block of text in a novel.
data class SourcePage(
    val index: Int,
    val imageUrl: String? = null,
    val text: String? = null,
    val descramble: Descramble? = null,
)

// A PDF or an EPUB a chapter points at, with the headers its address wants.
data class SourceBook(val url: String, val headers: Map<String, String> = emptyMap())

// An image cut into cols by rows tiles that must be put back in this order.
@Serializable
data class Descramble(val cols: Int, val rows: Int, val order: List<Int>)

// A subtitle or an audio track of a video.
data class SourceTrack(
    val url: String,
    val label: String,
    val language: String? = null,
    // The kind of subtitle file, such as vtt, srt or ass, when the address does not show it.
    val format: String? = null,
    // How many milliseconds later the lines of a subtitle file show than the file says, or earlier when below zero.
    val offsetMs: Long = 0,
)

// A stretch of an episode in milliseconds, such as the intro.
data class TimeRange(val startMs: Long, val endMs: Long)
