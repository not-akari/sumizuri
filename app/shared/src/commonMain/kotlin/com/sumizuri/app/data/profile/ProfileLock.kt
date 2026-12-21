package com.sumizuri.app.data.profile

import com.sumizuri.app.data.sync.UpdatePlatform
import com.sumizuri.app.data.text.nowMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Duration

// The lock of the profile that is open. It starts locked when the profile has a PIN and ends with the container of the profile, so a profile that was left asks for its PIN again.
class ProfileLock(private val profile: Long, private val pins: ProfilePins) {
    private val mutableLocked = MutableStateFlow(pins.has(profile))
    val locked: StateFlow<Boolean> = mutableLocked

    // What is kept of the PIN, or null while the profile has none.
    val pin: Flow<KeptPin?> = pins.kept.map { it[profile] }

    // Whether the profile has a PIN, so nothing of it shows outside the app.
    val hasPin: Boolean get() = pins.has(profile)

    // When the app went away, or null while it is in front.
    private var awayAt: Long? = null

    fun onAway() {
        if (!mutableLocked.value && awayAt == null) awayAt = nowMillis()
    }

    fun onBack() {
        val at = awayAt ?: return
        awayAt = null
        val after = pins.kept.value[profile]?.afterSeconds ?: return
        if (after >= 0 && nowMillis() - at >= after * 1000L) mutableLocked.value = true
    }

    fun lockNow() {
        if (hasPin) mutableLocked.value = true
    }

    fun waitLeft(): Duration = pins.waitLeft(profile)

    // Whether a PIN is the right one, for changing or removing it.
    suspend fun check(pin: String): PinAnswer = pins.check(profile, pin)

    // Opens the profile when the PIN is right.
    suspend fun open(pin: String): PinAnswer = check(pin).also(::openIfRight)

    // Opens the profile with its recovery code, which also takes the PIN away.
    suspend fun recover(code: String): PinAnswer = pins.recover(profile, code).also(::openIfRight)

    private fun openIfRight(answer: PinAnswer) {
        if (answer != PinAnswer.Right) return
        awayAt = null
        mutableLocked.value = false
    }

    // Gives the profile a PIN and gives back its recovery code. The notices already on the screen name its titles, so they go.
    suspend fun setPin(pin: String): String = pins.set(profile, pin).also { UpdatePlatform.clearNews() }

    suspend fun removePin() = pins.remove(profile)

    suspend fun setAfter(seconds: Int) = pins.setAfter(profile, seconds)
}
