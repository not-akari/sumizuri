package com.sumizuri.app.feature.reader.translate.page.erase

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.feature.reader.translate.page.points.area
import com.sumizuri.app.feature.reader.translate.page.points.around
import com.sumizuri.app.feature.reader.translate.page.points.brightness
import com.sumizuri.app.feature.reader.translate.page.points.color
import com.sumizuri.app.feature.reader.translate.page.points.distance
import com.sumizuri.app.feature.reader.translate.page.points.grown
import com.sumizuri.app.feature.reader.translate.page.points.joined
import com.sumizuri.app.feature.reader.translate.page.points.usualSize
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// How far a color may be from the paper and still count as it, in each of its three parts. Pictures are saved with a little noise around every letter.
private const val InkFrom = 30

// The least a color is off the paper to be seen as dust, and how much of the room around the words may be such.
internal const val DustFrom = 4
private const val MostDust = 0.3f

// How far off the paper the art that shines through a bubble is, and the least part of the room around the letters it has.
private const val ShadeFrom = 8
private const val ManyShades = 0.12f

// The least a color is off the paper to bound the words in a bubble, next to their strongest letter. Less is only art that shines through.
private const val BoundInk = 0.35f

// The most a soft edge is off the paper where it leaves the letters.
private const val MostGlow = 160

// A shape only belongs to the words when it is at least this strong in color compared to their strongest letter, so pale patterns stay.
private const val SameInk = 0.5f

// How much further the erasing goes around each letter, as a part of the width of the page, so its soft edge goes with it.
private const val SoftEdge = 1f / 260f

// The same for words on a busy part of the art, which have a wide edge of another color to stand out from it.
private const val WideEdge = 1f / 90f

// The widest edge of a letter next to its size.
private const val EdgeOfLetter = 0.16f

// How far a glow around the letters is followed, as a part of the width of the page.
private const val GlowReach = 1f / 40f

// Shapes smaller than this part of the width of the page are specks, which words may stand on.
private const val Speck = 1f / 60f

// The largest a letter may be next to the usual ones of the same words, and the largest step between two of them.
private const val LargeLetter = 2.5f
private const val LetterStep = 1.1f
private const val ArtStep = 0.6f

// The least part of a letter that lies where the finder saw words.
private const val MostlyHere = 0.5f

// The lowest room worth having next to the size of the old letters.
private const val LowestRoom = 0.8f

// How much larger than the words the shape around them may be to still be their bubble, with and without the finder having seen one.
private const val BubbleLarger = 3f
private const val FrameLarger = 8f

// Two colors must differ this much in brightness to be read well, out of 255.
internal const val ReadableFrom = 90

// One connected shape of ink.
private class Shape(val points: IntArray, val box: Rect, val strength: Int) {
    val size = max(box.width, box.height)
}

