package com.sumizuri.app.feature.browse.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.browse.FolderKey
import com.sumizuri.app.data.browse.SourceFolder
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.folder_new
import com.sumizuri.app.shared.resources.sources_count
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.card.softPress
import com.sumizuri.app.ui.kit.cover.SourceMark
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// How tall every folder card is, the new one too, so a line of them stays even, and the narrowest one gets, so a phone has two in a line.
private val TileHeight = 128.dp
internal val FolderTileMin = 150.dp

// How many sources a face of a folder shows.
private const val FaceSources = 4

// The face of a folder: the icons of the first sources in it two by two, one large when it holds one, or the mark of the folder while it is empty. Folders tell apart by what is in them, not only by a name.
@Composable
internal fun FolderFace(
    key: FolderKey,
    sources: List<InstalledSource>,
    size: Dp,
    shape: Shape = RoundedCornerShape(size * 0.3f),
) {
    val colors = MaterialTheme.colorScheme
    val shown = sources.take(FaceSources)
    Box(Modifier.size(size).clip(shape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
        when (shown.size) {
            0 -> Icon(folderIcon(key), null, Modifier.size(size * 0.45f), tint = colors.onSecondaryContainer)

            1 -> SourceMark(shown[0].iconUrl, size = size * 0.62f, sourceId = shown[0].id)

            else -> {
                // A round face keeps its icons nearer the middle, so its edge never cuts them.
                val icon = if (shape == CircleShape) size * 0.3f else size * 0.38f
                val gap = size * 0.05f
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    for (line in shown.chunked(2)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (source in line) SourceMark(source.iconUrl, size = icon, sourceId = source.id)
                            if (line.size == 1) Spacer(Modifier.size(icon))
                        }
                    }
                }
            }
        }
    }
}

// One folder as a card: its face with its menu beside it, then its name and how many sources it holds. A tap opens it.
@Composable
internal fun FolderTile(folder: SourceFolder, onOpen: () -> Unit, modifier: Modifier, menu: @Composable () -> Unit) {
    Column(
        modifier.height(TileHeight).softPress(onOpen).padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 2.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            FolderFace(folder.key, folder.sources, 54.dp)
            Spacer(Modifier.weight(1f))
            menu()
        }
        Column(Modifier.padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                folderTitle(folder.key, folder.name),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pluralStringResource(Res.plurals.sources_count, folder.sources.size, folder.sources.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// The card at the end of the folders that makes a new one: a dashed outline as tall as a folder, which asks for a name.
@Composable
internal fun NewFolderTile(onCreate: (String) -> Unit, modifier: Modifier = Modifier) {
    var asking by remember { mutableStateOf(false) }
    val line = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    val corner = MaterialTheme.shapes.small.topStart
    Column(
        modifier
            .height(TileHeight)
            .softPress({ asking = true })
            .drawBehind {
                drawRoundRect(
                    line,
                    cornerRadius = CornerRadius(corner.toPx(size, this)),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                )
            }.padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.Add, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(Res.string.folder_new),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (asking) {
        FolderNameDialog("", {
            asking = false
            onCreate(it)
        }) { asking = false }
    }
}
