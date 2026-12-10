package com.sumizuri.app.ui.kit.cover.focus

import com.sumizuri.app.ui.kit.cover.focus.face.FaceBox
import com.sumizuri.app.ui.kit.cover.focus.face.FaceCascade
import com.sumizuri.app.ui.kit.cover.focus.face.detect
import com.sumizuri.app.ui.kit.cover.focus.face.equalizedGray
import com.sumizuri.app.ui.kit.cover.focus.text.TextBand
import com.sumizuri.app.ui.kit.cover.focus.text.textBandsOf

// What a cover holds for cutting a part of it out: the width over the height, the place to keep in sight and how wide the face there is, 0 when the place is a guess and not a face, and the lines of letters to keep out. All as fractions of the cover.
data class CoverFrame(val aspect: Float, val x: Float, val y: Float, val face: Float, val text: List<TextBand>)

// A part of a cover, as fractions of its width and height.
data class CoverWindow(val left: Float, val top: Float, val width: Float, val height: Float)

// A face needs this many windows that agree, and is not looked for below this share of the height, where titles sit.
private const val MinAgree = 2
private const val LowestFace = 0.75f

// The skin finder is tuned for a picture this wide.
private const val SkinWidth = 64

// Looks at a cover once for its face and its letters.
suspend fun frameOfCover(cover: CoverPixels): CoverFrame {
    val aspect = cover.width.toFloat() / cover.height
    // Big titles have strokes too thick for the cells to see at full size, so the cover is also looked at half as big.
    val text = textBandsOf(cover) + textBandsOf(cover.scaledToWidth(cover.width / 2))
    val face = FaceCascade.get()?.let { cascade ->
        bestFace(
            cascade.detect(equalizedGray(cover), cover.width, cover.height),
            cover,
        )
    }
    if (face != null) {
        val x = face.x / cover.width
        val y = face.y / cover.height
        val size = face.size / cover.width
        // Eyes and hair are sharp too, so what was taken for letters on the face is the face.
        val reach = size * aspect / 2f
        val clear = text.filterNot {
            it.left < x + size / 2f && it.right > x - size / 2f && it.top < y + reach &&
                it.bottom > y - reach
        }
        return CoverFrame(aspect, x, y, size, clear)
    }
    val guess = focusOfPixels(cover.scaledToWidth(SkinWidth), ignoreTitles = true)
    return CoverFrame(aspect, guess.x, guess.y, 0f, text)
}

// The face to keep, the one most windows agree on and the biggest, leaving out the ones that sit on letters.
private fun bestFace(faces: List<FaceBox>, cover: CoverPixels): FaceBox? = faces
    .filter { it.neighbors >= MinAgree && it.y / cover.height < LowestFace }
    .maxByOrNull { it.neighbors * it.size }

// How much nearer the cover may be drawn than the size that just fills the view, the steps tried on the way, and how many places each step tries along each side.
private const val MostZoom = 2f
private val Zooms = floatArrayOf(1f, 1.15f, 1.3f, 1.5f, 1.75f, 2f)

// With only a guessed place and no face, the cover is drawn nearly whole, since a tight crop on a guess loses the art.
private const val MostZoomGuess = 1.3f

// A face keeps at least this much of its width around it, so a crop is never tight on it.
private const val FaceRoom = 2.5f
private const val Places = 12

// Below this share of the height is where most covers put their title.
private const val TitleZone = 0.74f

// Above this share of the height is where logos and some titles sit.
private const val LogoZone = 0.14f

// The face sits this far down the view and not in its middle, so there is room above the head.
private const val EyeLine = 0.4f

// The part of the cover to show in a view of this width over height: the face whole and near the middle, as little of the letters as can be, and drawn no nearer than it must be.
fun CoverFrame.window(viewAspect: Float): CoverWindow {
    // In units of the cover's width, so the sides are alike.
    val coverHeight = 1f / aspect
    val fill = minOf(1f, viewAspect * coverHeight)
    var best: CoverWindow? = null
    var bestScore = Float.NEGATIVE_INFINITY
    val targetX = x
    val targetY = y * coverHeight
    val half = face / 2f
    for (zoom in Zooms) {
        val guess = face <= 0f
        if (zoom > if (guess) MostZoomGuess else MostZoom) break
        val width = fill / zoom
        val height = width / viewAspect
        // A face must fit with room around it, or drawing nearer only cuts it.
        if (!guess && face * FaceRoom > minOf(width, height)) continue
        for (i in 0..Places) {
            val left = (1f - width) * i / Places
            for (j in 0..Places) {
                val top = (coverHeight - height) * j / Places
                var score = 0f
                // The face, or the guessed place, near the middle.
                val dx = (targetX - (left + width / 2f)) / width
                val dy = (targetY - (top + height * EyeLine)) / height
                score -= (dx * dx + dy * dy) * if (guess) 1f else 6f
                if (face > 0f) {
                    val whole = targetX - half >= left && targetX + half <= left + width &&
                        targetY - half >= top && targetY + half <= top + height
                    score += if (whole) 3f else -4f
                }
                // Letters shown, as a share of the view.
                var letters = 0f
                for (band in text) {
                    val w = overlap(band.left, band.right, left, left + width)
                    val h = overlap(band.top * coverHeight, band.bottom * coverHeight, top, top + height)
                    letters += w * h
                }
                score -= letters / (width * height) * 9f
                // Titles the finder missed are most often in the lowest part, and logos at the very top, so those parts count a little against.
                val low = overlap(TitleZone * coverHeight, coverHeight, top, top + height)
                val high = overlap(0f, LogoZone * coverHeight, top, top + height)
                // A face near the top keeps its headroom, so the logo zone counts only when there is no face.
                score -= low / height * 1.5f + if (guess) high / height * 1f else 0f
                // Drawing nearer shows less of the art, and more so for a guess.
                score -= (zoom - 1f) * if (guess) 3f else 1.2f
                if (score > bestScore) {
                    bestScore = score
                    best = CoverWindow(left, top / coverHeight, width, height / coverHeight)
                }
            }
        }
    }
    return best ?: CoverWindow(0f, 0f, 1f, 1f)
}

private fun overlap(a0: Float, a1: Float, b0: Float, b1: Float) = (minOf(a1, b1) - maxOf(a0, b0)).coerceAtLeast(0f)

// A frame written as text, to be kept between runs.
internal fun CoverFrame.encode(): String = buildString {
    append("$aspect,$x,$y,$face")
    for (band in text) append(";${band.top},${band.bottom},${band.left},${band.right}")
}

internal fun decodeFrame(saved: String): CoverFrame? {
    val parts = saved.split(";")
    val head = parts.first().split(",").mapNotNull { it.toFloatOrNull() }
    if (head.size != 4) return null
    val bands = parts.drop(1).mapNotNull { part ->
        part
            .split(
                ",",
            ).mapNotNull { it.toFloatOrNull() }
            .takeIf { it.size == 4 }
            ?.let { TextBand(it[0], it[1], it[2], it[3]) }
    }
    return CoverFrame(head[0], head[1], head[2], head[3], bands)
}
