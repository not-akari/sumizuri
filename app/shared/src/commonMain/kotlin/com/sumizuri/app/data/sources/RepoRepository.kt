package com.sumizuri.app.data.sources

import com.sumizuri.app.data.db.AppDatabase
import com.sumizuri.app.data.db.repo.RepoEntity
import com.sumizuri.app.data.model.Repo
import com.sumizuri.app.data.settings.SettingKey
import com.sumizuri.app.data.settings.SettingsRepository
import com.sumizuri.app.data.text.nowMillis
import com.sumizuri.app.source.SourceResult
import com.sumizuri.app.source.repo.RepoClient
import com.sumizuri.app.source.repo.repoAddressOf
import com.sumizuri.app.source.repo.sameRepo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// The official repo, with the connectors for servers a person runs themselves. It holds no content.
const val OfficialRepoUrl = "https://raw.githubusercontent.com/Sumizuri/sources/main"

// Where the official repo was before it moved to the organization. Apps that added it there keep that address, which still works.
private const val OldOfficialRepoUrl = "https://raw.githubusercontent.com/not-akari/sumizuri-sources/main"

fun isOfficialRepo(url: String): Boolean = sameRepo(url, OfficialRepoUrl) || sameRepo(url, OldOfficialRepoUrl)

// The repos the user added, and the official one, which is added once.
class RepoRepository(private val db: AppDatabase, private val client: RepoClient) {
    val repos: Flow<List<Repo>> = db.repos().observeAll().map { rows -> rows.map { Repo(it.url, it.name) } }

    // Reads the repo's index to check it, and keeps the repo under the name the index gives. Gives the problem when it fails.
    suspend fun add(address: String): RepoProblem? {
        val url = repoAddressOf(address) ?: return RepoProblem.NotAnAddress
        // The same repo written another way is not added twice.
        repos.first().firstOrNull { sameRepo(it.url, url) }?.let { return RepoProblem.AlreadyAdded(it.name) }
        return when (val result = client.fetchIndex(url)) {
            is SourceResult.Err -> RepoProblem.Detail(result.error.message)

            is SourceResult.Ok -> {
                db.repos().put(RepoEntity(url, result.value.name.ifBlank { url }, nowMillis()))
                null
            }
        }
    }

    // Adds the official repo the first time it can be reached. Once it is in, removing it keeps it removed.
    suspend fun addOfficialOnce(settings: SettingsRepository) {
        if (settings.flag(SettingKey.OfficialRepoAdded, false).first()) return
        val problem = add(OfficialRepoUrl)
        if (problem == null || problem is RepoProblem.AlreadyAdded) settings.setFlag(SettingKey.OfficialRepoAdded, true)
    }

    // Removing a repo leaves the sources that were installed from it where they are.
    suspend fun remove(url: String) = db.repos().delete(url)
}

// Why a repo was not added: the text is not a web address, the repo is there already, or what went wrong when its index was read.
sealed interface RepoProblem {
    data object NotAnAddress : RepoProblem
    data class AlreadyAdded(val name: String) : RepoProblem
    data class Detail(val text: String) : RepoProblem
}
