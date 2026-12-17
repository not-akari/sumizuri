package com.sumizuri.app.source.model

import com.sumizuri.app.data.model.AltName
import com.sumizuri.app.data.model.AltNames
import kotlinx.serialization.Serializable

// A title as a source lists it.
data class SourceEntry(
    val url: String,
    val title: String,
    // The other names the source gives the title, in other languages or scripts.
    val altNames: List<AltName> = emptyList(),
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val author: String? = null,
    val description: String? = null,
    val rating: Double? = null,
    val status: String? = null,
    val genres: List<String> = emptyList(),
    val webUrl: String? = null,
    // The id of the same title listed by volume instead of by chapter, for a source that offers both. Opening it gives whole volumes as the chapters.
    val volumesId: String? = null,
    // The youngest age the title is for, when the source rates titles one by one: 16 for mature and 18 for adults.
    val ageRating: Int? = null,
    // The people of the title in billing order, as the title page shows them.
    val cast: List<CastMember> = emptyList(),
)

// Every name the source gives an entry, its own first.
val SourceEntry.names: List<String> get() = listOf(title) + AltNames.of(altNames, description).map { it.name }

// One person of a title: a name, a photo, the part they play or their job, and the list of the source that holds their other titles.
@Serializable
data class CastMember(
    val name: String,
    val imageUrl: String? = null,
    val role: String? = null,
    val feed: String? = null,
)

// A chapter, or an episode for anime. Times are epoch milliseconds.
data class SourceChapter(
    val url: String,
    val title: String,
    val number: Double? = null,
    val volume: Double? = null,
    val scanlator: String? = null,
    // The language of the chapter, for a site that lists each chapter once for every language.
    val language: String? = null,
    // Any other labels of the chapter by name, such as an edition or a quality, so a title can show only some of them.
    val tags: Map<String, String> = emptyMap(),
    val uploadedAt: Long? = null,
    val locked: Boolean = false,
    val unlocksAt: Long? = null,
    val webUrl: String? = null,
    val season: String? = null,
    val seasonName: String? = null,
    val seasonCoverUrl: String? = null,
    // The picture of the chapter itself, such as the cover of a volume.
    val thumbnailUrl: String? = null,
)

// One round of chapter dates, by the address of each chapter, and the work the source says is left.
data class ChapterDates(val dates: Map<String, Long>, val remaining: Int)

data class SourceComment(
    val author: String,
    val text: String,
    val postedAt: Long? = null,
    val avatarUrl: String? = null,
    // The key of the comment on the site, which its replies are asked for by.
    val id: String? = null,
    val likes: Int? = null,
    // Hidden until tapped, as it gives something away.
    val spoiler: Boolean = false,
    // How many replies it has, and the ones the source gave with it. More can be asked for when there are more than it gave.
    val replyCount: Int = 0,
    val replies: List<SourceComment> = emptyList(),
)

// One page of comments or replies. Whether another page follows and how many there are in all are known only when the source says so.
data class CommentPage(val comments: List<SourceComment>, val hasNextPage: Boolean? = null, val total: Int? = null)

enum class CommentSort { Newest, Oldest, Top }

// What an extension says about itself, read once when it is loaded.
data class SourceInfo(
    val name: String,
    val lang: String?,
    val iconUrl: String?,
    val baseUrl: String?,
    val hasDetails: Boolean,
    val hasFilters: Boolean,
    val hasCatalogs: Boolean,
    val hasComments: Boolean = false,
    val hasChapterComments: Boolean = false,
    val hasCommentReplies: Boolean = false,
    val hasPreferences: Boolean = false,
)

// A named list a source offers besides popular and latest, such as a genre or a ranking.
data class SourceCatalog(val id: String, val name: String)
