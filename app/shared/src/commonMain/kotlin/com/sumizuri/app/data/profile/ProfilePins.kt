package com.sumizuri.app.data.profile

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.account.SealedFile
import com.sumizuri.app.data.security.DeviceUnlock
import com.sumizuri.app.data.security.PinHash
import com.sumizuri.app.data.text.nowMillis
import dev.whyoleg.cryptography.random.CryptographyRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okio.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// How many digits a recovery code has, as many as a PIN may have, so it is typed in the same field.
private const val RecoveryDigits = 12

// How many wrong tries in a row are free, and how long each one after them makes the person wait.
private const val FreeTries = 5
private val Waits = listOf(30.seconds, 1.minutes, 5.minutes, 15.minutes, 1.hours)

// How long the app may be away before a profile locks again, until the person chooses. A phone is handed to others with the app still open, while a window on a computer loses the focus all the time.
private val DefaultAfterSeconds = if (DeviceUnlock.awayOnBlur) -1 else 300

// What is kept of the PIN of a profile: its salted hash and the one of its recovery code, the wrong tries in a row and until when no more are taken, and how long the app may be away before it is asked for again, counted as the app lock counts it.
@Serializable
data class KeptPin(
    val hash: String,
    val recovery: String,
    val wrong: Int = 0,
    val waitUntil: Long = 0,
    val afterSeconds: Int = DefaultAfterSeconds,
)

// What came of a try at a PIN.
sealed interface PinAnswer {
    data object Right : PinAnswer
    data object Wrong : PinAnswer

    // Too many wrong tries, so none is looked at before this has passed.
    data class Wait(val left: Duration) : PinAnswer
}

// The PINs of the profiles of this device, by profile, in one sealed file beside the profiles. A file whose seal can no longer be opened, as after the app moved to a new phone, leaves the profiles without a PIN, as nobody could open them any more.
class ProfilePins(path: Path) {
    private val file = SealedFile(path)
    private val json = Json { ignoreUnknownKeys = true }
    private val format = MapSerializer(Long.serializer(), KeptPin.serializer())
    private val lock = Mutex()
    private val mutable = MutableStateFlow(load())
    val kept: StateFlow<Map<Long, KeptPin>> = mutable

    // When the waits of this run end by a clock nobody can set forward.
    private val waits = MutableStateFlow<Map<Long, TimeMark>>(emptyMap())

    private fun load(): Map<Long, KeptPin> =
        file.read()?.let { runCatching { json.decodeFromString(format, it) }.getOrNull() }.orEmpty()

    fun has(profile: Long): Boolean = profile in mutable.value

    // Gives a profile a PIN, and gives back the code that opens it when the PIN is forgotten. The code is new each time and is only known now.
    suspend fun set(profile: Long, pin: String): String = lock.withLock {
        val after = mutable.value[profile]?.afterSeconds ?: DefaultAfterSeconds
        val code = buildString { repeat(RecoveryDigits) { append(CryptographyRandom.nextInt(10)) } }
        put(profile, KeptPin(PinHash.of(pin), PinHash.of(code), afterSeconds = after))
        code
    }

    suspend fun remove(profile: Long) = lock.withLock { if (has(profile)) put(profile, null) }

    suspend fun setAfter(profile: Long, seconds: Int) = lock.withLock {
        mutable.value[profile]?.let { put(profile, it.copy(afterSeconds = seconds)) }
    }

    // How long the person still has to wait before another try.
    fun waitLeft(profile: Long): Duration {
        val now = mutable.value[profile] ?: return Duration.ZERO
        // A clock set back must not make the wait longer than it ever was.
        val byDate = (now.waitUntil - nowMillis()).milliseconds.coerceIn(Duration.ZERO, waitAfter(now.wrong))
        val byRun = waits.value[profile]?.let { -it.elapsedNow() } ?: Duration.ZERO
        return maxOf(byDate, byRun)
    }

    suspend fun check(profile: Long, pin: String): PinAnswer = lock.withLock { look(profile, pin) { it.hash } }

    // Looks at a recovery code. The right one takes the PIN away.
    suspend fun recover(profile: Long, code: String): PinAnswer = lock.withLock {
        look(profile, code) { it.recovery }.also { if (it == PinAnswer.Right) put(profile, null) }
    }

    // Looks at a try. It is counted before it is looked at, so closing the app in between gives nothing back.
    private suspend fun look(profile: Long, typed: String, hashOf: (KeptPin) -> String): PinAnswer {
        val now = mutable.value[profile] ?: return PinAnswer.Right
        val left = waitLeft(profile)
        if (left > Duration.ZERO) return PinAnswer.Wait(left)
        val wrong = now.wrong + 1
        val wait = waitAfter(wrong)
        val until = if (wait > Duration.ZERO) nowMillis() + wait.inWholeMilliseconds else 0
        put(profile, now.copy(wrong = wrong, waitUntil = until))
        if (PinHash.matches(typed, hashOf(now))) {
            put(profile, now.copy(wrong = 0, waitUntil = 0))
            return PinAnswer.Right
        }
        AppLog.warn("profile", "wrong PIN, $wrong in a row")
        if (wait == Duration.ZERO) return PinAnswer.Wrong
        waits.value += profile to TimeSource.Monotonic.markNow() + wait
        return PinAnswer.Wait(wait)
    }

    private fun waitAfter(wrong: Int): Duration =
        if (wrong < FreeTries) Duration.ZERO else Waits[(wrong - FreeTries).coerceAtMost(Waits.lastIndex)]

    private suspend fun put(profile: Long, pin: KeptPin?) {
        val next = if (pin == null) mutable.value - profile else mutable.value + (profile to pin)
        mutable.value = next
        if (pin == null) waits.value -= profile
        withContext(Dispatchers.IO) {
            runCatching { file.write(json.encodeToString(format, next)) }
                .onFailure { AppLog.error("profile", "the PINs could not be saved", it) }
        }
    }
}
