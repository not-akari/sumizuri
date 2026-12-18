package com.sumizuri.app.data.translate.words

import com.sumizuri.app.core.log.AppLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private const val Tag = "translate"

// The time between the end of one request and the start of the next.
private val BetweenRequests = 700.milliseconds

// How long an address is left alone the first time it says there were too many requests. It doubles each time after that, up to the longest.
private val FirstRest = 30.seconds
private val LongestRest = 10.minutes

// Keeps everything that asks the translate service in one line, with a short wait between two requests, and leaves an address alone for a while when it has had too many.
internal object TranslatePace {
    private class Rest(val length: Duration, val until: TimeMark)

    private val turn = Mutex()
    private val rests = mutableMapOf<String, Rest>()
    private var last: TimeMark? = null

    suspend fun <T> inTurn(work: suspend () -> T): T = turn.withLock { work() }

    // Runs one request once enough time has gone by since the one before it.
    suspend fun <T> request(work: suspend () -> T): T {
        last?.let { delay(BetweenRequests - it.elapsedNow()) }
        try {
            return work()
        } finally {
            last = TimeSource.Monotonic.markNow()
        }
    }

    fun isResting(address: String) = rests[address]?.until?.hasPassedNow() == false

    fun rest(address: String) {
        val length = rests[address]?.let { (it.length * 2).coerceAtMost(LongestRest) } ?: FirstRest
        rests[address] = Rest(length, TimeSource.Monotonic.markNow() + length)
        AppLog.warn(Tag, "an address had too many requests and rests for $length")
    }

    fun answered(address: String) {
        rests.remove(address)
    }

    // How long until one of the addresses may be asked again, or null when one may be asked now.
    fun untilOneMay(addresses: List<String>): Duration? = addresses
        .map { address -> rests[address]?.takeIf { isResting(address) } ?: return null }
        .minOfOrNull { -it.until.elapsedNow() }
}
