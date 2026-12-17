package com.sumizuri.app.data.backup

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.sync.Semaphore
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// How many titles may ask one source at the same time.
private const val PerSource = 2

// A source that failed this many times in a row, with none that worked, is left alone for the rest of the look.
private const val GiveUpAfter = 6

// How many titles a site must have at their old address before the rest are linked by it without asking, and how many of those that worked each one that failed takes.
private const val TrustAfter = 4
private const val RightForEach = 5

// How many old addresses a site may fail, with none that worked, before they are taken as gone.
private const val DeadAfter = 4

// An address that ends in a dot and the id of the title, as some sites wrote it before they moved the id to the front. The end of a page file is no id.
private val IdAtEnd = Regex("(.+)\\.([0-9a-z]{2,8})")
private val PageEnds = setOf("html", "htm", "php", "aspx", "jsp")

// How long a title may be looked for before its source is named as slow, and the most that are named.
private val SlowAfter = 12.seconds
private const val MostNamed = 3

// How a look for sources is going: how far it got while it runs, and how many titles found a source once it ended.
data class LinkRun(
    val checking: Pair<Int, Int>? = null,
    // How many titles found a source so far, while it runs.
    val linked: Int = 0,
    val found: Pair<Int, Int>? = null,
    // The sources that were installed because a title was found on them.
    val added: List<String> = emptyList(),
    // The sources the look waits for now, as they take long to answer.
    val slow: List<String> = emptyList(),
)

// How many titles were linked, the sources that were installed for them, and how many titles were in the library already from their source and were put into the saved ones.
class Linked(val count: Int, val added: List<String>, val joined: Int = 0)

// What one look keeps while it runs: the sources it may use, how the addresses of each are written, and how many titles in a row each has failed.
internal class Look(val offers: SourceOffers) {
    val learned = LearnedForms()
    private val lanes = MutableStateFlow(emptyMap<String, Semaphore>())
    private val failures = MutableStateFlow(emptyMap<String, Int>())

    // How many old addresses of each site worked and how many failed.
    private val addresses = MutableStateFlow(emptyMap<String, Pair<Int, Int>>())

    // Goes up each time a source has room for another title, so the waiting ones look again.
    private val turns = MutableStateFlow(0)

    private val linkedOnTrust = MutableStateFlow(emptyList<TrustedLink>())

    // The titles that were linked by their address alone, which are checked once the look is over.
    val onTrust: List<TrustedLink> get() = linkedOnTrust.value

    fun addOnTrust(link: TrustedLink) = linkedOnTrust.update { it + link }

    // The names of the sources and repos that are asked now, each with the time it was asked.
    private val asked = MutableStateFlow(emptyList<Pair<String, TimeSource.Monotonic.ValueTimeMark>>())

    private fun lane(id: String): Semaphore =
        lanes.updateAndGet { if (id in it) it else it + (id to Semaphore(PerSource)) }.getValue(id)

    // Waits until the source has room for another title, or until it has shown that its old addresses are right, and then gives the address of this one at once. With nothing given the title holds a place, which it has to leave again.
    suspend fun turnOrAddress(id: String, forms: Map<AddressForm, String>): String? {
        while (true) {
            val seen = turns.value
            if (trusts(id)) learned.sure(id, forms)?.let { return it }
            if (lane(id).tryAcquire()) return null
            turns.first { it != seen }
        }
    }

    fun leave(id: String) {
        lane(id).release()
        turns.update { it + 1 }
    }

    // A site that had nearly every title asked for at its old address has the others there too.
    private fun trusts(id: String): Boolean {
        val (right, wrong) = addresses.value[id] ?: return false
        return right >= TrustAfter && wrong * RightForEach <= right
    }

    // A site that changed how it writes its addresses knows none of the old ones, so after a few that all failed only the names are searched.
    fun addressesDied(id: String): Boolean =
        addresses.value[id]?.let { (right, wrong) -> right == 0 && wrong >= DeadAfter } ?: false

