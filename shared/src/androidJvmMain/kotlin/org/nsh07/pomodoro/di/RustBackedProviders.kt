package org.nsh07.pomodoro.di

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.AuthGateway
import org.ptilo.core.domain.BookmarkStateRepository
import org.ptilo.core.domain.BrowseHistoryEntry
import org.ptilo.core.domain.DownloadGateway
import org.ptilo.core.domain.FeedMediaFilterRepository
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.HistoryRepository
import org.ptilo.core.domain.KeepEntry
import org.ptilo.core.domain.KeepRepository
import org.ptilo.core.domain.MuteRepository
import org.ptilo.core.domain.MutedTag
import org.ptilo.core.domain.MutedUser
import org.ptilo.core.domain.MutedWork
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.WatchLaterEntry
import org.ptilo.core.domain.WatchLaterRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.storage.PtiloStorageProvider

/**
 * Rust-first storage provider wrapping [delegate]: routes Keep, WatchLater, Mute, History,
 * Account, Task, BookmarkState, FeedMediaFilter, and FeedProgress directly into the shared
 * Single-Rust engine (`libptilo_engine`), respecting strict mode (`strictRustNoFallback`)
 * and logging all fallbacks.
 */
class RustFirstPtiloStorageProvider(
    private val delegate: PtiloStorageProvider
) : PtiloStorageProvider by delegate {
    override val accountRepository: AccountRepository = RustAccountRepository(delegate.accountRepository)
    override val taskRepository: TaskRepository = RustTaskRepository(delegate.taskRepository)
    override val bookmarkStateRepository: BookmarkStateRepository = RustBookmarkStateRepository(delegate.bookmarkStateRepository)
    override val feedMediaFilterRepository: FeedMediaFilterRepository = RustFeedMediaFilterRepository(delegate.feedMediaFilterRepository)
    override val feedProgressRepository: FeedProgressRepository = RustFeedProgressRepository(delegate.feedProgressRepository)
    override val keepRepository: KeepRepository = RustKeepRepository(delegate.keepRepository)
    override val watchLaterRepository: WatchLaterRepository = RustWatchLaterRepository(delegate.watchLaterRepository)
    override val muteRepository: MuteRepository = RustMuteRepository(delegate.muteRepository)
    override val historyRepository: HistoryRepository = RustHistoryRepository(delegate.historyRepository)
}

private class RustKeepRepository(private val fallback: KeepRepository) : KeepRepository {
    private val keptIdsFlow = MutableStateFlow(
        if (PtiloRustEngineBridge.isAvailable) loadKeptIds() else emptySet()
    )

    private fun loadKeptIds(): Set<Long> {
        val data = PtiloRustEngineBridge.dispatchData("keep.list")?.takeUnless { it is JsonNull }?.jsonObject
            ?: return emptySet()
        return data["items"]?.jsonArray?.mapNotNull {
            it.jsonObject["artworkId"]?.jsonPrimitive?.longOrNull
                ?: it.jsonObject["artwork_id"]?.jsonPrimitive?.longOrNull
        }?.toSet().orEmpty()
    }

    private fun refreshFlow() {
        keptIdsFlow.value = loadKeptIds()
    }

    override fun addKeep(artworkId: Long, createdAt: Long): Boolean {
        val already = isKept(artworkId)
        PtiloRustEngineBridge.dispatchData("keep.add", buildJsonObject { put("artworkId", artworkId) })
            ?: return PtiloRustEngineBridge.fallbackOrThrow("keep.add", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.addKeep(artworkId, createdAt)
            }
        refreshFlow()
        return !already
    }

    override fun removeKeep(artworkId: Long): Boolean {
        val existed = isKept(artworkId)
        PtiloRustEngineBridge.dispatchData("keep.remove", buildJsonObject { put("artworkId", artworkId) })
            ?: return PtiloRustEngineBridge.fallbackOrThrow("keep.remove", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.removeKeep(artworkId)
            }
        refreshFlow()
        return existed
    }

