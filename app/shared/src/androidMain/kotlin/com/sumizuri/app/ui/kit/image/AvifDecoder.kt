package com.sumizuri.app.ui.kit.image

import android.graphics.Bitmap
import android.os.Build
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Dimension
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.max

// Android reads AVIF by itself from Android 12.
private const val FirstAvif = 31

// A picture is cut down only when it is bigger than the room it has by more than this.
private const val Enough = 1.1f

// Reads AVIF pictures with our own reader on phones before Android 12.
internal class AvifDecoder(private val file: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult? {
        val pixels = AvifNative.read(file.source().readByteArray()) ?: return null
        val full = Bitmap.createBitmap(pixels.width, pixels.height, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(ByteBuffer.wrap(pixels.rgba))
        val shown = shrunk(full)
        return DecodeResult(shown.asImage(), isSampled = shown !== full)
    }

    // The picture at the size it is wanted at, as the system reader would give it, so a cover in a grid does not fill the memory.
    private fun shrunk(full: Bitmap): Bitmap {
        val wantedWidth = (options.size.width as? Dimension.Pixels)?.px
        val wantedHeight = (options.size.height as? Dimension.Pixels)?.px
        if (wantedWidth == null && wantedHeight == null) return full
        val scale = max(
            wantedWidth?.let { it.toFloat() / full.width } ?: 0f,
            wantedHeight?.let { it.toFloat() / full.height } ?: 0f,
        )
        if (scale <= 0f || scale > 1f / Enough) return full
        val width = ceil(full.width * scale).toInt().coerceAtLeast(1)
        val height = ceil(full.height * scale).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(full, width, height, true)
        if (small !== full) full.recycle()
        return small
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            if (Build.VERSION.SDK_INT >= FirstAvif || !result.source.isAvif()) return null
            return AvifDecoder(result.source, options)
        }
    }
}
