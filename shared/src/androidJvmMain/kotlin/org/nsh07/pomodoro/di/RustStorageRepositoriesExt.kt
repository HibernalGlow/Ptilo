package org.nsh07.pomodoro.di

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.contracts.DiagnosticItemDto
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.BookmarkStateRepository
import org.ptilo.core.domain.DownloadTask
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.FeedMediaFilter
import org.ptilo.core.domain.FeedMediaFilterRepository
import org.ptilo.core.domain.FeedMediaSurface
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.NetworkDiagnosticsGateway
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TaskRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.infrastructure.network.ImageUrlRewriter

internal class RustAccountRepository(private val fallback: AccountRepository) : AccountRepository {
    private data class AccountSnapshot(val revision: Long, val accounts: List<AccountSession>)
    private val snapshotLock = Any()
    private var snapshot: AccountSnapshot? = null

    override fun getActiveAccount(): AccountSession? =
        getAllAccounts().firstOrNull { it.isActive }

    override fun getAllAccounts(): List<AccountSession> {
        // Cache Rust results only. A Room fallback must not hide a later strict-mode failure.
        synchronized(snapshotLock) {
            val revision = PtiloRustEngineBridge.accountRevision
            snapshot?.takeIf { it.revision == revision }?.let { return it.accounts }
            readRustAccounts()?.let { accounts ->
                if (revision != null && revision == PtiloRustEngineBridge.accountRevision) {
                    snapshot = AccountSnapshot(revision, accounts)
                }
                return accounts
            }
        }
        return PtiloRustEngineBridge.fallbackOrThrow(
            "auth.list_full",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) { fallback.getAllAccounts() }
    }

    private fun readRustAccounts(): List<AccountSession>? {
        val arr = PtiloRustEngineBridge.dispatchData("auth.list_full") as? JsonArray ?: return null
        return arr.mapNotNull { elem ->
            val o = elem.jsonObject
            val uid = o.longOrNull("userId") ?: return@mapNotNull null
            AccountSession(
                userId = uid,
                userName = o.strOrNull("userName") ?: "",
                userAccount = o.strOrNull("userAccount") ?: "",
                avatarUrl = o.strOrNull("avatarUrl") ?: "",
                accessToken = o.strOrNull("accessToken") ?: "",
                refreshToken = o.strOrNull("refreshToken") ?: "",
                expiresAt = o.longOrNull("expiresAt") ?: 0L,
                isPremium = o.boolOrNull("isPremium") ?: false,
                isActive = o.boolOrNull("isActive") ?: false,
                updatedAt = o.longOrNull("updatedAt") ?: 0L
            )
        }
    }

