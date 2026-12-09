@file:OptIn(ExperimentalForeignApi::class)

package com.sumizuri.app.ui.kit.image

import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.ImageSource
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import okio.FileSystem
import okio.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFDictionaryCreate
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFURLCreateFromFileSystemRepresentation
import platform.CoreFoundation.kCFAllocatorDefault
import platform.CoreFoundation.kCFBooleanFalse
import platform.CoreFoundation.kCFNumberSInt32Type
import platform.CoreGraphics.CGAffineTransform
import platform.CoreGraphics.CGAffineTransformMake
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBlendMode
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceCreateWithName
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextConcatCTM
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGContextSetBlendMode
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreGraphics.kCGColorSpaceSRGB
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateImageAtIndex
import platform.ImageIO.CGImageSourceCreateWithData
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.CGImageSourceRef
import platform.ImageIO.kCGImagePropertyOrientation
import platform.ImageIO.kCGImageSourceShouldCache

// Enough of the ISO file type box to check the major brand and compatible brands without reading the whole picture.
private const val HeaderBytes = 64

private val AppleBrands = setOf("avif", "avis", "heic", "heix", "hevc", "hevx", "mif1", "msf1")

// Peeks at the first bytes without consuming the source so Skia still gets the full stream when ImageIO is not needed.
internal fun isApplePicture(source: ImageSource): Boolean = runCatching {
    val peek = source.source().peek()
    peek.request(HeaderBytes.toLong())
    val available = minOf(HeaderBytes.toLong(), peek.buffer.size)
    if (available < 12L) return@runCatching false
    isAppleHeader(peek.readByteArray(available))
}.getOrDefault(false)

private fun isAppleHeader(header: ByteArray): Boolean {
    if (header.size < 12) return false
    if (header[4] != 'f'.code.toByte() ||
        header[5] != 't'.code.toByte() ||
        header[6] != 'y'.code.toByte() ||
        header[7] != 'p'.code.toByte()
    ) {
        return false
    }
    val boxSize =
        ((header[0].toInt() and 0xFF) shl 24) or
            ((header[1].toInt() and 0xFF) shl 16) or
            ((header[2].toInt() and 0xFF) shl 8) or
            (header[3].toInt() and 0xFF)
    if (boxSize in 2..11) return false
    val limit = if (boxSize == 0 || boxSize == 1) header.size else minOf(boxSize, header.size)
    if (header.decodeToString(8, 12) in AppleBrands) return true
    var offset = 16
    while (offset + 4 <= limit) {
        if (header.decodeToString(offset, offset + 4) in AppleBrands) return true
        offset += 4
    }
    return false
}

// Decodes AVIF and HEIF pictures through Apple's ImageIO because the bundled Skia build on iOS has no codec for them.
internal fun decodeWithImageIO(source: ImageSource): DecodeResult? {
    val imageSource = openImageSource(source) ?: return null
    try {
        val orientation = readOrientation(imageSource)
        val cgImage = createImage(imageSource) ?: return null
        try {
            val bitmap = toSkiaBitmap(cgImage, orientation) ?: return null
            return DecodeResult(bitmap.asImage(), isSampled = false)
        } finally {
            CGImageRelease(cgImage)
        }
    } finally {
        CFRelease(imageSource)
    }
}

// Opens disk files by URL so ImageIO reads from storage without copying the whole compressed picture into Kotlin memory first.
private fun openImageSource(source: ImageSource): CGImageSourceRef? {
    val path = if (source.fileSystem == FileSystem.SYSTEM) source.fileOrNull() else null
    if (path != null) {
        val pathBytes = path.toString().encodeToByteArray()
        if (pathBytes.isEmpty()) return null
        val cfUrl = pathBytes.usePinned {
            CFURLCreateFromFileSystemRepresentation(
                kCFAllocatorDefault,
                it.addressOf(0).reinterpret(),
                pathBytes.size.convert(),
                false,
            )
        } ?: return null
        return try {
            CGImageSourceCreateWithURL(cfUrl, null)
        } finally {
            CFRelease(cfUrl)
        }
    }
    val bytes = source.source().use { it.readByteArray() }
    if (bytes.isEmpty()) return null
    val cfData = bytes.usePinned {
        CFDataCreate(kCFAllocatorDefault, it.addressOf(0).reinterpret(), bytes.size.convert())
    } ?: return null
    return try {
        CGImageSourceCreateWithData(cfData, null)
    } finally {
        CFRelease(cfData)
    }
}

