package com.sumizuri.app.source.host.net

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// The key of a request that only reads: the same address, headers and kind of answer make the same key. A request with a body or another method than GET has none, so it is never shared or kept.
internal fun plainReadKey(arguments: JsonObject): String? {
    val options = arguments["options"] as? JsonObject
    val method = (options?.get("method") as? JsonPrimitive)?.content?.uppercase() ?: "GET"
    if (method != "GET" || options?.get("body") != null) return null
    return arguments.toString()
}
