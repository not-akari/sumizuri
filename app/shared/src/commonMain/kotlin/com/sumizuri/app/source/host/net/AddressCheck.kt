package com.sumizuri.app.source.host.net

import com.sumizuri.app.data.net.hostOf
import com.sumizuri.app.source.host.BlockedException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.TimeSource

// How long a name that was looked up is trusted, in minutes.
private const val LookupMinutes = 10

// Says whether a source may reach an address: a host its repo listed, and a public web address as written and as the name resolves.
internal class AddressCheck(
    private val allowedHosts: List<String>?,
    private val resolver: HostResolver,
    private val allowPrivateAddresses: Boolean,
    private val homeNetwork: (suspend () -> Boolean)?,
) {
    // Requests run side by side, so the map of lookups is only touched with this lock held.
    private val lock = Mutex()
    private val lookups = HashMap<String, Pair<Boolean, TimeSource.Monotonic.ValueTimeMark>>()

    // The address, once it is known to be one the source may reach.
    suspend fun check(url: String): String {
        allowedHosts?.let { allowed ->
            val host = hostOf(url.trim())
            if (allowed.none { hostMatches(it, host) }) {
                throw BlockedException("This source may not reach \"$host\", it is not in the hosts its repo gave.")
            }
        }
        if (allowPrivateAddresses) return url.trim()
        // With the home network allowed for this source, only the kind of address is still checked.
        if (homeNetwork?.invoke() == true) return AddressGuard.checkScheme(url)
        val homeAllowable = homeNetwork != null
        val clean = AddressGuard.check(url, homeAllowable)
        val host = hostOf(clean)
        // A literal address was fully checked above.
        if (AddressGuard.isLiteralAddress(host)) return clean
        val known = lock.withLock { lookups[host] }
        if (known != null && known.second.elapsedNow().inWholeMinutes < LookupMinutes) {
            if (known.first) throw AddressGuard.blocked(host, homeAllowable)
            return clean
        }
        val blocked = resolver.resolve(host).any { AddressGuard.isBlockedHost(it) }
        lock.withLock { lookups[host] = blocked to TimeSource.Monotonic.markNow() }
        if (blocked) throw AddressGuard.blocked(host, homeAllowable)
        return clean
    }
}
