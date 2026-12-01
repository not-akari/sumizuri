package com.sumizuri.app.feature.logs

import com.sumizuri.app.core.log.LogEntry
import com.sumizuri.app.core.log.LogLevel
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.logs_all
import com.sumizuri.app.shared.resources.logs_area_all
import com.sumizuri.app.shared.resources.logs_area_app
import com.sumizuri.app.shared.resources.logs_area_library
import com.sumizuri.app.shared.resources.logs_area_performance
import com.sumizuri.app.shared.resources.logs_area_player
import com.sumizuri.app.shared.resources.logs_area_sources
import com.sumizuri.app.shared.resources.logs_area_sync
import com.sumizuri.app.shared.resources.logs_area_trackers
import com.sumizuri.app.shared.resources.logs_info
import com.sumizuri.app.shared.resources.logs_problems
import org.jetbrains.compose.resources.StringResource

// The parts of the app a line of the log comes from, found by its tag. A tag no part names is a source, as each source logs under its own name.
internal enum class LogArea(val label: StringResource, val tags: Set<String>) {
    Everything(Res.string.logs_area_all, emptySet()),
    App(
        Res.string.logs_area_app,
        setOf("app", "log", "crash", "setup", "profile", "storage", "secret", "work", "archive", "appupdate"),
    ),
    Performance(Res.string.logs_area_performance, setOf("perf", "images", "covers", "cover")),
    Sources(
        Res.string.logs_area_sources,
        setOf("sources", "source", "browse", "network", "wireguard", "browser", "desktop-browser", "challenge", "web"),
    ),
    Library(Res.string.logs_area_library, setOf("updates", "library", "migrate", "import", "downloads")),
    Sync(Res.string.logs_area_sync, setOf("sync", "backup")),
    Trackers(Res.string.logs_area_trackers, setOf("tracker")),
    Player(Res.string.logs_area_player, setOf("player", "mpv")),
}

private val byTag: Map<String, LogArea> = LogArea.entries.flatMap { area -> area.tags.map { it to area } }.toMap()

internal fun areaOf(tag: String): LogArea = byTag[tag] ?: LogArea.Sources

// How much of each line to show, from a level upward.
internal enum class LogFilter(val label: StringResource, val lowest: LogLevel) {
    All(Res.string.logs_all, LogLevel.Debug),
    Info(Res.string.logs_info, LogLevel.Info),
    Problems(Res.string.logs_problems, LogLevel.Warn),
}

// The lines one area and level show, newest first, how many lines each area holds at that level, and how many problems each holds at any level.
internal class LogView(val shown: List<LogEntry>, val counts: Map<LogArea, Int>, val problems: Map<LogArea, Int>)

internal fun viewOf(entries: List<LogEntry>, area: LogArea, filter: LogFilter, words: String = ""): LogView {
    val counts = HashMap<LogArea, Int>()
    val problems = HashMap<LogArea, Int>()
    val shown = ArrayList<LogEntry>()
    for (entry in entries.asReversed()) {
        val from = areaOf(entry.tag)
        if (entry.level >= LogLevel.Warn) {
            problems[from] = (problems[from] ?: 0) + 1
            problems[LogArea.Everything] = (problems[LogArea.Everything] ?: 0) + 1
        }
        if (entry.level.ordinal < filter.lowest.ordinal) continue
        counts[from] = (counts[from] ?: 0) + 1
        counts[LogArea.Everything] = (counts[LogArea.Everything] ?: 0) + 1
        if (area != LogArea.Everything && from != area) continue
        if (words.isNotEmpty() &&
            !entry.tag.contains(words, ignoreCase = true) &&
            !entry.message.contains(words, ignoreCase = true)
        ) {
            continue
        }
        shown += entry
    }
    return LogView(shown, counts, problems)
}
