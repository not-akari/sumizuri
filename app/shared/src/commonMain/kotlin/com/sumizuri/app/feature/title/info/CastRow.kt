package com.sumizuri.app.feature.title.info

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.title_cast
import com.sumizuri.app.source.model.CastMember
import com.sumizuri.app.ui.kit.image.imageRequest
import com.sumizuri.app.ui.kit.page.EdgeRow
import com.sumizuri.app.ui.kit.scroll.mouseDragScroll
import org.jetbrains.compose.resources.stringResource

private val Photo = 60.dp
private val Cell = 76.dp
private val Gap = 10.dp

// The people of a title in a row that scrolls sideways: a round photo, the name and the part. A person the source has a list for opens it. On a phone the row runs to the edges of the screen and its words glow over the cover.
@Composable
internal fun CastRow(
    cast: List<CastMember>,
    sourceId: String,
    onOpen: (CastMember) -> Unit,
    modifier: Modifier = Modifier,
    edge: Boolean = false,
) {
    val list = rememberLazyListState()
    val people: LazyListScope.() -> Unit = {
        items(cast) { Person(it, sourceId, edge, onOpen) }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.title_cast),
            style = MaterialTheme.typography.labelLarge.copy(shadow = glowOf(edge)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (edge) {
            EdgeRow(list, Gap, content = people)
        } else {
            LazyRow(
                Modifier.fillMaxWidth().mouseDragScroll(list, horizontal = true),
                state = list,
                contentPadding = PaddingValues(0.dp),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                content = people,
            )
        }
    }
}

@Composable
private fun glowOf(on: Boolean): Shadow? =
    if (on) Shadow(MaterialTheme.colorScheme.background, blurRadius = 24f) else null

@Composable
private fun Person(person: CastMember, sourceId: String, overCover: Boolean, onOpen: (CastMember) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val glow = glowOf(overCover)
    val tap = if (person.feed !=
        null
    ) {
        Modifier.clip(MaterialTheme.shapes.small).clickable { onOpen(person) }
    } else {
        Modifier
    }
    Column(
        tap.width(Cell).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .padding(bottom = 4.dp)
                .size(Photo)
                .clip(CircleShape)
                .background(colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Person, null, Modifier.size(Photo * 0.5f), tint = colors.outline)
            person.imageUrl?.let {
                AsyncImage(
                    imageRequest(it, maxWidth = 180, sourceId = sourceId),
                    null,
                    Modifier.size(Photo),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Text(
            person.name,
            style = MaterialTheme.typography.labelMedium.copy(shadow = glow),
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        person.role?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall.copy(shadow = glow),
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
