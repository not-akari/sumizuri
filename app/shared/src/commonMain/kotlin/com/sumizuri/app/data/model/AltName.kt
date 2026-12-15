package com.sumizuri.app.data.model

// Another name of a title and the language it is in when known: en, ja, ko or zh for the language itself, and ja-ro, ko-ro or zh-ro for one in Latin letters. A name found on AniList is marked, so a look at the source keeps it.
data class AltName(val name: String, val language: String = "", val fromAniList: Boolean = false) {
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

// The other names of a title as the database keeps them, one a line, with a mark for AniList, the language and the name between tabs.
object AltNames {
    fun read(text: String?): List<AltName> = text
        .orEmpty()
        .lineSequence()
        .mapNotNull { line ->
            val parts = line.split('\t', limit = 3)
            if (parts.size < 3 || parts[2].isBlank()) null else AltName(parts[2], parts[1], parts[0] == "a")
        }.toList()

    fun write(names: List<AltName>): String = names.joinToString("\n") { name ->
        listOf(
            if (name.fromAniList) "a" else "s",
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
        return names.filter { seen.add(it.name.trim().lowercase()) }
    }
}
