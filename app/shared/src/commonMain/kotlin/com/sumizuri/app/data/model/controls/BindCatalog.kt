package com.sumizuri.app.data.model.controls

import com.sumizuri.app.shared.resources.Res
import com.sumizuri.app.shared.resources.bind_group_app
import com.sumizuri.app.shared.resources.bind_group_auto
import com.sumizuri.app.shared.resources.bind_group_chapters
import com.sumizuri.app.shared.resources.bind_group_episodes
import com.sumizuri.app.shared.resources.bind_group_layout
import com.sumizuri.app.shared.resources.bind_group_look
import com.sumizuri.app.shared.resources.bind_group_menus
import com.sumizuri.app.shared.resources.bind_group_open
import com.sumizuri.app.shared.resources.bind_group_pages
import com.sumizuri.app.shared.resources.bind_group_playback
import com.sumizuri.app.shared.resources.bind_group_screen
import com.sumizuri.app.shared.resources.bind_group_seeking
import com.sumizuri.app.shared.resources.bind_group_speed
import com.sumizuri.app.shared.resources.bind_group_tabs
import com.sumizuri.app.shared.resources.bind_group_text
import com.sumizuri.app.shared.resources.bind_group_tracks
import com.sumizuri.app.shared.resources.bind_group_volume
import com.sumizuri.app.shared.resources.bind_group_window
import org.jetbrains.compose.resources.StringResource

// What the value of a step counts: seconds, a share, a speed, a number of pages, or a plain number.
enum class ValueUnit { Seconds, Percent, Times, Pages, Plain }

// How the value of a step is set: what it counts, its range, the step of its slider, and the value it starts at. A step with no usual value may also be left empty, which takes the value of the settings.
data class ValueSpec(
    val unit: ValueUnit,
    val range: ClosedFloatingPointRange<Float>,
    val step: Float,
    val usual: Float? = null,
)

// The values the actions share.
internal object BindValues {
    val ScrollShare = ValueSpec(ValueUnit.Percent, 5f..100f, 5f)
    val JumpSeconds = ValueSpec(ValueUnit.Seconds, 1f..600f, 1f)
    val VolumeStep = ValueSpec(ValueUnit.Percent, 1f..50f, 1f, usual = 5f)
    val VolumeSet = ValueSpec(ValueUnit.Percent, 0f..100f, 5f, usual = 50f)
    val SpeedStep = ValueSpec(ValueUnit.Times, 0.05f..1f, 0.05f, usual = 0.25f)
    val SpeedSet = ValueSpec(ValueUnit.Times, 0.25f..4f, 0.05f, usual = 1f)
    val SeekShare = ValueSpec(ValueUnit.Percent, 0f..95f, 5f, usual = 50f)
    val Pages = ValueSpec(ValueUnit.Pages, 1f..50f, 1f, usual = 5f)
    val AutoStep = ValueSpec(ValueUnit.Plain, 5f..200f, 5f, usual = 20f)
    val AutoSet = ValueSpec(ValueUnit.Plain, 20f..600f, 10f, usual = 120f)
    val LightStep = ValueSpec(ValueUnit.Percent, 1f..50f, 1f, usual = 10f)
    val ContrastStep = ValueSpec(ValueUnit.Times, 0.05f..0.5f, 0.05f, usual = 0.1f)
    val TextStep = ValueSpec(ValueUnit.Plain, 1f..8f, 1f, usual = 1f)
    val LineStep = ValueSpec(ValueUnit.Times, 0.1f..0.5f, 0.1f, usual = 0.1f)
}

// The groups the actions are listed under.
enum class BindGroup(val label: StringResource) {
    Pages(Res.string.bind_group_pages),
    Chapters(Res.string.bind_group_chapters),
    Menus(Res.string.bind_group_menus),
    Auto(Res.string.bind_group_auto),
    Look(Res.string.bind_group_look),
    Layout(Res.string.bind_group_layout),
    Text(Res.string.bind_group_text),
    Screen(Res.string.bind_group_screen),
    Playback(Res.string.bind_group_playback),
    Seeking(Res.string.bind_group_seeking),
    Volume(Res.string.bind_group_volume),
    Speed(Res.string.bind_group_speed),
    Tracks(Res.string.bind_group_tracks),
    Window(Res.string.bind_group_window),
    Episodes(Res.string.bind_group_episodes),
    Tabs(Res.string.bind_group_tabs),
    Open(Res.string.bind_group_open),
    App(Res.string.bind_group_app),
}

// One action a key can do: its id, the place it works in, the group it is listed under, its words and how its value is set.
class BindAction(
    val id: String,
    val place: KeyPlace,
    val group: BindGroup,
    val label: StringResource,
    val value: ValueSpec? = null,
)

// Every action a key can do, in the order they are listed.
object BindCatalog {
    val all: List<BindAction> =
        ReaderAction.entries.map { BindAction(readerId(it), KeyPlace.Reader, it.group, it.label, it.value) } +
            PlayerAction.entries.map { BindAction(playerId(it), KeyPlace.Player, it.group, it.label, it.value) } +
            AppShortcut.entries.map { BindAction(appId(it), KeyPlace.Everywhere, it.group, it.label) }

    private val byId = all.associateBy { it.id }

    fun of(id: String): BindAction? = byId[id]

    fun of(place: KeyPlace): List<BindAction> = all.filter { it.place == place }
}
