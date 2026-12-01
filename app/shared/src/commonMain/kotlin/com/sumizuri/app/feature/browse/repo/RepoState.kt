package com.sumizuri.app.feature.browse.repo

import com.sumizuri.app.data.model.Kind
import com.sumizuri.app.data.model.Repo
import com.sumizuri.app.source.repo.RepoSource

// A source installed from this repo, with the id it is installed under, its version, and what it is called and looks like.
data class InstalledRef(val id: String, val version: Int, val name: String = "", val iconUrl: String = "")

// A source that is about to be removed while saved titles still came from it.
data class RemovePrompt(val id: String, val name: String, val titles: Int)

// The sources of one repo under the same heading, a language.
class RepoGroup(val language: String, val sources: List<RepoSource>)

data class RepoState(
    val repo: Repo,
    val available: List<RepoSource> = emptyList(),
    // What is installed from this repo, by the id the repo gives the source. A source of the same name installed from another repo is not in it.
    val installed: Map<String, InstalledRef> = emptyMap(),
    val loading: Boolean = true,
    val error: String? = null,
    // The sources that are being installed or removed right now.
    val busy: Set<String> = emptySet(),
    val removing: RemovePrompt? = null,
    val query: String = "",
    val chosenKind: Kind? = null,
    val showNsfw: Boolean = false,
    // The one language on show, or null for all of them.
    val chosenLanguage: String? = null,
) {
    // Each of these is worked out once for this state and kept, as a big repo lists hundreds of sources and the page reads them on every change.

    // The kinds the repo has a source of, and the one on show. A kind the repo lacks falls back to the first it has.
    val kinds: List<Kind> by lazy {
        val present = available.mapTo(HashSet()) { it.kind }
        Kind.entries.filter { it in present }
    }
    val kind: Kind? by lazy { chosenKind?.takeIf { it in kinds } ?: kinds.firstOrNull() }
    val hasNsfw: Boolean by lazy { available.any { it.nsfw } }

    // The languages of the sources the kind and the adult choice leave, the biggest first, and the one on show. A language no longer there falls back to all.
    val languages: List<String> by lazy {
        val shown = kind
        available
            .filter { (shown == null || it.kind == shown) && (showNsfw || !it.nsfw) }
            .groupingBy { it.lang }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
    }
    val language: String? by lazy { chosenLanguage?.takeIf { it in languages } }

    // What shows under the filters: the kind, the typed words, and the sources the repo marks for adults only when those are asked for.
    val visible: List<RepoSource> by lazy {
        val words = query.trim().lowercase()
        val shown = kind
        val lang = language
        available.filter {
            (shown == null || it.kind == shown) && (showNsfw || !it.nsfw) &&
                (lang == null || it.lang == lang) &&
                (words.isEmpty() || it.name.lowercase().contains(words))
        }
    }

    // One heading for each language with the biggest first, each with its sources by name.
    val groups: List<RepoGroup> by lazy {
        visible
            .groupBy { it.lang }
            .map { (language, list) -> RepoGroup(language, list.sortedBy { it.name.lowercase() }) }
            .sortedWith(compareByDescending<RepoGroup> { it.sources.size }.thenBy { it.language })
    }

    // The installed sources the repo has a newer version of.
    val updates: List<RepoSource> by lazy {
        available.filter { source -> installed[source.id]?.let { it.version < source.version } == true }
    }

    // Installed from here but no longer listed, so they will get no updates. Nothing is said while the list is not read.
    val obsolete: List<InstalledRef> by lazy {
        if (loading || error != null) {
            emptyList()
        } else {
            val listed = available.mapTo(HashSet()) { it.id }
            installed.filterKeys { it !in listed }.values.toList()
        }
    }
}

// What the callbacks of the repo page do.
class RepoActions(
    val onLoad: () -> Unit,
    val onInstall: (RepoSource) -> Unit,
    // Installs every source of a list that is not installed yet, one after the other.
    val onInstallAll: (List<RepoSource>) -> Unit,
    val onRemove: (String, String) -> Unit,
    val onQuery: (String) -> Unit,
    val onKind: (Kind) -> Unit,
    val onLanguage: (String?) -> Unit,
    val onShowNsfw: (Boolean) -> Unit,
    val onUpdateAll: () -> Unit,
    val onCopyAddress: () -> Unit,
    val onBack: () -> Unit,
)
