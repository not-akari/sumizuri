package com.sumizuri.app.feature.browse.discover

import androidx.compose.runtime.Composable
import com.sumizuri.app.data.browse.SectionContent
import com.sumizuri.app.data.browse.SectionStyle
import com.sumizuri.app.data.browse.fromSources
import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.browse_for_you
import com.sumizuri.app.shared.resources.browse_for_you_hint
import com.sumizuri.app.shared.resources.browse_for_you_hint_two
import com.sumizuri.app.shared.resources.browse_from
import com.sumizuri.app.shared.resources.browse_latest
import com.sumizuri.app.shared.resources.browse_more
import com.sumizuri.app.shared.resources.browse_popular
import com.sumizuri.app.shared.resources.browse_popular_on
import com.sumizuri.app.shared.resources.browse_search_row
import com.sumizuri.app.shared.resources.browse_top_count
import org.jetbrains.compose.resources.stringResource

// The heading of a part: its title and the line under it. The page itself goes on as it is scrolled, so a heading has no way to a page of all.
internal class HeadText(val title: String, val note: String?)

// The heading a part gets unless the person named it: what it shows, from which sources, and for a chart how far down it goes.
@Composable
internal fun headOf(slice: Slice, state: DiscoverState): HeadText {
    val section = slice.section
    val own = section.source?.let { id -> (state.strip + state.hiddenSources).firstOrNull { it.id == id } }
    val one = if (section.content.fromSources) own ?: state.chosen else null
    val usual = when (section.content) {
        SectionContent.Popular -> when (section.style) {
            // While the chart is on its way it is named by how far down it will go.
            SectionStyle.Chart -> stringResource(
                Res.string.browse_top_count,
                slice.from + if (slice.items.isEmpty()) slice.count ?: 0 else slice.items.size,
            )

            SectionStyle.Grid -> stringResource(Res.string.browse_more)

            else -> one?.let { stringResource(Res.string.browse_popular_on, it.name) }
                ?: stringResource(Res.string.browse_popular)
        }

        SectionContent.Latest -> stringResource(Res.string.browse_latest)

        SectionContent.ForYou -> stringResource(Res.string.browse_for_you)

        SectionContent.Search -> stringResource(Res.string.browse_search_row, section.query.trim())

        else -> stringResource(section.content.label())
    }
    val note = when {
        section.content == SectionContent.ForYou && state.genres.size >= 2 ->
            stringResource(Res.string.browse_for_you_hint_two, state.genres[0], state.genres[1])

        section.content == SectionContent.ForYou && state.genres.isNotEmpty() ->
            stringResource(Res.string.browse_for_you_hint, state.genres[0])

        !section.content.fromSources -> null

        // A popular row already names its one source in its title.
        one != null -> one.name.takeUnless {
            section.content == SectionContent.Popular && section.style != SectionStyle.Chart
        }

        slice.from > 0 -> null

        else -> stringResource(Res.string.browse_from, state.mixing.joinToString { it.name })
    }
    return HeadText(section.title.ifBlank { usual }, note)
}
