package com.sumizuri.app.ui.kit.image

import coil3.decode.ImageSource
import okio.use

// How much of the start and the end of a picture is read to tell whether it came whole. The end is read wide, since some pictures carry a little extra after their end mark.
private const val HeadBytes = 12
private const val TailBytes = 4096

// Whether the bytes of a picture look whole. A download cut short still draws its top part, and the rest stays empty, so such a picture must not be kept. A JPEG ends with its end mark, a PNG with its last chunk, a GIF with its end byte, and a WebP is as long as it says. Other kinds, and a picture that cannot be read here, are taken as whole.
internal fun looksWhole(head: ByteArray, tail: ByteArray, size: Long): Boolean {
    fun at(i: Int) = head.getOrNull(i)?.toInt()?.and(0xFF) ?: -1
    fun tailHas(vararg mark: Int): Boolean = (0..tail.size - mark.size).any { start ->
        mark.indices.all { (tail[start + it].toInt() and 0xFF) == mark[it] }
    }
    return when {
        at(0) == 0xFF && at(1) == 0xD8 -> tailHas(0xFF, 0xD9)

        at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47 -> tailHas(0x49, 0x45, 0x4E, 0x44)

        at(0) == 0x47 && at(1) == 0x49 && at(2) == 0x46 -> tailHas(0x3B)

        at(0) == 0x52 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x46 && at(8) == 0x57 && at(9) == 0x45 -> {
            val said = at(4).toLong() or (at(5).toLong() shl 8) or (at(6).toLong() shl 16) or (at(7).toLong() shl 24)
            size >= said + 8
        }

        else -> true
    }
}

// The same check on bytes in hand.
internal fun ByteArray.looksWhole(): Boolean {
    val head = copyOf(minOf(size, HeadBytes))
    val tail = copyOfRange(maxOf(0, size - TailBytes), size)
    return looksWhole(head, tail, size.toLong())
}

// How many bytes a fetched picture has, or null when it cannot be told.
internal fun ImageSource.byteCount(): Long? = runCatching {
    val path = fileOrNull()
    if (path != null) {
        fileSystem.metadata(path).size
    } else {
        source()
            .peek()
            .readByteArray()
            .size
            .toLong()
    }
}.getOrNull()

// The same check on a picture that was fetched, read from its file in the disk cache or from the bytes in memory.
internal fun ImageSource.looksWhole(): Boolean = runCatching {
    val path = fileOrNull()
    if (path == null) return@runCatching source().peek().readByteArray().looksWhole()
    fileSystem.openReadOnly(path).use { file ->
        val size = file.size()
        val head = ByteArray(minOf(size, HeadBytes.toLong()).toInt())
        file.read(0, head, 0, head.size)
        val tail = ByteArray(minOf(size, TailBytes.toLong()).toInt())
        file.read(size - tail.size, tail, 0, tail.size)
        looksWhole(head, tail, size)
    }
}.getOrDefault(true)
