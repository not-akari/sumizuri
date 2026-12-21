package com.sumizuri.app.data.backup

import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Status
import com.sumizuri.app.data.model.readChapterName
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.gzip
import okio.use

// Reads a Mihon backup, a gzip file of protobuf, or one of the apps built from it, such as Aniyomi, which adds videos. The titles that are in the library come with their chapters, their reading history and the shelves they were on.
fun readMihonBackup(file: Path, system: FileSystem = FileSystem.SYSTEM): ImportedBackup {
    val top = try {
        ProtoMessage.decode(
            system
                .source(file)
                .gzip()
                .buffer()
                .use { it.readByteArray() },
        )
    } catch (error: Throwable) {
        throw BackupUnreadable(BackupProblem.NotBackup, error)
    }
    try {
        val manga = partOf(top, Kind.Manga, MangaList, CategoryList, SourceList)
        // Older backups of Aniyomi keep the videos under other numbers.
        val older = listOf(OldAnimeList, OldAnimeCategoryList, OldAnimeSourceList).any { top.messages(it).isNotEmpty() }
        val anime = if (older) {
            partOf(top, Kind.Anime, OldAnimeList, OldAnimeCategoryList, OldAnimeSourceList)
        } else {
            partOf(top, Kind.Anime, AnimeList, AnimeCategoryList, AnimeSourceList)
        }
        // Manga and videos have shelves of their own, and two of one name become one shelf.
        val both = manga.shelves.map { it.lowercase() }.intersect(anime.shelves.map { it.lowercase() }.toSet())
        val shelves = (manga.shelves + anime.shelves)
            .distinctBy { it.lowercase() }
            .map { ImportedShelf(it, shared = it.lowercase() in both) }
        return ImportedBackup(BackupApp.Mihon, manga.titles + anime.titles, shelves)
    } catch (error: Throwable) {
        throw BackupUnreadable(BackupProblem.Damaged, error)
    }
}

// The titles of one kind and the names of the shelves for that kind.
private class Part(val titles: List<ImportedTitle>, val shelves: List<String>)

// Reads one kind of title from the lists that hold its titles, shelves and sources. Each kind numbers its shelves on its own, so they are only looked up within the kind.
private fun partOf(top: ProtoMessage, kind: Kind, titleList: Int, categoryList: Int, sourceList: Int): Part {
    val sources = top
        .messages(sourceList)
        .mapNotNull { source ->
            source.number(SourceId)?.let { id -> source.text(SourceName)?.let { id to it } }
        }.toMap()
    val shelves = top.messages(categoryList).mapNotNull { category ->
        category.text(CategoryName)?.let { it.trim() to (category.number(CategoryOrder) ?: 0L) }
    }
    val shelfByOrder = shelves.associate { (name, order) -> order to name }
    val titles = top
        .messages(titleList)
        // A title that is not a favourite is only a title that was opened once, and is not in the library.
        .filter { it.number(Favorite) != 0L }
        .map { titleOf(it, kind, sources, shelfByOrder) }
    return Part(titles, shelves.map { it.first })
}

// One title. What the person changed about it, which Komikku keeps next to what the source says, comes first.
private fun titleOf(
    entry: ProtoMessage,
    kind: Kind,
    sources: Map<Long, String>,
    shelves: Map<Long, String>,
): ImportedTitle {
    fun first(vararg fields: Int): String? =
        fields.asList().firstNotNullOfOrNull { field -> entry.text(field)?.trim()?.takeIf { it.isNotEmpty() } }

    val history = entry
        .messages(HistoryList)
        .mapNotNull { visit ->
            visit.text(HistoryUrl)?.let { url ->
                visit.number(HistoryTime)?.takeIf { it > 0 }?.let { url to it }
            }
        }.toMap()
    val sourceName = entry.number(TitleSource)?.let { sources[it] }
    return ImportedTitle(
        name = first(CustomTitle, TitleName).orEmpty(),
        url = entry.text(TitleUrl).orEmpty(),
        coverUrl = first(CustomCover) ?: entry.text(TitleCover),
        kind = kind,
        favorite = true,
        sourceName = sourceName,
        sourceUrl = null,
        // A manga and a video can share the name of the source and the address, such as two folders on the device, so videos get an id of their own.
        sourceId = if (kind == Kind.Anime) ImportedSources.idOf("Aniyomi", sourceName) else null,
        shelves = entry.numbers(TitleCategories).mapNotNull { shelves[it] },
        chapters = chaptersOf(entry, kind, history),
        addedAt = entry.number(TitleAdded)?.takeIf { it > 0 },
        status = statusOf(entry.number(CustomStatus)) ?: statusOf(entry.number(TitleStatus)),
        summary = first(CustomSummary, TitleSummary).orEmpty(),
        author = first(CustomAuthor, TitleAuthor, CustomArtist, TitleArtist).orEmpty(),
        genres = entry
            .texts(CustomGenres)
            .ifEmpty { entry.texts(TitleGenres) }
            .map { it.trim() }
            .filter { it.isNotEmpty() },
    )
}

