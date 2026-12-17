package com.sumizuri.app.data.backup

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.plainName
import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.title.TitleOrigin
import com.sumizuri.app.data.library.ChapterCarry
import com.sumizuri.app.data.library.LibraryRepository
import com.sumizuri.app.data.migration.MigrationSubject
import com.sumizuri.app.data.migration.TitleMigration
import com.sumizuri.app.data.model.Title
import com.sumizuri.app.data.net.siteNameOrNull
import com.sumizuri.app.data.sources.RepoRepository
import com.sumizuri.app.data.sources.SourceRepository
import com.sumizuri.app.data.work.BusyKind
import com.sumizuri.app.data.work.BusyWork
import com.sumizuri.app.source.Source
import com.sumizuri.app.source.SourceManager
import com.sumizuri.app.source.model.SourceEntry
import com.sumizuri.app.source.repo.InstalledSource
import com.sumizuri.app.source.repo.originId
import com.sumizuri.app.source.repo.originIdOf
import com.sumizuri.app.source.valueOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// How many titles are worked on at once.
private const val AtOnce = 6

// The longest a page that fails may take before the other forms of its address are left out.
private val SlowPage = 20.seconds

// The longest the address of a title and the search for its name may each hold a source, so a slow site does not keep the whole look waiting.
private val AddressLook = 45.seconds
private val NameLook = 60.seconds

// How long leaving a profile waits for a look to end.
private val CloseWait = 5.seconds

// How often the look says which sites keep it waiting.
private val SlowCheck = 3.seconds

