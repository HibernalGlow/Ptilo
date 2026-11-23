/*
 * Ptilo Cloud Sync Providers (WebDAV + GitHub Contents API + ZIP Backup)
 * Architecture inspired by cwuom/NeriPlayer (GPL-3.0): https://github.com/cwuom/NeriPlayer
 */
package org.ptilo.infrastructure.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class RemoteSyncPayload(
    val envelope: PtiloSyncEnvelope?,
    val revision: String?, // WebDAV ETag or GitHub blob SHA
    val exists: Boolean
)

internal object SyncCryptoUtil {
    fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isStrongEtag(etag: String?): Boolean {
        if (etag.isNullOrBlank()) return false
        val trimmed = etag.trim()
        return !trimmed.startsWith("W/", ignoreCase = true)
    }
}

/**
 * WebDAV 同步客户端（兼容 Nextcloud / 坚果云 Nutstore / Alist / OwnCloud）：
 * - 支持自动递归 MKCOL 创建目录
 * - 写入保护：优先使用强 ETag If-Match；对坚果云等弱 ETag 或无锁服务，改为比对远端清单 contentFingerprint
 */
class WebDavSyncClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val json = SyncCompression.compactJson
    private val gzipMediaType = "application/gzip".toMediaType()

    private fun resolveTargetUrl(baseUrl: String, remotePath: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanPath = remotePath.trim().ifBlank { "/Ptilo/ptilo-sync.json" }.let {
            if (it.startsWith("/")) it else "/$it"
        }
        return "$cleanBase$cleanPath"
    }

    private fun authHeader(credentials: PtiloSyncCredentials): String? {
        if (credentials.webDavUsername.isBlank() && credentials.webDavPassword.isBlank()) return null
        return Credentials.basic(credentials.webDavUsername, credentials.webDavPassword, Charsets.UTF_8)
    }

    suspend fun testConnection(baseUrl: String, credentials: PtiloSyncCredentials): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            require(cleanBase.startsWith("http://") || cleanBase.startsWith("https://")) {
                "WebDAV 地址必须以 https:// 或 http:// 开头"
            }
            val reqBuilder = Request.Builder()
                .url("$cleanBase/")
                .method("PROPFIND", ByteArray(0).toRequestBody(null))
                .header("Depth", "0")
            authHeader(credentials)?.let { reqBuilder.header("Authorization", it) }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code in listOf(200, 204, 207)) {
                    val warning = if (cleanBase.startsWith("http://")) "（警告：当前使用 HTTP 明文传输）" else ""
                    "WebDAV 连接成功 (HTTP ${resp.code})$warning"
                } else {
                    throw IOException("WebDAV 返回 HTTP ${resp.code}: ${resp.message}")
                }
            }
        }
    }

    private fun ensureParentDirs(baseUrl: String, remotePath: String, credentials: PtiloSyncCredentials) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val segments = remotePath.trim().trim('/').split('/').dropLast(1).filter { it.isNotBlank() }
        var current = cleanBase
        val auth = authHeader(credentials)
        for (seg in segments) {
            current = "$current/$seg"
            val req = Request.Builder()
                .url("$current/")
                .method("MKCOL", ByteArray(0).toRequestBody(null))
                .apply { if (auth != null) header("Authorization", auth) }
                .build()
            runCatching { httpClient.newCall(req).execute().close() }
        }
    }

    /** 以 PROPFIND Depth:0 复核目标是否真实存在，用于区分「父目录缺失」与真实错误。 */
    private fun remoteEntryExists(targetUrl: String, credentials: PtiloSyncCredentials): Boolean {
        val req = Request.Builder()
            .url(targetUrl)
            .method("PROPFIND", ByteArray(0).toRequestBody(null))
            .header("Depth", "0")
            .apply { authHeader(credentials)?.let { header("Authorization", it) } }
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { it.code == 207 }
        }.getOrDefault(false)
    }

    suspend fun pull(
        baseUrl: String,
        remotePath: String,
        credentials: PtiloSyncCredentials
    ): Result<RemoteSyncPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = resolveTargetUrl(baseUrl, remotePath)
            val req = Request.Builder()
                .url(targetUrl)
                .get()
                .apply { authHeader(credentials)?.let { header("Authorization", it) } }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                when (resp.code) {
                    404 -> RemoteSyncPayload(envelope = null, revision = null, exists = false)
                    // 坚果云等部分服务在父目录不存在时对 GET 返回 409 而非 404，
                    // 用 PROPFIND 复核，避免把真实的 409 冲突误判为「远端为空」而覆盖远端数据。
                    409 -> if (remoteEntryExists(targetUrl, credentials)) {
                        throw IOException("WebDAV 拉取失败 HTTP ${resp.code}: ${resp.message}")
                    } else {
                        RemoteSyncPayload(envelope = null, revision = null, exists = false)
                    }
                    in 200..299 -> {
                        val rawBytes = resp.body?.bytes() ?: ByteArray(0)
                        val env = if (rawBytes.isEmpty()) null else SyncCompression.decodeJsonMaybeGzip(
                            PtiloSyncEnvelope.serializer(),
                            rawBytes,
                            SyncCompression.MAX_ENVELOPE_CLEAR_BYTES
                        )
                        RemoteSyncPayload(
                            envelope = env,
                            revision = resp.header("ETag"),
                            exists = env != null
                        )
                    }
                    else -> throw IOException("WebDAV 拉取失败 HTTP ${resp.code}: ${resp.message}")
                }
            }
        }
    }

    suspend fun push(
        baseUrl: String,
        remotePath: String,
        credentials: PtiloSyncCredentials,
        envelope: PtiloSyncEnvelope,
        expectedEtag: String? = null
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            ensureParentDirs(baseUrl, remotePath, credentials)
            val targetUrl = resolveTargetUrl(baseUrl, remotePath)
            val rawWithoutFingerprint = json.encodeToString(PtiloSyncEnvelope.serializer(), envelope.copy(contentFingerprint = ""))
            val finalEnvelope = envelope.copy(contentFingerprint = SyncCryptoUtil.sha256Hex(rawWithoutFingerprint))
            val payload = SyncCompression.encodeJsonGzip(
                PtiloSyncEnvelope.serializer(),
                finalEnvelope,
                SyncCompression.MAX_ENVELOPE_CLEAR_BYTES
            )

            val isNutstore = baseUrl.contains("jianguoyun.com", ignoreCase = true)
            val req = Request.Builder()
                .url(targetUrl)
                .put(payload.toRequestBody(gzipMediaType))
                .apply {
                    authHeader(credentials)?.let { header("Authorization", it) }
                    if (!isNutstore && SyncCryptoUtil.isStrongEtag(expectedEtag)) {
                        header("If-Match", expectedEtag!!)
                    }
                }
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful || resp.code in listOf(200, 201, 204)) {
                    resp.header("ETag") ?: finalEnvelope.contentFingerprint
                } else if (resp.code == 412) {
                    throw IOException("远端文件已被其他设备更新 (HTTP 412)，请重新同步合并")
                } else {
                    throw IOException("WebDAV 上传失败 HTTP ${resp.code}: ${resp.message}")
                }
            }
        }
    }
}