// The status by the number the backup writes. A title that is licensed counts as ongoing, as it still comes out.
private fun statusOf(code: Long?): Status? = when (code) {
    1L, 3L -> Status.Ongoing
    2L, 4L -> Status.Completed
    5L -> Status.Cancelled
    6L -> Status.Hiatus
    else -> null
}

// The chapters of a title, with copies of one chapter folded into one, keeping the one that was read. Copies share the number and the volume, piece and extra their names give, so the parts of a split chapter and the same number in two volumes stay apart. Episodes of two seasons stay apart too.
private fun chaptersOf(entry: ProtoMessage, kind: Kind, history: Map<String, Long>): List<ImportedChapter> {
    val byPlace = LinkedHashMap<List<Any?>, ImportedChapter>()
    val unnumbered = ArrayList<ImportedChapter>()
    for (chapter in entry.messages(ChapterList)) {
        val url = chapter.text(ChapterUrl).orEmpty()
        val read = (chapter.number(ChapterRead) ?: 0L) != 0L
        // Mihon keeps the number as a 32-bit number, which as it is gives 90.0999984 for 90.1. Its shortest written form is the number the site gave. Mihon writes -1 for a chapter it found no number for, and then the name may still have one.
        val name = chapter.text(ChapterName)?.trim()?.takeIf { it.isNotEmpty() }
        val number = chapter
            .float(ChapterNumber)
            ?.toString()
            ?.toDoubleOrNull()
            ?.takeIf { it >= 0 } ?: name?.let(::chapterNumberFromName)
        val made = ImportedChapter(
            url = url,
            number = number ?: 0.0,
            name = name,
            uploadedAt = (chapter.number(ChapterDate) ?: 0L).coerceAtLeast(0),
            read = read,
            readAt = if (read) history[url] else null,
            // Mihon keeps the page the reader was on and not how many pages there are, so only a video has a fraction to give.
            position = if (kind == Kind.Anime && !read) watchedPart(chapter) else null,
            bookmarked = (chapter.number(ChapterBookmark) ?: 0L) != 0L,
        )
        if (number == null) {
            unnumbered += made
            continue
        }
        val said = readChapterName(name)
        val season = said.season.takeIf { kind == Kind.Anime }
        val place = listOf(number, said.volume, said.piece, said.extra, season)
        val existing = byPlace[place]
        val further =
            existing != null && !existing.read && (made.read || (existing.position ?: 0.0) < (made.position ?: 0.0))
        if (existing == null || further) byPlace[place] = made
    }
    return byPlace.values.toList() + unnumbered
}

// How far through an episode the person got, from the second they reached and its length, or null when they did not start it or the length is not known.
private fun watchedPart(episode: ProtoMessage): Double? {
    val reached = episode.number(EpisodeReached)?.takeIf { it > 0 } ?: return null
    val length = episode.number(EpisodeLength)?.takeIf { it > 0 } ?: return null
    return (reached.toDouble() / length).coerceAtMost(1.0)
}

private const val MangaList = 1
private const val CategoryList = 2
private const val SourceList = 101
private const val AnimeList = 501
private const val AnimeCategoryList = 502
private const val AnimeSourceList = 503
private const val OldAnimeList = 3
private const val OldAnimeCategoryList = 4
private const val OldAnimeSourceList = 103
private const val TitleSource = 1
private const val TitleUrl = 2
private const val TitleName = 3
private const val TitleArtist = 4
private const val TitleAuthor = 5
private const val TitleSummary = 6
private const val TitleGenres = 7
private const val TitleStatus = 8
private const val TitleCover = 9
private const val TitleAdded = 13
private const val ChapterList = 16
private const val TitleCategories = 17
private const val Favorite = 100
private const val CustomStatus = 602
private const val CustomCover = 603
private const val CustomTitle = 800
private const val CustomArtist = 801
private const val CustomAuthor = 802
private const val CustomSummary = 804
private const val CustomGenres = 805
private const val HistoryList = 104
private const val HistoryUrl = 1
private const val HistoryTime = 2
private const val ChapterUrl = 1
private const val ChapterName = 2
private const val ChapterRead = 4
private const val ChapterBookmark = 5
private const val EpisodeReached = 6
private const val ChapterDate = 8
private const val ChapterNumber = 9
private const val EpisodeLength = 16
private const val SourceName = 1
private const val SourceId = 2
private const val CategoryName = 1
private const val CategoryOrder = 2
