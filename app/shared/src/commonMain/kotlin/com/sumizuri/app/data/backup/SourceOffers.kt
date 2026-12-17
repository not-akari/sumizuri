package com.sumizuri.app.data.backup

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.data.net.siteNameOrNull
import com.sumizuri.app.data.sources.RepoRepository
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.source.Source
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.SourceResult
import com.sumizuri.app.source.model.AgeLimit
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.repo.RepoSource
import com.sumizuri.app.source.repo.installIdFor
import com.sumizuri.app.source.repo.originId
import com.sumizuri.app.source.valueOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

// The longest a repo may take to give its list or one source.
private val LongestFetch = 45.seconds

// The sources titles can be linked to during one look: the installed ones, and the ones the added repos offer. An offered source is fetched and tried without being installed, and is installed once a title was found on it. The ones nothing was found on leave nothing behind.
internal class SourceOffers(
    private val sources: SourceRepository,
    private val repos: RepoRepository,
    private val manager: SourceManager,
) {
    // Titles are worked on side by side, so what is kept here is only ever replaced by a new map, and each source is fetched and installed by one of them at a time.
    private val lock = Mutex()
    private val turns = HashMap<String, Mutex>()
    private val offered = MutableStateFlow(emptyMap<String, Pair<RepoSource, String>>())
    private val fetched = MutableStateFlow(emptyMap<String, InstalledSource?>())
    private val added = MutableStateFlow(emptyMap<String, String>())

    // The names of the sources that were installed.
    val addedNames: List<String> get() = added.value.values.toList()

    private suspend fun <T> inTurn(id: String, block: suspend () -> T): T =
        lock.withLock { turns.getOrPut(id) { Mutex() } }.withLock { block() }

    // The sources of the added repos whose site has no source installed here, still without their code. A repo that does not answer is passed over, and a source for an age the person hides is left out. One that is switched off counts as installed, since the person chose that.
    suspend fun list(look: Look): List<InstalledSource> {
        val installed = sources.installed.first()
        val have = installed.map { it.originId to it.kind }.toSet()
        val sites = installed.mapNotNull { source -> siteNameOrNull(source.baseUrl)?.let { it to source.kind } }.toSet()
        val known = repos.repos.first()
        val indexes = coroutineScope {
            known
                .map { repo ->
                    async {
                        repo.url to look.timing(repo.name) {
                            withTimeoutOrNull(LongestFetch) { manager.repos.fetchIndex(repo.url).valueOrNull() }
                        }
                    }
                }.awaitAll()
        }
        val hideFrom = AgeLimit.hideFrom
        return indexes
            .flatMap { (url, index) -> index?.sources.orEmpty().map { url to it } }
            .filter { (_, source) ->
                (source.id to source.kind) !in have && (siteNameOrNull(source.baseUrl) to source.kind) !in sites
            }.distinctBy { (_, source) -> source.id }
            .map { (url, source) ->
                val id = installIdFor(url, source.id, installed)
                offered.update { it + (id to (source to url)) }
                placeholder(source, url, id)
            }.filter { hideFrom <= 0 || it.youngestAge() < hideFrom }
    }

    // Opens a source, fetching an offered one first, or gives nothing when it cannot be had.
    suspend fun open(source: InstalledSource): Source? {
        val (offer, url) = offered.value[source.id] ?: return manager.open(source).valueOrNull()
        val ready = inTurn(source.id) {
            if (source.id !in fetched.value) {
                val got = fetch(offer, url)?.copy(id = source.id)
                fetched.update { it + (source.id to got) }
            }
            fetched.value[source.id]
        }
        return ready?.let { manager.open(it).valueOrNull() }
    }

    private suspend fun fetch(offer: RepoSource, url: String): InstalledSource? {
        val got = withTimeoutOrNull(LongestFetch) { manager.repos.fetchSource(offer, url) }
        if (got is SourceResult.Ok) return got.value
        val why = (got as? SourceResult.Err)?.error?.message ?: "its repo did not answer in time"
        AppLog.warn("backup", "${offer.id} could not be fetched to be tried, $why")
        return null
    }

    // Installs an offered source the first time a title was found on it.
    suspend fun keep(source: InstalledSource) = inTurn(source.id) {
        val ready = fetched.value[source.id]
        if (ready != null && source.id !in added.value) {
            sources.save(ready)
            added.update { it + (source.id to ready.name) }
            AppLog.info("backup", "${source.id} was installed, as a title was found on it")
        }
    }

    // Lets go of the sources that were only tried, with what they stored.
    suspend fun finish() {
        for (id in fetched.value.keys) {
            if (id in added.value || sources.find(id) != null) continue
            manager.close(id)
            sources.remove(id)
        }
    }

    private fun placeholder(source: RepoSource, repoUrl: String, id: String) = InstalledSource(
        id = id,
        repoUrl = repoUrl,
        name = source.name,
        lang = source.lang,
        kind = source.kind,
        engineKind = source.engineKind,
        version = source.version,
        iconUrl = source.iconUrl,
        baseUrl = source.baseUrl,
        code = "",
        extra = source.extra,
    )
}
