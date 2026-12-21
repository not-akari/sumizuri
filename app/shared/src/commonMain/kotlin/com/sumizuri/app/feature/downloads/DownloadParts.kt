package com.sumizuri.app.feature.downloads

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.sumizuri.app.data.db.download.DownloadEntity
import com.sumizuri.app.data.download.missedQuality
import com.sumizuri.app.feature.browse.manage.onRightClick
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.download_choose
import com.sumizuri.app.shared.resources.download_saved_as
import com.sumizuri.app.shared.resources.download_saved_instead
import com.sumizuri.app.shared.resources.download_saved_missed
import org.jetbrains.compose.resources.stringResource

// The round button that saves an episode or tries it again. Holding it, or a press of the right mouse button, opens the choice of quality where there is one.
@Composable
internal fun SaveButton(onClick: () -> Unit, onChoose: (() -> Unit)?, size: Dp, content: @Composable () -> Unit) {
    if (onChoose == null) {
        IconButton(onClick, Modifier.size(size), content = content)
        return
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = stringResource(Res.string.download_choose),
                onLongClick = onChoose,
                onClick = onClick,
            ).onRightClick(onChoose),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// What a saved episode was saved in, and the quality that was picked when it could not be had, or null when there is nothing to say.
@Composable
internal fun savedQualityText(download: DownloadEntity): String? {
    val missed = remember(download) { download.missedQuality }
    val saved = download.savedAs
    return when {
        missed != null && saved != null -> stringResource(Res.string.download_saved_instead, saved, missed)
        missed != null -> stringResource(Res.string.download_saved_missed, missed)
        saved != null -> stringResource(Res.string.download_saved_as, saved)
        else -> null
    }
}
