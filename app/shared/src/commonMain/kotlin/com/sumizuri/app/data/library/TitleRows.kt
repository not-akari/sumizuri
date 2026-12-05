package com.sumizuri.app.data.library

import com.sumizuri.app.data.db.title.TitleRow
import com.sumizuri.app.data.db.title.UnreadCount
import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Status
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.model.sourceStateOf

// A row of the database as a title, with its counts when they are known and whether its source can be asked now.
internal fun toTitle(row: TitleRow, count: UnreadCount?, on: Map<String, Boolean>) = Title(
    id = row.id,
    name = row.name,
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
    sourceState = sourceStateOf(row.sourceId, on),
    rating = row.rating,
    webUrl = row.webUrl,
    addedAt = row.addedAt,
    ageRating = row.ageRating,
)
