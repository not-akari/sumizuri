package com.sumizuri.app.data.model.controls

import com.sumizuri.app.ui.controls.KeyChord

// Where a binding works: in the reader, in the player, or anywhere else in the app.
enum class KeyPlace { Reader, Player, Everywhere }

// One thing a binding does: an action of the catalog by its id, with the value the person set for it, or null for the usual one.
data class KeyStep(val action: String, val value: Float? = null)

// What one press does: the key or button, the steps it runs in order, and a name the person gave it. More than one step makes a combo.
data class KeyBind(val chord: KeyChord, val steps: List<KeyStep>, val name: String? = null)

// Every binding of the three places. A key does one thing in each place, so a binding takes its key from any other binding there.
data class KeyBinds(
    val reader: List<KeyBind> = ReaderDefaults,
    val player: List<KeyBind> = PlayerDefaults,
    val everywhere: List<KeyBind> = EverywhereDefaults,
) {
    fun of(place: KeyPlace): List<KeyBind> = when (place) {
        KeyPlace.Reader -> reader
        KeyPlace.Player -> player
        KeyPlace.Everywhere -> everywhere
    }

    fun find(place: KeyPlace, chord: KeyChord): KeyBind? = of(place).firstOrNull { it.chord == chord }

    // Puts a binding in its place, in the spot of the one it replaces when given, and takes its key from any other binding there.
    fun with(place: KeyPlace, bind: KeyBind, replacing: KeyChord? = null): KeyBinds {
        val list = of(place)
        val at = list.indexOfFirst { it.chord == (replacing ?: bind.chord) }
        val rest = list.filter { it.chord != bind.chord && it.chord != replacing }
        val placed = if (at < 0) rest + bind else rest.toMutableList().also { it.add(at.coerceAtMost(it.size), bind) }
        return set(place, placed)
    }

    fun without(place: KeyPlace, chord: KeyChord): KeyBinds = set(place, of(place).filter { it.chord != chord })

    fun reset(place: KeyPlace): KeyBinds = set(place, Defaults.of(place))

    private fun set(place: KeyPlace, list: List<KeyBind>): KeyBinds = when (place) {
        KeyPlace.Reader -> copy(reader = list)
        KeyPlace.Player -> copy(player = list)
        KeyPlace.Everywhere -> copy(everywhere = list)
    }

    companion object {
        val Defaults = KeyBinds()

        // The bindings the keys of the reader and the shortcuts of the app made before there were bindings, so nothing the person set is lost.
        fun from(reader: ReaderControls, app: AppGestures): KeyBinds = KeyBinds(
            reader = single(reader.keys) { readerId(it) },
            everywhere = single(app.shortcuts) { appId(it) },
        )
    }
}

fun readerId(action: ReaderAction): String = "reader.${action.name}"

fun playerId(action: PlayerAction): String = "player.${action.name}"

fun appId(shortcut: AppShortcut): String = "app.${shortcut.name}"

// One binding of one step for each key of each action, in the order of the actions.
private fun <T> single(keys: Map<T, List<KeyChord>>, id: (T) -> String): List<KeyBind> =
    keys.flatMap { (action, chords) -> chords.map { KeyBind(it, listOf(KeyStep(id(action)))) } }

private fun read(chord: KeyChord, action: ReaderAction) = KeyBind(chord, listOf(KeyStep(readerId(action))))

private val ReaderDefaults = single(ReaderControls.DefaultKeys) { readerId(it) } +
    listOf(read(KeyChord("Home"), ReaderAction.FirstPage), read(KeyChord("End"), ReaderAction.LastPage))

private val EverywhereDefaults = single(AppGestures.DefaultShortcuts) { appId(it) } +
    KeyBind(KeyChord("F11"), listOf(KeyStep(appId(AppShortcut.Fullscreen))))

private fun play(chord: KeyChord, action: PlayerAction, value: Float? = null) =
    KeyBind(chord, listOf(KeyStep(playerId(action), value)))

// The keys the player always had, the ones most video sites use for speed, subtitles and the small player, and the digits that go to a tenth of the video each.
private val PlayerDefaults = listOf(
    play(KeyChord("Space"), PlayerAction.PlayPause),
    play(KeyChord("K"), PlayerAction.PlayPause),
    play(KeyChord("Left"), PlayerAction.JumpBack, 5f),
    play(KeyChord("Right"), PlayerAction.JumpOn, 5f),
    play(KeyChord("J"), PlayerAction.JumpBack),
    play(KeyChord("L"), PlayerAction.JumpOn),
    play(KeyChord("Up"), PlayerAction.VolumeUp, 5f),
    play(KeyChord("Down"), PlayerAction.VolumeDown, 5f),
    play(KeyChord("M"), PlayerAction.Mute),
    play(KeyChord("Period", shift = true), PlayerAction.Faster),
    play(KeyChord("Comma", shift = true), PlayerAction.Slower),
    play(KeyChord("C"), PlayerAction.Subtitles),
    play(KeyChord("F"), PlayerAction.Fullscreen),
    play(KeyChord("I"), PlayerAction.MiniPlayer),
    play(KeyChord("N"), PlayerAction.NextEpisode),
    play(KeyChord("P"), PlayerAction.PreviousEpisode),
    play(KeyChord("Escape"), PlayerAction.Close),
    play(KeyChord("Home"), PlayerAction.Restart),
) + (0..9).map { play(KeyChord("Digit$it"), PlayerAction.SeekTo, it * 10f) }

// The action of the reader, the player or the app a step stands for, or null when it is for another place.
fun readerActionOf(id: String): ReaderAction? =
    id.removePrefix("reader.").takeIf { id.startsWith("reader.") }?.let { name ->
        ReaderAction.entries.firstOrNull {
            it.name ==
                name
        }
    }

fun playerActionOf(id: String): PlayerAction? = id
    .removePrefix("player.")
    .takeIf {
        id.startsWith("player.")
    }?.let { name ->
        PlayerAction.entries.firstOrNull {
            it.name ==
                name
        }
    }

fun appShortcutOf(id: String): AppShortcut? = id.removePrefix("app.").takeIf { id.startsWith("app.") }?.let { name ->
    AppShortcut.entries.firstOrNull {
        it.name ==
            name
    }
}