    override fun toggleKeep(artworkId: Long, createdAt: Long): Boolean {
        val data = PtiloRustEngineBridge.dispatchData("keep.toggle", buildJsonObject { put("artworkId", artworkId) })
            ?.jsonObject ?: return PtiloRustEngineBridge.fallbackOrThrow("keep.toggle", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.toggleKeep(artworkId, createdAt)
        }
        refreshFlow()
        return data["kept"]?.jsonPrimitive?.content == "true"
    }

    override fun isKept(artworkId: Long): Boolean {
        val data = PtiloRustEngineBridge.dispatchData("keep.status", buildJsonObject { put("artworkId", artworkId) })
            ?.jsonObject ?: return PtiloRustEngineBridge.fallbackOrThrow("keep.status", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.isKept(artworkId)
        }
        return data["kept"]?.jsonPrimitive?.content == "true"
    }

    override fun getKeptArtworkIds(artworkIds: Collection<Long>): Set<Long> {
        val all = keptIdsFlow.value
        return artworkIds.filterTo(HashSet()) { it in all }
    }

    override fun listKeeps(limit: Int, offset: Int, ascending: Boolean): List<KeepEntry> {
        val data = PtiloRustEngineBridge.dispatchData("keep.list")?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow("keep.list", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.listKeeps(limit, offset, ascending)
            }
        val entries = data["items"]?.jsonArray?.mapNotNull { elem ->
            val obj = elem.jsonObject
            val id = obj["artworkId"]?.jsonPrimitive?.longOrNull
                ?: obj["artwork_id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val ts = obj["createdAt"]?.jsonPrimitive?.longOrNull
                ?: obj["created_at"]?.jsonPrimitive?.longOrNull ?: 0L
            KeepEntry(artworkId = id, createdAt = ts)
        }.orEmpty()
        val ordered = if (ascending) entries.sortedBy { it.createdAt } else entries.sortedByDescending { it.createdAt }
        return ordered.drop(offset).take(limit)
    }

    override fun countKeeps(): Int = keptIdsFlow.value.size
    override fun observeKeptArtworkIds(): Flow<Set<Long>> = keptIdsFlow.asStateFlow()
}

private class RustWatchLaterRepository(private val fallback: WatchLaterRepository) : WatchLaterRepository {
    override fun addWatchLater(entry: WatchLaterEntry) {
        PtiloRustEngineBridge.dispatchData("watch_later.add", buildJsonObject {
            put("workId", entry.workId)
            put("workType", entry.workType)
            put("title", entry.title)
            put("authorName", entry.authorName)
            put("coverUrl", entry.coverUrl)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow("watch_later.add", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.addWatchLater(entry)
        }
    }

    override fun removeWatchLater(workId: Long, workType: String): Boolean {
        PtiloRustEngineBridge.dispatchData("watch_later.remove", buildJsonObject {
            put("workId", workId)
            put("workType", workType)
        }) ?: return PtiloRustEngineBridge.fallbackOrThrow("watch_later.remove", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.removeWatchLater(workId, workType)
        }
        return true
    }

    override fun listWatchLater(limit: Int, offset: Int): List<WatchLaterEntry> {
        val arr = PtiloRustEngineBridge.dispatchData("watch_later.list")?.jsonArray
            ?: return PtiloRustEngineBridge.fallbackOrThrow("watch_later.list", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.listWatchLater(limit, offset)
            }
        return arr.drop(offset).take(limit).mapNotNull { elem ->
            val o = elem.jsonObject
            val id = o["workId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            WatchLaterEntry(
                workId = id,
                workType = o["workType"]?.jsonPrimitive?.content ?: "illust",
                title = o["title"]?.jsonPrimitive?.content ?: "",
                authorName = o["authorName"]?.jsonPrimitive?.content ?: "",
                coverUrl = o["coverUrl"]?.jsonPrimitive?.content ?: "",
                addedAt = o["addedAt"]?.jsonPrimitive?.longOrNull ?: 0L
            )
        }
    }

    override fun isWatchLater(workId: Long, workType: String): Boolean =
        listWatchLater(limit = 500).any { it.workId == workId && it.workType == workType }

    override fun clearAll() {
        listWatchLater(limit = 500).forEach { removeWatchLater(it.workId, it.workType) }
    }
}

private class RustMuteRepository(private val fallback: MuteRepository) : MuteRepository {
    override fun addMuteTag(tag: String) {
        PtiloRustEngineBridge.dispatchData("mute.tag.add", buildJsonObject { put("tag", tag) })
            ?: PtiloRustEngineBridge.fallbackOrThrow("mute.tag.add", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.addMuteTag(tag)
            }
    }

    override fun removeMuteTag(tag: String): Boolean {
        PtiloRustEngineBridge.dispatchData("mute.tag.remove", buildJsonObject { put("tag", tag) })
            ?: return PtiloRustEngineBridge.fallbackOrThrow("mute.tag.remove", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.removeMuteTag(tag)
            }
        return true
    }

    override fun getMutedTags(): List<MutedTag> {
        val resp = PtiloRustEngineBridge.dispatchData("mute.list")?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow("mute.list", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.getMutedTags()
            }
        return resp["tags"]?.jsonObject?.get("data")?.jsonArray?.mapNotNull {
            val name = it.jsonObject["tagName"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            MutedTag(tagName = name)
        }.orEmpty()
    }

    override fun isTagMuted(tag: String): Boolean = getMutedTags().any { it.tagName.equals(tag, ignoreCase = true) }

    override fun addMuteUser(userId: Long, userName: String) {
        PtiloRustEngineBridge.dispatchData("mute.user.add", buildJsonObject {
            put("userId", userId); put("userName", userName)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow("mute.user.add", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.addMuteUser(userId, userName)
        }
    }

    override fun removeMuteUser(userId: Long): Boolean {
        PtiloRustEngineBridge.dispatchData("mute.user.remove", buildJsonObject { put("userId", userId) })
            ?: return PtiloRustEngineBridge.fallbackOrThrow("mute.user.remove", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.removeMuteUser(userId)
            }
        return true
    }

    override fun getMutedUsers(): List<MutedUser> {
        val resp = PtiloRustEngineBridge.dispatchData("mute.list")?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow("mute.list", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.getMutedUsers()
            }
        return resp["users"]?.jsonObject?.get("data")?.jsonArray?.mapNotNull {
            val o = it.jsonObject
            val id = o["userId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            MutedUser(userId = id, userName = o["userName"]?.jsonPrimitive?.contentOrNull ?: "")
        }.orEmpty()
    }

    override fun isUserMuted(userId: Long): Boolean = getMutedUsers().any { it.userId == userId }

    override fun addMuteWork(workId: Long, workType: String, title: String) {
        PtiloRustEngineBridge.dispatchData("mute.work.add", buildJsonObject {
            put("workId", workId); put("workType", workType); put("title", title)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow("mute.work.add", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.addMuteWork(workId, workType, title)
        }
    }

    override fun removeMuteWork(workId: Long, workType: String): Boolean {
        PtiloRustEngineBridge.dispatchData("mute.work.remove", buildJsonObject {
            put("workId", workId); put("workType", workType)
        }) ?: return PtiloRustEngineBridge.fallbackOrThrow("mute.work.remove", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.removeMuteWork(workId, workType)
        }
        return true
    }

    override fun getMutedWorks(workType: String?): List<MutedWork> {
        val resp = PtiloRustEngineBridge.dispatchData("mute.list")?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow("mute.list", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.getMutedWorks(workType)
            }
        val all = resp["works"]?.jsonObject?.get("data")?.jsonArray?.mapNotNull {
            val o = it.jsonObject
            val id = o["workId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            MutedWork(
                workId = id,
                workType = o["workType"]?.jsonPrimitive?.contentOrNull ?: "illust",
                title = o["title"]?.jsonPrimitive?.contentOrNull ?: ""
            )
        }.orEmpty()
        return if (workType == null) all else all.filter { it.workType == workType }
    }

    override fun isWorkMuted(workId: Long, workType: String): Boolean =
        getMutedWorks(workType).any { it.workId == workId }
}

private class RustHistoryRepository(private val fallback: HistoryRepository) : HistoryRepository {
    override fun recordVisit(entry: BrowseHistoryEntry) {
        PtiloRustEngineBridge.dispatchData("history.add", buildJsonObject {
            put("workId", entry.workId)
            put("workType", entry.workType)
            put("title", entry.title)
            put("authorId", entry.authorId)
            put("authorName", entry.authorName)
            put("coverUrl", entry.coverUrl)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow("history.add", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.recordVisit(entry)
        }
    }

    override fun listRecent(limit: Int): List<BrowseHistoryEntry> {
        val arr = PtiloRustEngineBridge.dispatchData("history.list", buildJsonObject { put("limit", limit) })
            ?.jsonArray ?: return PtiloRustEngineBridge.fallbackOrThrow("history.list", PtiloRustEngineBridge.lastError ?: "rust returned null") {
            fallback.listRecent(limit)
        }
        return arr.mapNotNull { elem ->
            val o = elem.jsonObject
            val id = o["workId"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            BrowseHistoryEntry(
                workId = id,
                workType = o["workType"]?.jsonPrimitive?.contentOrNull ?: "illust",
                title = o["title"]?.jsonPrimitive?.contentOrNull ?: "",
                authorId = o["authorId"]?.jsonPrimitive?.longOrNull ?: 0L,
                authorName = o["authorName"]?.jsonPrimitive?.contentOrNull ?: "",
                coverUrl = o["coverUrl"]?.jsonPrimitive?.contentOrNull ?: "",
                visitedAt = o["visitedAt"]?.jsonPrimitive?.longOrNull ?: 0L
            )
        }
    }

    override fun clearAll() {
        PtiloRustEngineBridge.dispatchData("history.clear")
            ?: PtiloRustEngineBridge.fallbackOrThrow("history.clear", PtiloRustEngineBridge.lastError ?: "rust returned null") {
                fallback.clearAll()
            }
    }
}

class RustFirstAuthGateway(private val fallback: AuthGateway) : AuthGateway {
    override fun createPkceSession(): Pair<String, String> {
        val data = PtiloRustEngineBridge.dispatchData("auth.login_start")?.takeUnless { it is JsonNull }?.jsonObject
        val url = data?.get("loginUrl")?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull
        val verifier = data?.get("codeVerifier")?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull
        return if (!url.isNullOrBlank() && !verifier.isNullOrBlank()) {
            url to verifier
        } else {
            PtiloRustEngineBridge.fallbackOrThrow("auth.login_start", PtiloRustEngineBridge.lastError ?: "empty pkce payload") {
                fallback.createPkceSession()
            }
        }
    }

    override fun exchangeCode(settings: PtiloSettings, codeOrUrl: String, codeVerifier: String): Result<AccountSession> {
        val obj = PtiloRustEngineBridge.dispatchData("auth.login_complete", buildJsonObject {
            put("codeOrCallbackUrl", codeOrUrl)
            put("codeVerifier", codeVerifier)
        })?.takeUnless { it is JsonNull }?.jsonObject
        val session = obj?.let(::parseAuthSession)
        if (session != null && session.accessToken.isNotBlank()) {
            return Result.success(session)
        }
        return loginFailure("auth.login_complete") { fallback.exchangeCode(settings, codeOrUrl, codeVerifier) }
    }

    override fun refreshToken(settings: PtiloSettings, refreshToken: String): Result<AccountSession> {
        val obj = PtiloRustEngineBridge.dispatchData("auth.login_refresh_token", buildJsonObject {
            put("refreshToken", refreshToken)
        })?.takeUnless { it is JsonNull }?.jsonObject
        val session = obj?.let(::parseAuthSession)
        if (session != null && session.accessToken.isNotBlank()) {
            return Result.success(session)
        }
        return loginFailure("auth.login_refresh_token") { fallback.refreshToken(settings, refreshToken) }
    }

    private fun loginFailure(method: String, legacy: () -> Result<AccountSession>): Result<AccountSession> {
        val bridge = PtiloRustEngineBridge
        val reason = bridge.lastError ?: "Rust OAuth returned no usable session"
        if (bridge.strictRustNoFallback) {
            bridge.recordStrictBlock(method, reason)
            return Result.failure(IllegalStateException(reason))
        }
        return bridge.fallbackOrThrow(method, reason, legacy)
    }

    private fun parseAuthSession(o: JsonObject): AccountSession? {
        val uid = o["userId"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull ?: return null
        val access = o["accessToken"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull.orEmpty()
        val refresh = o["refreshToken"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull.orEmpty()
        if (uid <= 0L || access.isBlank()) return null
        return AccountSession(
            userId = uid,
            userName = o["userName"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull ?: "",
            userAccount = o["userAccount"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull ?: "",
            avatarUrl = o["avatarUrl"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull ?: "",
            accessToken = access,
            refreshToken = refresh,
            expiresAt = o["expiresAt"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull
                ?: (currentTimeMillis() + 3_600_000L),
            isPremium = o["isPremium"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull ?: false,
            isActive = o["isActive"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull ?: true,
            updatedAt = currentTimeMillis()
        )
    }
}

class RustFirstDownloadGateway(private val fallback: DownloadGateway) : DownloadGateway {
    override suspend fun findSharedAsset(
        source: String,
        workId: String,
        slot: String,
        preferredFormats: List<String>,
    ): String? {
        if (!PtiloRustEngineBridge.isAvailable) return null
        return withContext(Dispatchers.IO) {
            val data = PtiloRustEngineBridge.dispatchData("download.find_shared_asset", buildJsonObject {
                put("source", source)
                put("workId", workId)
                put("slot", slot)
                if (preferredFormats.isNotEmpty()) {
                    putJsonArray("preferredFormats") { preferredFormats.forEach { add(it) } }
                }
            })?.jsonObject
            data?.get("path")?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun registerSharedAsset(
        source: String,
        workId: String,
        slot: String,
        variant: String,
        kind: String,
        format: String,
        path: String,
        sourceUrl: String?,
    ) {
        if (!PtiloRustEngineBridge.isAvailable || path.isBlank()) return
        withContext(Dispatchers.IO) {
            PtiloRustEngineBridge.dispatchData("download.register_shared_asset", buildJsonObject {
                put("source", source)
                put("workId", workId)
                put("slot", slot)
                put("variant", variant)
                put("kind", kind)
                put("format", format)
                put("path", path)
                if (!sourceUrl.isNullOrBlank()) put("sourceUrl", sourceUrl)
            })
        }
    }

    override suspend fun findSharedIllustrationPage(illustId: Long, pageIndex: Int, url: String): String? {
        if (!PtiloRustEngineBridge.isAvailable) return null
        return withContext(Dispatchers.IO) {
            val data = PtiloRustEngineBridge.dispatchData("download.find_shared_page", buildJsonObject {
                put("illustId", illustId)
                put("pageIndex", pageIndex)
                put("mediaUrl", url)
            })?.jsonObject
            data?.get("path")?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }
    }

    override suspend fun registerSharedIllustrationPage(illustId: Long, pageIndex: Int, path: String) {
        if (!PtiloRustEngineBridge.isAvailable || path.isBlank()) return
        withContext(Dispatchers.IO) {
            PtiloRustEngineBridge.dispatchData("download.register_shared_page", buildJsonObject {
                put("illustId", illustId)
                put("pageIndex", pageIndex)
                put("path", path)
            })
        }
    }

    override suspend fun downloadFile(
        url: String,
        destPath: String,
        settings: PtiloSettings,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<Long> {
        if (!PtiloRustEngineBridge.isAvailable) {
            return PtiloRustEngineBridge.fallbackOrThrowSuspend("booru_download.execute_one", "engine not loaded") {
                fallback.downloadFile(url, destPath, settings, onProgress)
            }
        }
        val data = withContext(Dispatchers.IO) {
            PtiloRustEngineBridge.dispatchData("booru_download.execute_one", buildJsonObject {
                put("mediaUrl", url)
                put("destFilePath", destPath)
                put("referer", "https://www.pixiv.net/")
            })?.jsonObject
        }
        val downloaded = data?.get("downloadedBytes")?.jsonPrimitive?.longOrNull
        if (downloaded != null) {
            onProgress(downloaded, downloaded)
            return Result.success(downloaded)
        }
        return PtiloRustEngineBridge.fallbackOrThrowSuspend(
            "booru_download.execute_one",
            PtiloRustEngineBridge.lastError ?: "rust download returned null"
        ) {
            fallback.downloadFile(url, destPath, settings, onProgress)
        }
    }
}
