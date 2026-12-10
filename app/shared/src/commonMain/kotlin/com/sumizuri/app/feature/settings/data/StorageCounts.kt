package com.sumizuri.app.feature.settings.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sumizuri.app.data.LocalAppContainer
import com.sumizuri.app.data.db.download.SavedTitle
import com.sumizuri.app.data.storage.StorageUse
import com.sumizuri.app.data.storage.freeBytes
import com.sumizuri.app.ui.kit.image.PageCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

// What the app takes, as the storage pages show it: the picture caches, the database, the saved chapters by title and in all, the pages kept in memory, and the space left on the drive.
internal data class StorageCounts(
    val images: Long,
    val data: StorageUse,
    val saved: List<SavedTitle>,
    val downloads: Long,
    val pages: Long,
    val free: Long?,
)

// The counts of the storage, taken again whenever the round changes, such as after a clear.
@Composable
internal fun rememberStorageCounts(round: Int, diskMb: Int): StorageCounts {
    val container = LocalAppContainer.current
    val images = rememberImageBytes(round, diskMb)
    val data by produceState(StorageUse(), round) { value = container.storage.use() }
    val saved by remember(container) { container.storage.savedByTitle() }.collectAsStateWithLifecycle(emptyList())
    val downloads = remember(saved) { saved.sumOf { it.bytes } }
    val pages = remember(round) { PageCache.bytes() }
    val database = container.databasePath
    val free by produceState<Long?>(
        null,
        round,
        database,
    ) { value = withContext(Dispatchers.IO) { freeBytes(database) } }
    return StorageCounts(images, data, saved, downloads, pages, free)
}
