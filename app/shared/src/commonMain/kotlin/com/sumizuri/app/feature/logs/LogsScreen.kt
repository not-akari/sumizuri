package com.sumizuri.app.feature.logs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sumizuri.app.core.log.LogEntry
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.clear
import com.sumizuri.app.shared.resources.logs_copy
import com.sumizuri.app.shared.resources.logs_lines
import com.sumizuri.app.shared.resources.logs_search
import com.sumizuri.app.shared.resources.logs_title
import com.sumizuri.app.ui.kit.chips.ChipRow
import com.sumizuri.app.ui.kit.chips.FilterTabs
import com.sumizuri.app.ui.kit.input.AppSearchBar
import com.sumizuri.app.ui.kit.page.PageGutter
import com.sumizuri.app.ui.kit.page.PageTopBar
import com.sumizuri.app.ui.kit.page.ReadableColumn
import com.sumizuri.app.ui.kit.scroll.RegisterScrollTarget
import org.jetbrains.compose.resources.stringResource

// How wide the page may grow on a big window, so the lines have room beside the list of areas.
private val WideLogWidth = 1180.dp
private val AreaPanelWidth = 220.dp

// The page shows the areas down the side from this width of its own, which leaves the lines enough room beside them.
private val WideFrom = 900.dp

// A report of the last time the app stopped, with copy and dismiss, or null when there is none.
class CrashCard(val report: String, val onCopy: () -> Unit, val onDismiss: () -> Unit)

// What the page shows now and how to change it, for both of its layouts.
private class LogsPick(
    val area: LogArea,
    val problemsOnly: Boolean,
    val details: Boolean,
    val query: String,
    val onArea: (LogArea) -> Unit,
    val onProblemsOnly: () -> Unit,
    val onDetails: () -> Unit,
    val onQuery: (String) -> Unit,
    val list: LazyListState,
)

// The lines the app has logged, newest first. A wide window shows the areas of the app down the side with their counts and problems, and a narrow one shows them as tabs. Above the lines sit a search and switches for problems only and for details.
@Composable
fun LogsScreen(
    entries: List<LogEntry>,
    startedAt: Long,
    crash: CrashCard?,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
) {
    var area by rememberSaveable { mutableStateOf(LogArea.Everything) }
    var problemsOnly by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(true) }
    var query by rememberSaveable { mutableStateOf("") }
    val words = query.trim()
    val filter = when {
        problemsOnly -> LogFilter.Problems
        details -> LogFilter.All
        else -> LogFilter.Info
    }
    val view = remember(entries, area, filter, words) { viewOf(entries, area, filter, words) }
    val rows = remember(view) { rowsOf(view.shown) }
    val pick = LogsPick(
        area,
        problemsOnly,
        details,
        query,
        onArea = { area = it },
        onProblemsOnly = { problemsOnly = !problemsOnly },
        // Asking for details while only problems show brings back every line.
        onDetails = {
            if (problemsOnly) {
                problemsOnly = false
                details = true
            } else {
                details = !details
            }
        },
        onQuery = { query = it },
        list = rememberLazyListState(),
    )
    val bar: @Composable () -> Unit = {
        PageTopBar(
            stringResource(Res.string.logs_title),
            subtitle = stringResource(Res.string.logs_lines, entries.size),
            onBack = onBack,
        ) {
            IconButton(onCopy) { Icon(Icons.Outlined.ContentCopy, stringResource(Res.string.logs_copy)) }
            IconButton(onClear) { Icon(Icons.Outlined.DeleteOutline, stringResource(Res.string.clear)) }
        }
    }
    // The layout follows the room the page itself has, not the window, which also holds the bar of tabs. The list keeps its place when a resize swaps the layout.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= WideFrom) {
            WideLogs(bar, view, rows, pick, crash, startedAt, words.isNotEmpty())
        } else {
            NarrowLogs(bar, view, rows, pick, crash, startedAt, words.isNotEmpty())
        }
    }
}

// A big window: the bar across the top, the areas down the left, and the search, switches and lines on the right. Nothing here hides while scrolling, as there is room for it all.
@Composable
private fun WideLogs(
    bar: @Composable () -> Unit,
    view: LogView,
    rows: List<LogRow>,
    pick: LogsPick,
    crash: CrashCard?,
    startedAt: Long,
    searching: Boolean,
) {
    ReadableColumn(WideLogWidth) {
        Column(Modifier.fillMaxSize()) {
            bar()
            Row(
                Modifier.fillMaxSize().padding(horizontal = PageGutter),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                AreaPanel(
                    view,
                    pick.area,
                    pick.onArea,
                    Modifier
                        .width(AreaPanelWidth)
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp, bottom = 16.dp),
                )
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppSearchBar(
                            pick.query,
                            pick.onQuery,
                            stringResource(Res.string.logs_search),
                            Modifier.weight(1f),
                        )
                        LevelSwitches(pick.problemsOnly, pick.details, pick.onProblemsOnly, pick.onDetails)
                    }
                    crash?.let { CrashReportCard(it, Modifier.padding(vertical = 6.dp)) }
                    val list = pick.list
                    RegisterScrollTarget(list)
                    LogList(rows, startedAt, searching, wide = true, list, PaddingValues(bottom = 24.dp))
                }
            }
        }
    }
}

// A phone or a narrow window: the bar, search, area tabs and switches stay above the lines. They do not slide over the lines, as text under text is hard to read.
@Composable
private fun NarrowLogs(
    bar: @Composable () -> Unit,
    view: LogView,
    rows: List<LogRow>,
    pick: LogsPick,
    crash: CrashCard?,
    startedAt: Long,
    searching: Boolean,
) {
    val tabs = LogArea.entries
        .filter { it == LogArea.Everything || it == pick.area || (view.counts[it] ?: 0) > 0 }
        .map { it to stringResource(it.label) }
    ReadableColumn {
        Column(Modifier.fillMaxSize()) {
            Column {
                bar()
                AppSearchBar(
                    pick.query,
                    pick.onQuery,
                    stringResource(Res.string.logs_search),
                    Modifier.padding(horizontal = PageGutter, vertical = 4.dp),
                )
                FilterTabs(
                    tabs,
                    pick.area,
                    pick.onArea,
                    contentPadding = PaddingValues(horizontal = PageGutter - 12.dp),
                )
                ChipRow(Modifier.padding(horizontal = PageGutter, vertical = 4.dp)) {
                    LevelSwitches(pick.problemsOnly, pick.details, pick.onProblemsOnly, pick.onDetails)
                }
                crash?.let { CrashReportCard(it, Modifier.padding(horizontal = PageGutter, vertical = 6.dp)) }
            }
            val list = pick.list
            RegisterScrollTarget(list)
            LogList(
                rows,
                startedAt,
                searching,
                wide = false,
                list,
                PaddingValues(
                    start = PageGutter - 10.dp,
                    end = PageGutter - 10.dp,
                    top = 4.dp,
                    bottom = 16.dp,
                ),
            )
        }
    }
}
