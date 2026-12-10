package com.sumizuri.app.core

// A name with only its letters and digits in small letters, so names that differ only in case, spaces or marks are found the same.
fun plainName(name: String): String = name.lowercase().filter(Char::isLetterOrDigit)
