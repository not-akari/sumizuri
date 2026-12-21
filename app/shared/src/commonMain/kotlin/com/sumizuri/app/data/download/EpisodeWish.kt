package com.sumizuri.app.data.download

import com.sumizuri.app.data.db.download.DownloadEntity
import com.sumizuri.app.data.db.download.DownloadState
import com.sumizuri.app.data.db.download.status
import com.sumizuri.app.data.net.hostOf
import com.sumizuri.app.feature.player.VideoChoice
import com.sumizuri.app.playback.hls.isHls
import com.sumizuri.app.source.model.SourceVideo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

// What a person picked for an episode to be saved in. It holds no address, as those run out, only what finds the same video again: its quality with the word for sub or dub, its server, its host and its place in the list.
@Serializable
data class EpisodeWish(
    val quality: String? = null,
    val server: String? = null,
    val host: String? = null,
    val place: Int = 0,
) {
    fun text(): String = Format.encodeToString(serializer(), this)

    // The videos in the order they are tried in: the one picked, the same quality from another server, then the nearest quality. The sound picked comes before the quality, so a dub stays a dub while there is one.
    fun order(videos: List<SourceVideo>): List<SourceVideo> = videos
        .withIndex()
        .sortedWith(
            compareBy<IndexedValue<SourceVideo>>(
                { soundGap(it.value.quality) },
                { qualityGap(it.value.quality) },
                { it.value.quality != quality },
                { it.value.server != server },
                { hostOf(it.value.url) != host },
                { it.index != place },
                { !it.value.isHls },
                { -(VideoChoice.height(it.value.quality) ?: 0) },
            ),
        ).map { it.value }

    // Whether a video saved under this label is of another quality or sound than the one picked.
    fun missed(saved: String?): Boolean = quality != null && (soundGap(saved) > 0 || qualityGap(saved) > 0)

    private fun soundGap(label: String?): Int {
        val dub = VideoChoice.saysDub(quality)
        if (!dub && !VideoChoice.saysSub(quality)) return 0
        val same = if (dub) VideoChoice.saysDub(label) else VideoChoice.saysSub(label)
        val other = if (dub) VideoChoice.saysSub(label) else VideoChoice.saysDub(label)
        return if (same) {
            0
        } else if (other) {
            2
        } else {
            1
        }
    }

    private fun qualityGap(label: String?): Int {
        val wanted = VideoChoice.height(quality)
        val height = VideoChoice.height(label)
        return when {
            wanted != null && height != null -> abs(wanted - height)
            wanted == null && VideoChoice.withoutVersion(quality) == VideoChoice.withoutVersion(label) -> 0
            else -> Int.MAX_VALUE
        }
    }

    companion object {
        private val Format = Json { ignoreUnknownKeys = true }

        // The wish that finds a video of the list again.
        fun of(video: SourceVideo, videos: List<SourceVideo>): EpisodeWish =
            EpisodeWish(video.quality, video.server, hostOf(video.url), videos.indexOf(video).coerceAtLeast(0))

        fun read(text: String?): EpisodeWish? =
            text?.let { runCatching { Format.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

// The quality picked for a download that was saved in another one, or null when it got what was picked.
val DownloadEntity.missedQuality: String?
    get() = EpisodeWish.read(wanted)?.takeIf { status == DownloadState.Done && it.missed(savedAs) }?.quality
