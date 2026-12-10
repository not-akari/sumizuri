package com.sumizuri.app.data.library

// A chapter its site holds back, found from the note a source puts in its name, such as Chapter 70 (Locked, unlocks in 5h 8m) or Chapter 12 (Locked, 30 shards). The name is the one without the note, left is how long the site said was left, cost is the price it asks, and paid means only a paying account opens it, never waiting.
class ChapterLock(val name: String?, val left: String?, val cost: String? = null, val paid: Boolean = false)

// The words of a note that say a chapter is held back.
private val LockWords = Regex("\\b(locked|paid|premium|early access|coins?|shards?)\\b", RegexOption.IGNORE_CASE)

// A price in a note, such as 30 shards or 5 coins.
private val Cost = Regex("\\b\\d[\\d,.]*\\s*(?:shards?|coins?|points?|tickets?|gems?)\\b", RegexOption.IGNORE_CASE)

// The words of a note that say only a paying account opens the chapter.
private val PaidWords = Regex("\\b(paid|premium|vip|mythic|members?)\\b", RegexOption.IGNORE_CASE)

// A note in round or square brackets.
private val Notes = Regex("[(\\[]([^)\\]]*)[)\\]]")

// How long is left, such as unlocks in 5h 8m or free in 2d.
private val LeftIn = Regex("(?:unlocks?|free|available)\\s+in\\s+(\\d[\\dwdhms ]*[wdhms])\\b", RegexOption.IGNORE_CASE)

private const val LockMark = "🔒"
private val Spaces = Regex("\\s{2,}")

// The lock of a chapter, or null when its name says nothing of one.
fun chapterLock(name: String?): ChapterLock? {
    if (name.isNullOrBlank()) return null
    val note = Notes.findAll(name).firstOrNull { LockWords.containsMatchIn(it.groupValues[1]) }
    if (note == null && !name.contains(LockMark)) return null
    // The time left is read from the note first, and else from the rest of the name, where it is taken out too.
    val outside = if (note?.let { LeftIn.containsMatchIn(it.value) } == true) null else LeftIn.find(name)
    val left = (note?.let { LeftIn.find(it.value) } ?: outside)?.groupValues?.get(1)?.trim()
    val bare = (if (note != null) name.removeRange(note.range) else name)
        .let { rest -> outside?.value?.let { rest.replace(it, " ") } ?: rest }
        .replace(LockMark, " ")
        .replace(Spaces, " ")
        .trim()
        .trimEnd('-', ':', '|')
        .trim()
    // A chapter with a time left opens by waiting, so only one without it counts as paid.
    val said = note?.groupValues?.get(1).orEmpty()
    val cost = if (left == null) Cost.find(said)?.value?.trim() else null
    val paid = left == null && (cost != null || PaidWords.containsMatchIn(said))
    return ChapterLock(bare.ifEmpty { null }, left, cost, paid)
}
