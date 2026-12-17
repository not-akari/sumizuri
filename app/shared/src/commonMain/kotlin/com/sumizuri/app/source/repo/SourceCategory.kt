package com.sumizuri.app.source.repo

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Explicit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.ui.graphics.vector.ImageVector
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.folder_adult
import com.sumizuri.app.shared.resources.folder_anime
import com.sumizuri.app.shared.resources.folder_books
import com.sumizuri.app.shared.resources.folder_comics
import com.sumizuri.app.shared.resources.folder_donghua
import com.sumizuri.app.shared.resources.folder_dramas
import com.sumizuri.app.shared.resources.folder_fanfic
import com.sumizuri.app.shared.resources.folder_general
import com.sumizuri.app.shared.resources.folder_hentai
import com.sumizuri.app.shared.resources.folder_lightnovels
import com.sumizuri.app.shared.resources.folder_manga
import com.sumizuri.app.shared.resources.folder_manhwa
import com.sumizuri.app.shared.resources.folder_movies
import com.sumizuri.app.shared.resources.folder_scans
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.StringResource

// The folder a repo puts a source in, as the "category" of its entry in the index. A category the app does not know is treated as none.
enum class SourceCategory(val key: String, val kind: Kind, val icon: ImageVector, val label: StringResource) {
    Manga("manga", Kind.Manga, Icons.AutoMirrored.Outlined.MenuBook, Res.string.folder_manga),
    Manhwa("manhwa", Kind.Manga, Icons.Outlined.ViewDay, Res.string.folder_manhwa),
    Comics("comics", Kind.Manga, Icons.Outlined.AutoStories, Res.string.folder_comics),
    Scans("scans", Kind.Manga, Icons.Outlined.Groups, Res.string.folder_scans),
    General("general", Kind.Manga, Icons.Outlined.Apps, Res.string.folder_general),
    Adult("adult", Kind.Manga, Icons.Outlined.Explicit, Res.string.folder_adult),
    Books("books", Kind.Novel, Icons.AutoMirrored.Outlined.LibraryBooks, Res.string.folder_books),
    Fanfic("fanfic", Kind.Novel, Icons.Outlined.EditNote, Res.string.folder_fanfic),
    LightNovels("lightnovels", Kind.Novel, Icons.Outlined.Bookmark, Res.string.folder_lightnovels),
    Anime("anime", Kind.Anime, Icons.Outlined.LiveTv, Res.string.folder_anime),
    Donghua("donghua", Kind.Anime, Icons.Outlined.Animation, Res.string.folder_donghua),
    Dramas("dramas", Kind.Anime, Icons.Outlined.TheaterComedy, Res.string.folder_dramas),
    Movies("movies", Kind.Anime, Icons.Outlined.Movie, Res.string.folder_movies),
    Hentai("hentai", Kind.Anime, Icons.Outlined.Explicit, Res.string.folder_hentai),
    ;

    companion object {
        fun ofKey(key: String?): SourceCategory? = entries.firstOrNull { it.key == key }
    }
}

private const val CategoryKey = "category"

private fun objectOf(extra: String): JsonObject =
    runCatching { Json.parseToJsonElement(extra) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())

// The folder the repo gave the source, or null when it gave none, one this app does not know, or one of another kind, as the novel half of a source of both shares the folder of its comics.
fun categoryOf(source: InstalledSource): SourceCategory? =
    SourceCategory.ofKey(categoryText(source.extra))?.takeIf { it.kind == source.kind }

// The extra of a source with its category set to this one, or taken out for null, and the rest as it was.
fun withCategory(extra: String, category: String?): String {
    val rest = objectOf(extra) - CategoryKey
    return JsonObject(if (category == null) rest else rest + (CategoryKey to JsonPrimitive(category))).toString()
}

// The source as it is saved now, with the category a check found for it. The check read the source before asking the repos, and an update in the meantime keeps its new code and version.
fun withCategoryFrom(fresh: InstalledSource, changed: InstalledSource): InstalledSource =
    fresh.copy(extra = withCategory(fresh.extra, categoryText(changed.extra)))

private fun categoryText(extra: String): String? =
    runCatching { objectOf(extra)[CategoryKey]?.jsonPrimitive?.content }.getOrNull()

// The installed sources whose folder changed after a check of every repo. A source takes the folder its own repo gives it, and when that repo gives none, the folder the same source has in another repo, so a source of a repo with no folders can borrow one. Only sources their own repo still lists change.
fun categoryChanges(installed: List<InstalledSource>, indexes: Map<String, RepoIndex>): List<InstalledSource> {
    val elsewhere = indexes.values
        .flatMap { it.sources }
        .mapNotNull { listed -> categoryText(listed.extra)?.let { listed.id to it } }
        .toMap()
    val byRepo = indexes.mapKeys { repoKey(it.key) }
    return installed.mapNotNull { source ->
        val listed =
            byRepo[source.repoUrl?.let(::repoKey)]?.sources?.firstOrNull { it.id == source.originId }
                ?: return@mapNotNull null
        val next = categoryText(listed.extra) ?: elsewhere[source.originId]
        if (categoryText(source.extra) == next) null else source.copy(extra = withCategory(source.extra, next))
    }
}
