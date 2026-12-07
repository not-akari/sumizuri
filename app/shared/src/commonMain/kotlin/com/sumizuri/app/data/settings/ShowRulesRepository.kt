package com.sumizuri.app.data.settings

import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.setting.SettingEntity
import com.sumizuri.app.data.library.ShowRules
import com.sumizuri.app.data.model.Kind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// The rules that join the seasons of one show on Browse, kept as a setting row for each choice. A choice never made has its usual value.
class ShowRulesRepository(private val db: AppDatabase) {
    val rules: Flow<ShowRules> = db.settings().observeWithPrefix(Prefix).distinctUntilChanged().map { rows ->
        val saved = SavedChoices(rows.associate { it.name.removePrefix(Prefix) to it.value })
        val usual = ShowRules()
        ShowRules(
            on = saved.flag("on", usual.on),
            kinds = saved["kinds"]?.let { codes ->
                codes.split(',').mapNotNull { it.trim().toIntOrNull()?.let(Kind::fromCode) }.toSet()
            } ?: usual.kinds,
            notes = saved.flag("notes", usual.notes),
            years = saved.flag("years", usual.years),
            subtitles = saved.flag("subtitles", usual.subtitles),
            shortest = saved.whole("shortest", usual.shortest, ShowRules.ShortestRange),
            seasons = saved.flag("seasons", usual.seasons),
            parts = saved.flag("parts", usual.parts),
            roman = saved.flag("roman", usual.roman),
            seasonWords = saved["words"].lines(),
            cuts = saved["cuts"].lines(),
            never = saved["never"].lines(),
        )
    }

    // Applies a change to the rules as they are now, and saves every choice in one write.
    suspend fun update(change: (ShowRules) -> ShowRules) {
        val now = change(rules.first())
        val rows = mapOf(
            "on" to now.on.toString(),
            "kinds" to now.kinds.joinToString(",") { it.code.toString() },
            "notes" to now.notes.toString(),
            "years" to now.years.toString(),
            "subtitles" to now.subtitles.toString(),
            "shortest" to now.shortest.toString(),
            "seasons" to now.seasons.toString(),
            "parts" to now.parts.toString(),
            "roman" to now.roman.toString(),
            "words" to now.seasonWords.joinToString("\n"),
            "cuts" to now.cuts.joinToString("\n"),
            "never" to now.never.joinToString("\n"),
        )
        db.settings().putAll(rows.map { SettingEntity(Prefix + it.key, it.value) })
    }

    // Takes every rule back to its usual value.
    suspend fun reset() = db.settings().deleteWithPrefix(Prefix, "~none~")

    private fun String?.lines(): List<String> = this?.split('\n').orEmpty().filter { it.isNotBlank() }

    private companion object {
        const val Prefix = "browse.join."
    }
}
