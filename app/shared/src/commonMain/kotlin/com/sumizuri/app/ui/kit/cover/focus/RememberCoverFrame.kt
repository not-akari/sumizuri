package com.sumizuri.app.ui.kit.cover.focus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import com.sumizuri.app.core.putFirst
import com.sumizuri.app.ui.kit.cover.CoverMemo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The cover is read this many pixels wide, enough for the cascade to see a face and for letters to show their strokes.
private const val ReadWidth = 256

// What each cover was found to hold, so a cover is only looked at once while the app runs. It is used from the main thread only.
private val framed = HashMap<String, CoverFrame>()

// What is used for a cover that cannot be read: its upper middle, where a face usually is.
private val Guess = CoverFrame(0.7f, 0.5f, 0.35f, 0f, emptyList())

// Looks at the cover for its face and its letters, or null when it cannot be read.
suspend fun findCoverFrame(context: PlatformContext, url: String): CoverFrame? {
    framed[url]?.let { return it }
    // A cover looked at in an earlier run is not looked at again.
    CoverMemo.get("frame:$url")?.let(::decodeFrame)?.let { return it.also { framed[url] = it } }
    val pixels = readCoverPixels(context, url, ReadWidth) ?: return null
    val frame = withContext(Dispatchers.Default) { frameOfCover(pixels) }
    framed[url] = frame
    CoverMemo.put("frame:$url", frame.encode())
    return frame
}

// What the cover holds as the page learns it, null until it is known, and a plain guess when it cannot be read.
@Composable
fun rememberCoverFrame(url: String?): State<CoverFrame?> {
    val context = LocalPlatformContext.current
    return produceState(url?.let { framed[it] }, url) {
        value = if (url.isNullOrBlank()) Guess else findCoverFrame(context, url) ?: Guess
    }
}

// Takes in a frame found in an earlier run, so the cover has its place on the first frame.
internal fun keepFrame(url: String, saved: String) {
    decodeFrame(saved)?.let { frame -> framed.putFirst(url) { frame } }
}
