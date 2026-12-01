package com.sumizuri.app.ui.kit.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.sumizuri.app.ui.kit.scroll.SideArrows
import com.sumizuri.app.ui.kit.scroll.mouseDragScroll
import com.sumizuri.app.ui.kit.scroll.stepPage

// A row of a page that scrolls sideways to the edges of the window, its first item in line with the rest of the page. A finger or a mouse drag moves it, and a mouse over it gets an arrow at each end.
@Composable
fun EdgeRow(list: LazyListState, gap: Dp, modifier: Modifier = Modifier, content: LazyListScope.() -> Unit) {
    SideArrows(
        list.canScrollBackward,
        list.canScrollForward,
        { list.stepPage(it) },
        modifier.bleed(PageGutter).fillMaxWidth(),
    ) {
        LazyRow(
            Modifier.fillMaxWidth().mouseDragScroll(list, horizontal = true),
            state = list,
            contentPadding = PaddingValues(horizontal = PageGutter),
            horizontalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }
}
