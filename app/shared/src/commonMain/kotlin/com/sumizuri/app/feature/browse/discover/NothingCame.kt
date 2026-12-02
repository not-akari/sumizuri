package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sumizuri.app.data.browse.fromSources
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_manage
import com.sumizuri.app.shared.resources.browse_nothing_came_all
import com.sumizuri.app.shared.resources.browse_nothing_came_one
import com.sumizuri.app.shared.resources.browse_nothing_came_title
import com.sumizuri.app.shared.resources.browse_open_source
import com.sumizuri.app.shared.resources.browse_retry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.art.InkButton
import com.sumizuri.app.ui.kit.art.InkOutlinedButton
import com.sumizuri.app.ui.kit.card.softCard
import com.sumizuri.app.ui.motion.entrance
import org.jetbrains.compose.resources.stringResource

// Whether every part that shows a list of the sources is done and came back with nothing, so the page says so instead of standing empty. A part still asking, or not asked yet, never counts.
internal fun nothingCame(slices: List<Slice>): Boolean {
    val lists = slices.filter { !it.section.hidden && it.section.content.fromSources }
    return lists.isNotEmpty() &&
        lists.all { slice ->
            val page = slice.page
            slice.items.isEmpty() && page != null && !page.loading && (page.ended || page.settled)
        }
}

// The card in place of the parts when the sources sent nothing: what happened in plain words, a way to ask again, and a way to the source itself, where a site that wants a check can be opened, or to the sources when they are mixed.
@Composable
internal fun NothingCame(chosen: InstalledSource?, calls: DiscoverCalls, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .entrance()
            .softCard()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.CloudOff, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            stringResource(Res.string.browse_nothing_came_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (chosen != null) {
                stringResource(Res.string.browse_nothing_came_one, chosen.name)
            } else {
                stringResource(Res.string.browse_nothing_came_all)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton(calls.onRefresh) { Text(stringResource(Res.string.browse_retry)) }
            if (chosen != null) {
                InkOutlinedButton({ calls.onOpenSource(chosen) }) {
                    Text(stringResource(Res.string.browse_open_source, chosen.name))
                }
            } else {
                InkOutlinedButton(calls.onManage) { Text(stringResource(Res.string.browse_manage)) }
            }
        }
    }
}
