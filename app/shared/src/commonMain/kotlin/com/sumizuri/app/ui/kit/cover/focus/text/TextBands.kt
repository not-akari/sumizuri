package com.sumizuri.app.ui.kit.cover.focus.text

import com.sumizuri.app.ui.kit.cover.focus.CoverPixels
import kotlin.math.abs

// A line of title or logo letters on a cover, as fractions of its width and height.
data class TextBand(val top: Float, val bottom: Float, val left: Float, val right: Float)

// The cover is cut into square cells this many pixels wide, and a cell is sharp when it holds many stroke edges and a wide gap between dark and light.
private const val Cell = 8

// A change of brightness this big from one pixel to the next is the edge of a stroke.
private const val StrokeEdge = 40
private const val MinEdges = 0.2f
private const val MinContrast = 70

// A cluster of sharp cells is a title when it is wide and low like a line of words: wider than this share of the cover, no taller than that share, this many times as wide as tall, and filled this much.
private const val MinWidth = 0.22f
private const val MostHeight = 0.26f
private const val MinStretch = 1.8f
private const val MinFill = 0.4f

// A title written top to bottom is at least this share of the cover wide.
private const val MinThickness = 0.08f

// Finds the titles, logos and names on a cover. Letters are sharp and high in contrast, and a line of them is wide and low, which a face, a body or a crowd of shaded art is not. Sharp cells are joined across the gaps between letters and words, and each cluster shaped like a line of words is a band.
fun textBandsOf(cover: CoverPixels): List<TextBand> {
    val width = cover.width
    val height = cover.height
    val columns = width / Cell
    val rows = height / Cell
    if (columns < 4 || rows < 4) return emptyList()
    val gray = IntArray(cover.argb.size) {
        val color = cover.argb[it]
        ((color shr 16 and 0xFF) * 299 + (color shr 8 and 0xFF) * 587 + (color and 0xFF) * 114) / 1000
    }
    val sharp = BooleanArray(rows * columns) { isSharp(gray, width, it % columns * Cell, it / columns * Cell) }
    // Letters have gaps between them and between words, so a sharp cell reaches one cell to each side, and up and down for titles written top to bottom.
    val joined = BooleanArray(sharp.size) {
        val column = it % columns
        val row = it / columns
        sharp[it] ||
            (column > 0 && column + 1 < columns && sharp[it - 1] && sharp[it + 1]) ||
            (row > 0 && row + 1 < rows && sharp[it - columns] && sharp[it + columns])
    }
    val seen = BooleanArray(joined.size)
    val bands = ArrayList<TextBand>()
    val queue = IntArray(joined.size)
    for (startCell in joined.indices) {
        if (!joined[startCell] || seen[startCell]) continue
        var head = 0
        var tail = 0
        queue[tail++] = startCell
        seen[startCell] = true
        var left = columns
        var right = -1
        var top = rows
        var bottom = -1
        var count = 0
        while (head < tail) {
            val cell = queue[head++]
            val row = cell / columns
            val column = cell % columns
            count++
            left = minOf(left, column)
            right = maxOf(right, column)
            top = minOf(top, row)
            bottom = maxOf(bottom, row)
            for (next in intArrayOf(cell - 1, cell + 1, cell - columns, cell + columns)) {
                if (next < 0 || next >= joined.size) continue
                if ((next == cell - 1 || next == cell + 1) && next / columns != row) continue
                if (joined[next] && !seen[next]) {
                    seen[next] = true
                    queue[tail++] = next
                }
            }
        }
        val wide = right - left + 1
        val tall = bottom - top + 1
        val filled = count >= MinFill * wide * tall
        val across = wide >= MinWidth * columns && tall <= MostHeight * rows && wide >= MinStretch * tall
        // Titles written top to bottom, as on many Japanese and Korean covers, are thick enough not to be a sword or a pole.
        val down = tall >= MinWidth * rows && wide <= MostHeight * columns && tall >= MinStretch * wide &&
            wide >= MinThickness * columns
        val looksLikeWords = filled && (across || down)
        if (looksLikeWords) {
            bands += TextBand(
                top * Cell / height.toFloat(),
                (bottom + 1) * Cell / height.toFloat(),
                left * Cell / width.toFloat(),
                (right + 1) * Cell / width.toFloat(),
            )
        }
    }
    return bands
}

// Whether one cell is sharp: enough stroke edges and a wide gap between its darkest and lightest.
private fun isSharp(gray: IntArray, width: Int, x0: Int, y0: Int): Boolean {
    var low = 255
    var high = 0
    var edges = 0
    for (y in y0 until y0 + Cell) {
        for (x in x0 until x0 + Cell) {
            val value = gray[y * width + x]
            if (value < low) low = value
            if (value > high) high = value
            if (x + 1 < x0 + Cell && abs(gray[y * width + x + 1] - value) > StrokeEdge) edges++
            if (y + 1 < y0 + Cell && abs(gray[(y + 1) * width + x] - value) > StrokeEdge) edges++
        }
    }
    return high - low >= MinContrast && edges >= MinEdges * Cell * (Cell - 1) * 2
}
