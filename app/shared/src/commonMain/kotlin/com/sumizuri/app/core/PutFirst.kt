package com.sumizuri.app.core

// Puts a value under a key only when the key has none yet, so the first one found stays.
inline fun <K, V> MutableMap<K, V>.putFirst(key: K, value: () -> V) {
    if (key !in this) this[key] = value()
}