    override fun saveAndActivate(account: AccountSession) {
        PtiloRustEngineBridge.dispatchData("auth.save_session", buildJsonObject {
            put("userId", account.userId)
            put("userName", account.userName)
            put("userAccount", account.userAccount)
            put("avatarUrl", account.avatarUrl)
            put("accessToken", account.accessToken)
            put("refreshToken", account.refreshToken)
            put("isPremium", account.isPremium)
            put("expiresAt", account.expiresAt)
            put("updatedAt", account.updatedAt)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow(
            "auth.save_session",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.saveAndActivate(account)
        }
    }

    override fun switchAccount(userId: Long): Boolean {
        val resp = PtiloRustEngineBridge.dispatch("auth.switch", buildJsonObject { put("userId", userId) })
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "auth.switch",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.switchAccount(userId)
            }
        if (resp["ok"]?.jsonPrimitive?.contentOrNull == "true") {
            return resp["data"]?.takeUnless { it is JsonNull }?.jsonObject?.boolOrNull("switched") ?: true
        }
        val errText = resp["error"]?.toString().orEmpty()
        if (errText.contains("not found", ignoreCase = true)) {
            return false
        }
        return PtiloRustEngineBridge.fallbackOrThrow("auth.switch", errText.ifBlank { "rust switch failed" }) {
            fallback.switchAccount(userId)
        }
    }

    override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {
        PtiloRustEngineBridge.dispatchData("auth.update_tokens", buildJsonObject {
            put("userId", userId)
            put("accessToken", accessToken)
            put("refreshToken", refreshToken)
            put("expiresAt", expiresAt)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow(
            "auth.update_tokens",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.updateTokens(userId, accessToken, refreshToken, expiresAt)
        }
    }

    override fun removeAccount(userId: Long): Boolean {
        val data = PtiloRustEngineBridge.dispatchData("auth.remove", buildJsonObject { put("userId", userId) })
            ?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "auth.remove",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.removeAccount(userId)
            }
        return data.boolOrNull("removed") ?: false
    }
}

internal class RustTaskRepository(private val fallback: TaskRepository) : TaskRepository {
    override fun saveTask(task: DownloadTask) {
        PtiloRustEngineBridge.dispatchData("task.save", buildJsonObject {
            put("taskId", task.taskId)
            put("workId", task.workId)
            put("title", task.title)
            put("authorName", task.authorName)
            put("workType", task.workType)
            put("sourceUrl", task.sourceUrl)
            put("destFilePath", task.destFilePath)
            put("format", task.format)
            put("downloadedBytes", task.downloadedBytes)
            put("totalBytes", task.totalBytes)
            put("state", task.state.name)
            task.errorMessage?.let { put("errorMessage", it) }
            put("createdAt", task.createdAt)
            task.completedAt?.let { put("completedAt", it) }
        }) ?: PtiloRustEngineBridge.fallbackOrThrow(
            "task.save",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.saveTask(task)
        }
    }

    override fun getTask(taskId: String): DownloadTask? {
        val data = PtiloRustEngineBridge.dispatchData("task.get", buildJsonObject { put("taskId", taskId) })
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "task.get",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.getTask(taskId)
            }
        if (data is JsonNull) return null
        return parseDownloadTask(data.jsonObject)
    }

    override fun listTasks(limit: Int, offset: Int): List<DownloadTask> {
        val arr = PtiloRustEngineBridge.dispatchData("task.list", buildJsonObject {
            put("limit", limit)
            put("offset", offset)
        })?.jsonArray ?: return PtiloRustEngineBridge.fallbackOrThrow(
            "task.list",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.listTasks(limit, offset)
        }
        return arr.mapNotNull { parseDownloadTask(it.jsonObject) }
    }

    override fun deleteTask(taskId: String): Boolean {
        val data = PtiloRustEngineBridge.dispatchData("task.delete", buildJsonObject { put("taskId", taskId) })
            ?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "task.delete",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.deleteTask(taskId)
            }
        return data.boolOrNull("deleted") ?: false
    }

    private fun parseDownloadTask(o: JsonObject): DownloadTask? {
        val tid = o.strOrNull("taskId") ?: return null
        val stateRaw = o.strOrNull("state") ?: "QUEUED"
        val state = DownloadTaskState.entries.firstOrNull { it.name == stateRaw } ?: DownloadTaskState.QUEUED
        return DownloadTask(
            taskId = tid,
            workId = o.longOrNull("workId") ?: 0L,
            title = o.strOrNull("title") ?: "",
            authorName = o.strOrNull("authorName") ?: "",
            workType = o.strOrNull("workType") ?: "illust",
            sourceUrl = o.strOrNull("sourceUrl") ?: "",
            destFilePath = o.strOrNull("destFilePath") ?: "",
            format = o.strOrNull("format") ?: "jpg",
            downloadedBytes = o.longOrNull("downloadedBytes") ?: 0L,
            totalBytes = o.longOrNull("totalBytes") ?: 0L,
            state = state,
            errorMessage = o.strOrNull("errorMessage"),
            createdAt = o.longOrNull("createdAt") ?: 0L,
            completedAt = o.longOrNull("completedAt")
        )
    }
}