/**
 * GitHub 仓库同步客户端（GitHub REST API v3 Contents Endpoint）：
 * - 支持 Token 校验、自动创建默认私有仓库、SHA 冲突检测与双向元数据同步
 */
class GitHubRepoSyncClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val json = SyncCompression.compactJson
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val apiRoot = "https://api.github.com"

    private fun baseRequest(url: String, token: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Ptilo-Sync-Client")
            .header("Authorization", "Bearer ${token.trim()}")

    suspend fun testConnection(repoFullName: String, token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(token.isNotBlank()) { "请先填写 GitHub Personal Access Token (repo 权限)" }
            val userReq = baseRequest("$apiRoot/user", token).get().build()
            val login = httpClient.newCall(userReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("GitHub Token 校验失败 HTTP ${resp.code}")
                json.parseToJsonElement(body).jsonObject["login"]?.jsonPrimitive?.content ?: "unknown"
            }
            if (repoFullName.isBlank()) {
                "GitHub Token 有效（@$login），可填写 owner/repo 或点击新建私有仓库"
            } else {
                val repoReq = baseRequest("$apiRoot/repos/${repoFullName.trim()}", token).get().build()
                httpClient.newCall(repoReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        "GitHub 连接成功（@$login · $repoFullName）"
                    } else if (resp.code == 404) {
                        "Token 有效（@$login），仓库 $repoFullName 尚未创建"
                    } else {
                        throw IOException("访问仓库失败 HTTP ${resp.code}")
                    }
                }
            }
        }
    }

    suspend fun createPrivateRepository(repoName: String, token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(token.isNotBlank()) { "请先填写 GitHub Token" }
            val cleanName = repoName.trim().substringAfterLast('/').ifBlank { "ptilo-sync-backup" }
            val payload = buildJsonObject {
                put("name", cleanName)
                put("description", "Ptilo cross-device metadata sync repository")
                put("private", true)
                put("auto_init", true)
            }.toString()
            val req = baseRequest("$apiRoot/user/repos", token)
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("创建私有仓库失败 HTTP ${resp.code}: ${body.take(160)}")
                json.parseToJsonElement(body).jsonObject["full_name"]?.jsonPrimitive?.content ?: cleanName
            }
        }
    }

    suspend fun pull(
        repoFullName: String,
        branch: String,
        filePath: String,
        token: String
    ): Result<RemoteSyncPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repoFullName.trim()
            val cleanPath = filePath.trim().trimStart('/').ifBlank { "ptilo-sync.json" }
            val cleanBranch = branch.trim().ifBlank { "main" }
            val url = "$apiRoot/repos/$cleanRepo/contents/$cleanPath?ref=$cleanBranch"
            val req = baseRequest(url, token).get().build()
            httpClient.newCall(req).execute().use { resp ->
                when (resp.code) {
                    404 -> RemoteSyncPayload(envelope = null, revision = null, exists = false)
                    in 200..299 -> {
                        val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        val sha = root["sha"]?.jsonPrimitive?.content
                        val encoded = root["content"]?.jsonPrimitive?.content.orEmpty().replace("\n", "").replace("\r", "")
                        val decodedBytes = Base64.getDecoder().decode(encoded)
                        val env = SyncCompression.decodeJsonMaybeGzip(
                            PtiloSyncEnvelope.serializer(),
                            decodedBytes,
                            SyncCompression.MAX_ENVELOPE_CLEAR_BYTES
                        )
                        RemoteSyncPayload(envelope = env, revision = sha, exists = true)
                    }
                    else -> throw IOException("GitHub 拉取失败 HTTP ${resp.code}: ${resp.message}")
                }
            }
        }
    }

    suspend fun push(
        repoFullName: String,
        branch: String,
        filePath: String,
        token: String,
        envelope: PtiloSyncEnvelope,
        expectedSha: String? = null
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repoFullName.trim()
            val cleanPath = filePath.trim().trimStart('/').ifBlank { "ptilo-sync.json" }
            val cleanBranch = branch.trim().ifBlank { "main" }
            val rawWithoutFingerprint = json.encodeToString(PtiloSyncEnvelope.serializer(), envelope.copy(contentFingerprint = ""))
            val finalEnvelope = envelope.copy(contentFingerprint = SyncCryptoUtil.sha256Hex(rawWithoutFingerprint))
            val compressed = SyncCompression.encodeJsonGzip(
                PtiloSyncEnvelope.serializer(),
                finalEnvelope,
                SyncCompression.MAX_ENVELOPE_CLEAR_BYTES
            )
            val b64 = Base64.getEncoder().encodeToString(compressed)

            val bodyJson = buildJsonObject {
                put("message", "chore(ptilo-sync): update metadata snapshot")
                put("content", b64)
                put("branch", cleanBranch)
                if (!expectedSha.isNullOrBlank()) put("sha", expectedSha)
            }.toString()

            val req = baseRequest("$apiRoot/repos/$cleanRepo/contents/$cleanPath", token)
                .put(bodyJson.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val root = json.parseToJsonElement(respBody).jsonObject
                    root["content"]?.jsonObject?.get("sha")?.jsonPrimitive?.content ?: finalEnvelope.contentFingerprint
                } else if (resp.code == 409) {
                    throw IOException("GitHub 分支存在并发更新冲突 (HTTP 409)，请重新执行合并同步")
                } else {
                    throw IOException("GitHub 上传失败 HTTP ${resp.code}: ${respBody.take(160)}")
                }
            }
        }
    }
}

