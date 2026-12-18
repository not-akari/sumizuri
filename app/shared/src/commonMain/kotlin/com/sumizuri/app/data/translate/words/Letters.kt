package com.sumizuri.app.data.translate.words

// The first letter of the languages written without spaces.
private const val FirstOfTheEast = 0x2E80

internal fun Char.isKorean() = code in 0xAC00..0xD7A3 || code in 0x1100..0x11FF || code in 0x3130..0x318F

// Whether a letter has one of the marks only Vietnamese writes.
internal fun Char.isVietnamese() = code in 0x1EA0..0x1EF9 || lowercaseChar() in "ăđơư"

// Whether a letter is of East Asia, Korean among them.
internal fun Char.isEastern() = code >= FirstOfTheEast

// Whether a letter is Japanese or Chinese, whose words have no spaces between them.
internal fun Char.isOfTheEast() = isEastern() && !isKorean()

// Dots written in any of their ways, which a translator would count one by one.
private val Dots = Regex("[…．・･.]{2,}|…")

internal fun String.withPlainDots() = replace(Dots, "...")
