@file:OptIn(ExperimentalForeignApi::class)

package com.sumizuri.app.data.widget

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.navigation.AppLinks
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.choice_year
import com.sumizuri.app.shared.resources.history_empty
import com.sumizuri.app.shared.resources.library_continue
import com.sumizuri.app.shared.resources.lock_title
import com.sumizuri.app.shared.resources.stats_current_streak
import com.sumizuri.app.shared.resources.stats_today
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import kotlin.time.Duration.Companion.seconds

// The most covers the widgets show.
private const val MostTitles = 6
private const val CoverWidth = 480
private const val CoverHeight = 720
private const val Density2x = 2f

private const val SnapshotFile = "widgets.json"
private val CoverWait = 6.seconds

// The sizes of the home screen widgets in points, which the background is drawn for.
private val Pages = mapOf("small" to (170f to 170f), "medium" to (364f to 170f), "large" to (364f to 382f))

// Writes what the widgets show into the folder the app and the widgets share.
internal object WidgetWriter {
    // Writes the words first with the covers already there, so a lock or a newly hidden title counts at once, then fetches the covers that are missing. A build signed without the shared folder writes nothing.
    suspend fun write(container: AppContainer, look: WidgetLook, written: () -> Unit) {
        val folder = sharedFolder() ?: return
        val locked = WidgetReads.locked(container)
        val reading = if (locked) emptyList() else WidgetReads.reading(container, MostTitles)
        val stats = if (locked) null else WidgetReads.stats(container)
        FileSystem.SYSTEM.createDirectories(folder)
        val covers = reading.associate { it.title.id to coverName(it.title) }
        val snapshot = snapshot(look, locked, reading, stats?.daily.orEmpty())

        fun save() {
            val items = snapshot.reading.map { item ->
                item.copy(cover = covers[item.id]?.takeIf { FileSystem.SYSTEM.exists(folder / it) })
            }
            val text = Json.encodeToString(WidgetSnapshot.serializer(), snapshot.copy(reading = items))
            replace(folder / SnapshotFile, text.encodeToByteArray())
        }
        save()
        dropOldCovers(folder, covers.values.toSet())
        writeBackdrops(folder, look)
        // iOS counts each reload, so it is asked once here and once more only when covers came in.
        written()
        var fetched = false
        for ((title, _) in reading) {
            val file = folder / covers.getValue(title.id)
            if (FileSystem.SYSTEM.exists(file)) continue
            val picture = withTimeoutOrNull(CoverWait) { cover(title.coverUrl) } ?: continue
            replace(file, picture)
            fetched = true
        }
        if (fetched) {
            save()
            written()
        }
    }

    private suspend fun snapshot(
        look: WidgetLook,
        locked: Boolean,
        reading: List<ReadingTitle>,
        daily: Map<Long, Int>,
    ) = WidgetSnapshot(
        light = look.colors(look.isDark(false)),
        dark = look.colors(look.isDark(true)),
        cover = look.spec.shapes.cover
            .corners(),
        font = look.spec.options.typography.bodyFont,
        headingFont = look.spec.options.typography.displayFont,
        locked = locked,
        words = WidgetSnapshot.Words(
            getString(Res.string.library_continue),
            getString(Res.string.history_empty),
            getString(Res.string.lock_title),
            getString(Res.string.choice_year),
            getString(Res.string.stats_current_streak),
            getString(Res.string.stats_today),
        ),
        reading = reading.map { (title, line) ->
            WidgetSnapshot.Item(title.id, title.name, line, AppLinks.titleLink(title.id, read = true), null)
        },
        days = daily.mapKeys { it.key.toString() },
    )

    private fun writeBackdrops(folder: Path, look: WidgetLook) {
        for (dark in listOf(false, true)) {
            val shown = look.isDark(dark)
            for ((name, size) in Pages) {
                val page = WidgetArt.backdrop(look, shown, size.first, size.second, Density2x, corners = null)
                val file = "backdrop-${if (dark) "dark" else "light"}-$name.png"
                replace(folder / file, encoded(page, EncodedImageFormat.PNG))
            }
        }
    }

    // A widget may read at any moment, so a file is written beside its place and moved in whole.
    private fun replace(file: Path, bytes: ByteArray) {
        val part = file.parent!! / "${file.name}.part"
        FileSystem.SYSTEM.write(part) { write(bytes) }
        FileSystem.SYSTEM.atomicMove(part, file)
    }

    private fun sharedFolder(): Path? {
        val own = NSBundle.mainBundle.objectForInfoDictionaryKey("SumizuriAppGroup") as? String ?: return null
        // AltStore and SideStore rename the group for the account that signs, and write the new name here.
        val renamed = NSBundle.mainBundle.objectForInfoDictionaryKey("ALTAppGroups") as? List<*>
        val group = renamed?.filterIsInstance<String>()?.firstOrNull { it.startsWith(own) } ?: own
        val url = NSFileManager.defaultManager.containerURLForSecurityApplicationGroupIdentifier(group) ?: return null
        return url.path?.toPath()?.div("widgets")
    }

    // Named after the address and the size too, so a change of either fetches the cover again.
    private fun coverName(title: Title): String = "cover-${title.id}-${title.coverUrl.hashCode()}-$CoverWidth.jpg"

    // The cover cut to a 2 by 3 shape as a JPEG, or null when there is none to be had.
    private suspend fun cover(url: String?): ByteArray? {
        if (url.isNullOrBlank()) return null
        val context = PlatformContext.INSTANCE
        val request = ImageRequest
            .Builder(context)
            .data(url)
            .size(CoverWidth * 2, CoverHeight * 2)
            .build()
        return try {
            val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
            encoded(cropped(result.image.toBitmap().asComposeImageBitmap()), EncodedImageFormat.JPEG)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.warn("widget", "cover not written: ${e.message}")
            null
        }
    }

    // Fills the size with the middle of the picture, as a cover in the app does.
    private fun cropped(source: ImageBitmap): ImageBitmap {
        val scale = maxOf(CoverWidth.toFloat() / source.width, CoverHeight.toFloat() / source.height)
        val cutWidth = (CoverWidth / scale).toInt().coerceIn(1, source.width)
        val cutHeight = (CoverHeight / scale).toInt().coerceIn(1, source.height)
        val out = ImageBitmap(CoverWidth, CoverHeight)
        val size = Size(CoverWidth.toFloat(), CoverHeight.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), size) {
            drawImage(
                source,
                srcOffset = IntOffset((source.width - cutWidth) / 2, (source.height - cutHeight) / 2),
                srcSize = IntSize(cutWidth, cutHeight),
                dstSize = IntSize(CoverWidth, CoverHeight),
            )
        }
        return out
    }

    private fun encoded(image: ImageBitmap, format: EncodedImageFormat): ByteArray {
        val data = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(format, 88)
        return checkNotNull(data).bytes
    }

    private fun dropOldCovers(folder: Path, kept: Set<String>) {
        FileSystem.SYSTEM
            .list(folder)
            .filter { it.name.startsWith("cover-") && it.name !in kept }
            .forEach { FileSystem.SYSTEM.delete(it) }
    }
}
