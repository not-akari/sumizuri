package com.sumizuri.app.data.nearby

import com.sumizuri.app.data.pair.isHomeAddress
import com.sumizuri.sync.core.SyncCrypto
import io.ktor.http.Url

// Letters and digits that are hard to mix up, so a code read off a screen is typed right. I, L, O and U are left out, and read as 1, 1, 0 and V.
private const val Letters = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

// The characters of a code: fifteen for the address, the port and the number, and one that checks them.
private const val CodeLength = 16

// What a device shows for pairing when the two cannot find each other: where it listens and a number that only this code holds. It is typed as four groups of four, or read from a QR code.
class NearbyCode(val address: String, val pin: Int) {
    // The code as typed, in groups of four parted by a dash.
    val text: String get() = plain.chunked(4).joinToString("-")

    // The link a QR code holds, which the camera of a phone opens in Sumizuri.
    val link: String get() = "sumizuri://nearby?c=$plain"

    private val plain: String
        get() {
            val host = address.substringBefore(':').split('.').map { it.toInt() }
            val port = address.substringAfter(':').toInt()
            val bytes = host + listOf(port shr 8, port and 0xff, pin shr 16, (pin shr 8) and 0xff, pin and 0xff)
            var bits = 0L
            var count = 0
            val out = StringBuilder()
            for (byte in bytes) {
                bits = (bits shl 8) or byte.toLong()
                count += 8
                while (count >= 5) {
                    count -= 5
                    out.append(Letters[((bits shr count) and 31).toInt()])
                }
            }
            if (count > 0) out.append(Letters[((bits shl (5 - count)) and 31).toInt()])
            return out.toString() + Letters[check(out)]
        }

    companion object {
        // A new code for a device that listens at the address given, with a fresh number.
        fun make(address: String): NearbyCode? {
            if (!isHomeAddress(address)) return null
            val random = SyncCrypto.randomBytes(4)
            val value = random.fold(0L) { at, byte -> (at shl 8) or (byte.toLong() and 0xff) }
            return NearbyCode(address, (value % 1_000_000).toInt())
        }

        // Reads a code as typed or a link of one, or null when it is not one, such as with a letter typed wrong.
        fun read(input: String): NearbyCode? {
            val text = input.trim()
            val raw = if (text.startsWith("sumizuri:", ignoreCase = true)) {
                runCatching { Url(text).parameters["c"] }.getOrNull() ?: return null
            } else {
                text
            }
            val clean = raw
                .uppercase()
                .filter { it.isLetterOrDigit() }
                .map {
                    when (it) {
                        'O' -> '0'
                        'I', 'L' -> '1'
                        'U' -> 'V'
                        else -> it
                    }
                }.joinToString("")
            if (clean.length != CodeLength || clean.any { it !in Letters }) return null
            val body = clean.dropLast(1)
            if (Letters[check(body)] != clean.last()) return null
            var bits = 0L
            var count = 0
            val bytes = ArrayList<Int>()
            for (char in body) {
                bits = (bits shl 5) or Letters.indexOf(char).toLong()
                count += 5
                if (count >= 8) {
                    count -= 8
                    bytes += ((bits shr count) and 0xff).toInt()
                }
            }
            if (bytes.size != 9) return null
            val address = bytes.take(4).joinToString(".") + ":" + ((bytes[4] shl 8) or bytes[5])
            val pin = (bytes[6] shl 16) or (bytes[7] shl 8) or bytes[8]
            if (pin >= 1_000_000 || !isHomeAddress(address)) return null
            return NearbyCode(address, pin)
        }

        // A check of the other characters, so one typed wrong is caught before anything is sent.
        private fun check(body: CharSequence): Int =
            body.foldIndexed(0) { at, sum, char -> (sum + (at + 1) * Letters.indexOf(char)) % 31 }
    }
}
