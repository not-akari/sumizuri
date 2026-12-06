package com.sumizuri.app.feature.title.chapter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.library.EpisodeStill
import com.sumizuri.app.data.library.EpisodeStills
import com.sumizuri.app.data.library.showNameOf
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.feature.title.ChapterItem
import com.sumizuri.app.feature.title.TitleState
import com.sumizuri.app.feature.tv.player.restOfName

// The name of an episode: its own when the source gives one beyond its number, or else the one found with its picture.
internal fun episodeTitleOf(chapter: ChapterItem, numbered: String, found: EpisodeStill?): String? =
    restOfName(chapter.name, numbered) ?: found?.name?.trim()?.takeIf { it.isNotEmpty() }

// The picture and the name of each episode of a video title by the key of the episode, looked up while the person lets the app do so. Other kinds have none.
@Composable
internal fun rememberEpisodeArt(state: TitleState): Map<String, EpisodeStill> {
    val container = LocalAppContainer.current
    val on by remember(container) { container.settings.flag(SettingKey.EpisodePictures, true) }
        .collectAsStateWithLifecycle(false)
    val title = state.title
    val name = title?.name?.takeIf { on && title.kind == Kind.Anime && state.chapters.isNotEmpty() }
    val seasons = remember(state.chapters) { state.chapters.map { it.season to it.seasonName }.distinct() }
    val found by produceState(emptyMap<String, List<EpisodeStill>>(), name, seasons) {
        value = name?.let { lookUpStills(container.episodeStills, it, seasons) }.orEmpty()
    }
    return remember(state.chapters, found) { episodeArtOf(state.chapters, found) }
}

// With seasons, the show is named without a season of its own at the end, so each season is looked up by its own name.
private suspend fun lookUpStills(
    stills: EpisodeStills,
    name: String,
    seasons: List<Pair<String?, String?>>,
): Map<String, List<EpisodeStill>> {
    val show = if (seasons.map { it.first }.distinct().size > 1) showNameOf(name) else name
    return stills.stills(show, seasonLookupNames(show, seasons), seasonNumbers(seasons))
}

// The pictures found, matched to the episodes season by season.
private fun episodeArtOf(
    chapters: List<ChapterItem>,
    found: Map<String, List<EpisodeStill>>,
): Map<String, EpisodeStill> {
    if (found.isEmpty()) return emptyMap()
    val art = HashMap<String, EpisodeStill>()
    for ((key, episodes) in chapters.groupBy { it.season.orEmpty() }) {
        val byNumber = stillsOf(episodes, found[key], single = key.isEmpty())
        for (episode in episodes) byNumber[episode.number]?.let { art[episode.key] = it }
    }
    return art
}

// The pictures of the episodes of one season by number. An episode is matched by its name first, since a site may number every season on from the last, then by its number where the number counts inside the season, or for a show of one season. An episode nothing fits keeps the picture of its season, as a wrong picture is worse than none.
private fun stillsOf(
    episodes: List<ChapterItem>,
    found: List<EpisodeStill>?,
    single: Boolean,
): Map<Double, EpisodeStill> {
    if (found.isNullOrEmpty()) return emptyMap()
    val byName = found
        .mapNotNull { still ->
            still.name?.let(::plainName)?.takeIf { it.isNotEmpty() }?.let {
                it to still
            }
        }.toMap()
    val byNumber = found
        .filter {
            it.ownSeason || single
        }.mapNotNull { still -> still.number?.let { it to still } }
        .toMap()
    return episodes
        .mapNotNull { episode ->
            val name = restOfName(episode.name, numberedName(episode.number))
            val still = name?.let { byName[plainName(it)] } ?: byNumber[episode.number]
            still?.let { episode.number to it }
        }.toMap()
}

// A name with only its letters and digits, in small letters, so the same name written two ways matches.
private fun plainName(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

// How the number of an episode reads at the start of its name, for taking it off.
private fun numberedName(number: Double): String =
    "Episode " + (if (number % 1.0 == 0.0) number.toLong().toString() else number.toString())
