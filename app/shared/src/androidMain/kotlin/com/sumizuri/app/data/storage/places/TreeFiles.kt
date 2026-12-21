package com.sumizuri.app.data.storage.places

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.system.Os
import com.sumizuri.app.AndroidApp
import com.sumizuri.app.core.quietly
import okio.FileHandle
import okio.FileMetadata
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import okio.Source
import okio.sink
import okio.source
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.nio.ByteBuffer
import kotlin.io.encoding.Base64

// The part of the system that gives the folders of the phone, its memory cards and its drives. Folders of other apps, such as online drives, are not used, as they are slow and may go away.
internal const val DeviceFiles = "com.android.externalstorage.documents"

// The first folder of the paths this app gives to picked folders. The next one is the address the system gave, in letters a path can hold.
private const val Mark = "sumizuri-picked"
private const val AnyFile = "application/octet-stream"
private val Coder = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
private val Columns = arrayOf(
    Document.COLUMN_DOCUMENT_ID,
    Document.COLUMN_MIME_TYPE,
    Document.COLUMN_SIZE,
    Document.COLUMN_LAST_MODIFIED,
)

// The path this app uses for a folder the person picked.
internal fun pickedPath(tree: Uri): String = "/$Mark/${Coder.encode(tree.toString().encodeToByteArray())}"

// The folder the system gave for a path in a picked folder, or null for a plain path.
internal fun treeOf(path: Path): Uri? =
    path.segments.takeIf { it.size > 1 && it[0] == Mark }?.let { Uri.parse(Coder.decode(it[1]).decodeToString()) }

// The address the system knows a file in a picked folder by, or null for a plain path.
internal fun pickedAddress(path: Path): Uri? {
    val tree = treeOf(path) ?: return null
    return DocumentsContract.buildDocumentUriUsingTree(tree, idOf(tree, path.segments.drop(2)))
}

// The files of the phone name themselves by their path in it, so the name of a file is known without looking through its folders.
private fun idOf(tree: Uri, below: List<String>): String {
    val root = DocumentsContract.getTreeDocumentId(tree)
    if (below.isEmpty()) return root
    return root + (if (root.endsWith(":")) "" else "/") + below.joinToString("/")
}

// Plain files as they are, and the files of picked folders through the system, which gives no path to them. Everything that reads or writes downloads, backups and local files goes through this.
internal class TreeFiles(private val context: () -> Context) : ForwardingFileSystem(FileSystem.SYSTEM) {
    private val resolver get() = context().contentResolver

    private fun isPicked(path: Path) = path.segments.firstOrNull() == Mark

    private fun addressOf(path: Path): Uri = pickedAddress(path) ?: throw FileNotFoundException("$path")

    // Asking for a file that is gone fails in different ways between the versions of Android, and all of them mean it is not there.
    override fun metadataOrNull(path: Path): FileMetadata? {
        if (!isPicked(path)) return super.metadataOrNull(path)
        return runCatching {
            resolver.query(addressOf(path), Columns, null, null, null)?.use { row ->
                if (row.moveToFirst()) factsOf(row.getString(1), row.getLong(2), row.getLong(3)) else null
            }
        }.getOrNull()
    }

    private fun factsOf(type: String?, size: Long, changed: Long): FileMetadata {
        val folder = type == Document.MIME_TYPE_DIR
        return FileMetadata(!folder, folder, null, if (folder) null else size, null, changed.takeIf { it > 0 }, null)
    }

    override fun list(dir: Path): List<Path> {
        if (!isPicked(dir)) return super.list(dir)
        return listOrNull(dir) ?: throw FileNotFoundException("no such folder: $dir")
    }

    override fun listOrNull(dir: Path): List<Path>? {
        if (!isPicked(dir)) return super.listOrNull(dir)
        if (metadataOrNull(dir)?.isDirectory != true) return null
        val tree = treeOf(dir)!!
        val inside = DocumentsContract.buildChildDocumentsUriUsingTree(tree, idOf(tree, dir.segments.drop(2)))
        return runCatching {
            resolver.query(inside, Columns, null, null, null)?.use { row ->
                buildList {
                    while (row.moveToNext()) add(dir / row.getString(0).substringAfterLast('/').substringAfterLast(':'))
                }.sorted()
            }
        }.getOrNull()
    }

    private fun opened(path: Path, mode: String): ParcelFileDescriptor =
        resolver.openFileDescriptor(addressOf(path), mode) ?: throw FileNotFoundException("$path")

    override fun source(file: Path): Source {
        if (!isPicked(file)) return super.source(file)
        return guarded { ParcelFileDescriptor.AutoCloseInputStream(opened(file, "r")).source() }
    }

    override fun sink(file: Path, mustCreate: Boolean): Sink {
        if (!isPicked(file)) return super.sink(file, mustCreate)
        if (exists(file)) {
            if (mustCreate) throw IOException("$file already exists")
        } else {
            make(file, AnyFile)
        }
        return guarded { ParcelFileDescriptor.AutoCloseOutputStream(opened(file, "wt")).sink() }
    }

    override fun appendingSink(file: Path, mustExist: Boolean): Sink {
        if (!isPicked(file)) return super.appendingSink(file, mustExist)
        if (!exists(file)) {
            if (mustExist) throw FileNotFoundException("$file")
            make(file, AnyFile)
        }
        return guarded { ParcelFileDescriptor.AutoCloseOutputStream(opened(file, "wa")).sink() }
    }

