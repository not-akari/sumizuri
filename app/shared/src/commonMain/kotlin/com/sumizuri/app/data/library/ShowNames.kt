package com.sumizuri.app.data.library

import com.sumizuri.app.data.model.Kind

// How the seasons, parts and cuts of one show are found to be one show on Browse, as the person set it. Each switch turns one kind of cut on or off, and the lists add the person's own words.
data class ShowRules(
    val on: Boolean = true,
    val kinds: Set<Kind> = setOf(Kind.Anime),
    val notes: Boolean = true,
    val years: Boolean = true,
    val subtitles: Boolean = true,
    val shortest: Int = DefaultShortest,
    val seasons: Boolean = true,
    val parts: Boolean = true,
    val roman: Boolean = true,
    // More words that name a season, such as Staffel or Saison.
    val seasonWords: List<String> = emptyList(),
    // Words or patterns taken out of every name.
    val cuts: List<String> = emptyList(),
    // Names that are always a show of their own.
    val never: List<String> = emptyList(),
) {
    // Whether the titles of a kind are joined at all.
    fun joins(kind: Kind): Boolean = on && kind in kinds

    internal val seasonOnward: Regex = seasonPattern(seasonWords)
    internal val ownCuts: List<Regex> = cuts.mapNotNull { line ->
        line.trim().takeIf { it.isNotEmpty() }?.let(
            ::patternOf,
        )
    }
    internal val neverKeys: Set<String> = never.map(::plainKey).filter { it.isNotEmpty() }.toSet()

    companion object {
        const val DefaultShortest = 5
        val ShortestRange = 1..20
    }
}

// The lines of a list that are not a pattern and are taken as plain words instead.
fun plainLines(lines: List<String>): List<String> = lines.map { it.trim() }.filter {
    it.isNotEmpty() &&
        runCatching { Regex(it) }.isFailure
}

// A line taken as a pattern when it is one, or as plain words when it is not.
private fun patternOf(line: String): Regex = runCatching {
    Regex(
        line,
        RegexOption.IGNORE_CASE,
    )
}.getOrElse { Regex(Regex.escape(line), RegexOption.IGNORE_CASE) }

// A season after the name with all that follows it, such as Season 2, 2nd Season or The Final Season, with the person's own season words too.
private fun seasonPattern(extra: List<String>): Regex {
    val words = (
        listOf(
            "season",
        ) + extra.map { it.trim() }.filter { it.isNotEmpty() }.map(Regex::escape)
        ).joinToString("|")
    return Regex(
        "(?i)[\\s:-]+(?:(?:$words)\\s*\\d+|\\d+(?:st|nd|rd|th)\\s+(?:$words)|(?:the\\s+)?final\\s+(?:$words))\\b.*$",
    )
}

// The last part named without a number at the very end, such as The Final Part or Final Chapters.
private val TrailingFinal = Regex("(?i)[\\s:-]+(?:the\\s+)?final\\s+(?:part|chapters?)$")

// A season told by a Roman number at the very end, such as Overlord IV. A lone V or X is left alone, as a name may end in one.
private val TrailingRoman = Regex("\\s+(?:II|III|IV|VI|VII|VIII|IX)$")

// The year in brackets that tells two shows of one name apart, such as Hunter x Hunter (2011).
private val BracketYear = Regex("[(\\[]\\s*(?:19|20)\\d\\d\\s*[)\\]]")

// Where a subtitle starts after the name of a show, such as Bleach: Thousand-Year Blood War or Demon Slayer - Swordsmith Village Arc.
private val SubtitleMark = Regex(":\\s+|\\s+[-–]\\s+")

// A name in small letters and digits only, as names are compared.
private fun plainKey(name: String): String =
    buildString { for (char in name) if (char.isLetterOrDigit()) append(char.lowercaseChar()) }

// The name of the show alone, so every season, part, arc and cut of one show has the same one. Each cut runs only when its switch is on, and a name on the never list stays whole.
fun showName(name: String, rules: ShowRules = ShowRules()): String {
    val plain = name.trim()
    if (plainKey(plain) in rules.neverKeys) return plain
    var show = plain
    if (rules.notes) {
        show = Bracketed
            .replace(show) { match -> if (isNote(match.groupValues[1])) "" else match.value }
            .replace(TrailingNote, "")
    }
    if (rules.years) show = show.replace(BracketYear, "")
    for (cut in rules.ownCuts) show = show.replace(cut, "")
    show = show.tidy()
    if (rules.subtitles) {
        SubtitleMark.find(show)?.let { mark ->
            val head = show.substring(0, mark.range.first).tidy()
            if (head.count { it.isLetterOrDigit() } >= rules.shortest) show = head
        }
    }
    while (true) {
        var cut = show
        if (rules.seasons) cut = cut.replace(rules.seasonOnward, "")
        if (rules.parts) cut = cut.replace(TrailingPart, "").replace(TrailingFinal, "")
        if (rules.roman) cut = cut.replace(TrailingRoman, "")
        cut = cut.tidy()
        if (cut == show || cut.isEmpty()) break
        show = cut
    }
    return show.ifEmpty { plain }
}