/**
 * 本地 ZIP 打包导出与恢复引擎（对齐参考图「导出数据为 zip / 从 zip 文件恢复数据」）。
 */
object PtiloZipBackupEngine {
    private val json = SyncCompression.compactJson

    fun exportToZip(
        destZip: File,
        envelope: PtiloSyncEnvelope,
        downloadsDir: File? = null
    ): Result<File> = runCatching {
        destZip.parentFile?.mkdirs()
        ZipOutputStream(destZip.outputStream().buffered()).use { zos ->
            zos.setLevel(Deflater.BEST_COMPRESSION)
            val manifestBytes = json.encodeToString(PtiloSyncEnvelope.serializer(), envelope).toByteArray(Charsets.UTF_8)
            zos.putNextEntry(ZipEntry("ptilo-sync.json"))
            zos.write(manifestBytes)
            zos.closeEntry()

            if (downloadsDir != null && downloadsDir.exists() && downloadsDir.isDirectory) {
                downloadsDir.walkTopDown()
                    .filter { it.isFile }
                    .take(500)
                    .forEach { file ->
                        val relPath = file.relativeTo(downloadsDir).invariantSeparatorsPath
                        zos.putNextEntry(ZipEntry("downloads/$relPath"))
                        file.inputStream().buffered().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
            }
        }
        destZip
    }

    fun importFromZip(
        sourceZip: File,
        downloadsRestoreDir: File? = null
    ): Result<PtiloSyncEnvelope> = runCatching {
        var envelope: PtiloSyncEnvelope? = null
        ZipInputStream(sourceZip.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.replace('\\', '/')
                    if (name == "ptilo-sync.json") {
                        val content = zis.readBytes().toString(Charsets.UTF_8)
                        envelope = json.decodeFromString(PtiloSyncEnvelope.serializer(), content)
                    } else if (name.startsWith("downloads/") && downloadsRestoreDir != null && !name.contains("..")) {
                        val rel = name.removePrefix("downloads/")
                        val outFile = File(downloadsRestoreDir, rel)
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().buffered().use { zis.copyTo(it) }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        envelope ?: throw IOException("ZIP 压缩包中未找到 ptilo-sync.json")
    }
}
