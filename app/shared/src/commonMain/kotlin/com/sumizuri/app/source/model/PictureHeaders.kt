package com.sumizuri.app.source.model

import kotlin.concurrent.Volatile

// How many pictures are remembered, the oldest going first.
private const val MostPictures = 5000

// The headers an extension gave with a picture, such as a cover or the pages of a chapter, by the address of the picture, so they go with it wherever it is drawn or saved.
object PictureHeaders {
    @Volatile
    private var byUrl: Map<String, Map<String, String>> = emptyMap()

    fun of(url: String): Map<String, String> = byUrl[url].orEmpty()

    fun put(urls: Collection<String>, headers: Map<String, String>) {
        if (urls.isEmpty() || headers.isEmpty()) return
        val next = LinkedHashMap(byUrl)
        urls.forEach { next.remove(it) }
        urls.forEach { next[it] = headers }
        val extra = next.size - MostPictures
        if (extra > 0) next.keys.take(extra).forEach { next.remove(it) }
        byUrl = next
    }
}
