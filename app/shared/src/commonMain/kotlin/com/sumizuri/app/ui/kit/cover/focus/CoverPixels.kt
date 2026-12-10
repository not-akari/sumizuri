package com.sumizuri.app.ui.kit.cover.focus

import androidx.compose.ui.graphics.ImageBitmap
import coil3.Image
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Dimension
import coil3.size.Size
import com.sumizuri.app.ui.kit.image.buildImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A small picture as a list of colors, one number for each pixel in the order of the rows, with the alpha in the top byte.
class CoverPixels(val width: Int, val height: Int, val argb: IntArray)

// The colors of a decoded picture, or null when they cannot be read.
expect fun Image.argbPixels(): CoverPixels?

// Asks for a picture the app can cut up, which on Android means one kept in ordinary memory and not on the graphics card.
expect fun ImageRequest.Builder.cpuReadable(): ImageRequest.Builder

// A picture to draw, made from the colors of a small picture.
expect fun CoverPixels.toImageBitmap(): ImageBitmap

// The colors of a cover read at a small width, for looking at its colors or its faces. Null when the picture cannot be had.
suspend fun readCoverPixels(context: PlatformContext, url: String, width: Int): CoverPixels? {
    val request = buildImageRequest(context, url)
        .newBuilder()
        .size(Size(Dimension(width), Dimension.Undefined))
        .cpuReadable()
        .build()
    val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
    return withContext(Dispatchers.Default) { image.argbPixels() }
}