// Tells the letters in a part of a page from what is behind them.
internal class Lifter(
    private val points: IntArray,
    private val width: Int,
    private val height: Int,
    private val page: Int,
    private val paper: Int,
    // The color of the letters when they are on a busy part of the art, where everything else differs from the paper too.
    private val onArt: Int?,
    private val endsAbove: Boolean,
    private val endsBelow: Boolean,
    // Whether letters beside those the finder saw are taken in.
    private val grows: Boolean,
) {
    private val ink = BooleanArray(points.size) {
        if (onArt == null) points[it].distance(paper) >= InkFrom else points[it].distance(onArt) < EndOfScale
    }

    fun lift(found: Rect, bubble: Rect?, others: List<Rect>, move: Offset): LiftedWords {
        val shapes = shapes()
        val (letters, letter) = gather(shapes, found, bubble, others)
        val strongest = letters.maxOfOrNull { it.strength } ?: 0
        val box = (letters.map { it.box }.reduceOrNull(Rect::joined) ?: found)
            .intersect(Rect(0f, 0f, width.toFloat(), height.toFloat()))
        val marked = marks(letters)
        val lined = WordLines(marked, width, height, box, letter)
        // Tiny points and the pale clouds a saved picture has around its letters. New words may stand on them.
        val specks = shapes.filter {
            it.size < page * Speck || (it.strength < strongest * SameInk && it.size <= letter * LargeLetter)
        }
        val edge = if (onArt == null) SoftEdge else WideEdge
        val wide = grown(marked, width, height, max(2, max(page * WideEdge, letter * EdgeOfLetter).toInt()))
        val shaded = bubble != null && onArt == null && isShaded(wide, box, strongest)
        // In a bubble specks go together with the letters, and clouds only when they lie close around one, as art may shine through.
        val dust = if (bubble == null) {
            emptyList()
        } else {
            specks.filter { speck ->
                box.inflate(letter / 2).contains(speck.box.center) &&
                    (
                        !shaded || speck.size < page * Speck ||
                            speck.points.count { wide[it] } > speck.points.size * MostlyHere
                        )
            }
        }
        val soft = grown(marks(letters + dust), width, height, max(2, (page * edge).toInt()))
        // Where the art shines through a bubble, its letters have an edge in the color of the paper, which goes too.
        if (shaded) for (point in soft.indices) if (wide[point] && !ink[point]) soft[point] = true
        val patch = PagePatch(points, width, height, paper)
        val halves = onArt == null && patch.hasOtherShade(wide, box.inflate(letter / 2))
        if (bubble != null) takeDust(soft, if (shaded || halves) wide else null, box.inflate(letter / 2))
        val softEdge = max(2, (page * SoftEdge).toInt())
        val glowReach = (page * GlowReach).toInt()
        val glow = glowAround(points, width, height, paper, marked, strongest, softEdge, glowReach)
        if (glow != null) {
            for (point in soft.indices) if (glow[point]) soft[point] = true
        } else if (onArt == null && !halves) {
            takeGlow(soft)
        }
        val flat = onArt == null && !shaded && patch.isFlat(wide)
        if (flat) takeSpecks(soft, wide)
        val spots = marks(specks)
        val bound = if (!shaded) InkFrom else max(InkFrom, (strongest * BoundInk).toInt())
        val free = BooleanArray(points.size) {
            onArt != null || points[it].distance(paper) < bound || soft[it] || spots[it]
        }
        val inside = if (onArt == null) paperAround(free, width, height, box) else null
        val most = if (bubble != null) bubble.joined(box).area * BubbleLarger else box.area * FrameLarger
        val shared = others.any { inside?.holds(it.center) == true }
        val closed = inside != null && inside.box.area <= most
        val middle = when {
            closed && !shared -> inside.middle
            bubble != null && !shared && bubble.contains(box.center) -> bubble.center
            else -> box.center
        }
        // Where no line closes the words in, they keep to about the place of the old ones.
        val reach = if (closed) {
            Offset(width.toFloat(), height.toFloat())
        } else {
            Offset(max(box.width * 0.7f, page * 0.16f), max(box.height * 0.6f, letter * 1.5f))
        }
        val rooms = roomsNear(free, width, height, middle, reach, page, box, letter)
            .ifEmpty { roomsNear(free, width, height, box.center, reach, page, box, letter) }
            // Where a frame lies close above and below, the place of the old words is the best there is.
            .filter { it.height >= letter * LowestRoom }
            .ifEmpty { listOf(box) }
        return LiftedWords(
            box.translate(move),
            letter,
            onArt ?: inkOf(letters),
            patch.patchOf(
                soft,
                if (onArt !=
                    null
                ) {
                    Float.MAX_VALUE
                } else if (shaded) {
                    strongest * SameInk
                } else {
                    InkFrom.toFloat()
                },
                move,
                flat,
            ),
            lined.lines().map { it.translate(move) },
            lined.inColumns(),
            rooms.map { it.translate(move) },
        )
    }

    // Whether art shines through the paper between the words. Art that merely lies beside a bubble is mostly further off the paper.
    private fun isShaded(letters: BooleanArray, box: Rect, strongest: Int): Boolean {
        var all = 0
        var pale = 0
        var other = 0
        for (y in box.top.toInt() until box.bottom.toInt()) {
            for (x in box.left.toInt() until box.right.toInt()) {
                val point = y * width + x
                if (letters[point]) continue
                all++
                val off = points[point].distance(paper)
                if (off >= strongest * BoundInk) {
                    other++
                } else if (off >= ShadeFrom) {
                    pale++
                }
            }
        }
        return pale > all * ManyShades && pale > other * 2
    }

    // Adds the points around the letters that are only a shade off the paper, unless there are so many that the paper itself has shades.
    private fun takeDust(into: BooleanArray, near: BooleanArray?, area: Rect) {
        val inside = area.intersect(Rect(0f, 0f, width.toFloat(), height.toFloat()))
        val pale = ArrayList<Int>()
        for (y in inside.top.toInt() until inside.bottom.toInt()) {
            for (x in inside.left.toInt() until inside.right.toInt()) {
                val point = y * width + x
                if (near?.get(point) != false && !into[point] &&
                    points[point].distance(paper) in DustFrom until InkFrom
                ) {
                    pale += point
                }
            }
        }
        if (pale.size < inside.area * MostDust) for (point in pale) into[point] = true
    }

    // Adds what is barely off the paper close to the letters, where the paper is even. A saved picture has such a faint outline around every letter.
    private fun takeSpecks(into: BooleanArray, near: BooleanArray) {
        for (point in into.indices) {
            if (near[point] && points[point].distance(paper) in 1 until InkFrom) into[point] = true
        }
    }

    // Goes on from the letters for as long as the color comes closer to the paper, which is the glow some letters have and never the next line.
    private fun takeGlow(into: BooleanArray) {
        var edge = into.indices.filter { into[it] }
        repeat((page * GlowReach).toInt()) {
            val next = ArrayList<Int>()
            for (point in edge) {
                val here = points[point].distance(paper)
                around(point % width, point / width, width, height) { beside ->
                    if (!into[beside] && points[beside].distance(paper) in DustFrom..min(here, MostGlow)) {
                        into[beside] = true
                        next += beside
                    }
                }
            }
            edge = next
        }
    }

    private fun marks(shapes: List<Shape>): BooleanArray {
        val out = BooleanArray(points.size)
        for (shape in shapes) for (point in shape.points) out[point] = true
        return out
    }

    private fun shapes(): List<Shape> {
        val seen = BooleanArray(ink.size)
        val line = IntArray(ink.size)
        val out = ArrayList<Shape>()
        for (start in ink.indices) {
            if (!ink[start] || seen[start]) continue
            var count = 0
            var at = 0
            var left = width
            var right = 0
            var top = height
            var bottom = 0
            var strength = 0
            line[count++] = start
            seen[start] = true
            while (at < count) {
                val point = line[at++]
                val x = point % width
                val y = point / width
                left = min(left, x)
                right = max(right, x)
                top = min(top, y)
                bottom = max(bottom, y)
                strength = max(strength, points[point].distance(paper))
                around(x, y, width, height) { next ->
                    if (ink[next] && !seen[next]) {
                        seen[next] = true
                        line[count++] = next
                    }
                }
            }
            // What runs out of the part looked at is a frame, the line of a bubble or the art. Only where the page itself ends may it be a letter cut in two.
            if (left == 0 || right == width - 1 || (top == 0 && !endsAbove) ||
                (bottom == height - 1 && !endsBelow)
            ) {
                continue
            }
            val box = Rect(left.toFloat(), top.toFloat(), right + 1f, bottom + 1f)
            out += Shape(line.copyOf(count), box, strength)
        }
        return out
    }

    // Starts with the shapes where the finder saw words and takes in their neighbors step by step, as long as they are like them in size and color. Gives the shapes and how large the usual letter is.
    private fun gather(shapes: List<Shape>, found: Rect, bubble: Rect?, others: List<Rect>): Pair<List<Shape>, Float> {
        // A part of the art shut in between bubbles may have its middle here too, but not most of itself.
        val first = shapes.filter {
            found.contains(it.box.center) && it.size < max(found.width, found.height) * 0.9f &&
                it.box.intersect(found).area > it.box.area * MostlyHere
        }
        val strongest = first.maxOfOrNull { it.strength } ?: return emptyList<Shape>() to min(found.width, found.height)
        val strong = first.filter { it.strength >= strongest * SameInk }
        val letter = usualSize(strong.map { it.size }.filter { it > page / 200f }) ?: min(found.width, found.height)
        val taken = strong.filterTo(ArrayList()) { it.size <= letter * LargeLetter }
        val open = shapes.filterTo(ArrayList()) { shape ->
            shape.size <= letter * LargeLetter && shape.strength >= strongest * SameInk &&
                !found.contains(shape.box.center) && others.none { it.contains(shape.box.center) }
        }
        var box = taken.map { it.box }.reduceOrNull(Rect::joined) ?: return emptyList<Shape>() to letter
        while (grows) {
            val near = box.inflate(letter * LetterStep)
            // Only what goes on in line with the words counts, and not what merely stands beside one end of them.
            val next = open.filter {
                // Past the bubble the finder saw, a sound drawn beside it is easily taken for more of its words.
                val sure = onArt == null && bubble?.contains(it.box.center) != false
                // A drawn sound often reaches into the bubble from outside, and its middle tells.
                val here = bubble?.inflate(letter / 2)?.contains(it.box.center) != false
                here && near.overlaps(it.box) &&
                    if (sure) it.box.inLineWith(box, letter) else it.box.goesOn(box, letter)
            }
            if (next.isEmpty()) break
            taken += next
            open.removeAll(next.toSet())
            box = next.fold(box) { all, shape -> all.joined(shape.box) }
        }
        return taken to letter
    }

    private fun Rect.inLineWith(box: Rect, slack: Float): Boolean =
        (left >= box.left - slack * 0.3f && right <= box.right + slack * 0.3f) ||
            (top >= box.top - slack * 0.3f && bottom <= box.bottom + slack * 0.3f)

    // Lines and shadows of the art look like letters too, so there only what goes on straight along the words counts.
    private fun Rect.goesOn(box: Rect, letter: Float): Boolean {
        val close = box.inflate(letter * ArtStep)
        return if (box.height > box.width) {
            left >= box.left - 2 && right <= box.right + 2 && close.overlaps(this)
        } else {
            top >= box.top - 2 && bottom <= box.bottom + 2 && close.overlaps(this)
        }
    }

    // The color the letters had, or plain black or white when that would be hard to read on the paper.
    private fun inkOf(letters: List<Shape>): Int {
        val far = letters.maxOfOrNull { it.strength } ?: 0
        val counts = HashMap<Int, IntArray>()
        for (shape in letters) {
            for (point in shape.points) {
                val color = points[point]
                if (color.distance(paper) < far * 3 / 4) continue
                val sums = counts.getOrPut(color and 0xE0E0E0) { IntArray(4) }
                sums[0] += color shr 16 and 0xFF
                sums[1] += color shr 8 and 0xFF
                sums[2] += color and 0xFF
                sums[3]++
            }
        }
        val plain = if (paper.brightness() > 110) color(0, 0, 0) else color(255, 255, 255)
        val most = counts.values.maxByOrNull { it[3] } ?: return plain
        val ink = color(most[0] / most[3], most[1] / most[3], most[2] / most[3])
        return if (abs(ink.brightness() - paper.brightness()) >= ReadableFrom) ink else plain
    }
}
