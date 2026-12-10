package com.sumizuri.app.data.backup

import okio.Buffer
import okio.BufferedSink
import okio.Deflater
import okio.DeflaterSink
import okio.FileSystem
import okio.ForwardingSink
import okio.Path
import okio.Sink
import okio.buffer
import okio.use

// The most a plain zip can hold in one file or in all of them, past which it needs the larger form this writer does not make.
private const val ZipLimit = 0xFFFF_FFFFL

private const val LocalHeader = 0x04034b50
private const val DataEnd = 0x08074b50
private const val CentralHeader = 0x02014b50
private const val ArchiveEnd = 0x06054b50

// Deflate, the version of the zip format that reads it, and how hard it packs.
private const val Deflated = 8
private const val Version = 20
private const val PackLevel = 6

// No time of day, on the first day zip dates can hold, since the copy carries its date in its name.
private const val FirstDay = 33 shl 16

// The sizes and the check value follow the data, and the names are UTF-8.
private const val Flags = (1 shl 3) or (1 shl 11)

private const val ChunkSize = 64 * 1024

private class Entry(val name: String, val offset: Long, val crc: Int, val packed: Long, val size: Long)

// Counts the bytes that pass, so each part knows where in the file it starts.
private class Counting(delegate: Sink) : ForwardingSink(delegate) {
    var count = 0L

    override fun write(source: Buffer, byteCount: Long) {
        count += byteCount
        super.write(source, byteCount)
    }
}

// Lets the packer close its own stream without closing the zip under it.
private class Unclosing(delegate: Sink) : ForwardingSink(delegate) {
    override fun close() = flush()
}

// Packs a folder and all inside it into one zip file, so a copy can be saved as a single file the person can keep anywhere. Each file is read once as it is written, so a big library does not need to fit in memory.
fun zipFolder(from: Path, to: Path, fs: FileSystem = FileSystem.SYSTEM) {
    val files = mutableListOf<Path>()
    collect(fs, from, files)
    val entries = mutableListOf<Entry>()
    val counting = Counting(fs.sink(to))
    counting.buffer().use { out ->
        files.forEach { file ->
            val name = file.relativeTo(from).segments.joinToString("/")
            out.flush()
            val offset = counting.count
            out
                .intLe(LocalHeader)
                .shortLe(Version)
                .shortLe(Flags)
                .shortLe(Deflated)
                .intLe(FirstDay)
            out
                .intLe(0)
                .intLe(0)
                .intLe(0)
                .nameLength(name)
                .shortLe(0)
            out.writeUtf8(name)
            out.flush()
            val start = counting.count
            var crc = Crc32.Start
            var size = 0L
            val packer = DeflaterSink(Unclosing(counting), Deflater(PackLevel, true))
            val bytes = ByteArray(ChunkSize)
            val chunk = Buffer()
            fs.source(file).buffer().use { source ->
                while (true) {
                    val read = source.read(bytes)
                    if (read == -1) break
                    crc = Crc32.update(crc, bytes, read)
                    size += read
                    chunk.write(bytes, 0, read)
                    packer.write(chunk, chunk.size)
                }
            }
            packer.close()
            val packed = counting.count - start
            check(size < ZipLimit && counting.count < ZipLimit) { "the library is too big for one zip file" }
            val entry = Entry(name, offset, Crc32.finish(crc), packed, size)
            out
                .intLe(DataEnd)
                .intLe(entry.crc)
                .intLe(packed.toInt())
                .intLe(size.toInt())
            entries += entry
        }
        out.flush()
        val directory = counting.count
        entries.forEach { e ->
            out
                .intLe(CentralHeader)
                .shortLe(Version)
                .shortLe(Version)
                .shortLe(Flags)
                .shortLe(Deflated)
            out
                .intLe(FirstDay)
                .intLe(e.crc)
                .intLe(e.packed.toInt())
                .intLe(e.size.toInt())
                .nameLength(e.name)
            out
                .shortLe(0)
                .shortLe(0)
                .shortLe(0)
                .shortLe(0)
                .intLe(0)
                .intLe(e.offset.toInt())
            out.writeUtf8(e.name)
        }
        out.flush()
        val length = counting.count - directory
        out
            .intLe(ArchiveEnd)
            .shortLe(0)
            .shortLe(0)
            .shortLe(entries.size)
            .shortLe(entries.size)
        out.intLe(length.toInt()).intLe(directory.toInt()).shortLe(0)
    }
}

private fun collect(fs: FileSystem, folder: Path, into: MutableList<Path>) {
    fs.list(folder).forEach { path ->
        val meta = fs.metadataOrNull(path) ?: return@forEach
        if (meta.isDirectory) {
            collect(fs, path, into)
        } else if (meta.isRegularFile) {
            into += path
        }
    }
}

private fun BufferedSink.intLe(value: Int): BufferedSink = writeIntLe(value)

private fun BufferedSink.shortLe(value: Int): BufferedSink = writeShortLe(value)

private fun BufferedSink.nameLength(name: String): BufferedSink = writeShortLe(name.encodeToByteArray().size)

// The check value a zip keeps for each file, worked out as the bytes are read.
private object Crc32 {
    const val Start = -1

    private val table = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        c
    }

    fun update(crc: Int, data: ByteArray, count: Int): Int {
        var c = crc
        for (i in 0 until count) c = table[(c xor data[i].toInt()) and 0xFF] xor (c ushr 8)
        return c
    }

    fun finish(crc: Int): Int = crc.inv()
}
