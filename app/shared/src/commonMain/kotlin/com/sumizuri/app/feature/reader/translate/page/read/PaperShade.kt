package com.sumizuri.app.feature.reader.translate.page.read

import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.feature.reader.translate.page.points.PagePixels
import com.sumizuri.app.feature.reader.translate.page.points.color
import com.sumizuri.app.feature.reader.translate.page.points.distance
import kotlin.math.min

// How far from the paper the shades of art behind a bubble go.
private const val ShadesTo = 110

// How far a color may be from the paper and still count as it, in each of its three parts.
private const val PaperWithin = 36

// The color most of a box has, which is the paper behind the words, how much of the box is that color, and how much of it is a shade between the paper and the letters.
class PaperShade(val color: Int, val plain: Float, val between: Float)

internal fun PagePixels.paperOf(box: Rect): PaperShade {
    val left = box.left.toInt()
    val top = box.top.toInt()
    val width = min(box.width.toInt(), this.width - left)
    val height = min(box.height.toInt(), this.height - top)
    val pixels = read(left, top, width, height)

    // Colors are counted in rough steps, and the one found most gives its finer shade as the one in the middle of its points. An average would come out a shade too dark.
    fun rough(pixel: Int) = (pixel shr 12 and 0xF00) or (pixel shr 8 and 0xF0) or (pixel shr 4 and 0xF)
    val counts = IntArray(1 shl 12)
    for (pixel in pixels) counts[rough(pixel)]++
    val common = counts.indices.maxBy { counts[it] }
    fun middle(shift: Int): Int {
        val shades = IntArray(256)
        for (pixel in pixels) if (rough(pixel) == common) shades[(pixel shr shift) and 0xFF]++
        var passed = 0
        return shades.indices.first { shade ->
            passed += shades[shade]
            passed * 2 >= counts[common]
        }
    }
    val red = middle(16)
    val green = middle(8)
    val blue = middle(0)
    val paper = color(red, green, blue)
    val plain = pixels.count { it.distance(paper) < PaperWithin }
    val between = pixels.count { it.distance(paper) in PaperWithin until ShadesTo }
    return PaperShade(paper, plain.toFloat() / pixels.size, between.toFloat() / pixels.size)
}
