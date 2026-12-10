package com.sumizuri.app.core

// Runs a step whose failure does not matter, such as tidying a file that may already be gone, and goes on either way.
inline fun quietly(block: () -> Unit) {
    try {
        block()
    } catch (failure: Throwable) {
        // Nothing to do, the step was only worth a try.
    }
}
