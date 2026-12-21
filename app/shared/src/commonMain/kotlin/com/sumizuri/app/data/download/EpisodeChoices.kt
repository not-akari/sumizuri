package com.sumizuri.app.data.download

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.model.ChapterPlace
import com.sumizuri.app.data.settings.PlayerPrefsRepository
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.feature.player.VideoChoice
import com.sumizuri.app.playback.hls.expandHlsMasters
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.download_err_no_video
import com.sumizuri.app.shared.resources.download_err_source
import com.sumizuri.app.shared.resources.download_save_failed
import com.sumizuri.app.shared.resources.reader_chapter_gone
import com.sumizuri.app.source.Source
import com.sumizuri.app.source.SourceError
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.SourceResult
import com.sumizuri.app.source.model.SourceChapter
import com.sumizuri.app.source.model.SourceVideo
import com.sumizuri.app.source.repo.InstalledSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

// What asking a source for the videos of an episode came to.
sealed interface EpisodeLook {
    data object Asking : EpisodeLook

    // The address is that of a bot check a person can pass.
    class Failed(val message: String, val challengeUrl: String?) : EpisodeLook

    // The likely one is what was picked for the episode before, or what a plain tap would save.
    class Found(val place: ChapterPlace, val videos: List<SourceVideo>, val likely: SourceVideo?) : EpisodeLook
}

// Lets a person pick what an episode is saved in: it lists the videos there are now, and puts episodes in the queue with the one picked.
class EpisodeChoices(
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val sources: SourceRepository,
    private val manager: SourceManager,
    private val playerPrefs: PlayerPrefsRepository,
    private val downloads: Downloader,
    private val scope: CoroutineScope,
) {
    suspend fun look(chapterId: Long): EpisodeLook = try {
        val place = library.chapterPlace(chapterId) ?: throw DownloadProblem(getString(Res.string.reader_chapter_gone))
        val videos = videosOf(manager.opened(sources.toSaveFrom(place)), place)
        if (videos.isEmpty()) throw DownloadProblem(getString(Res.string.download_err_no_video))
        val before = EpisodeWish.read(db.downloads().get(chapterId)?.wanted)
        val liked = playerPrefs.prefs.first()
        val likely = before?.order(videos)?.first()
            ?: VideoChoice.pick(videos, liked.preferredQuality, liked.qualityMode, liked.audioPreference)
        EpisodeLook.Found(place, videos, likely)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        AppLog.warn("downloads", "could not list the videos to pick from, ${error.message}")
        val message = error.message ?: getString(Res.string.download_save_failed)
        EpisodeLook.Failed(message, (error as? DownloadProblem)?.challengeUrl)
    }

    // Queues episodes of one title with what was picked. It goes on when the sheet that asked is closed.
    fun save(chapterIds: List<Long>, wish: EpisodeWish) {
        scope.launch {
            val titleId = chapterIds.firstOrNull()?.let { library.chapterPlace(it) }?.titleId ?: return@launch
            downloads.queue(titleId, chapterIds, wish)
        }
    }
}

// The source the chapters of a place are saved from, which has to be installed and on.
internal suspend fun SourceRepository.toSaveFrom(place: ChapterPlace): InstalledSource =
    find(place.sourceId)?.takeIf { it.enabled } ?: throw DownloadProblem(getString(Res.string.download_err_source))

internal suspend fun SourceManager.opened(installed: InstalledSource): Source = open(installed).orProblem()

// The videos an episode can be saved in, with each stream opened up into its qualities.
internal suspend fun videosOf(source: Source, place: ChapterPlace): List<SourceVideo> =
    expandHlsMasters(source.videos(SourceChapter(url = place.url, title = "")).orProblem())

internal fun <T> SourceResult<T>.orProblem(): T = when (this) {
    is SourceResult.Err -> throw DownloadProblem(error.message, (error as? SourceError.Challenge)?.url)
    is SourceResult.Ok -> value
}