    fun addressFailed(id: String) = countAddress(id, 0, 1)

    fun addressWorked(id: String) = countAddress(id, 1, 0)

    private fun countAddress(id: String, right: Int, wrong: Int) {
        addresses.update {
            val now = it[id] ?: (0 to 0)
            it + (id to (now.first + right to now.second + wrong))
        }
        turns.update { it + 1 }
    }

    fun gaveUp(id: String): Boolean = (failures.value[id] ?: 0) >= GiveUpAfter

    fun giveUp(id: String) = failures.update { it + (id to GiveUpAfter) }

    // One that was given up stays so, also when a title asked before still gets its answer.
    fun worked(id: String) = failures.update { if ((it[id] ?: 0) >= GiveUpAfter) it else it + (id to 0) }

    fun failed(id: String) = failures.update { it + (id to (it[id] ?: 0) + 1) }

    // Runs the block while the source or repo of this name is known as being asked.
    suspend fun <T> timing(name: String, block: suspend () -> T): T {
        val entry = name to TimeSource.Monotonic.markNow()
        asked.update { it + entry }
        try {
            return block()
        } finally {
            asked.update { it - entry }
        }
    }

    fun slow(): List<String> = asked.value
        .filter { (_, since) -> since.elapsedNow() > SlowAfter }
        .map { (name, _) -> name }
        .distinct()
        .sorted()
        .take(MostNamed)
}

// The ways an address of a backup is written for the source here.
internal enum class AddressForm { IdFirst, Last, Given, Path, Whole }

// The forms to try: with the id at its end moved to the front, its last part, which is what nearly every source knows a title by, then the address as it is, without its leading mark, and as a whole link on the site of the source. A wrong one can take a minute on a site that has to be drawn, so the likely one comes first.
internal fun addressesOf(url: String, baseUrl: String): Map<AddressForm, String> {
    val path = if ("://" in url) "/" + url.substringAfter("://").substringAfter('/', "") else url
    val last = path.trimEnd('/').substringAfterLast('/')
    val whole = if (url.startsWith("/") && baseUrl.isNotBlank()) baseUrl.trimEnd('/') + url else null
    val ending = IdAtEnd.matchEntire(last)?.groupValues?.takeIf { it[2] !in PageEnds }
    return buildMap {
        if (ending != null) put(AddressForm.IdFirst, "${ending[2]}-${ending[1]}")
        put(AddressForm.Last, last)
        put(AddressForm.Given, url)
        put(AddressForm.Path, path.trimStart('/'))
        if (whole != null) put(AddressForm.Whole, whole)
    }.filterValues { it.isNotBlank() }
}

// Which form worked for each source during one look. The titles of one source are all written the same way, so once one form worked the others are not asked for, as each wrong one can take a minute. Addresses with an id at the end are another way of writing, so they are learned apart.
internal class LearnedForms {
    private val known = MutableStateFlow(emptyMap<Pair<String, Boolean>, AddressForm>())

    fun add(sourceId: String, forms: Map<AddressForm, String>, form: AddressForm) =
        known.update { it + (keyOf(sourceId, forms) to form) }

    // The address in the form that worked for this source, or nothing while none did.
    fun sure(sourceId: String, forms: Map<AddressForm, String>): String? =
        known.value[keyOf(sourceId, forms)]?.let(forms::get)

    fun pick(sourceId: String, forms: Map<AddressForm, String>): List<Pair<AddressForm, String>> {
        val form = known.value[keyOf(sourceId, forms)]
        val address = form?.let(forms::get)
        // Forms that come out the same are asked for once.
        return if (address != null) listOf(form to address) else forms.toList().distinctBy { it.second }
    }

    private fun keyOf(sourceId: String, forms: Map<AddressForm, String>) = sourceId to (AddressForm.IdFirst in forms)
}
