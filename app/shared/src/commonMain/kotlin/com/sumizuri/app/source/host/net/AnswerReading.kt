package com.sumizuri.app.source.host.net

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.charset
import io.ktor.http.contentType
import io.ktor.http.fromHttpToGmtDate
import io.ktor.util.date.GMTDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// How many times a busy site is asked again before its answer is handed on.
internal const val BusyRetries = 3

// How long to wait before asking again after a site said it is busy: a 429, or a 503 that says when to come back. Null when the answer is not one to wait out. A bot check is never waited out.
internal fun busyWait(status: Int, headers: Headers): Duration? {
    if (headers["cf-mitigated"] != null) return null
    val after = headers[HttpHeaders.RetryAfter]?.trim()
    if (status != HttpStatusCode.TooManyRequests.value && !(status == 503 && after != null)) return null
    val seconds = after?.toLongOrNull()
        ?: after?.let { runCatching { (it.fromHttpToGmtDate().timestamp - GMTDate().timestamp) / 1000 }.getOrNull() }
        ?: 2
    return seconds.coerceIn(1, 30).seconds
}

// The body as text, as the format reads it: by the charset the site names, else text and JSON as UTF-8 and other kinds such as pictures as one character for each byte.
internal suspend fun HttpResponse.textAsFormatReads(): String {
    val type = contentType()
    if (type?.charset() != null) return bodyAsText()
    val textual = type == null || type.contentType == "text" ||
        listOf("json", "xml", "javascript", "html", "x-www-form-urlencoded").any { it in type.contentSubtype }
    if (textual) return bodyAsText()
    val bytes = bodyAsBytes()
    return CharArray(bytes.size) { (bytes[it].toInt() and 0xFF).toChar() }.concatToString()
}
