package com.sumizuri.app.ui.kit.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// How wide a page must be for the tabs, the field and the buttons to share a line, and how wide the field is then.
private val OneLineFrom = 760.dp
private val FieldWidth = 340.dp

// The tools at the top of a page as Browse has them: tabs at the start, then a search field and other buttons at the end. A wide page has them on one line, and a narrow one puts the field above.
@Composable
fun ToolLine(
    field: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    tabs: @Composable () -> Unit = {},
    end: @Composable RowScope.() -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val oneLine = maxWidth >= OneLineFrom
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!oneLine) field(Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { tabs() }
                if (oneLine) field(Modifier.width(FieldWidth))
                end()
            }
        }
    }
}
