package com.sumizuri.app.feature.title.chapter

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.sumizuri.app.data.library.EpisodeStill
import com.sumizuri.app.data.library.chapterLock
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.feature.title.ChapterCallbacks
import com.sumizuri.app.feature.title.ChapterItem
import com.sumizuri.app.ui.kit.cover.MarkColors
import com.sumizuri.app.ui.kit.cover.rememberMarkColors
import com.sumizuri.app.ui.kit.image.ImageFilter
import com.sumizuri.app.ui.kit.image.imageRequest
import com.sumizuri.app.ui.text.agoText
import com.sumizuri.app.ui.text.numberedUnit

// The picture of an episode, wide like the video, with its state on it: a play mark on the next one, a lock on one held back, a tick on one watched and a bar along the bottom for how far it was watched. One watched is dimmed.
@Composable
internal fun EpisodePicture(
    art: Title,
    chapter: ChapterItem,
    next: Boolean,
    locked: Boolean,
    marks: MarkColors,
    modifier: Modifier = Modifier,
    // The picture of the season or the title, shown when the picture of the episode cannot be loaded.
    standIn: String? = null,
    // A cover of a book, such as a volume, is tall instead of wide like a video.
    tall: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val progress = chapter.progress
    // Each picture that fails gives way to the next, and with none left a plain mark shows.
    val tries = remember(art.coverUrl, standIn) { listOfNotNull(art.coverUrl, standIn).distinct() }
    var failed by remember(tries) { mutableIntStateOf(0) }
    val url = tries.getOrNull(failed)
    Box(
        modifier
            .aspectRatio(
                if (tall) 2f / 3f else 16f / 9f,
            ).clip(MaterialTheme.shapes.small)
            .background(colors.surfaceContainerHighest),
    ) {
        if (url != null) {
            AsyncImage(
                imageRequest(url, maxWidth = PictureWidth, sourceId = art.sourceId),
                null,
                Modifier.fillMaxSize().graphicsLayer { alpha = if (chapter.read) 0.45f else 1f },
                contentScale = ContentScale.Crop,
                filterQuality = ImageFilter,
                onError = { failed++ },
            )
        } else {
            Icon(
                if (tall) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.Movie,
                null,
                Modifier.align(Alignment.Center).size(26.dp),
                tint = colors.outline,
            )
        }
        when {
            next -> Badge(Modifier.align(Alignment.Center).size(34.dp), colors.primary) {
                Icon(
                    if (locked) Icons.Rounded.Lock else Icons.Rounded.PlayArrow,
                    null,
                    Modifier.size(if (locked) 17.dp else 21.dp),
                    tint = colors.onPrimary,
                )
            }

            locked && !chapter.read -> Badge(Modifier.align(Alignment.Center).size(28.dp), Shade) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(15.dp), tint = Color.White)
            }

            chapter.read -> Badge(Modifier.align(Alignment.Center).size(28.dp), Shade) {
                Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = Color.White)
            }
        }
        if (chapter.bookmarked) {
            Icon(
                Icons.Filled.Bookmark,
                null,
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp),
                tint = marks.bookmark,
            )
        }
        if (!chapter.read && progress != null) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Shade),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .background(marks.bar.firstOrNull() ?: colors.primary),
                )
            }
        }
    }
}

// One episode as a card of the grid: its picture, and under it its name and when it came out, with the button that saves it. A picked card has a ring.
@Composable
internal fun EpisodeGridCell(
    chapter: ChapterItem,
    art: Title,
    preview: Boolean,
    next: Boolean,
    selecting: Boolean,
    selected: Boolean,
    calls: ChapterCallbacks,
    modifier: Modifier = Modifier,
    download: RowDownload? = null,
    found: EpisodeStill? = null,
    standIn: String? = null,
    kind: Kind = Kind.Anime,
) {
    val colors = MaterialTheme.colorScheme
    val marks = rememberMarkColors()
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val lock = remember(chapter.name) { chapterLock(chapter.name) }
    // Only a video has episode names to find. A book shows its own name, such as Volume 2.
    val tall = kind != Kind.Anime
    val numbered = if (tall) {
        rowName(
            lock?.name ?: chapter.name,
            chapter.number,
            kind,
        )
    } else {
        numberedUnit(Kind.Anime, chapter.number)
    }
    val named = if (tall) null else episodeTitleOf(chapter.copy(name = lock?.name ?: chapter.name), numbered, found)
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .hoverable(hover)
            .chapterClicks(chapter, calls, selecting, preview)
            .background(if (hovered || selected) colors.onSurface.copy(alpha = 0.06f) else Color.Transparent)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box {
            EpisodePicture(
                art,
                chapter,
                next,
                lock != null,
                marks,
                if (selected) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.small) else Modifier,
                standIn,
                tall,
            )
            if (selecting) PickMark(selected, Modifier.align(Alignment.TopStart).padding(5.dp).size(20.dp))
        }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(horizontal = 2.dp)) {
                // The number and the date on one small line, over the name when there is one.
                val small =
                    listOfNotNull(numbered.takeIf { named != null }, chapter.at.takeIf { it > 0 }?.let { agoText(it) })
                Text(
                    named ?: numbered,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (chapter.read) FontWeight.Normal else FontWeight.SemiBold,
                    color = when {
                        next -> colors.primary
                        chapter.read -> colors.onSurfaceVariant
                        else -> colors.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (small.isNotEmpty()) {
                    Text(
                        small.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!selecting && !preview && download != null) ChapterDownloadButton(chapter.id, download)
        }
    }
}

// A round mark over the picture.
@Composable
private fun Badge(modifier: Modifier, fill: Color, content: @Composable () -> Unit) {
    Box(modifier.clip(CircleShape).background(fill), contentAlignment = Alignment.Center) { content() }
}

private val Shade = Color.Black.copy(alpha = 0.55f)

// The picture is asked for small, as a card is only a few hundred pixels wide.
private const val PictureWidth = 480
