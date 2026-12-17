package com.sumizuri.app.data.model

import com.sumizuri.app.data.text.deviceLanguage

// The chapters in one language, for a source that lists each chapter once for each language. A chapter whose language is not known stays, and with no language given all of them do.
fun <T> List<T>.inLanguage(language: String?, languageOf: (T) -> String?): List<T> =
    if (language == null) this else filter { item -> languageOf(item)?.equals(language, ignoreCase = true) != false }

// The language a title is read in, from its chapters in the order they are read: the one of the furthest chapter read. With that chapter read in several, as marking many at once does, or with nothing read, it is the one of the device, then English. Null when the chapters do not tell.
fun <T> List<T>.languageRead(read: (T) -> Boolean, spotOf: (T) -> Any, languageOf: (T) -> String?): String? {
    val furthest = lastOrNull(read)
    if (furthest == null) return usualOf(mapNotNullTo(LinkedHashSet(), languageOf))
    val spot = spotOf(furthest)
    val copies = filter { read(it) && spotOf(it) == spot }.mapNotNullTo(LinkedHashSet(), languageOf)
    return usualOf(copies) ?: languageOf(furthest)
}

private fun usualOf(listed: Set<String>): String? =
    listOf(deviceLanguage().lowercase(), "en").firstNotNullOfOrNull { wanted ->
        listed.firstOrNull { it.equals(wanted, ignoreCase = true) }
            ?: listed.firstOrNull { it.startsWith("$wanted-", ignoreCase = true) }
    }
