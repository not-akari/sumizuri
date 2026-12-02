package com.sumizuri.app.ui.kit.scroll

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.concurrent.Volatile

// The press of the mouse that a part of a page keeps for itself, such as the handle of a row that is put in order by dragging. A list that moves when the mouse drags it sees the press first, so without this it took a drag that went along the list and the row let go halfway.
internal object MouseDragClaim {
    @Volatile
    private var held: PointerId? = null

    fun claim(id: PointerId) {
        held = id
    }

    // Whether this press belongs to a part of the page, so the list leaves it alone.
    fun isClaimed(id: PointerId): Boolean = held == id
}

// Keeps a mouse drag that starts here away from the list around it, so the drag of this part is never taken over.
fun Modifier.keepsMouseDrag(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        MouseDragClaim.claim(down.id)
    }
}
