package com.sumizuri.app.ui.kit.input

import androidx.compose.ui.focus.FocusRequester
import com.sumizuri.app.core.quietly

// The search fields that are on screen, so a shortcut can put the cursor in the one that was shown last, which is the one of the page on top.
object SearchFocus {
    private val fields = mutableListOf<FocusRequester>()

    // The search field that has the cursor, or null.
    private var active: FocusRequester? = null

    // The place that listens for the shortcuts, which takes the cursor out of a field without losing the keys. A TV has none, as it moves the focus by itself.
    internal var home: FocusRequester? = null

    // Whether a search is being typed in.
    val typing: Boolean get() = active != null

    internal fun add(field: FocusRequester) {
        fields += field
    }

    internal fun remove(field: FocusRequester) {
        fields -= field
        moved(field, false)
    }

    internal fun moved(field: FocusRequester, focused: Boolean) {
        if (focused) {
            active = field
        } else if (active === field) {
            active = null
        }
    }

    // Takes the cursor out of the field that has it.
    fun leave() = quietly { home?.requestFocus() }

    // Says whether there was a field to take the focus.
    fun request(): Boolean {
        val field = fields.lastOrNull() ?: return false
        return runCatching { field.requestFocus() }.isSuccess
    }
}
