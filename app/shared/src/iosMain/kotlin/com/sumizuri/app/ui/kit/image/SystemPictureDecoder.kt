@file:OptIn(ExperimentalForeignApi::class)

package com.sumizuri.app.ui.kit.image

import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.fetch.SourceFetchResult
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFRelease
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Big
import platform.ImageIO.CGImageSourceCreateImageAtIndex
import platform.ImageIO.CGImageSourceCreateWithData

// The brands of the HEIF family, such as AVIF, which Skia cannot read here and the system reads from iOS 16.
private val SystemBrands = setOf("avif", "avis", "mif1", "msf1", "heic", "heix", "hevc", "hevx")

// Whether the picture is one the system reads in place of Skia, by the brand in its first bytes.
internal fun isSystemPicture(result: SourceFetchResult): Boolean {
    val peek = result.source.source().peek()
    if (!peek.request(12)) return false
    val head = peek.readByteArray(12)
    return head.decodeToString(4, 8) == "ftyp" && head.decodeToString(8, 12) in SystemBrands
}

// Reads a picture with ImageIO of the system and hands it on as a Skia bitmap, so the rest of the app treats it as any other.
internal class SystemPictureDecoder(private val result: SourceFetchResult) : Decoder {
    override suspend fun decode(): DecodeResult? {
        val bytes = try {
            result.source.source().readByteArray()
        } finally {
            result.source.close()
        }
        val bitmap = systemBitmap(bytes) ?: return null
        return DecodeResult(bitmap.asImage(), isSampled = false)
    }
}

// Draws the first picture in the bytes into a plain RGBA bitmap. Null when the system cannot read it, as on iOS before 16.
private fun systemBitmap(bytes: ByteArray): Bitmap? {
    if (bytes.isEmpty()) return null
    val data =
        bytes.usePinned { CFDataCreate(null, it.addressOf(0).reinterpret<UByteVar>(), bytes.size.convert()) }
            ?: return null
    try {
        val source = CGImageSourceCreateWithData(data, null) ?: return null
        try {
            val image = CGImageSourceCreateImageAtIndex(source, 0.convert(), null) ?: return null
            try {
                val width = CGImageGetWidth(image).toInt()
                val height = CGImageGetHeight(image).toInt()
                if (width <= 0 || height <= 0) return null
                val pixels = ByteArray(width * height * 4)
                val space = CGColorSpaceCreateDeviceRGB()
                try {
                    val drawn = pixels.usePinned { pinned ->
                        val context = CGBitmapContextCreate(
                            pinned.addressOf(0),
                            width.convert(),
                            height.convert(),
                            8.convert(),
                            (width * 4).convert(),
                            space,
                            CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or kCGBitmapByteOrder32Big,
                        ) ?: return@usePinned false
                        CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
                        CGContextRelease(context)
                        true
                    }
                    if (!drawn) return null
                } finally {
                    CGColorSpaceRelease(space)
                }
                val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
                val bitmap = Bitmap()
                if (!bitmap.installPixels(info, pixels, width * 4)) {
                    bitmap.close()
                    return null
                }
                bitmap.setImmutable()
                return bitmap
            } finally {
                CGImageRelease(image)
            }
        } finally {
            CFRelease(source)
        }
    } finally {
        CFRelease(data)
    }
}
