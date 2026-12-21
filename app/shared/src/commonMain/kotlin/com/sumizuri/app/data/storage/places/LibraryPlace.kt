package com.sumizuri.app.data.storage.places

import kotlinx.coroutines.flow.StateFlow

// What the app found out about a folder for the whole library, before anything is changed.
sealed interface LibraryLook {
    data object Same : LibraryLook

    data object Overlaps : LibraryLook

    data object NotWritable : LibraryLook

    // A library of the app is in the folder already, so it can only be opened there. Nothing is moved over it.
    class Found(val address: String) : LibraryLook

    class Good(val address: String, val bytes: Long, val free: Long?, val fits: Boolean) : LibraryLook
}

// What happens to the library at the next start: the folder it goes to, and whether one that is there already is only opened. The problem is why the last move did not go through.
data class LibraryPlan(val next: String? = null, val opens: Boolean = false, val problem: String? = null)

// The folder of the whole library on a computer: its database, profiles, settings and all that is kept beside them. It changes only while the app starts, as the library is open after that.
interface LibraryPlace {
    val folder: String
    val isUsual: Boolean
    val plan: StateFlow<LibraryPlan>

    // An empty address is the usual folder.
    suspend fun look(picked: String): LibraryLook

    suspend fun planNext(address: String, opens: Boolean)

    suspend fun cancel()
}

// The folder of the library, or null on a device that keeps it in a place of its own.
expect fun libraryPlace(): LibraryPlace?
