package com.sumizuri.app.data.translate.models

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.work.BusyKind
import com.sumizuri.app.data.work.BusyWork
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.HashingSink
import okio.Path
import okio.Path.Companion.toPath
import okio.buffer
import okio.use

private const val Tag = "models"

// How the models are on this device: not here, on their way, ready, or stopped by a download that failed.
sealed interface ModelState {
    data object Missing : ModelState
    data class Fetching(val done: Long) : ModelState
    data object Ready : ModelState
    data object Failed : ModelState
}

// Keeps a pack of models on the device once the person asks for them, and takes them away again. Several packs may share a folder.
class ModelStore(val pack: ModelPack, val folder: Path, private val scope: CoroutineScope) {
    private val files = FileSystem.SYSTEM

    private val mutableState = MutableStateFlow<ModelState>(ModelState.Missing)
    val state: StateFlow<ModelState> = mutableState
    private var fetching: Job? = null

    init {
        if (CanRunModels) {
            scope.launch(Dispatchers.IO) {
                if (pack.files.all(::here)) mutableState.value = ModelState.Ready
            }
        }
    }

    // A file only gets its name once its hash was checked, so its size says enough afterwards.
    private fun here(file: ModelFile) = files.metadataOrNull(folder / file.name)?.size == file.size

    private fun partOf(file: ModelFile) = folder / "${file.name}.part"

    // How much is still to be fetched, as some of the files may be here from before.
    val left: Long get() = pack.files.filterNot(::here).sumOf { it.size }

    fun fetch() {
        if (fetching?.isActive == true) return
        val before = fetching
        mutableState.value = ModelState.Fetching(0)
        fetching = scope.launch(Dispatchers.IO) {
            // A download that was just stopped is let finish its tidying first.
            before?.join()
            mutableState.value = ModelState.Fetching(0)
            try {
                BusyWork.keep(BusyKind.Models, ::percent, ::stop) { fetchAll() }
                mutableState.value = ModelState.Ready
            } catch (cancelled: CancellationException) {
                mutableState.value = ModelState.Missing
                throw cancelled
            } catch (error: Exception) {
                AppLog.warn(Tag, "the models could not be fetched, ${error.message}")
                mutableState.value = ModelState.Failed
            }
        }
    }

    fun stop() {
        fetching?.cancel()
    }

    fun remove() {
        stop()
        scope.launch(Dispatchers.IO) {
            fetching?.join()
            runCatching {
                for (file in pack.files) {
                    files.delete(folder / file.name, mustExist = false)
                    files.delete(partOf(file), mustExist = false)
                }
                if (files.listOrNull(folder)?.isEmpty() == true) files.delete(folder)
            }.onFailure { AppLog.warn(Tag, "the models could not be removed, ${it.message}") }
            mutableState.value = ModelState.Missing
        }
    }

    private fun percent(): Pair<Int, Int>? = (mutableState.value as? ModelState.Fetching)
        ?.let { (it.done * 100 / pack.size).toInt() to 100 }

    // Files that came whole in an earlier try are kept, so trying again only fetches the rest.
    private suspend fun fetchAll() {
        files.createDirectories(folder)
        HttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 30_000
            }
        }.use { http ->
            var before = 0L
            for (file in pack.files) {
                if (!here(file)) fetchOne(http, file, before)
                before += file.size
            }
        }
    }

    private suspend fun fetchOne(http: HttpClient, file: ModelFile, before: Long) {
        val part = partOf(file)
        try {
            http.prepareGet(file.address).execute { response ->
                if (!response.status.isSuccess()) error("${file.name} answered ${response.status.value}")
                val channel = response.bodyAsChannel()
                val hash = HashingSink.sha256(files.sink(part))
                hash.buffer().use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = channel.readAvailable(buffer, 0, buffer.size)
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                        done += read
                        if (done > file.size) error("${file.name} is longer than it should be")
                        mutableState.value = ModelState.Fetching(before + done)
                    }
                }
                val found = hash.hash.hex()
                if (found != file.sha256) error("${file.name} has the hash $found, not the pinned one")
            }
            files.atomicMove(part, folder / file.name)
        } finally {
            files.delete(part, mustExist = false)
        }
    }
}

// The models are in the main folder of the app, so every profile uses the same copy.
fun modelFolder(databasePath: String): Path {
    val parent = databasePath.takeIf { it.isNotBlank() }?.toPath()?.parent
        ?: return FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "sumizuri-models"
    val home = if (parent.name == "profiles") parent.parent ?: parent else parent
    // Android keeps databases and files apart, and beside them a folder it leaves out of its own backup, which stops for the whole app when there is too much in it.
    val android = home.parent.takeIf { home.name == "databases" || home.name == "files" }
    return (android?.div("no_backup") ?: home) / "models"
}
