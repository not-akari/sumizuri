package com.sumizuri.app.feature.reader.translate.page.read

import androidx.compose.ui.geometry.Rect
import com.sumizuri.app.data.translate.models.ModelRunner
import com.sumizuri.app.data.translate.models.openModelRunner
import com.sumizuri.app.data.translate.words.isSound
import com.sumizuri.app.feature.reader.translate.page.erase.LiftedWords
import com.sumizuri.app.feature.reader.translate.page.erase.lettersOnArt
import com.sumizuri.app.feature.reader.translate.page.erase.lift
import com.sumizuri.app.feature.reader.translate.page.erase.plainLettersOnArt
import com.sumizuri.app.feature.reader.translate.page.points.PagePixels
import com.sumizuri.app.feature.reader.translate.page.points.area
import okio.Path
import kotlin.math.min

// Two boxes that share more than this part of the smaller one are the same thing found twice.
private const val SameThing = 0.5f

// The least part of a box that must be plain paper for words outside of bubbles to be told from it by its color.
private const val PlainFrom = 0.5f

// The least part of it for the paper to be even. Below it the paper has shades, and black or white letters are better told by their own color.
private const val EvenFrom = 0.72f

// The least part of a box the shades of art behind a bubble have. Letters and their soft edges alone stay far below it.
private const val ManyShades = 0.13f

// How much larger than the finder saw them words must be to be tried again without what was gathered around them.
private const val Overgrown = 1.5f

// How far words may lie from the page and still have their bubble reach into it, as a part of its width.
private const val NearPage = 0.3f

// The address of a site, which sites print over the pages they show. Its end is often too faint to be read right, so a name that runs into a row of numbers counts too.
private val SiteName = Regex(
    "[\\w-]+\\.(com|net|org|me|to|io|cc|xyz|site|club)\\b|[a-z]{3,}scans\\.|[a-z]{3,}\\d{2,}[-~]\\d",
    RegexOption.IGNORE_CASE,
)

// Words found on a page: how they were told from what is behind them, the color of that paper, and what they say.
class FoundWords(val lifted: LiftedWords, val paper: Int, val text: String)

// What finds the words of a page and says what they are.
interface PageSight : AutoCloseable {
    // Everything readable on the page in about the order it is read. Words that only lie on the pages around it are left to those, and so are the ones already taken from there. The check is asked between two pieces of work, so the reading can be stopped.
    fun read(page: PagePixels, taken: List<Rect> = emptyList(), check: () -> Unit): List<FoundWords>
}

// Reads pages with the models saved in a folder.
fun openPageReader(folder: Path): PageSight = PageReader(openModelRunner(folder), ModelLetters(folder))

// Reads a page with models that run on the device.
class PageReader(private val runner: ModelRunner, letters: ModelLetters) : PageSight {
    private val finder = BubbleFinder(runner)
    private val reader = WordReader(runner, letters)

    // From the top and from the right, as Japanese pages are read.
    override fun read(page: PagePixels, taken: List<Rect>, check: () -> Unit): List<FoundWords> {
        val finds = finder.find(page, check)
        val out = mutableListOf<FoundWords>()
        for (word in finds.words) {
            check()
            val bubble = finds.bubbles.filter { it.contains(word.center) }.minByOrNull { it.area }
            val place = (bubble ?: word).inflate(page.width * NearPage)
            if (place.bottom <= page.from || place.top >= page.to) continue
            val (letters, paper) = page.colorsOf(word, bubble != null) ?: continue
            val others = finds.words.filter { it !== word }

            fun lift(grows: Boolean) = page.lift(word, bubble, others, paper, letters, grows)

            fun says(lifted: LiftedWords) =
                reader.read(page, lifted, paper, bubble != null)?.takeIf { words -> words.any { it.isLetter() } }
            var lifted = lift(true)
            if (!lifted.touches(page) ||
                (taken + out.map { it.lifted.box }).any { it.shares(lifted.box) > SameThing }
            ) {
                continue
            }
            var text = says(lifted)
            // A sound drawn right beside the words may have been gathered with them.
            if (text == null && lifted.box.area > word.area * Overgrown) {
                lifted = lift(false)
                text = says(lifted)
            }
            if (text == null) continue
            if ((bubble == null && text.isSound(lifted.inColumns)) || SiteName.containsMatchIn(text)) continue
            out += FoundWords(lifted, paper, text)
        }
        return out.sortedWith(
            compareBy({ (it.lifted.box.center.y / page.width * 4).toInt() }, { -it.lifted.box.center.x }),
        )
    }

    // The color of the letters and that of the paper. On plain paper the first is null, as everything that is not the paper is a letter there. Nothing comes back when the words cannot be told from the art, which goes for all but black and white ones outside of bubbles.
    private fun PagePixels.colorsOf(word: Rect, inBubble: Boolean): Pair<Int?, Int>? {
        val shade = paperOf(word)
        // A bubble the art shines through has many shades between the paper and the letters.
        val onArt = if (shade.plain < EvenFrom && (!inBubble || shade.between > ManyShades)) {
            lettersOnArt(word)
                ?: if (!inBubble && shade.plain < PlainFrom) plainLettersOnArt(word) else null
        } else {
            null
        }
        if (onArt != null) return onArt
        return if (!inBubble && shade.plain < PlainFrom) null else null to shade.color
    }

    private fun LiftedWords.touches(page: PagePixels) = (rooms + box).any { it.bottom > page.from && it.top < page.to }

    override fun close() = runner.close()
}

// How much of the smaller of two boxes lies in the other.
internal fun Rect.shares(other: Rect): Float {
    val both = intersect(other)
    return if (both.isEmpty) 0f else both.area / min(area, other.area)
}
