package com.sumizuri.app.feature.browse.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.ui.kit.cover.PlaceBlock
import com.sumizuri.app.ui.kit.cover.PlaceGroup
import com.sumizuri.app.ui.kit.cover.PlaceLine
import com.sumizuri.app.ui.kit.cover.TilePlace
import com.sumizuri.app.ui.kit.page.PageGutter

// How many circles and covers the first look of Browse holds, more than fit, so the edge is never empty.
private const val StripCircles = 8
private const val RowCovers = 8

// The shape of Browse while it is read for the first time: the strip of sources, a spotlight, and a heading over a row of covers, all breathing together, so the page does not jump when it fills.
@Composable
internal fun BrowsePlace() {
    PlaceGroup(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(StripCircles) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PlaceBlock(Modifier.size(54.dp), CircleShape)
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val height = if (maxWidth >= 720.dp - PageGutter * 2) 280.dp else 200.dp
                PlaceBlock(Modifier.fillMaxWidth().height(height), RoundedCornerShape(28.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PlaceLine(0.3f, 18.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(LocalRowGap)) {
                    repeat(RowCovers) { TilePlace(Modifier.width(RowCoverWidth)) }
                }
            }
        }
    }
}

// The covers of the first look match the rows Browse shows by default.
private val RowCoverWidth = 124.dp
private val LocalRowGap = 12.dp
