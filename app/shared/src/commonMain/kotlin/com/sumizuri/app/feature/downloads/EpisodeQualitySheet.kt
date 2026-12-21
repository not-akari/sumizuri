package com.sumizuri.app.feature.downloads

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.download.EpisodeLook
import com.sumizuri.app.data.download.EpisodeWish
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.net.siteNameOf
import com.sumizuri.app.feature.player.VideoChoice
import com.sumizuri.app.feature.player.picker.PickerRow
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.download_choose
import com.sumizuri.app.shared.resources.download_choose_many
import com.sumizuri.app.shared.resources.download_choose_none
import com.sumizuri.app.shared.resources.download_looking
import com.sumizuri.app.shared.resources.player_audio_dub
import com.sumizuri.app.shared.resources.player_audio_sub
import com.sumizuri.app.shared.resources.player_server
import com.sumizuri.app.source.model.SourceVideo
import com.sumizuri.app.ui.kit.card.CardPlace
import com.sumizuri.app.ui.kit.page.AppSheet
import com.sumizuri.app.ui.kit.page.LoadStatus
import com.sumizuri.app.ui.kit.setting.PartTabs
import com.sumizuri.app.ui.kit.text.NoteText
import com.sumizuri.app.ui.kit.text.WorkingRow
import com.sumizuri.app.ui.motion.AppMotion
import com.sumizuri.app.ui.motion.motionMs
import com.sumizuri.app.ui.text.numberedName
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// Asks the source for the videos of an episode and lets the person pick the one to save. For several episodes the first one is looked up, and each of them is saved in what is nearest to the pick. Closing it stops the lookup.
@Composable
internal fun EpisodeQualitySheet(chapterIds: List<Long>, onDismiss: () -> Unit, onPicked: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var tries by remember { mutableIntStateOf(0) }
    var look by remember { mutableStateOf<EpisodeLook>(EpisodeLook.Asking) }
    val first = chapterIds.firstOrNull()
    LaunchedEffect(first, tries) {
        look = EpisodeLook.Asking
        if (first != null) look = container.episodeChoices.look(first)
    }
    AppSheet(onDismiss, title = stringResource(Res.string.download_choose)) {
        Column(
            Modifier.fillMaxWidth().animateContentSize(tween(motionMs(AppMotion.Fast))),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (first == null) {
                NoteText(stringResource(Res.string.download_choose_none))
                return@Column
            }
            when (val now = look) {
                EpisodeLook.Asking -> WorkingRow(stringResource(Res.string.download_looking))

                is EpisodeLook.Failed -> LoadStatus(
                    loading = false,
                    error = now.message,
                    onRetry = { tries++ },
                    onSolve = now.challengeUrl?.let { url ->
                        {
                            scope.launch {
                                container.solver.solve(url)
                                tries++
                            }
                        }
                    },
                )

                is EpisodeLook.Found -> {
                    val name = numberedName(Kind.Anime, now.place.number, now.place.name)
                    NoteText(
                        if (chapterIds.size == 1) {
                            name
                        } else {
                            pluralStringResource(
                                Res.plurals.download_choose_many,
                                chapterIds.size,
                                chapterIds.size,
                                name,
                            )
                        },
                    )
                    VideoList(now) { video ->
                        container.episodeChoices.save(chapterIds, EpisodeWish.of(video, now.videos))
                        onPicked()
                        onDismiss()
                    }
                }
            }
        }
    }
}

// The videos as the rows of one card, the tallest first. A source with sub and dub apart shows them as two tabs, as the player does.
@Composable
private fun VideoList(found: EpisodeLook.Found, onPick: (SourceVideo) -> Unit) {
    val versions = remember(found) { VideoChoice.versions(found.videos, found.likely) }
    var dubbed by remember(found) { mutableStateOf(VideoChoice.saysDub(found.likely?.quality)) }
    if (versions != null) {
        PartTabs(listOf(false, true), dubbed, {
            stringResource(if (it) Res.string.player_audio_dub else Res.string.player_audio_sub)
        }, accent = true) { dubbed = it }
    }
    val shown = remember(found, dubbed) {
        found.videos
            .filter { versions == null || VideoChoice.isDub(it) == dubbed }
            .sortedByDescending { VideoChoice.height(it.quality) ?: 0 }
    }
    // The list keeps the height of its longer part, so the tabs stay under the finger that switches them.
    var tallest by remember(found) { mutableIntStateOf(0) }
    val least = with(LocalDensity.current) { tallest.toDp() }
    Column(Modifier.heightIn(min = least).onSizeChanged { tallest = maxOf(tallest, it.height) }) {
        shown.forEachIndexed { index, video ->
            val label = if (versions == null) video.quality else VideoChoice.withoutVersion(video.quality)
            // The site is named only to tell two videos of the same quality apart.
            val twin = shown.count { it.quality == video.quality } > 1
            val from = video.server ?: siteNameOf(video.url).takeIf { twin }
            val sound = video.pairedAudio?.label?.takeIf { it.isNotBlank() }
            PickerRow(
                Icons.Outlined.HighQuality,
                label ?: stringResource(Res.string.player_server, found.videos.indexOf(video) + 1),
                { onPick(video) },
                CardPlace(index, shown.size),
                subtitle = listOfNotNull(from, sound).joinToString(", ").ifEmpty { null },
                selected = video == found.likely,
            )
        }
    }
}
