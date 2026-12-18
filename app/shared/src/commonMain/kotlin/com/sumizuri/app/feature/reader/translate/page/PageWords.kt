package com.sumizuri.app.feature.reader.translate.page

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.sumizuri.app.feature.reader.translate.page.points.PagePlace
import com.sumizuri.app.feature.reader.translate.page.read.FoundWords
import com.sumizuri.app.ui.kit.cover.focus.CoverPixels
import com.sumizuri.app.ui.kit.cover.focus.toImageBitmap

// Words put in another language, and how to draw them over the page. The boxes are parts of the page, from 0 to 1, and go past that where the words reach into the next page.
class PageWords(
    // Where the old words are.
    val box: Rect,
    // The rooms the new words may take, the largest first.
    val rooms: List<Rect>,
    // How large the old letters are, as a part of the width of the page.
    val letter: Float,
    val paper: Color,
    val ink: Color,
    val text: String,
    // The picture that takes the old letters away, and where it goes.
    val patch: CoverPixels,
    val patchAt: Rect,
) {
    val patchPicture: ImageBitmap by lazy { patch.toImageBitmap() }
}

// Where the new words go on a page, which they may only partly lie on.
internal fun FoundWords.placed(answer: String, across: Int, page: PagePlace): PageWords {
    val width = across.toFloat()
    fun part(rect: Rect) = Rect(
        rect.left / width,
        (rect.top - page.top) / page.height,
        rect.right / width,
        (rect.bottom - page.top) / page.height,
    )
    val patch = lifted.patch
    val at = Offset(patch.left.toFloat(), patch.top.toFloat())
    return PageWords(
        part(lifted.box),
        lifted.rooms.map(::part),
        lifted.letter / width,
        Color(paper),
        Color(lifted.ink),
        answer,
        CoverPixels(patch.width, patch.height, patch.points),
        part(Rect(at, Size(patch.width.toFloat(), patch.height.toFloat()))),
    )
}

// Whether any of the words or the room they take lies on the page.
internal fun PageWords.touchesPage() = (rooms + box).any { it.bottom > 0f && it.top < 1f }

// A box on a page, in points of the pages read together with it.
internal fun Rect.onto(page: PagePlace, width: Int) =
    Rect(left * width, page.top + top * page.height, right * width, page.top + bottom * page.height)