    override fun openReadOnly(file: Path): FileHandle {
        if (!isPicked(file)) return super.openReadOnly(file)
        return guarded { PickedHandle(opened(file, "r")) }
    }

    override fun openReadWrite(file: Path, mustCreate: Boolean, mustExist: Boolean): FileHandle {
        if (!isPicked(file)) return super.openReadWrite(file, mustCreate, mustExist)
        throw IOException("A file in a picked folder is not changed in place")
    }

    // The system gives a new name when one is taken or not allowed, and then the file is not where it is looked for.
    private fun make(path: Path, type: String) {
        val parent = path.parent ?: throw IOException("no folder for $path")
        guarded {
            val made = DocumentsContract.createDocument(resolver, addressOf(parent), type, path.name)
                ?: throw IOException("$path could not be made")
            wanted(made, path)
        }
    }

    private fun wanted(made: Uri, path: Path) {
        if (DocumentsContract.getDocumentId(made) == DocumentsContract.getDocumentId(addressOf(path))) return
        quietly { DocumentsContract.deleteDocument(resolver, made) }
        throw IOException("the system gave ${path.name} another name")
    }

    override fun createDirectory(dir: Path, mustCreate: Boolean) {
        if (!isPicked(dir)) return super.createDirectory(dir, mustCreate)
        val now = metadataOrNull(dir)
        if (now?.isDirectory == true) {
            if (mustCreate) throw IOException("$dir already exists")
            return
        }
        if (now != null) throw IOException("$dir is a file")
        make(dir, Document.MIME_TYPE_DIR)
    }

    override fun atomicMove(source: Path, target: Path) {
        if (!isPicked(source) && !isPicked(target)) return super.atomicMove(source, target)
        if (treeOf(source) != treeOf(target)) throw IOException("files go between picked folders only as copies")
        val old = metadataOrNull(source) ?: throw FileNotFoundException("$source")
        if (source.parent != target.parent) throw IOException("files go between folders only as copies")
        // A file takes the place of one with its name, as it does everywhere else.
        if (exists(target)) {
            if (old.isDirectory) throw IOException("$target already exists")
            delete(target)
        }
        guarded {
            val made = DocumentsContract.renameDocument(resolver, addressOf(source), target.name)
            val id = made?.let(DocumentsContract::getDocumentId)
            if (id != null && id != DocumentsContract.getDocumentId(addressOf(target))) {
                quietly { DocumentsContract.renameDocument(resolver, made, source.name) }
                throw IOException("the system gave ${target.name} another name")
            }
        }
    }

    override fun delete(path: Path, mustExist: Boolean) {
        if (!isPicked(path)) return super.delete(path, mustExist)
        val now = metadataOrNull(path)
        if (now == null) {
            if (mustExist) throw FileNotFoundException("$path")
            return
        }
        // The system deletes a folder with all in it, so one that is not empty is refused here as it is for plain files.
        if (now.isDirectory && !listOrNull(path).isNullOrEmpty()) throw IOException("$path is not empty")
        guarded { if (!DocumentsContract.deleteDocument(resolver, addressOf(path))) throw IOException("$path stays") }
    }

    override fun canonicalize(path: Path): Path = if (isPicked(path)) path.normalized() else super.canonicalize(path)

    override fun createSymlink(source: Path, target: Path) {
        if (isPicked(source)) throw IOException("no links in a picked folder")
        super.createSymlink(source, target)
    }

    // The system throws many kinds of errors when a folder was taken back or its drive is out, and the app looks for the one of files.
    private fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (error: IOException) {
        throw error
    } catch (error: RuntimeException) {
        throw IOException(error.message ?: "the folder is not there", error)
    }
}

// Reads a file of a picked folder from any place in it, as archives need.
private class PickedHandle(private val file: ParcelFileDescriptor) : FileHandle(false) {
    private val channel = FileInputStream(file.fileDescriptor).channel

    override fun protectedRead(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int): Int {
        val buffer = ByteBuffer.wrap(array, arrayOffset, byteCount)
        var total = 0
        while (total < byteCount) {
            val read = channel.read(buffer, fileOffset + total)
            if (read == -1) return if (total == 0) -1 else total
            total += read
        }
        return total
    }

    override fun protectedSize(): Long = channel.size()

    override fun protectedClose() {
        channel.close()
        file.close()
    }

    override fun protectedWrite(fileOffset: Long, array: ByteArray, arrayOffset: Int, byteCount: Int) =
        throw IOException("read only")

    override fun protectedFlush() = Unit

    override fun protectedResize(size: Long) = throw IOException("read only")
}

actual val PlaceFiles: FileSystem = TreeFiles { AndroidApp.context }

// The room on the drive of a picked folder is asked of any file or folder in it, as it has no path.
internal fun freeInPicked(path: Path): Long? = runCatching {
    val address = pickedAddress(path) ?: return null
    AndroidApp.context.contentResolver.openFileDescriptor(address, "r")?.use {
        val facts = Os.fstatvfs(it.fileDescriptor)
        facts.f_bavail * facts.f_frsize
    }
}.getOrNull()

internal fun nearestPicked(path: Path): Path =
    generateSequence(path) { it.parent }.firstOrNull { PlaceFiles.exists(it) } ?: "/".toPath()
