package com.sumizuri.app.data.library

import com.sumizuri.app.data.model.Title

// Genres that sources use for titles meant for adults.
private val AdultGenres =
    setOf("adult", "hentai", "smut", "erotica", "pornographic", "porn", "nsfw", "explicit", "18+", "r18", "r-18")

// The youngest age a title is for: what its source rated it, what the whole source is rated, or 18 when its genres say it is for adults, whichever is highest. 0 means anyone.
fun Title.youngestAge(sourceAge: Int): Int {
    val genre = if (genres.any { it.trim().lowercase() in AdultGenres }) 18 else 0
    return maxOf(ageRating ?: 0, sourceAge, genre)
}
