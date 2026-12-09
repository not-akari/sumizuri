package com.sumizuri.app.feature.logs

import com.sumizuri.app.ui.kit.art.InkTextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.logs_crash_copy
import com.sumizuri.app.shared.resources.logs_crash_dismiss
import com.sumizuri.app.shared.resources.logs_crash_hint
import com.sumizuri.app.shared.resources.logs_crash_title
import com.sumizuri.app.shared.resources.logs_details
import com.sumizuri.app.shared.resources.logs_earlier_runs
import com.sumizuri.app.shared.resources.logs_no_match
import com.sumizuri.app.shared.resources.logs_problems_only
import com.sumizuri.app.shared.resources.logs_this_run
import com.sumizuri.app.ui.kit.card.AppCard
import com.sumizuri.app.ui.kit.card.AppSectionLabel
import com.sumizuri.app.ui.kit.chips.ToggleChip
import com.sumizuri.app.ui.kit.scroll.mouseDragScroll
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The areas of the log as a list down the side of a wide page: each with how many lines it holds, and a mark with the number of problems in it when there are any.
@Composable
internal fun AreaPanel(view: LogView, area: LogArea, onArea: (LogArea) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (each in LogArea.entries) {
            val count = view.counts[each] ?: 0
            if (count == 0 && each != LogArea.Everything && each != area) continue
            val chosen = each == area
            val problems = view.problems[each] ?: 0
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (chosen) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable { onArea(each) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(each.label),
                    Modifier.weight(1f),
                    color = if (chosen) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
                if (problems > 0) ProblemMark(problems)
                Text(
                    count.toString(),
                    color = MaterialTheme.colorScheme.outline,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
    }
}

// The number of problems of an area in the color of a warning.
@Composable
private fun ProblemMark(count: Int) {
    Text(
        count.toString(),
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f))
            .padding(horizontal = 7.dp, vertical = 1.dp),
        color = MaterialTheme.colorScheme.tertiary,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

// The two switches of what to show: only problems, and the detail lines the sources write for every request. Both always stay in place.
@Composable
internal fun LevelSwitches(problemsOnly: Boolean, details: Boolean, onProblemsOnly: () -> Unit, onDetails: () -> Unit) {
    ToggleChip(stringResource(Res.string.logs_problems_only), problemsOnly, onProblemsOnly)
    ToggleChip(stringResource(Res.string.logs_details), details && !problemsOnly, onDetails)
}

// The lines, newest first, under a heading for this run and one for earlier runs, as rows on a wide page and in groups on a phone. Each row keeps its own key, so new lines coming in on top never move the ones being read.
@Composable
internal fun LogList(
    rows: List<LogRow>,
    startedAt: Long,
    searching: Boolean,
    wide: Boolean,
    list: LazyListState,
    padding: PaddingValues,
) {
    val firstEarlier = rows.indexOfFirst { it.entry.time < startedAt }
    val thisRun = if (firstEarlier < 0) rows else rows.subList(0, firstEarlier)
    val earlier = if (firstEarlier < 0) emptyList() else rows.subList(firstEarlier, rows.size)
    // A phone shows the lines of one place together under one heading.
    val groups = remember(rows, wide) {
        if (wide) null else groupsOf(thisRun, startedAt) to groupsOf(earlier, startedAt)
    }
    SelectionContainer {
        LazyColumn(
            Modifier.fillMaxSize().mouseDragScroll(list),
            state = list,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(if (wide) 2.dp else 6.dp),
        ) {
            if (rows.isEmpty() && searching) {
                item(key = "empty") {
                    Text(
                        stringResource(Res.string.logs_no_match),
                        Modifier.padding(10.dp),
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
            if (thisRun.isNotEmpty()) {
                item(key = "this run") { RunLabel(Res.string.logs_this_run) }
                if (groups == null) {
                    items(thisRun, key = { it.key }, contentType = { "line" }) { LogLine(it, startedAt, wide = true) }
                } else {
                    items(groups.first, key = { it.key }, contentType = { "group" }) { PhoneGroup(it, startedAt) }
                }
            }
            if (earlier.isNotEmpty()) {
                item(key = "earlier") { RunLabel(Res.string.logs_earlier_runs) }
                if (groups == null) {
                    items(earlier, key = { it.key }, contentType = { "line" }) { LogLine(it, startedAt, wide = true) }
                } else {
                    items(groups.second, key = { it.key }, contentType = { "group" }) { PhoneGroup(it, startedAt) }
                }
            }
        }
    }
}

@Composable
private fun RunLabel(text: StringResource) {
    Box(Modifier.padding(start = 10.dp)) { AppSectionLabel(text) }
}

// The error that stopped the app, the way to copy the whole report into a bug report, and the way to put it away.
@Composable
internal fun CrashReportCard(crash: CrashCard, modifier: Modifier = Modifier) {
    val error = crash.report
        .lineSequence()
        .firstOrNull { it.startsWith("Error: ") }
        ?.removePrefix("Error: ")
    AppCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
                Text(
                    stringResource(Res.string.logs_crash_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                stringResource(Res.string.logs_crash_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            error?.let {
                Text(it, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                InkTextButton(crash.onDismiss) { Text(stringResource(Res.string.logs_crash_dismiss)) }
                InkTextButton(crash.onCopy) { Text(stringResource(Res.string.logs_crash_copy)) }
            }
        }
    }
}
