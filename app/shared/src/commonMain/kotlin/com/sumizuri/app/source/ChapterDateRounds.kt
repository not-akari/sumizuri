package com.sumizuri.app.source

import com.sumizuri.app.source.model.SourceEntry

// The format lets a source be asked for chapter dates this many times after its list shows.
private const val MaxRounds = 80

// Asks a source for the dates its chapter list lacked, round after round, handing on each round as it comes. It stops when the source says nothing is left, or quietly when a round fails, since the list works without dates.
suspend fun Source.chapterDateRounds(entry: SourceEntry, take: suspend (Map<String, Long>) -> Unit) {
    repeat(MaxRounds) {
        val round = (chapterDates(entry) as? SourceResult.Ok)?.value ?: return
        if (round.dates.isNotEmpty()) take(round.dates)
        if (round.remaining <= 0) return
    }
}
