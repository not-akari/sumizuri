package com.sumizuri.app.playback

// One line of a subtitle file with the time it shows from and until, in milliseconds.
class SubtitleCue(val startMs: Long, val endMs: Long, val text: String)

// Reads the subtitle files a source sends, for the engines that draw subtitles themselves.
object SubtitleParser {
    private val Tags = Regex("<[^>]*>")
    private val Braces = Regex("\\{[^}]*\\}")
    private val Gaps = Regex("\n{2,}")

    // Reads WebVTT, SubRip and ASS or SSA text into cues in order of their start. Lines it cannot read are left out.
    fun parse(source: String): List<SubtitleCue> {
        val text = source.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        val styled = text.contains("[Script Info]") || text.contains("\nDialogue:") || text.startsWith("Dialogue:")
        val cues = if (styled) styledCues(text) else plainCues(text)
        return cues.filter { it.text.isNotBlank() && it.endMs > it.startMs }.sortedBy { it.startMs }
    }

    // The words showing at a time, one cue under the other when several overlap, or an empty text.
    fun at(cues: List<SubtitleCue>, ms: Long): String =
        cues.filter { ms >= it.startMs && ms < it.endMs }.joinToString("\n") { it.text }

    private fun plainCues(text: String): List<SubtitleCue> = text.split(Gaps).mapNotNull { block ->
        val lines = block.trim().lines()
        val at = lines.indexOfFirst { it.contains("-->") }
        if (at < 0) return@mapNotNull null
        val times = lines[at].split("-->")
        val start = millis(times[0]) ?: return@mapNotNull null
        val end = millis(times[1].trim().substringBefore(' ')) ?: return@mapNotNull null
        SubtitleCue(start, end, clean(lines.drop(at + 1).joinToString("\n")))
    }

    private fun styledCues(text: String): List<SubtitleCue> {
        var fields = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
        val cues = mutableListOf<SubtitleCue>()
        var inEvents = false
        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.startsWith("[") -> inEvents = line.equals("[Events]", ignoreCase = true)

                inEvents && line.startsWith("Format:") ->
                    fields = line.removePrefix("Format:").split(",").map { it.trim().lowercase() }

                inEvents && line.startsWith("Dialogue:") -> {
                    val parts = line.removePrefix("Dialogue:").trim().split(",", limit = fields.size)
                    val start = fields.indexOf("start").takeIf { it in parts.indices }?.let { millis(parts[it]) }
                    val end = fields.indexOf("end").takeIf { it in parts.indices }?.let { millis(parts[it]) }
                    val words = fields.indexOf("text").takeIf { it in parts.indices }?.let { parts[it] }
                    if (start != null && end != null && words != null) {
                        cues += SubtitleCue(
                            start,
                            end,
                            clean(words.replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")),
                        )
                    }
                }
            }
        }
        return cues
    }

    // Turns 00:01:02.500, 01:02,500 or 1:02:03.45 into milliseconds.
    private fun millis(text: String): Long? {
        val parts = text.trim().replace(',', '.').split(':')
        if (parts.size !in 2..3) return null
        val seconds = parts.last().toDoubleOrNull() ?: return null
        val minutes = parts[parts.size - 2].toLongOrNull() ?: return null
        val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
        return ((hours * 3600 + minutes * 60) * 1000 + seconds * 1000).toLong()
    }

    // Takes the markup out of a line and leaves the words.
    private fun clean(line: String): String = line
        .replace(Tags, "")
        .replace(Braces, "")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
        .lines()
        .joinToString("\n") { it.trim() }
        .trim()
}
