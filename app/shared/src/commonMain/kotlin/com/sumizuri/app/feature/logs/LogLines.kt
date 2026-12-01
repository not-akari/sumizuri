package com.sumizuri.app.feature.logs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumizuri.app.core.log.LogEntry
import com.sumizuri.app.core.log.LogLevel
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.logs_repeats
import com.sumizuri.app.shared.resources.logs_show_all
import com.sumizuri.app.shared.resources.logs_show_less
import com.sumizuri.app.ui.text.agoText
import org.jetbrains.compose.resources.stringResource

// A long message shows this many lines until it is opened. A detail line is only cut, as it is seldom worth opening.
private const val CutAfterLines = 4
private const val DetailCutAfterLines = 3

// One row of the list: the newest of the lines written the same in a row, how many there were, and a key that stays the same as more of them come.
internal class LogRow(val entry: LogEntry, val repeats: Int, val key: Long)

// Lines written again and again in a row, such as a site that stays out of reach, become one row with a count.
internal fun rowsOf(shown: List<LogEntry>): List<LogRow> {
    val rows = ArrayList<LogRow>()
    for (entry in shown) {
        val last = rows.lastOrNull()
        if (last != null && last.entry.level == entry.level && last.entry.tag == entry.tag &&
            last.entry.message == entry.message
        ) {
            rows[rows.size - 1] = LogRow(last.entry, last.repeats + 1, entry.number)
        } else {
            rows += LogRow(entry, 1, entry.number)
        }
    }
    return rows
}

@Composable
internal fun levelColor(level: LogLevel): Color = when (level) {
    LogLevel.Error -> MaterialTheme.colorScheme.error
    LogLevel.Warn -> MaterialTheme.colorScheme.tertiary
    LogLevel.Info -> MaterialTheme.colorScheme.primary
    LogLevel.Debug -> MaterialTheme.colorScheme.outlineVariant
}

// A line as a row. On a wide page the time, a dot of the level, where it came from and what it says sit in columns that line up from row to row. On a narrow one where it came from and when sit above what it says. Problems sit on a faint wash of their color, and detail lines are quieter and closer together.
@Composable
internal fun LogLine(row: LogRow, startedAt: Long, wide: Boolean) {
    val entry = row.entry
    val color = levelColor(entry.level)
    val problem = entry.level >= LogLevel.Warn
    val detail = entry.level == LogLevel.Debug
    val time = whenOf(entry.time, startedAt)
    val shape = RoundedCornerShape(8.dp)
    val frame = Modifier
        .fillMaxWidth()
        .clip(shape)
        .then(if (problem) Modifier.background(color.copy(alpha = 0.09f), shape) else Modifier)
        .padding(horizontal = 10.dp, vertical = if (detail) 2.dp else 6.dp)
    val tagColor = when {
        problem -> color
        detail -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    if (wide) {
        Row(frame, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                time,
                Modifier.width(80.dp),
                color = MaterialTheme.colorScheme.outline,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.End,
                maxLines = 1,
                lineHeight = 18.sp,
            )
            Box(
                Modifier
                    .padding(top = 6.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                entry.tag,
                Modifier.width(112.dp),
                color = tagColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
            )
            Column(Modifier.weight(1f)) {
                Message(entry.message, detail)
                Repeats(row.repeats)
            }
        }
    } else {
        if (detail) {
            DetailLine(row, time, frame)
            return
        }
        Column(frame, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(color))
                Text(
                    entry.tag,
                    Modifier.weight(1f, fill = false),
                    color = tagColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    time,
                    color = MaterialTheme.colorScheme.outline,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Repeats(row.repeats)
            }
            Message(entry.message, detail)
        }
    }
}

// On a narrow page a detail line takes one quiet row: where it came from, when, and what it says, run together.
@Composable
private fun DetailLine(row: LogRow, time: String, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val repeats = if (row.repeats > 1) stringResource(Res.string.logs_repeats, row.repeats) else null
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)) {
                append(row.entry.tag)
            }
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp)) { append("  $time  ") }
            append(row.entry.message)
            repeats?.let { withStyle(SpanStyle(color = colors.onSurfaceVariant)) { append("  ($it)") } }
        },
        modifier,
        color = colors.outline,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

// How many times the line was written in a row, shown only when more than once.
@Composable
internal fun Repeats(count: Int) {
    if (count < 2) return
    Text(
        stringResource(Res.string.logs_repeats, count),
        Modifier
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
    )
}

// What a line says, cut after a few lines when it is long, such as the stack of a freeze, with a way to see all of it.
@Composable
internal fun Message(text: String, detail: Boolean) {
    var open by remember(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    Text(
        text,
        color = if (detail) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
        fontSize = if (detail) 12.5.sp else 13.5.sp,
        lineHeight = 18.sp,
        maxLines = if (open) {
            Int.MAX_VALUE
        } else if (detail) {
            DetailCutAfterLines
        } else {
            CutAfterLines
        },
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!open) cut = it.hasVisualOverflow },
    )
    if (!detail && (cut || open)) {
        Text(
            stringResource(if (open) Res.string.logs_show_less else Res.string.logs_show_all),
            Modifier.clip(RoundedCornerShape(6.dp)).clickable { open = !open }.padding(vertical = 3.dp),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

// The time of a line: minutes and seconds into this run, or how long ago for a line of an earlier run.
@Composable
internal fun whenOf(time: Long, startedAt: Long): String {
    if (time < startedAt) return agoText(time)
    val seconds = (time - startedAt) / 1000
    val minutes = seconds / 60
    val clock = "${minutes % 60}:${(seconds % 60).toString().padStart(2, '0')}"
    return if (minutes >= 60) "${minutes / 60}:${clock.padStart(5, '0')}" else clock
}
