package com.sumizuri.app.source.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// The age from which titles for older readers are left out, or 0 to show them all: from the lists and searches of sources, the library and its shelves, and the sources of Browse. Set from the settings of the profile, and watched by the pages that hide them.
object AgeLimit {
    private val level = MutableStateFlow(0)
    val changes: StateFlow<Int> = level

    var hideFrom: Int
        get() = level.value
        set(value) {
            level.value = value
        }

    fun hides(age: Int?): Boolean = hideFrom > 0 && age != null && age >= hideFrom
}