internal class RustBookmarkStateRepository(
    private val fallback: BookmarkStateRepository
) : BookmarkStateRepository {
    override fun get(accountId: Long, illustId: Long): Boolean? {
        val obj = PtiloRustEngineBridge.dispatchData("bookmark_state.get", buildJsonObject {
            put("accountId", accountId)
            put("illustId", illustId)
        })?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "bookmark_state.get",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.get(accountId, illustId)
            }
        return obj.boolOrNull("bookmarked")
    }

    override fun list(accountId: Long): Map<Long, Boolean> {
        val obj = PtiloRustEngineBridge.dispatchData("bookmark_state.list", buildJsonObject {
            put("accountId", accountId)
        })?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "bookmark_state.list",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.list(accountId)
            }
        val out = LinkedHashMap<Long, Boolean>(obj.size)
        for ((k, v) in obj) {
            val id = k.toLongOrNull() ?: continue
            val bm = v.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull ?: continue
            out[id] = bm
        }
        return out
    }

    override fun set(accountId: Long, illustId: Long, bookmarked: Boolean) {
        PtiloRustEngineBridge.dispatchData("bookmark_state.set", buildJsonObject {
            put("accountId", accountId)
            put("illustId", illustId)
            put("bookmarked", bookmarked)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow(
            "bookmark_state.set",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.set(accountId, illustId, bookmarked)
        }
    }

    override fun remove(accountId: Long, illustId: Long): Boolean {
        val obj = PtiloRustEngineBridge.dispatchData("bookmark_state.remove", buildJsonObject {
            put("accountId", accountId)
            put("illustId", illustId)
        })?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "bookmark_state.remove",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.remove(accountId, illustId)
            }
        return obj.boolOrNull("removed") ?: false
    }

    override fun clearAccount(accountId: Long) {
        PtiloRustEngineBridge.dispatchData("bookmark_state.clear_account", buildJsonObject {
            put("accountId", accountId)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow(
            "bookmark_state.clear_account",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.clearAccount(accountId)
        }
    }
}

internal class RustFeedMediaFilterRepository(
    private val fallback: FeedMediaFilterRepository
) : FeedMediaFilterRepository {
    override fun load(surface: FeedMediaSurface): FeedMediaFilter {
        val obj = PtiloRustEngineBridge.dispatchData("feed_filter.get", buildJsonObject {
            put("surface", surface.key)
        })?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrow(
                "feed_filter.get",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.load(surface)
            }
        val stored = obj.strOrNull("filter")
        return FeedMediaFilter.entries.firstOrNull { it.name == stored && surface.accepts(it) }
            ?: surface.defaultFilter
    }

    override fun save(surface: FeedMediaSurface, filter: FeedMediaFilter) {
        if (!surface.accepts(filter)) return
        PtiloRustEngineBridge.dispatchData("feed_filter.set", buildJsonObject {
            put("surface", surface.key)
            put("filter", filter.name)
        }) ?: PtiloRustEngineBridge.fallbackOrThrow(
            "feed_filter.set",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.save(surface, filter)
        }
    }
}

internal class RustFeedProgressRepository(
    private val fallback: FeedProgressRepository
) : FeedProgressRepository {
    private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val changes = MutableSharedFlow<Long>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    override val feedProgressChanges: Flow<Long> = changes.asSharedFlow()

    override suspend fun getCheckpoint(accountId: Long, streamKey: String): FeedProgressCheckpoint? {
        val obj = PtiloRustEngineBridge.dispatchData("feed_progress.get", buildJsonObject {
            put("accountId", accountId)
            put("streamKey", streamKey)
            put("nowMs", currentTimeMillis())
        })?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrowSuspend(
                "feed_progress.get",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.getCheckpoint(accountId, streamKey)
            }
        val payloadJson = obj.strOrNull("payloadJson") ?: return null
        return runCatching { codec.decodeFromString(FeedProgressCheckpoint.serializer(), payloadJson) }.getOrNull()
    }

    override suspend fun saveCheckpoint(accountId: Long, checkpoint: FeedProgressCheckpoint) {
        val payloadJson = codec.encodeToString(FeedProgressCheckpoint.serializer(), checkpoint)
        val obj = PtiloRustEngineBridge.dispatchData("feed_progress.save", buildJsonObject {
            put("accountId", accountId)
            put("streamKey", checkpoint.streamKey)
            put("payloadJson", payloadJson)
            put("updatedAt", checkpoint.updatedAt)
            put("nowMs", currentTimeMillis())
        })?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrowSuspend(
                "feed_progress.save",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.saveCheckpoint(accountId, checkpoint)
            }
        if (obj.boolOrNull("saved") == true) {
            changes.tryEmit(accountId)
        }
    }

    override suspend fun deleteCheckpoint(accountId: Long, streamKey: String, deletedAt: Long) {
        PtiloRustEngineBridge.dispatchData("feed_progress.delete", buildJsonObject {
            put("accountId", accountId)
            put("streamKey", streamKey)
            put("deletedAt", deletedAt)
        }) ?: return PtiloRustEngineBridge.fallbackOrThrowSuspend(
            "feed_progress.delete",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.deleteCheckpoint(accountId, streamKey, deletedAt)
        }
        changes.tryEmit(accountId)
    }

    override suspend fun clearAllCheckpoints(accountId: Long, deletedAt: Long) {
        PtiloRustEngineBridge.dispatchData("feed_progress.clear", buildJsonObject {
            put("accountId", accountId)
            put("deletedAt", deletedAt)
        }) ?: return PtiloRustEngineBridge.fallbackOrThrowSuspend(
            "feed_progress.clear",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.clearAllCheckpoints(accountId, deletedAt)
        }
        changes.tryEmit(accountId)
    }

    override suspend fun getAllCheckpoints(accountId: Long): List<FeedProgressCheckpoint> {
        val arr = PtiloRustEngineBridge.dispatchData("feed_progress.list", buildJsonObject {
            put("accountId", accountId)
            put("nowMs", currentTimeMillis())
        })?.jsonArray ?: return PtiloRustEngineBridge.fallbackOrThrowSuspend(
            "feed_progress.list",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.getAllCheckpoints(accountId)
        }
        return arr.mapNotNull { elem ->
            val raw = elem.jsonObject.strOrNull("payloadJson") ?: return@mapNotNull null
            runCatching { codec.decodeFromString(FeedProgressCheckpoint.serializer(), raw) }.getOrNull()
        }
    }

    override suspend fun getSyncArchive(accountId: Long): FeedProgressSyncArchive {
        val obj = PtiloRustEngineBridge.dispatchData("feed_progress.archive", buildJsonObject {
            put("accountId", accountId)
            put("nowMs", currentTimeMillis())
        })?.takeUnless { it is JsonNull }?.jsonObject
            ?: return PtiloRustEngineBridge.fallbackOrThrowSuspend(
                "feed_progress.archive",
                PtiloRustEngineBridge.lastError ?: "rust returned null"
            ) {
                fallback.getSyncArchive(accountId)
            }
        val cpMap = LinkedHashMap<String, FeedProgressCheckpoint>()
        obj["checkpoints"]?.takeUnless { it is JsonNull }?.jsonArray?.forEach { elem ->
            val row = elem.jsonObject
            val raw = row.strOrNull("payloadJson") ?: return@forEach
            val cp = runCatching { codec.decodeFromString(FeedProgressCheckpoint.serializer(), raw) }.getOrNull()
                ?: return@forEach
            cpMap[cp.streamKey] = cp
        }
        val tbMap = LinkedHashMap<String, Long>()
        obj["tombstones"]?.takeUnless { it is JsonNull }?.jsonObject?.forEach { (k, v) ->
            val delAt = v.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull ?: return@forEach
            tbMap[k] = delAt
        }
        return FeedProgressSyncArchive(
            version = obj.intOrNull("version") ?: 1,
            checkpoints = cpMap,
            tombstones = tbMap
        )
    }

    override suspend fun mergeSyncArchive(
        accountId: Long,
        remote: FeedProgressSyncArchive,
        now: Long
    ): FeedProgressSyncArchive {
        if (!PtiloRustEngineBridge.isAvailable) {
            return PtiloRustEngineBridge.fallbackOrThrowSuspend("feed_progress.replace_archive", "engine not loaded") {
                fallback.mergeSyncArchive(accountId, remote, now)
            }
        }
        val local = getSyncArchive(accountId)
        val merged = local.merge(remote, now)
        val checkpointsJson = buildJsonArray {
            for (cp in merged.checkpoints.values) {
                add(buildJsonObject {
                    put("streamKey", cp.streamKey)
                    put("payloadJson", codec.encodeToString(FeedProgressCheckpoint.serializer(), cp))
                    put("updatedAt", cp.updatedAt)
                })
            }
        }
        val tombstonesJson = buildJsonObject {
            for ((k, delAt) in merged.tombstones) {
                put(k, delAt)
            }
        }
        PtiloRustEngineBridge.dispatchData("feed_progress.replace_archive", buildJsonObject {
            put("accountId", accountId)
            put("nowMs", now)
            put("checkpoints", checkpointsJson)
            put("tombstones", tombstonesJson)
        }) ?: return PtiloRustEngineBridge.fallbackOrThrowSuspend(
            "feed_progress.replace_archive",
            PtiloRustEngineBridge.lastError ?: "rust returned null"
        ) {
            fallback.mergeSyncArchive(accountId, remote, now)
        }
        changes.tryEmit(accountId)
        return merged
    }
}

class RustFirstNetworkDiagnosticsGateway(
    private val fallback: NetworkDiagnosticsGateway
) : NetworkDiagnosticsGateway {
    override suspend fun runDiagnostics(settings: PtiloSettings): DiagnosticReportDto = withContext(Dispatchers.IO) {
        if (!PtiloRustEngineBridge.isAvailable) {
            return@withContext PtiloRustEngineBridge.fallbackOrThrowSuspend("network.diagnose", "engine not loaded") {
                fallback.runDiagnostics(settings)
            }
        }
        val params = buildJsonObject {
            put("imageHostDisplayName", settings.imageHostMode.displayName)
            put("imageHostUrl", resolveImageHostProbeUrl(settings))
            when (settings.desktopProxyType) {
                ProxyType.DIRECT -> put("noProxy", true)
                ProxyType.HTTP -> {
                    val host = settings.desktopProxyHost.trim()
                    if (host.isNotEmpty() && settings.desktopProxyPort > 0) {
                        put("proxyUrl", "http://$host:${settings.desktopProxyPort}")
                    }
                }
                else -> Unit
            }
        }
        val obj = PtiloRustEngineBridge.dispatchData("network.diagnose", params)
            ?.takeUnless { it is JsonNull }?.jsonObject
        val items = obj?.get("items")?.takeUnless { it is JsonNull }?.jsonArray?.mapNotNull { elem ->
            val o = elem.jsonObject
            val name = o.strOrNull("name") ?: return@mapNotNull null
            DiagnosticItemDto(
                name = name,
                targetUrl = o.strOrNull("targetUrl") ?: "",
                success = o.boolOrNull("success") ?: false,
                latencyMs = o.longOrNull("latencyMs") ?: 0L,
                httpStatus = o.intOrNull("httpStatus"),
                message = o.strOrNull("message") ?: ""
            )
        }.orEmpty()
        if (items.isNotEmpty()) {
            val allOk = obj?.boolOrNull("allSuccess") ?: items.all { it.success }
            return@withContext DiagnosticReportDto(allSuccess = allOk, items = items)
        }
        PtiloRustEngineBridge.fallbackOrThrowSuspend(
            "network.diagnose",
            PtiloRustEngineBridge.lastError ?: "rust diagnostics returned null"
        ) {
            fallback.runDiagnostics(settings)
        }
    }

    private fun resolveImageHostProbeUrl(settings: PtiloSettings): String =
        ImageUrlRewriter.rewrite("https://i.pximg.net/", settings.imageHostMode, settings.customImageHost)
}

private fun JsonObject.strOrNull(key: String): String? =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.contentOrNull

private fun JsonObject.longOrNull(key: String): Long? =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull

private fun JsonObject.intOrNull(key: String): Int? =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull

private fun JsonObject.boolOrNull(key: String): Boolean? =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull
