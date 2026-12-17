package com.sumizuri.app.data.migration

import com.sumizuri.app.data.db.chapter.ChapterEntity
import com.sumizuri.app.data.model.readChapterName
import com.sumizuri.app.data.text.deviceLanguage
import com.sumizuri.app.source.model.SourceChapter
import kotlin.math.abs
import kotlin.math.roundToLong

// The number of each chapter as it is saved. Many sources give 0 or a number below zero when they have none, so a number above zero is taken as it is, and else the number in the name, such as 16 in Chapter 16. A chapter whose name has none keeps a 0 its source gave, and with nothing at all it takes its place in the list, counted from the end.
fun chapterNumbers(chapters: List<SourceChapter>): List<Double> = chapters.mapIndexed { index, chapter ->
    chapter.number?.takeIf { it > 0 }
        ?: readChapterName(chapter.title).chapter
        ?: chapter.number?.takeIf { it == 0.0 }
        ?: (chapters.size - index).toDouble()
}

// Two chapters are the same one when their numbers agree to the third decimal.
internal fun numberKey(number: Double): Long = (number * 1000).roundToLong()

private val NotWord = Regex("[^\\p{L}\\p{N}]+")

// What tells one chapter from another, from the surest to the loosest: the number with the season, the number, the name, and the place the name gives, with the volume and without. A key a chapter does not have is null.
private class ChapterKeys(chapter: ChapterEntity) {
    val number = numberKey(chapter.number)
    val seasoned = chapter.season?.let { it to number }

    // Case, spaces and marks are left out, so "Chapter 12: The Fall" and "chapter 12 the fall" are the same.
    var name = chapter.name
        ?.lowercase()
        ?.replace(NotWord, " ")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
    val named: Double?
    val place: List<Long?>?
    val placeInVolume: List<Long?>?

    init {
        val read = readChapterName(chapter.name)
        named = read.chapter
        place =
            read.chapter?.let {
                listOf(
                    read.season,
                    it,
                    read.piece,
                    if (read.extra) 1.0 else null,
                ).map { part -> part?.let(::numberKey) }
            }
        placeInVolume = read.volume?.let { volume -> place?.let { listOf(numberKey(volume)) + it } }
    }
}

// A source may list one chapter once for each language, and then the copy in the language of the old chapter is the same one. A chapter from another app may only tell its language at the end of its address. With none known it is the copy in the language of the device, then the English one, then the first.
private class LanguagePick(new: List<ChapterEntity>) {
    private val languageOf = new.associate { it.id to it.language?.lowercase() }
    private val listed = languageOf.values
        .filterNotNull()
        .distinct()
        .sortedByDescending { it.length }
    private val usual = listOf(deviceLanguage().lowercase(), "en")

    fun of(old: ChapterEntity, copies: List<Long>): Long {
        if (copies.size == 1 || listed.size < 2) return copies.first()
        val own = old.language?.lowercase() ?: listed.firstOrNull { old.url.lowercase().endsWith("-$it") }
        return (listOfNotNull(own) + usual).firstNotNullOfOrNull { wanted ->
            copies.firstOrNull { languageOf[it] == wanted }
                ?: copies.firstOrNull { languageOf[it]?.startsWith("$wanted-") == true }
        } ?: copies.first()
    }
}

private val Lookups: List<(ChapterKeys) -> Any?> =
    listOf({ it.seasoned }, { it.number }, { it.name }, { it.placeInVolume }, { it.place })

// The same for a chapter whose number is the place of another one in the new list, where the name is what the person saw.
private val NamedLookups: List<(ChapterKeys) -> Any?> =
    listOf({ it.placeInVolume }, { it.place }, { it.seasoned }, { it.number }, { it.name })

// Tells the chapters whose number leads to another chapter. Some sources number by the place in the list, so an extra chapter shifts all after it, and Chapter 62 has the number 63. A chapter counts when the new one with its number has another name while one with its own name is there. One whose number is far from its name is left to its number, as that is how a source counts on when each season starts again, and so is one whose name comes more than once.
private class ShiftedNumbers(old: List<ChapterKeys>, new: List<ChapterKeys>) {
    private val places = new.mapNotNullTo(HashSet()) { it.place }
    private val placesOfNumber = new.filter { it.place != null }.groupBy({ it.number }, { it.place })
    private val numbersOfPlace = old.filter { it.place != null }.groupBy({ it.place }, { it.number })

    fun holds(chapter: ChapterKeys): Boolean {
        val place = chapter.place?.takeIf { it in places } ?: return false
        val named = chapter.named ?: return false
        if (abs(chapter.number - numberKey(named)) > numberKey(NearNumber + named * NearShare)) return false
        if (numbersOfPlace[place].orEmpty().distinct().size > 1) return false
        return placesOfNumber[chapter.number]?.let { place !in it } == true
    }
}

// How far a number may be from the one in the name, as a few chapters and a share of the number.
private const val NearNumber = 3.0
private const val NearShare = 0.1

// Pairs each old chapter with the chapter of the new list that is the same one, as old id to new id. The number decides first, with the season when the old chapter has one. A chapter whose number finds none is paired by its name, and then by the place its name gives, for two lists that number their chapters in different ways, such as one going on across seasons where the other starts each season again. A number that leads to a chapter of another name gives way to the name. A name that more than one new chapter has pairs nothing, as a source that calls every chapter the same says nothing by it.
fun matchChapters(old: List<ChapterEntity>, new: List<ChapterEntity>): Map<Long, Long> {
    val newKeys = new.map { it.id to ChapterKeys(it) }
    val shared = newKeys
        .mapNotNull { it.second.name }
        .groupingBy { it }
        .eachCount()
        .filterValues { it > 1 }
        .keys
    for ((_, keys) in newKeys) if (keys.name in shared) keys.name = null
    val oldKeys = old.map { it to ChapterKeys(it) }
    val shifted = ShiftedNumbers(oldKeys.map { it.second }, newKeys.map { it.second })

    fun indexed(lookups: List<(ChapterKeys) -> Any?>) = lookups.map { lookup ->
        lookup to
            newKeys.mapNotNull { (id, keys) -> lookup(keys)?.let { it to id } }.groupBy({ it.first }, { it.second })
    }
    val usual = indexed(Lookups)
    val named = indexed(NamedLookups)
    val pick = LanguagePick(new)
    return buildMap {
        for ((chapter, keys) in oldKeys) {
            (if (shifted.holds(keys)) named else usual)
                .firstNotNullOfOrNull { (lookup, index) -> lookup(keys)?.let(index::get) }
                ?.let { put(chapter.id, pick.of(chapter, it)) }
        }
    }
}
