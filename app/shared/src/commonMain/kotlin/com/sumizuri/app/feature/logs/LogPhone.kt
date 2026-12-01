package com.sumizuri.app.feature.logs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumizuri.app.core.log.LogLevel
import com.sumizuri.app.ui.kit.chips.SoftChip
import com.sumizuri.app.ui.kit.menu.AppMenu
import com.sumizuri.app.ui.kit.menu.AppMenuItem
import org.jetbrains.compose.resources.stringResource

// Lines this close together from the same place sit under one heading.
private const val GroupWithinMs = 60_000L

// Rows in a row from the same place, newest first, with a key that stays the same as newer rows join it.
internal class LogGroup(val tag: String, val rows: List<LogRow>, val key: Long)

// Puts rows next to each other that came from the same place within a minute under one heading, so a phone does not repeat the name of a source on every line. A group never spans the start of this run.
internal fun groupsOf(rows: List<LogRow>, startedAt: Long): List<LogGroup> {
    val groups = ArrayList<LogGroup>()
    var current = ArrayList<LogRow>()
    fun close() {
        if (current.isEmpty()) return
        groups += LogGroup(current.first().entry.tag, current, current.last().key)
        current = ArrayList()
    }
    for (row in rows) {
        val last = current.lastOrNull()?.entry
        val joins = last != null &&
            last.tag.equals(row.entry.tag, ignoreCase = true) &&
            last.time - row.entry.time < GroupWithinMs &&
            (last.time < startedAt) == (row.entry.time < startedAt)
        if (!joins) close()
        current += row
    }
    close()
    return groups
}

// The area chosen, as a chip that opens a menu of all areas with how many lines each holds. It takes the place of a row of tabs on a phone.
@Composable
internal fun AreaChip(view: LogView, area: LogArea, onArea: (LogArea) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SoftChip(
            selected = area != LogArea.Everything,
            onClick = { open = true },
            label = { Text(stringResource(area.label)) },
            trailingIcon = { Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp)) },
        )
        AppMenu(open, { open = false }) {
            for (each in LogArea.entries) {
                val count = view.counts[each] ?: 0
                if (count == 0 && each != LogArea.Everything && each != area) continue
                AppMenuItem(
                    text = stringResource(each.label),
                    icon = null,
                    onClick = {
                        onArea(each)
                        open = false
                    },
                    trailing = count.toString(),
                    chosen = each == area,
                )
            }
        }
    }
}

// A group on a phone: where the lines came from and when, once, with each line under it. A problem sits on a faint wash of its color with a dot, and a detail line is smaller and quieter.
@Composable
internal fun PhoneGroup(group: LogGroup, startedAt: Long) {
    val worst = group.rows.maxOf { it.entry.level }
    val newest = group.rows.first().entry
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                group.tag,
                Modifier.weight(1f),
                color = if (worst >= LogLevel.Warn) levelColor(worst) else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                whenOf(newest.time, startedAt),
                color = MaterialTheme.colorScheme.outline,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        for (row in group.rows) PhoneLine(row)
    }
}

@Composable
private fun PhoneLine(row: LogRow) {
    val level = row.entry.level
    if (level >= LogLevel.Warn) {
        val color = levelColor(level)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(color.copy(alpha = 0.1f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .padding(top = 6.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Column(Modifier.weight(1f)) {
                Message(row.entry.message, detail = false)
                Repeats(row.repeats)
            }
        }
    } else {
        Column {
            Message(row.entry.message, detail = level == LogLevel.Debug)
            Repeats(row.repeats)
        }
    }
    if (level != LogLevel.Debug) Spacer(Modifier.size(1.dp))
}
