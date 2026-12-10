package com.sumizuri.app.ui.kit.image

import coil3.decode.ImageSource
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.log.StartGuard
import java.io.File

// The pixels of a picture, four bytes each in the order red, green, blue and alpha, the colors already multiplied by alpha.
internal class AvifPixels(val width: Int, val height: Int, val rgba: ByteArray)

// Our own AVIF reader, written in Rust, for computers and for phones before Android 12, which cannot open AVIF by themselves.
internal object AvifNative {
    private val ready by lazy { load() }

    // The pixels of the file, or null when it cannot be read or the reader did not come with the app.
    fun read(file: ByteArray): AvifPixels? {
        // Safe mode leaves the native reader out, in case a picture it reads is what closed the app.
        if (StartGuard.safe || !ready) return null
        val size = IntArray(2)
        val rgba = runCatching { decode(file, size) }.getOrNull() ?: return null
        return AvifPixels(size[0], size[1], rgba)
    }

    @JvmStatic
    private external fun decode(file: ByteArray, size: IntArray): ByteArray?

    // A computer finds the reader with the other files of the app, and Android finds it with the native libraries of the app.
    private fun load(): Boolean = runCatching {
        val name = System.mapLibraryName("sumizuri_avif")
        val found = listOfNotNull(
            System.getProperty("sumizuri.avif.dir"),
            System.getProperty("compose.application.resources.dir"),
        ).map { File(it, name) }.firstOrNull { it.isFile }
        if (found != null) System.load(found.absolutePath) else System.loadLibrary("sumizuri_avif")
        true
    }.getOrElse {
        AppLog.warn("images", "the AVIF reader could not load, ${it.message}")
        false
    }
}

// Enough of the start of a file to read the kinds it says it is.
private const val HeaderBytes = 64L

private val AvifBrands = setOf("avif", "avis")

// Looks at the start of the file without using it up, so another reader still gets the whole file.
internal fun ImageSource.isAvif(): Boolean = runCatching {
    val peek = source().peek()
    peek.request(HeaderBytes)
    isAvifHeader(peek.readByteArray(minOf(HeaderBytes, peek.buffer.size)))
}.getOrDefault(false)

// An AVIF file starts with a type box that names its main kind and the other kinds it fits.
private fun isAvifHeader(header: ByteArray): Boolean {
    if (header.size < 16 || header.decodeToString(4, 8) != "ftyp") return false
    val boxSize = header.take(4).fold(0) { total, byte -> total shl 8 or (byte.toInt() and 0xFF) }
    val end = minOf(boxSize, header.size)
    val brands = buildList {
        add(header.decodeToString(8, 12))
        for (start in 16..end - 4 step 4) add(header.decodeToString(start, start + 4))
    }
    return brands.any { it in AvifBrands }
}
