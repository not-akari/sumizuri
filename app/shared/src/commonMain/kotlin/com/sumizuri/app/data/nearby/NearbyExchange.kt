package com.sumizuri.app.data.nearby

import com.sumizuri.app.core.log.AppLog
import com.sumizuri.app.core.quietly
import com.sumizuri.app.data.AppContainer
import com.sumizuri.app.data.account.SyncChanges
import com.sumizuri.app.data.account.SyncMerge
import com.sumizuri.app.data.account.SyncParts
import com.sumizuri.app.data.account.SyncState
import com.sumizuri.app.data.account.changesBetween
import com.sumizuri.app.data.account.only
import com.sumizuri.app.data.account.packLibrary
import com.sumizuri.app.data.account.printOf
import com.sumizuri.app.data.account.stateOf
import com.sumizuri.app.data.account.syncKey
import com.sumizuri.app.data.backup.BackupExtras
import com.sumizuri.app.data.backup.ImportedBackup
import com.sumizuri.app.data.backup.readSumizuriBackup
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.ui.tv.isTvDevice
import com.sumizuri.sync.core.SyncCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath

// What one nearby sync did: whether nothing had changed on either side, what changed here, how many titles changed on the other device, and the profile open there.
class NearbyResult(val skipped: Boolean, val here: SyncChanges, val there: Int, val profile: String)

// What this profile and one paired device agreed on at their last sync: the state of the library, a print of how this device packed it, what each side synced, and the id both keep of that agreement.
@Serializable
private class NearbyBase(
    val state: SyncState,
    val print: Long,
    val mine: SyncParts,
    val both: SyncParts,
    val agreement: String,
)

private val BaseJson = Json { ignoreUnknownKeys = true }

// One sync of the open profile with a paired device, over a locked channel. The device that asks sends its library when it changed. The other merges both by what each side changed since their last agreement, writes the result, and sends its library back, which the device that asked takes as it is. When neither changed, nothing more goes. It holds the lock of the sync with the server, so the two never write the library at once.
class NearbyExchange(private val container: AppContainer, private val profile: String) {
    suspend fun ask(channel: NearbyChannel, peerId: String): NearbyResult = locked {
        val parts = partsHere()
        val base = readBase(peerId)
        val text = packLibrary(container.backupWriter, parts.sources, parts.settings)
        val changed = base == null || base.print != printOf(text) || base.mine != parts
        channel.send(NearbyAsk.serializer(), NearbyAsk(parts, changed, profile, base?.agreement))
        if (changed) channel.sendLibrary(text)
        var answer = channel.receive(NearbyAnswer.serializer())
        if (answer.need) {
            channel.sendLibrary(text)
            answer = channel.receive(NearbyAnswer.serializer())
        }
        if (answer.skip) return@locked NearbyResult(true, SyncChanges(), 0, answer.profile)
        val theirBackup = readSumizuriBackup(channel.receiveLibrary())
        val localBackup = readSumizuriBackup(text)
        val local = stateOf(localBackup)
        val theirs = stateOf(theirBackup)
        // The other device merged both sides already, so what this device sent counts as the base and its result comes over as it is.
        val merged = SyncMerge.merge(local, theirs, local.only(answer.parts), answer.parts)
        val count = write(merged, local, theirBackup, answer.parts)
        val afterText = if (count == 0 && theirBackup.extras == null) text else packed(parts)
        val after = stateOf(readSumizuriBackup(afterText))
        writeBase(
            peerId,
            NearbyBase(after.only(answer.parts), printOf(afterText), parts, answer.parts, answer.agreement ?: ""),
        )
        channel.send(NearbyDone.serializer(), NearbyDone(count))
        NearbyResult(
            false,
            changesBetween(local, after, namesOf(localBackup, theirBackup)),
            answer.changed,
            answer.profile,
        )
    }

