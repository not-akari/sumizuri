package com.sumizuri.app.core.log

import com.sumizuri.app.core.quietly

// Java hands every error no thread caught to one handler. The report is written first, then the handler that was there before does what it did, which on Android closes the app.
internal actual fun installCrashHook(onCrash: (Throwable) -> Unit) {
    val before = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        quietly { onCrash(error) }
        before?.uncaughtException(thread, error) ?: error.printStackTrace()
    }
}

// Closes the app as a real crash would, for the test of safe mode: the handler writes the report, and the process ends even on a computer, where a thread that fails does not end it.
internal actual fun crashForTest(message: String) {
    val error = IllegalStateException(message)
    Thread.getDefaultUncaughtExceptionHandler()?.uncaughtException(Thread.currentThread(), error)
    Runtime.getRuntime().halt(1)
}
