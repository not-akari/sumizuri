package com.sumizuri.app.core.log

import com.sumizuri.app.core.quietly
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ReportUnhandledExceptionHook
import kotlin.native.processUnhandledException
import kotlin.native.setUnhandledExceptionHook
import kotlin.native.terminateWithUnhandledException

// Kotlin on the iPhone calls one hook for an error nothing caught, and then ends the app. The report is written first, then the hook that was there before runs.
@OptIn(ExperimentalNativeApi::class)
internal actual fun installCrashHook(onCrash: (Throwable) -> Unit) {
    var before: ReportUnhandledExceptionHook? = null
    before = setUnhandledExceptionHook { error ->
        quietly { onCrash(error) }
        before?.invoke(error)
    }
}

// Closes the app as a real crash would, for the test of safe mode, through the same hook and end as an error nothing caught.
@OptIn(ExperimentalNativeApi::class)
internal actual fun crashForTest(message: String) {
    val error = IllegalStateException(message)
    processUnhandledException(error)
    terminateWithUnhandledException(error)
}