private fun readOrientation(imageSource: CGImageSourceRef): Int {
    val properties = CGImageSourceCopyPropertiesAtIndex(imageSource, 0uL, null) ?: return 1
    return try {
        val raw = CFDictionaryGetValue(properties, kCGImagePropertyOrientation) ?: return 1
        memScoped {
            val out = alloc<IntVar>()
            if (CFNumberGetValue(raw.reinterpret(), kCFNumberSInt32Type, out.ptr)) out.value else 1
        }
    } finally {
        CFRelease(properties)
    }
}

// Disables ImageIO caching so decoded pages do not stay pinned in system memory alongside the reader's own page cache.
private fun createImage(imageSource: CGImageSourceRef): CGImageRef? = memScoped {
    val keys = allocArrayOf(kCGImageSourceShouldCache)
    val values = allocArrayOf(kCFBooleanFalse)
    val options: CFDictionaryRef? = CFDictionaryCreate(
        kCFAllocatorDefault,
        keys.reinterpret(),
        values.reinterpret(),
        1L,
        null,
        null,
    )
    try {
        CGImageSourceCreateImageAtIndex(imageSource, 0uL, options)
    } finally {
        if (options != null) CFRelease(options)
    }
}

private fun toSkiaBitmap(cgImage: CGImageRef, orientation: Int): Bitmap? {
    val rawWidth = CGImageGetWidth(cgImage).toInt()
    val rawHeight = CGImageGetHeight(cgImage).toInt()
    if (rawWidth <= 0 || rawHeight <= 0) return null
    val swaps = orientation in 5..8
    val width = if (swaps) rawHeight else rawWidth
    val height = if (swaps) rawWidth else rawHeight
    val rowBytes = width.toLong() * 4L
    if (rowBytes <= 0L || rowBytes * height > Int.MAX_VALUE) return null

    val colorSpace = CGColorSpaceCreateWithName(kCGColorSpaceSRGB) ?: CGColorSpaceCreateDeviceRGB() ?: return null
    val pixels = ByteArray((rowBytes * height).toInt())
    val bitmapInfo = kCGBitmapByteOrder32Little or CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value
    val drawn = try {
        pixels.usePinned { pinned ->
            val context = CGBitmapContextCreate(
                pinned.addressOf(0),
                width.convert(),
                height.convert(),
                8uL,
                rowBytes.convert(),
                colorSpace,
                bitmapInfo,
            ) ?: return@usePinned false
            try {
                CGContextSetBlendMode(context, CGBlendMode.kCGBlendModeCopy)
                if (orientation in 2..8) {
                    CGContextConcatCTM(
                        context,
                        orientationTransform(orientation, rawWidth.toDouble(), rawHeight.toDouble()),
                    )
                }
                CGContextDrawImage(context, CGRectMake(0.0, 0.0, rawWidth.toDouble(), rawHeight.toDouble()), cgImage)
                true
            } finally {
                CGContextRelease(context)
            }
        }
    } finally {
        CGColorSpaceRelease(colorSpace)
    }
    if (!drawn) return null

    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL, ColorSpace.sRGB)
    val bitmap = Bitmap()
    if (!bitmap.installPixels(info, pixels, rowBytes.toInt())) {
        bitmap.close()
        return null
    }
    bitmap.setImmutable()
    return bitmap
}

// Turns EXIF orientation into the CoreGraphics Y-up matrix that brings the drawn picture upright.
private fun orientationTransform(orientation: Int, width: Double, height: Double): CValue<CGAffineTransform> =
    when (orientation) {
        2 -> CGAffineTransformMake(-1.0, 0.0, 0.0, 1.0, width, 0.0)
        3 -> CGAffineTransformMake(-1.0, 0.0, 0.0, -1.0, width, height)
        4 -> CGAffineTransformMake(1.0, 0.0, 0.0, -1.0, 0.0, height)
        5 -> CGAffineTransformMake(0.0, -1.0, -1.0, 0.0, height, width)
        6 -> CGAffineTransformMake(0.0, -1.0, 1.0, 0.0, 0.0, width)
        7 -> CGAffineTransformMake(0.0, 1.0, 1.0, 0.0, 0.0, 0.0)
        8 -> CGAffineTransformMake(0.0, 1.0, -1.0, 0.0, height, 0.0)
        else -> CGAffineTransformMake(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
    }
