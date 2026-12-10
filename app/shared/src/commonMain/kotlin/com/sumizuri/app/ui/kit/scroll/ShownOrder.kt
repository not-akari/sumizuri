package com.sumizuri.app.ui.kit.scroll

// The order of every item when the ones shown are put in the order given, which takes the places the shown ones had and leaves the others where they are.
fun <K> List<K>.withShownOrder(shown: List<K>): List<K> {
    val places = shown.toMutableList()
    val here = shown.toSet()
    return map { if (it in here) places.removeAt(0) else it }
}
