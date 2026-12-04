package com.sumizuri.app.source.model

import kotlin.concurrent.Volatile

// The age from which titles a source rates are left out of its lists and searches, or 0 to show them all. Set from the settings of the profile.
object AgeLimit {
    @Volatile
    var hideFrom: Int = 0

    fun hides(age: Int?): Boolean = hideFrom > 0 && age != null && age >= hideFrom
}
