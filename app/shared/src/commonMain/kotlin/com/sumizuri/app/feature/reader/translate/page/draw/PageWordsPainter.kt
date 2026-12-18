package com.sumizuri.app.feature.reader.translate.page.draw

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import com.sumizuri.app.feature.reader.translate.page.PageWords
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.comic_neue_bold
import com.sumizuri.app.ui.kit.image.LocalPageFilter
import org.jetbrains.compose.resources.Font
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

// The translated words of a page by its address, or null where no page is translated.
val LocalPageWords = compositionLocalOf<((String) -> List<PageWords>?)?> { null }

// The largest letters of usual speech and the smallest ones as a part of the width of the page, and how much is kept of what old letters are larger than that.
private const val LargestLetters = 1f / 17f
private const val SmallestLetters = 1f / 56f
private const val SmallestOfAll = 1f / 80f
private const val KeptOfLarger = 0.65f

// How much larger than the old letters the new ones may be, as a few large words in a big bubble would shout.
private const val OverOld = 1.1f

// The least the old letters count as, as a word of small ones alone says little about its bubble.
private const val LeastOld = 1f / 24f

// How wide the edge around the letters is, as a part of their size.
private const val EdgeWidth = 0.2f

// How long the words take to come in.
private const val ComeInMs = 220

// Draws the translated words of a page over its picture, or null when it has none. They come in softly when they are ready while the page is already looked at.
@Composable
fun pageWordsPainter(page: String): (DrawScope.(Rect) -> Unit)? {
    val words = LocalPageWords.current?.invoke(page)
    val there = remember(page) { Animatable(if (words == null) 0f else 1f) }
    LaunchedEffect(page, words != null) {
        if (words !=
            null
        ) {
            there.animateTo(1f, tween(ComeInMs))
        } else {
            there.snapTo(0f)
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val font = FontFamily(Font(Res.font.comic_neue_bold, FontWeight.Bold))
    val style = remember(font) {
        TextStyle(
            fontFamily = font,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 1.0.em,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        )
    }
    val filter = LocalPageFilter.current
    return remember(words, measurer, style, filter) {
        if (words.isNullOrEmpty()) return@remember null
        val painter = PageWordsPainter(words, WordFitter(measurer, style))
        return@remember { picture -> painter.draw(this, picture, there.value, filter) }
    }
}

// Lays the words out once for each size the page is drawn at.
private class PageWordsPainter(private val words: List<PageWords>, private val fitter: WordFitter) {
    private var laidFor = Size.Zero
    private var laid = emptyList<FittedWords>()

    fun draw(scope: DrawScope, picture: Rect, shown: Float, filter: ColorFilter?) = with(scope) {
        if (shown == 0f || picture.isEmpty) return@with
        if (laidFor != picture.size) {
            laid = words.map { fit(it, picture, this) }
            laidFor = picture.size
        }
        // The words take the same color change as the page under them.
        val layer = filter?.let { Paint().apply { colorFilter = it } }
        drawIntoCanvas { canvas ->
            // A page may end between two points of the screen, and the old letters would show through a half covered one.
            val whole = Rect(floor(picture.left), floor(picture.top), ceil(picture.right), ceil(picture.bottom))
            if (layer != null) canvas.saveLayer(whole, layer)
            // Words that reach into the next page are drawn by both, each its own part.
            clipRect(whole.left, whole.top, whole.right, whole.bottom) {
                words.forEachIndexed { index, word -> drawWord(word, laid[index], picture, shown) }
            }
            if (layer != null) canvas.restore()
        }
    }

    private fun DrawScope.drawWord(word: PageWords, laid: FittedWords, picture: Rect, shown: Float) {
        val text = laid.text
        val room = laid.room
        val patch = word.patchAt.on(picture)
        val lid = word.patchPicture
        withTransform({
            translate(patch.left, patch.top)
            scale(patch.width / lid.width, patch.height / lid.height, Offset.Zero)
        }) { drawImage(lid, alpha = shown) }
        val at = Offset(
            room.center.x - text.size.width / 2f,
            room.center.y - text.size.height / 2f,
        )
        // An edge in the color of the paper keeps the words clear where they come near a line or a pattern.
        val edge = Stroke(
            text.layoutInput.style.fontSize
                .toPx() * EdgeWidth,
            join = StrokeJoin.Round,
        )
        drawText(text, word.paper, at, alpha = shown, drawStyle = edge)
        drawText(text, word.ink, at, alpha = shown, drawStyle = Fill)
    }

    // The sizes go by those of the old letters. Comics are lettered in capitals.
    private fun fit(word: PageWords, picture: Rect, density: Density): FittedWords {
        // Where the old letters are smaller still, the new ones may be about as small.
        val smallest = picture.width * word.letter.coerceIn(SmallestOfAll, SmallestLetters)
        val old = max(word.letter, LeastOld) * OverOld
        val most = min(old, LargestLetters) + max(old - LargestLetters, 0f) * KeptOfLarger
        val sizes = LetterSizes(
            (picture.width * most).coerceAtLeast(smallest * 1.5f),
            max(smallest, picture.width * SmallestLetters),
            smallest,
            picture.width * SmallestOfAll,
        )
        return fitter.fit(word.text.uppercase(), word.rooms.map { it.on(picture) }, sizes, density)
    }
}

private fun Rect.on(picture: Rect) = Rect(
    picture.left + left * picture.width,
    picture.top + top * picture.height,
    picture.left + right * picture.width,
    picture.top + bottom * picture.height,
)
