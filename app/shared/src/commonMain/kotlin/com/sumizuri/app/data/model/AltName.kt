package com.sumizuri.app.data.model

import com.sumizuri.app.core.plainName

// Another name of a title and the language it is in when known: en, ja, ko or zh for the language itself, and ja-ro, ko-ro or zh-ro for one in Latin letters. A name found on AniList is marked, so a look at the source keeps it, and so is one the title was known by before, from a backup, another source or an older list.
data class AltName(
    val name: String,
    val language: String = "",
    val fromAniList: Boolean = false,
    val kept: Boolean = false,
) {
    // Whether the name is in the language the title first came out in.
    val original: Boolean get() = language in OriginalLanguages || (language.isEmpty() && name.any(::isEastAsian))

    val romanized: Boolean get() = language.endsWith("-ro")

    val english: Boolean get() = language == "en"
}

// Which name every title shows: the one its source gave, or one of its other names in a language, when it has one.
enum class TitleNames(val key: String) {
    Source("source"),
    English("en"),
    Romanized("romanized"),
    Original("original"),
    ;

    // The name to show among the names of a title, or the one it has when none is in the language.
    fun pick(saved: String, names: List<AltName>): String {
        val match: (AltName) -> Boolean = when (this) {
            Source -> return saved
            English -> AltName::english
            Romanized -> AltName::romanized
            Original -> AltName::original
        }
        // The source knows its own title best, so its names come before the ones found on AniList.
        return names.sortedBy { it.fromAniList }.firstOrNull(match)?.name ?: saved
    }

    companion object {
        fun of(key: String?): TitleNames = entries.firstOrNull { it.key == key } ?: Source
    }
}

private val OriginalLanguages = setOf("ja", "ko", "zh")

// Kana, Hangul and the Han characters, the scripts of the languages manga, manhwa and manhua first come out in.
private fun isEastAsian(char: Char): Boolean =
    char in '぀'..'ヿ' || char in '㐀'..'䶿' || char in '一'..'鿿' || char in '가'..'힯'

// The heading other names stand under in the text of a title, what parts them when they share a line, and the marks around a name in a list.
private val NamesHeading =
    Regex(
        "^\\W*(?:(?:alt\\w*|associated|other)\\s+(?:title|name)s?|synonyms?)[\\s*_()s]*:[\\s*_]*",
        RegexOption.IGNORE_CASE,
    )
private val NameGap = Regex("\\s*;\\s*|\\s+/\\s+")
private val ListMarks = charArrayOf(' ', '\t', '-', '*', '\u2022', '\u00B7', '\u2013', '\\')

// The most names taken from a text, and the longest text taken for a name.
private const val MostInText = 30
private const val LongestName = 300

// What sites write where a title has no other name. Kept as a name it would make two such titles count as the same series.
private val NoNames = setOf("", "na", "none", "null", "nil", "unknown", "updating", "undefined", "tba", "tbd", "noalternative", "noalternativetitle", "noalternativetitles")

private fun isNoName(name: String): Boolean = plainName(name) in NoNames

// The other names of a title as the database keeps them, one a line, with a mark for where it is from, the language and the name between tabs.
object AltNames {
    // Only the names, without where they are from.
    fun namesIn(text: String?): List<String> = read(text).map { it.name }

    fun read(text: String?): List<AltName> = text
        .orEmpty()
        .lineSequence()
        .mapNotNull { line ->
            val parts = line.split('\t', limit = 3)
            if (parts.size < 3 ||
                isNoName(parts[2])
            ) {
                null
            } else {
                AltName(
                    parts[2],
                    parts[1],
                    fromAniList = parts[0] == "a",
                    kept =
                    parts[0] == "k",
                )
            }
        }.toList()

    // The names a source gives apart, or else the ones it lists in the text of the title.
    fun of(given: List<AltName>, text: String?): List<AltName> = given.ifEmpty { inText(text) }

    // The names listed in the text of a title under a heading such as Alternative Titles, beside the heading or one on each line below it.
    fun inText(text: String?): List<AltName> {
        val lines = text.orEmpty().lines()
        val at = lines.indexOfFirst { NamesHeading.containsMatchIn(it) }
        if (at < 0) return emptyList()
        val beside = lines[at].replace(NamesHeading, "").trim()
        val listed = if (beside.isNotEmpty()) {
            listOf(beside)
        } else {
            lines.drop(at + 1).dropWhile { it.isBlank() }.takeWhile { it.isNotBlank() }
        }
        val names = listed
            .flatMap { it.split(NameGap) }
            .map { it.trim(*ListMarks) }
            .filter { it.length in 2..LongestName }
        return distinct(names.map { AltName(it) }, besides = "").take(MostInText)
    }

    fun write(names: List<AltName>): String = names.joinToString("\n") { name ->
        listOf(
            when {
                name.fromAniList -> "a"
                name.kept -> "k"
                else -> "s"
            },
            name.language,
            name.name.replace('\t', ' ').replace('\n', ' '),
        ).joinToString("\t")
    }

    // A language as sources write it, brought to the few codes the app knows. A name in Latin letters of an East Asian language may come as ja_ro, ja-Latn or romaji.
    fun languageOf(given: String?): String {
        val code = given
            .orEmpty()
            .trim()
            .lowercase()
            .replace('_', '-')
        val base = when (code.substringBefore('-')) {
            "jp", "jpn", "japanese" -> "ja"
            "kr", "kor", "korean" -> "ko"
            "cn", "zho", "chinese" -> "zh"
            "eng", "english" -> "en"
            "romaji" -> return "ja-ro"
            else -> code.substringBefore('-')
        }
        val latin = code.endsWith("-ro") || code.endsWith("-latn")
        return if (latin && base in OriginalLanguages) "$base-ro" else base
    }

    // The names kept once each, without the one the title is called already.
    fun distinct(names: List<AltName>, besides: String): List<AltName> {
        val seen = mutableSetOf(besides.trim().lowercase())
        return names.filter { !isNoName(it.name) && seen.add(it.name.trim().lowercase()) }
    }
}