// Links titles whose source is missing to the same source: one on the site of the title, or, as a backup of another app often keeps no site, one of the name the backup gave. The sources installed here are looked at first, then the ones the added repos offer, which are only installed once a title was found on them. The address of the title is tried, and when the site no longer knows it the title is searched by its names. What the source gives must prove to be the title, and then the title is given to it, keeping its row, its shelves, its marks and its bookmarks. A title that no source took waits to be moved on the page that moves titles, where the person picks the sources and checks each match. The chapters the title brought hold its marks until the source's own chapters are read, when the title is opened or the library is checked, and then give way to them.
class SourceMatcher(
    private val db: AppDatabase,
    private val library: LibraryRepository,
    private val sources: SourceRepository,
    private val manager: SourceManager,
    private val carry: ChapterCarry,
    private val migration: TitleMigration,
    private val repos: RepoRepository,
) {
    // Every look runs for as long as the app does, so it goes on when the page or window it was started from is gone or the app is out of sight.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val handover = TitleHandover(db, library, carry, migration)
    private val linkCheck = LinkCheck(db, library, carry, sources, manager, migration, handover)
    private val linkState = MutableStateFlow(LinkRun())
    val linking: StateFlow<LinkRun> = linkState
    private var running: Running? = null

    // A look that is going on, and whether it was told to stop.
    private class Running(val stop: MutableStateFlow<Boolean>, val work: Deferred<Linked>)

    // Starts linking these titles unless a look is running already.
    fun linkAll(titles: List<Title>) {
        if (running?.work?.isActive == true) return
        start(titles.size) { candidatesOf(titles) }
    }

    // Starts linking the titles a backup brought, after a look that is still running, and gives what comes of it.
    fun link(candidates: List<SourceCandidate>): Deferred<Linked> = start(candidates.size) { candidates }

    private fun start(total: Int, candidates: suspend () -> List<SourceCandidate>): Deferred<Linked> {
        val before = running?.work
        val stop = MutableStateFlow(false)
        val work = scope.async {
            before?.join()
            linkState.value = LinkRun(checking = 0 to total)
            BusyWork.keep(BusyKind.Linking, { linkState.value.checking }, ::stopLinking) {
                var last = Linked(0, emptyList())
                var checked = 0
                try {
                    last = match(candidates(), stop) { now ->
                        checked = now.checking?.first ?: checked
                        // A title that was still being looked at as the look was stopped has no say any more.
                        if (!stop.value) linkState.value = now
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    AppLog.error("backup", "the look for sources ended on an error", error)
                    last = Linked(linkState.value.linked, linkState.value.added)
                }
                linkState.value =
                    LinkRun(found = last.count + last.joined to if (stop.value) checked else total, added = last.added)
                last
            }
        }
        running = Running(stop, work)
        return work
    }

    // Stops the look. The titles linked so far stay linked, and the page tells how many that were.
    fun stopLinking() {
        running?.stop?.value = true
        linkState.update { now ->
            now.checking?.let { LinkRun(found = now.linked to it.first, added = now.added) } ?: now
        }
    }

    // Ends a look and the check after it when the profile they belong to is left, before its database is closed.
    suspend fun close() {
        stopLinking()
        withTimeoutOrNull(CloseWait) { running?.work?.join() }
        scope.cancel()
        withTimeoutOrNull(CloseWait) { scope.coroutineContext.job.join() }
    }

    // The titles of the library written as candidates, each with the address the source gave it and the name of the source it came from when that is known.
    suspend fun candidatesOf(titles: List<Title>): List<SourceCandidate> = titles.mapNotNull { title ->
        val origin = db.titles().origin(title.id) ?: return@mapNotNull null
        SourceCandidate(
            title.id,
            title.kind,
            origin.externalId,
            ImportedSources.nameOf(title.sourceId),
            originIdOf(title.sourceId).takeIf { !ImportedSources.isImported(title.sourceId) },
        )
    }

    // The ids of the candidates that still have no source of their own, which is the case for those that no source took.
    suspend fun waiting(candidates: List<SourceCandidate>): List<Long> = candidates
        .map { it.titleId }
        .filter { id -> db.titles().origin(id)?.let { ImportedSources.isImported(it.sourceId) } == true }

    // Gives how many titles were linked and the sources installed for them. The sources installed here are asked while the repos are still being read. A title that no source here or in the repos is the same source for is passed over at once, without asking any site. The rest are worked on a few at once, each source asked by only a few of them at a time. A stop ends it at once, also while a site is being waited for.
    private suspend fun match(
        candidates: List<SourceCandidate>,
        stop: StateFlow<Boolean>,
        onProgress: (LinkRun) -> Unit,
    ): Linked {
        val installed = sources.installed.first().filter { it.enabled }
        val offers = SourceOffers(sources, repos, manager)
        val look = Look(offers)
        val known = joinKnown(candidates, installed)
        val done = MutableStateFlow(known.size)
        val linked = MutableStateFlow(0)
        val gate = Semaphore(AtOnce)

        fun tell() =
            onProgress(LinkRun(done.value to candidates.size, linked.value, null, offers.addedNames, look.slow()))
        try {
            coroutineScope {
                val work = launch {
                    // The repos are only asked when a title has no source here.
                    val offered = async {
                        if (candidates.all {
                                sourcesFor(
                                    it,
                                    installed,
                                ).isNotEmpty()
                            }
                        ) {
                            emptyList()
                        } else {
                            offers.list(look)
                        }
                    }
                    for (candidate in candidates) {
                        if (candidate.titleId in known) continue
                        launch {
                            val found = guarded(candidate) {
                                tryEach(candidate, sourcesFor(candidate, installed), look, gate) ||
                                    tryEach(candidate, sourcesFor(candidate, offered.await()), look, gate)
                            }
                            if (found) linked.update { it + 1 }
                            done.update { it + 1 }
                            tell()
                        }
                    }
                }
                val stopping = launch {
                    stop.first { it }
                    work.cancel()
                }
                val watching = launch {
                    while (true) {
                        delay(SlowCheck)
                        tell()
                    }
                }
                work.join()
                stopping.cancel()
                watching.cancel()
            }
        } finally {
            withContext(NonCancellable) { offers.finish() }
            if (look.onTrust.isNotEmpty()) scope.launch { linkCheck.run(look.onTrust) }
        }
        AppLog.info(
            "backup",
            "${linked.value} of ${candidates.size} titles were linked, ${look.onTrust.size} of them by their address alone, ${offers.addedNames.size} sources were installed for them",
        )
        return Linked(linked.value, offers.addedNames, known.size)
    }

    // Puts the titles the library has already from their own source into the saved ones, without asking any site, and gives their ids.
    private suspend fun joinKnown(candidates: List<SourceCandidate>, installed: List<InstalledSource>): Set<Long> {
        val known =
            knownTitles(candidates, db.titles().libraryNames()) { each -> sourcesFor(each, installed).map { it.id } }
        val joined = candidates.filter { each ->
            val savedId = known[each.titleId] ?: return@filter false
            guarded(each) { withContext(NonCancellable) { handover.join(each.titleId, savedId) } }
        }
        return joined.mapTo(HashSet()) { it.titleId }
    }

    // Runs one try for a title, so a failure of one title is logged and does not stop the others.
    private suspend fun guarded(candidate: SourceCandidate, block: suspend () -> Boolean): Boolean = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        AppLog.warn("backup", "linking title ${candidate.titleId} to its source failed, ${error.message}")
        false
    }

    // Gives the title to the first of its same sources that has it. It waits for the source before it takes one of the few places, so titles that wait for a slow site never keep those of other sites from being looked at. Once a site has shown that the old addresses are right, its other titles are linked by theirs without asking, as a site that has to be drawn takes seconds for each.
    private suspend fun tryEach(
        candidate: SourceCandidate,
        same: List<InstalledSource>,
        look: Look,
        gate: Semaphore,
    ): Boolean = same.any { installed ->
        val address = look.turnOrAddress(installed.id, addressesOf(candidate.url, installed.baseUrl))
        if (address !=
            null
        ) {
            return@any withContext(NonCancellable) { trust(candidate.titleId, installed, address, look) }
        }
        try {
            !look.gaveUp(installed.id) &&
                gate.withPermit { look.timing(installed.name) { tryOn(candidate, installed, look) } }
        } finally {
            look.leave(installed.id)
        }
    }

    // Links the title by its address alone, and keeps where it was for the check after the look.
    private suspend fun trust(titleId: Long, installed: InstalledSource, address: String, look: Look): Boolean {
        val title = db.titles().get(titleId) ?: return false
        val entry = SourceEntry(url = address, title = title.name)
        if (!take(titleId, installed, entry, look.offers)) return false
        look.addOnTrust(TrustedLink(titleId, installed, TitleOrigin(title.sourceId, title.externalId), address))
        return true
    }

    private suspend fun tryOn(candidate: SourceCandidate, installed: InstalledSource, look: Look): Boolean {
        val subject = migration.subjectOf(candidate.titleId) ?: return false
        val source = look.offers.open(installed)
        if (source == null) {
            // One that cannot be started will not start for the next title either.
            look.giveUp(installed.id)
            return false
        }
        val found = within(AddressLook, installed, look) { byAddress(candidate, subject, installed, source, look) }
            ?: within(NameLook, installed, look) { byName(subject, installed, source, look) }
            ?: return false
        // Once a title was found it is given to the source in whole, also when the look is stopped right then.
        return withContext(NonCancellable) { take(candidate.titleId, installed, found, look.offers) }
    }

    // A look that ran out of time counts as a failure of the source, so a site that never answers is left alone after a few.
    private suspend fun within(
        limit: Duration,
        installed: InstalledSource,
        look: Look,
        block: suspend () -> SourceEntry?,
    ): SourceEntry? {
        var answered = false
        val found = withTimeoutOrNull(limit) { block().also { answered = true } }
        if (!answered) {
            AppLog.info("backup", "${installed.id} did not answer within ${limit.inWholeSeconds} seconds")
            look.failed(installed.id)
        }
        return found
    }

    // The title at the address it had, in each form another app may have kept it in, such as /series/name where this source knows it as name.
    private suspend fun byAddress(
        candidate: SourceCandidate,
        subject: MigrationSubject,
        installed: InstalledSource,
        source: Source,
        look: Look,
    ): SourceEntry? {
        val forms = addressesOf(candidate.url, installed.baseUrl)
        if (look.addressesDied(installed.id)) return null
        for ((form, address) in look.learned.pick(installed.id, forms)) {
            // A title that is saved under that source already needs no look at the site.
            val saved = db.titles().findId(installed.id, address)?.takeIf { it != candidate.titleId }
            if (saved != null) return SourceEntry(url = address, title = subject.title)
            val asked = TimeSource.Monotonic.markNow()
            val details = source.details(SourceEntry(url = address, title = "")).valueOrNull()
            // A page that kept the site busy this long will not come in another form either.
            if (details == null && asked.elapsedNow() > SlowPage) break
            if (details == null) continue
            // A source that answers for any address gives an empty page for a wrong one, so a name is needed to count.
            if (details.title.isBlank()) continue
            val found = details.copy(url = address)
            if (!isSameTitle(subject, found, installed, source)) {
                AppLog.info("backup", "${installed.id} gave another title than ${candidate.titleId} for its address")
                continue
            }
            look.learned.add(installed.id, forms, form)
            look.worked(installed.id)
            look.addressWorked(installed.id)
            return found
        }
        look.addressFailed(installed.id)
        return null
    }

    private suspend fun byName(
        subject: MigrationSubject,
        installed: InstalledSource,
        source: Source,
        look: Look,
    ): SourceEntry? {
        val answer = searchTitle(subject, installed, source)
        if (answer.failure != null) look.failed(installed.id) else look.worked(installed.id)
        val found = answer.surely(source)
        val best = answer.options.firstOrNull()
        if (best != null && found == null) {
            AppLog.info(
                "backup",
                "${installed.id} has something like a title, not close enough: name ${best.score.title}, chapters ${best.score.chapters}",
            )
        }
        return found
    }

    // Gives the title to the source, which is installed first when it was only offered.
    private suspend fun take(
        titleId: Long,
        installed: InstalledSource,
        found: SourceEntry,
        offers: SourceOffers,
    ): Boolean {
        offers.keep(installed)
        return handover.take(titleId, installed.id, found)
    }

    // The sources that are the one the title came from: those on its site, then those of the name the backup gave.
    private fun sourcesFor(candidate: SourceCandidate, installed: List<InstalledSource>): List<InstalledSource> {
        val host = siteNameOrNull(candidate.url)
        val usable = installed.filter { it.kind == candidate.kind }
        // The same source installed from another repo, such as after the repo it first came from was removed, is tried first.
        val sameOrigin = candidate.originId?.let { origin -> usable.filter { it.originId == origin } }.orEmpty()
        val byHost = usable.filter { host != null && it !in sameOrigin && siteNameOrNull(it.baseUrl) == host }
        // Apps write the same source in different ways, such as Asura Scans and AsuraScans, so only the letters and numbers are compared.
        val wanted = candidate.sourceName?.let(::plainName)?.takeIf { it.isNotEmpty() }
        // Some apps name a source by its site, such as example.com.
        val site = candidate.sourceName?.trim()?.lowercase()
        val byName = usable.filter {
            it !in sameOrigin && it !in byHost && wanted != null &&
                (plainName(it.name) == wanted || siteNameOrNull(it.baseUrl) == site)
        }
        return sameOrigin + byHost + byName
    }
}
