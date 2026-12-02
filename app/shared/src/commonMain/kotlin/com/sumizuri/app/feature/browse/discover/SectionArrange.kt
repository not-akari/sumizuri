package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sumizuri.app.data.browse.BrowseSection
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_arrange_hint
import com.sumizuri.app.ui.kit.page.PageList
import com.sumizuri.app.ui.kit.scroll.keepsMouseDrag
import org.jetbrains.compose.resources.stringResource

// The space between the bars while they are arranged.
private val BarGap = 8.dp

// The parts as their bars alone, so the whole page fits in sight, each with a handle that drags it up or down. A bar takes the place of the next one once it has gone past half of it, so it stays under the finger, and the new order is kept when it is let go. The arrows, the sheet, hiding and removing work here too.
@Composable
internal fun ArrangeList(sections: List<BrowseSection>, layout: LayoutCalls, onChange: (String) -> Unit) {
    val ids = sections.map { it.id }
    val byId = sections.associateBy { it.id }
    var order by remember { mutableStateOf(ids) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    // The order follows the saved one unless a drag is on, or was let go and is not saved yet.
    LaunchedEffect(ids) { if (dragging == null) order = ids }
    val list = rememberLazyListState()
    val gap = with(LocalDensity.current) { BarGap.toPx() }
    val latest by rememberUpdatedState(sections)

    fun follow() {
        val id = dragging ?: return
        val index = order.indexOf(id)
        val toward = if (offset > 0) index + 1 else index - 1
        val other = order.getOrNull(toward) ?: return
        val step = (sizeOf(list, other) ?: return) + gap
        if (kotlin.math.abs(offset) > step / 2) {
            order = order.toMutableList().apply { add(toward, removeAt(index)) }
            offset -= if (offset > 0) step else -step
        }
    }

    PageList(state = list, gap = BarGap, mouseDrag = false) {
        item(key = "hint") {
            Text(
                stringResource(Res.string.browse_arrange_hint),
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        for (id in order) {
            val section = byId[id] ?: continue
            item(key = "bar:$id") {
                val held = dragging == id
                val handle = Modifier.keepsMouseDrag().pointerInput(id) {
                    detectDragGestures(
                        onDragStart = {
                            dragging = id
                            offset = 0f
                        },
                        onDragEnd = {
                            dragging = null
                            offset = 0f
                            val now = latest.associateBy { it.id }
                            layout.onSections(order.mapNotNull { now[it] })
                        },
                        onDragCancel = {
                            dragging = null
                            offset = 0f
                        },
                    ) { change, amount ->
                        change.consume()
                        offset += amount.y
                        follow()
                    }
                }
                SectionBar(
                    section,
                    movesOf(sections, id, layout) { onChange(id) },
                    (if (held) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer { if (held) translationY = offset }
                        .graphicsLayer {
                            if (held) {
                                scaleX = 1.01f
                                scaleY = 1.01f
                            }
                        },
                    handle = handle,
                )
            }
        }
    }
}

// How tall the bar of a part is now, when it is in sight.
private fun sizeOf(list: LazyListState, id: String): Int? = list.layoutInfo.visibleItemsInfo
    .firstOrNull { it.key == "bar:$id" }
    ?.size

// What the buttons of the bar of one part do: move it up or down a place, open its sheet, hide or show it, and remove it.
internal fun movesOf(
    sections: List<BrowseSection>,
    id: String,
    layout: LayoutCalls,
    onChange: () -> Unit,
): SectionMoves {
    val index = sections.indexOfFirst { it.id == id }
    return SectionMoves(
        onUp = { layout.onSections(sections.moved(id, -1)) }.takeIf { index > 0 },
        onDown = { layout.onSections(sections.moved(id, 1)) }.takeIf { index < sections.lastIndex },
        onChange = onChange,
        onHide = { layout.onSections(sections.changed(id) { it.copy(hidden = !it.hidden) }) },
        onRemove = { layout.onSections(sections.filter { it.id != id }) },
    )
}
