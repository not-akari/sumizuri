package com.sumizuri.app.data.browse

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.random.Random

// What a part of Browse shows: the strip of sources, a list the sources give, titles found by a word, or titles of the library.
@Serializable
enum class SectionContent { Strip, Popular, Latest, ForYou, Search, Reading, Added, Unread, Favorites }

// How a part of Browse lays out its titles.
@Serializable
enum class SectionStyle { Strip, Spotlight, Chart, List, Row, Grid }

@Serializable
enum class CoverSize { Small, Medium, Large }

// One part of Browse. A list the sources give follows the source picked in the strip unless one is set here. Parts that show the same list go on from each other, so the second starts where the first stopped. A count of 0 is the usual count of the style, and an endless part takes the rest of its list as the page scrolls.
@Serializable
data class BrowseSection(
    val id: String,
    val content: SectionContent,
    val style: SectionStyle,
    val source: String? = null,
    val query: String = "",
    val title: String = "",
    val count: Int = 0,
    val endless: Boolean = false,
    val size: CoverSize = CoverSize.Medium,
    val showNote: Boolean = true,
    val showSource: Boolean = true,
    val hidden: Boolean = false,
    // Starts at the first title of its list, instead of going on after the parts above that show the same list.
    val fromTop: Boolean = false,
)

@Serializable
private data class SavedLayout(val version: Int = 1, val sections: List<BrowseSection> = emptyList())

private val LayoutJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
}

// The styles a content can be shown in. The strip is only a strip, and the library has no spotlight, which needs what a source says about a title.
fun stylesFor(content: SectionContent): List<SectionStyle> = when (content) {
    SectionContent.Strip -> listOf(SectionStyle.Strip)

    SectionContent.Popular, SectionContent.Latest, SectionContent.ForYou, SectionContent.Search ->
        listOf(SectionStyle.Spotlight, SectionStyle.Chart, SectionStyle.List, SectionStyle.Row, SectionStyle.Grid)

    else -> listOf(SectionStyle.Chart, SectionStyle.List, SectionStyle.Row, SectionStyle.Grid)
}

// Whether a content comes from the sources, and so can follow the strip or name one source.
val SectionContent.fromSources: Boolean
    get() = this == SectionContent.Popular || this == SectionContent.Latest ||
        this == SectionContent.ForYou || this == SectionContent.Search

// How many sources All mixes unless the person changed it.
const val DefaultMix = 3

// A new id for a part, which only has to differ from the others of its page.
fun newSectionId(): String = "s" + Random.nextLong().toULong().toString(36)

// Browse as it was before it could be changed: the strip, a spotlight and a chart of the popular, rows of the latest and of the ones for the person, and the rest of the popular as a grid.
fun defaultSections(): List<BrowseSection> = listOf(
    BrowseSection("strip", SectionContent.Strip, SectionStyle.Strip),
    BrowseSection("spotlight", SectionContent.Popular, SectionStyle.Spotlight),
    BrowseSection("top", SectionContent.Popular, SectionStyle.Chart),
    BrowseSection("latest", SectionContent.Latest, SectionStyle.Row),
    BrowseSection("for-you", SectionContent.ForYou, SectionStyle.Row),
    BrowseSection("more", SectionContent.Popular, SectionStyle.Grid, endless = true),
)

// The parts of Browse for each kind, kept with the settings of the profile, so they go along with its backups and sync. A kind that was never changed shows Browse as it was.
class BrowseLayouts(private val settings: SettingsRepository) {
    private fun key(kind: Kind) = "browse.layout.${kind.code}"

    fun sections(kind: Kind): Flow<List<BrowseSection>> = settings.text(key(kind)).distinctUntilChanged().map { text ->
        text?.let(::decode) ?: defaultSections()
    }

    suspend fun save(kind: Kind, sections: List<BrowseSection>) = settings.setText(
        key(kind),
        LayoutJson.encodeToString(SavedLayout.serializer(), SavedLayout(sections = sections)),
    )

    // Changes the parts of a kind as they are now and keeps the change.
    suspend fun update(kind: Kind, change: (List<BrowseSection>) -> List<BrowseSection>) =
        save(kind, change(sections(kind).first()))

    suspend fun reset(kind: Kind) = settings.resetNames(key(kind))

    // How many sources All mixes for each kind, the most used and the pinned first, 3 unless the person changed it.
    val mixes: Flow<Map<Kind, Int>> = combine(
        Kind.entries.map { k -> settings.text("browse.mix.${k.code}").map { k to (it?.toIntOrNull() ?: DefaultMix) } },
    ) { it.toMap() }.distinctUntilChanged()

    suspend fun setMix(kind: Kind, count: Int) = settings.setText("browse.mix.${kind.code}", count.toString())

    // Gives one kind the parts of another, each with an id of its own.
    suspend fun copy(from: Kind, to: Kind) = save(to, sections(from).first().map { it.copy(id = newSectionId()) })

    private fun decode(text: String): List<BrowseSection>? =
        runCatching { LayoutJson.decodeFromString(SavedLayout.serializer(), text).sections }
            .onFailure { AppLog.warn("browse", "the parts of Browse could not be read, ${it.message}") }
            .getOrNull()
}

// A layout as it goes in a shared file: the kind it was made for and its parts.
@Serializable
private data class SharedLayout(val kind: Int, val sections: List<BrowseSection>)

// The parts of one kind as the content of a file of the app, which is how a layout is shared. The source a part names is left out, since the other person may not have it.
fun browseData(kind: Kind, sections: List<BrowseSection>): JsonElement = LayoutJson.encodeToJsonElement(
    SharedLayout.serializer(),
    SharedLayout(kind.code, sections.map { it.copy(source = null) }),
)

// The kind and the parts a file holds, each part with a new id, or null when it holds none.
fun decodeBrowse(data: JsonElement): Pair<Kind, List<BrowseSection>>? = runCatching {
    val shared = LayoutJson.decodeFromJsonElement(SharedLayout.serializer(), data)
    Kind.fromCode(shared.kind) to shared.sections.map { it.copy(id = newSectionId()) }
}.getOrNull()
