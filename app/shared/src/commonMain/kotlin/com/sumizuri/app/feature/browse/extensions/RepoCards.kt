package com.sumizuri.app.feature.browse.extensions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.model.Repo
import com.sumizuri.app.data.share.ShareKind
import com.sumizuri.app.data.share.reposData
import com.sumizuri.app.data.sources.SourceUpdate
import com.sumizuri.app.feature.browse.manage.PinBadge
import com.sumizuri.app.feature.browse.manage.SourceMenu
import com.sumizuri.app.feature.browse.manage.onRightClick
import com.sumizuri.app.feature.share.ShareDialog
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_add
import com.sumizuri.app.shared.resources.browse_share_repos
import com.sumizuri.app.shared.resources.ext_edit_new_row
import com.sumizuri.app.shared.resources.ext_edit_new_row_hint
import com.sumizuri.app.shared.resources.extensions_add_file
import com.sumizuri.app.shared.resources.extensions_add_file_hint
import com.sumizuri.app.shared.resources.extensions_add_repo
import com.sumizuri.app.shared.resources.more
import com.sumizuri.app.shared.resources.remove
import com.sumizuri.app.shared.resources.repo_move_button
import com.sumizuri.app.shared.resources.repos_add_repo_hint
import com.sumizuri.app.shared.resources.share_kind_repos
import com.sumizuri.app.shared.resources.share_title
import com.sumizuri.app.shared.resources.sources_update_versions
import com.sumizuri.app.shared.resources.update
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.repo.versionText
import com.sumizuri.app.ui.kit.art.InkCircularProgressIndicator
import com.sumizuri.app.ui.kit.art.InkTonalButton
import com.sumizuri.app.ui.kit.card.softCard
import com.sumizuri.app.ui.kit.card.softPress
import com.sumizuri.app.ui.kit.cover.SourceRing
import com.sumizuri.app.ui.kit.cover.shownName
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import com.sumizuri.app.ui.kit.page.EdgeRow
import com.sumizuri.app.ui.motion.entrance
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// How wide a page must be for the three ways to sit side by side.
private val WaysInLine = 760.dp

// The three ways to get sources as cards: a repo, which leads, a file, and one of the person's own. A wide page has them side by side with a line on each, a phone has them as three small tiles in a row.
@Composable
internal fun WayCards(calls: ReposCalls, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val small = maxWidth < WaysInLine
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(if (small) 8.dp else 12.dp),
        ) {
            val each = Modifier.weight(1f).fillMaxHeight()
            WayCard(
                Way(Icons.Outlined.Storefront, Res.string.extensions_add_repo, Res.string.repos_add_repo_hint, true),
                small,
                calls.onAddRepo,
                each,
            )
            WayCard(
                Way(
                    Icons.Outlined.FileOpen,
                    Res.string.extensions_add_file,
                    Res.string.extensions_add_file_hint,
                    false,
                ),
                small,
                calls.onAddFile,
                each,
            )
            WayCard(
                Way(Icons.Outlined.Code, Res.string.ext_edit_new_row, Res.string.ext_edit_new_row_hint, false),
                small,
                calls.onNewSource,
                each,
            )
        }
    }
}

// What one way shows: its icon, its name, the line on what it does, and whether it is the main way.
private class Way(val icon: ImageVector, val title: StringResource, val hint: StringResource, val strong: Boolean)

@Composable
private fun WayCard(way: Way, small: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val mark: @Composable () -> Unit = {
        Box(
            Modifier
                .size(if (small) 40.dp else 48.dp)
                .clip(CircleShape)
                .background(if (way.strong) scheme.primary else scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                way.icon,
                null,
                Modifier.size(22.dp),
                tint = if (way.strong) scheme.onPrimary else scheme.onPrimaryContainer,
            )
        }
    }
    if (small) {
        Column(
            modifier.softPress(onClick).padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            mark()
            Text(
                stringResource(way.title),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        return
    }
    Row(
        modifier.softPress(onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        mark()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(way.title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(way.hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// A source with a newer version: its icon, its name, the versions, and its own Update.
@Composable
internal fun UpdateCard(update: SourceUpdate, busy: Boolean, calls: ReposCalls, modifier: Modifier) {
    Row(
        modifier.softCard().padding(start = 12.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SourceRing(update.available.iconUrl, update.installedId, size = 36.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                update.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(
                    Res.string.sources_update_versions,
                    versionText(update.have),
                    versionText(update.available.version),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
        if (busy) {
            InkCircularProgressIndicator(Modifier.padding(horizontal = 16.dp).size(22.dp), strokeWidth = 2.dp)
        } else {
            InkTonalButton({ calls.onUpdate(update) }, Modifier.height(34.dp)) {
                Text(stringResource(Res.string.update), maxLines = 1)
            }
        }
    }
}

// The menu of a repo: move its sources to another repo when there is one, and remove it.
@Composable
internal fun RepoMenu(repo: Repo, canMove: Boolean, calls: ReposCalls) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Icon(Icons.Outlined.MoreVert, stringResource(Res.string.more), tint = MaterialTheme.colorScheme.outline)
        }
        AppMenu(open, { open = false }) {
            if (canMove) {
                Item(Res.string.repo_move_button, Icons.Outlined.SwapHoriz) {
                    open = false
                    calls.onMoveRepo(repo)
                }
            }
            Item(Res.string.remove, Icons.Outlined.DeleteOutline) {
                open = false
                calls.onRemoveRepo(repo)
            }
        }
    }
}

// The button in the bar that adds a repo, a file or a source of the person's own, and shares the repos added.
@Composable
internal fun AddMenu(calls: ReposCalls) {
    var open by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val repos by LocalAppContainer.current.repos.repos
        .collectAsStateWithLifecycle(emptyList())
    if (sharing) {
        val data = remember(repos) { reposData(repos) }
        val name = stringResource(Res.string.share_kind_repos)
        ShareDialog(stringResource(Res.string.share_title, name), "Sumizuri", ShareKind.Repos, data) { sharing = false }
    }
    Box {
        IconButton({ open = true }) { Icon(Icons.Outlined.Add, stringResource(Res.string.browse_add)) }
        AppMenu(open, { open = false }) {
            Item(Res.string.extensions_add_repo, Icons.Outlined.Storefront) {
                open = false
                calls.onAddRepo()
            }
            Item(Res.string.extensions_add_file, Icons.Outlined.FileOpen) {
                open = false
                calls.onAddFile()
            }
            Item(Res.string.ext_edit_new_row, Icons.Outlined.Code) {
                open = false
                calls.onNewSource()
            }
            if (repos.isNotEmpty()) {
                Item(Res.string.browse_share_repos, Icons.Outlined.Share) {
                    open = false
                    sharing = true
                }
            }
        }
    }
}

@Composable
private fun Item(label: StringResource, icon: ImageVector, onClick: () -> Unit) {
    AppMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
    )
}
