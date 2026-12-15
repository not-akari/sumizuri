package com.sumizuri.app.data.library

import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.title.TitleRow
import com.sumizuri.app.data.db.title.UnreadCount
import com.sumizuri.app.data.model.AltNames
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Status
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.TitleNames
import com.sumizuri.app.data.model.sourceStateOf
import com.sumizuri.app.data.settings.SettingKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

// What every title is shown with: which sources can be asked now, which name the person wants, and the titles they renamed by hand, which keep their name.
internal data class TitleLook(
    val on: Map<String, Boolean> = emptyMap(),
    val names: TitleNames = TitleNames.Source,
    val renamed: Set<Long> = emptySet(),
)

// A row of the database as a title, with its counts when they are known and whether its source can be asked now.
internal fun toTitle(row: TitleRow, count: UnreadCount?, look: TitleLook): Title {
    val others = AltNames.read(row.altNames)
    return Title(
        id = row.id,
        name = if (row.id in look.renamed) row.name else look.names.pick(row.name, others),
        kind = Kind.fromCode(row.kind),
        coverUrl = row.coverUrl,
        unread = count?.unread ?: 0,
        chapterCount = count?.total ?: 0,
        favorite = row.favorite,
        status = Status.fromCode(row.status),
        summary = row.summary,
        author = row.author,
        genres = row.genres.split("\n").filter { it.isNotBlank() },
        inLibrary = row.inLibrary,
        sourceId = row.sourceId,
        sourceState = sourceStateOf(row.sourceId, look.on),
        rating = row.rating,
        webUrl = row.webUrl,
        addedAt = row.addedAt,
        ageRating = row.ageRating,
        altNames = others,
        savedName = row.name,
    )
}

// Where the parts of a title written over by hand are marked, as TitleEdits keeps them.
private const val RenamedPrefix = "title.edited."

// The sources that are on, the name every title shows, and the titles renamed by hand, which keep the name they were given.
internal fun titleLook(db: AppDatabase, sourcesOn: Flow<Map<String, Boolean>>): Flow<TitleLook> = combine(
    sourcesOn,
    db
        .settings()
        .observe(SettingKey.TitleNames)
        .map(TitleNames::of)
        .distinctUntilChanged(),
    db
        .settings()
        .observeWithPrefix(RenamedPrefix)
        .map { rows ->
            rows
                .filter {
                    EditedPart.Name.name in it.value.split(',')
                }.mapNotNull { it.name.removePrefix(RenamedPrefix).toLongOrNull() }
                .toSet()
        }.distinctUntilChanged(),
) { on, names, renamed -> TitleLook(on, names, renamed) }
