package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.discover_hide
import com.sumizuri.app.shared.resources.discover_hide_suggestion
import com.sumizuri.app.shared.resources.discover_hide_suggestion_message
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.ui.kit.dialog.ConfirmDialog
import org.jetbrains.compose.resources.stringResource

// Hiding a suggestion of Browse: a long press or the right button on a title of a source asks to hide it. It stays out of every list, and each title hidden from a source counts against that source when All picks the sources it mixes.

// What a long press on a suggestion does, given by the page to every list of it.
internal val LocalHideSuggestion = compositionLocalOf<((Pick) -> Unit)?> { null }

// The right button of a mouse does what a long press does.
internal fun Modifier.menuPress(onMenu: (() -> Unit)?): Modifier = if (onMenu == null) {
    this
} else {
    pointerInput(onMenu) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                    event.changes.forEach { it.consume() }
                    onMenu()
                }
            }
        }
    }
}

// What a long press on a title does: only a title of a source can be hidden, not one of the library.
@Composable
internal fun hideOf(shown: Shown): (() -> Unit)? {
    val hide = LocalHideSuggestion.current ?: return null
    return (shown as? Pick)?.let { { hide(it) } }
}

// A title that opens with a tap and offers to be hidden with a long press or the right button.
@Composable
internal fun Modifier.suggestionClick(shown: Shown, onClick: () -> Unit): Modifier {
    val hide = hideOf(shown)
    return menuPress(hide).combinedClickable(onLongClick = hide, onClick = onClick)
}

// Asks before a suggestion is hidden, saying its source moves down in All.
@Composable
internal fun HideSuggestionDialog(pick: Pick, onHide: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        stringResource(Res.string.discover_hide_suggestion),
        stringResource(Res.string.discover_hide_suggestion_message, pick.entry.title, pick.source.name),
        stringResource(Res.string.discover_hide),
        onConfirm = onHide,
        onDismiss = onDismiss,
    )
}

// The list without the suggestions hidden one by one.
internal fun FeedPage.withoutHidden(hidden: Set<String>): FeedPage =
    if (hidden.isEmpty()) this else copy(picks = picks.filter { it.key !in hidden })

// The sources All mixes: the pinned ones first, then the ones with the most titles in the library, each hidden suggestion of a source a point against it. Ties keep the order of the strip.
internal fun mixOf(
    strip: List<InstalledSource>,
    pinned: Set<String>,
    held: Map<String, Int>,
    hidden: Set<String>,
    count: Int,
): List<InstalledSource> {
    val against = hidden.groupingBy { it.substringBefore('|') }.eachCount()
    return strip
        .sortedWith(
            compareByDescending<InstalledSource> { it.id in pinned }
                .thenByDescending { (held[it.id] ?: 0) - (against[it.id] ?: 0) },
        ).take(count)
}