    suspend fun answer(channel: NearbyChannel, peerId: String): NearbyResult = locked {
        val ask = channel.receive(NearbyAsk.serializer())
        val mine = partsHere()
        val both = SyncParts(
            ask.parts.progress && mine.progress,
            ask.parts.shelves && mine.shelves,
            ask.parts.settings && mine.settings,
            ask.parts.sources && mine.sources,
            ask.parts.lists && mine.lists,
        )
        var theirText = if (ask.changed) channel.receiveLibrary() else null
        // The last agreement counts only when both devices kept the same one, such as when neither switched profiles since.
        val base = readBase(peerId)?.takeIf { it.agreement == ask.agreement && it.both == both }
        if (theirText == null && base == null) {
            channel.send(NearbyAnswer.serializer(), NearbyAnswer(both, need = true, profile = profile))
            theirText = channel.receiveLibrary()
        }
        val text = packLibrary(container.backupWriter, mine.sources, mine.settings)
        if (theirText == null && base != null && base.print == printOf(text) && base.mine == mine) {
            channel.send(NearbyAnswer.serializer(), NearbyAnswer(both, skip = true, profile = profile))
            return@locked NearbyResult(true, SyncChanges(), 0, ask.profile)
        }
        val theirBackup = theirText?.let(::readSumizuriBackup)
        val localBackup = readSumizuriBackup(text)
        val local = stateOf(localBackup)
        val theirs = theirBackup?.let(::stateOf) ?: base?.state ?: SyncState()
        var conflicts = 0
        val merged = SyncMerge.merge(local, theirs, base?.state ?: SyncState(), both) { _, _ -> conflicts++ }
        val count = write(merged, local, theirBackup, both)
        val afterText = if (count == 0 && theirBackup?.extras == null) text else packed(mine)
        val after = stateOf(readSumizuriBackup(afterText))
        val agreement = idOf(SyncCrypto.randomBytes(12))
        writeBase(peerId, NearbyBase(after.only(both), printOf(afterText), mine, both, agreement))
        AppLog.info("nearby", "merged with ${ask.profile}, $count titles changed here, $conflicts conflicts")
        channel.send(
            NearbyAnswer.serializer(),
            NearbyAnswer(both, profile = profile, changed = count, agreement = agreement),
        )
        channel.sendLibrary(afterText)
        val done = channel.receive(NearbyDone.serializer())
        val names = theirBackup?.let { namesOf(localBackup, it) } ?: namesOf(localBackup, localBackup)
        NearbyResult(false, changesBetween(local, after, names), done.changed, ask.profile)
    }

    // Lets go of what this profile agreed on with a device that was forgotten.
    fun forget(peerId: String) {
        quietly { FileSystem.SYSTEM.delete(basePath(peerId), mustExist = false) }
    }

    private suspend fun <T> locked(block: suspend () -> T): T =
        container.librarySync.lock.withLock { withContext(Dispatchers.IO) { block() } }

    // Writes the merge here, with the repos and the values of sources this device lacks when sources sync.
    private suspend fun write(merged: SyncState, local: SyncState, from: ImportedBackup?, parts: SyncParts): Int {
        val count = container.syncApply.apply(merged, local, from)
        if (parts.sources) {
            from?.extras?.let {
                container.restorer.restoreExtras(
                    BackupExtras(repos = it.repos, values = it.values),
                    withSettings = false,
                )
            }
        }
        return count
    }

    private suspend fun packed(parts: SyncParts) = packLibrary(container.backupWriter, parts.sources, parts.settings)

    // What syncs, from the same switches as the sync with a server. A TV has no lists, so it never takes them.
    private suspend fun partsHere(): SyncParts {
        val settings = container.settings
        return SyncParts(
            settings.flag(SettingKey.SyncProgress, true).first(),
            settings.flag(SettingKey.SyncShelves, true).first(),
            settings.flag(SettingKey.SyncSettings, true).first(),
            settings.flag(SettingKey.SyncSources, true).first(),
            settings.flag(SettingKey.SyncLists, true).first() && !isTvDevice(),
        )
    }

    private fun namesOf(one: ImportedBackup, two: ImportedBackup): Map<String, String> =
        (one.titles + two.titles).filter { it.sourceId != null }.associate { syncKey(it.sourceId!!, it.url) to it.name }

    private fun basePath(peerId: String) = "${container.databasePath}.nearby-$peerId.json".toPath()

    private fun readBase(peerId: String): NearbyBase? = runCatching {
        val path = basePath(peerId)
        if (!FileSystem.SYSTEM.exists(path)) return null
        BaseJson.decodeFromString(NearbyBase.serializer(), FileSystem.SYSTEM.read(path) { readUtf8() })
    }.getOrNull()

    private fun writeBase(peerId: String, base: NearbyBase) {
        val path = basePath(peerId)
        val temporary = "$path.tmp".toPath()
        FileSystem.SYSTEM.write(temporary) { writeUtf8(BaseJson.encodeToString(NearbyBase.serializer(), base)) }
        FileSystem.SYSTEM.atomicMove(temporary, path)
    }
}
