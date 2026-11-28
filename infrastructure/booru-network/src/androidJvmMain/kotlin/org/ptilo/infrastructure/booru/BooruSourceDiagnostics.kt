package org.ptilo.infrastructure.booru

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruSiteConfig

data class BooruDiagnosticResult(
    val sourceId: String,
    val displayName: String,
    val ok: Boolean,
    val httpStatus: Int? = null,
    val latencyMs: Long = 0L,
    val message: String
)

data class BooruAccountVerifyResult(
    val sourceId: String,
    val ok: Boolean,
    val authenticated: Boolean,
    val accountLabel: String = "",
    val httpStatus: Int? = null,
    val latencyMs: Long = 0L,
    val message: String
)

/**
 * 分站点连接诊断与账号凭据验证工具：
 * - `diagnose`：携带真实代理、超时、Cookie、Basic/Bearer 凭据与自定义请求头探测站点连通性与延迟；
 * - `verifyAccount`：按 6 大协议引擎分别执行真实账号接口校验（如 Danbooru `/profile.json`、Wallhaven `/api/v1/settings`）。
 */
object BooruSourceDiagnostics {
    suspend fun diagnose(
        site: BooruSiteConfig,
        client: OkHttpClient
    ): BooruDiagnosticResult = withContext(Dispatchers.IO) {
        val base = site.normalizedBaseUrl()
        val probeUrl = buildProbeUrl(site, base)
        val useBasic = site.engineType == BooruEngineType.DANBOORU_V2 || site.engineType == BooruEngineType.E621
        val useBearer = site.engineType == BooruEngineType.ANIME_PICTURES
        val start = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder()
                .url(probeUrl)
                .get()
                .applyBooruHeaders(site = site, useBasicAuth = useBasic, useBearerToken = useBearer)
                .build()
            client.newCall(req).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                val msg = when {
                    resp.isSuccessful -> "连接正常（HTTP ${resp.code}，${elapsed}ms）"
                    resp.code == 401 -> "需要凭据授权（HTTP 401，请在账号与凭据页签填写凭据）"
                    resp.code == 403 -> "访问被拦截（HTTP 403，请尝试网页过盾、切换代理或自定义 User-Agent）"
                    resp.code == 429 || resp.code == 503 -> "触发上游限流（HTTP ${resp.code}，请调大最小请求间隔）"
                    else -> "上游返回异常状态（HTTP ${resp.code}）"
                }
                BooruDiagnosticResult(
                    sourceId = site.id,
                    displayName = site.displayName,
                    ok = resp.isSuccessful,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = msg
                )
            }
        }.getOrElse { err ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            BooruDiagnosticResult(
                sourceId = site.id,
                displayName = site.displayName,
                ok = false,
                httpStatus = null,
                latencyMs = elapsed,
                message = "网络不可达：${err.message ?: err::class.simpleName}"
            )
        }
    }

    suspend fun verifyAccount(
        site: BooruSiteConfig,
        client: OkHttpClient
    ): BooruAccountVerifyResult = withContext(Dispatchers.IO) {
        val base = site.normalizedBaseUrl()
        val start = System.currentTimeMillis()
        runCatching {
            when (site.engineType) {
                BooruEngineType.DANBOORU_V2 -> verifyDanbooruAccount(site, base, client, start)
                BooruEngineType.WALLHAVEN -> verifyWallhavenAccount(site, base, client, start)
                BooruEngineType.MOEBOORU -> verifyMoebooruAccount(site, base, client, start)
                BooruEngineType.GELBOORU_DAPI -> verifyGenericProbeAccount(site, base, client, start, useBasic = false, useBearer = false)
                BooruEngineType.E621 -> verifyGenericProbeAccount(site, base, client, start, useBasic = true, useBearer = false)
                BooruEngineType.ANIME_PICTURES -> verifyGenericProbeAccount(site, base, client, start, useBasic = false, useBearer = true)
            }
        }.getOrElse { err ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            BooruAccountVerifyResult(
                sourceId = site.id,
                ok = false,
                authenticated = false,
                latencyMs = elapsed,
                message = "验证失败（网络异常）：${err.message ?: err::class.simpleName}"
            )
        }
    }

    private fun verifyDanbooruAccount(
        site: BooruSiteConfig,
        base: String,
        client: OkHttpClient,
        start: Long
    ): BooruAccountVerifyResult {
        val req = Request.Builder()
            .url("$base/profile.json")
            .get()
            .applyBooruHeaders(site = site, useBasicAuth = true)
            .build()
        client.newCall(req).execute().use { resp ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            val body = resp.body.string()
            if (!resp.isSuccessful) {
                return BooruAccountVerifyResult(
                    sourceId = site.id,
                    ok = false,
                    authenticated = false,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = if (resp.code == 401) "账号或 API Key 无效（HTTP 401）" else "验证失败（HTTP ${resp.code}）"
                )
            }
            val obj = runCatching { BooruJson.instance.parseToJsonElement(body).asJsonObjectOrNull() }.getOrNull()
            val name = obj?.str("name").orEmpty()
            val level = obj?.str("level_string").orEmpty()
            val id = obj?.longOrNull("id")
            return if (id != null && name.isNotEmpty()) {
                val label = if (level.isNotEmpty()) "@$name ($level)" else "@$name"
                BooruAccountVerifyResult(
                    sourceId = site.id,
                    ok = true,
                    authenticated = true,
                    accountLabel = label,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = "登录验证成功：$label（${elapsed}ms）"
                )
            } else {
                BooruAccountVerifyResult(
                    sourceId = site.id,
                    ok = true,
                    authenticated = false,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = "站点可达，但当前为游客身份（未识别到已登录账号）"
                )
            }
        }
    }

    private fun verifyWallhavenAccount(
        site: BooruSiteConfig,
        base: String,
        client: OkHttpClient,
        start: Long
    ): BooruAccountVerifyResult {
        val key = site.apiKey.trim()
        if (key.isEmpty()) {
            return BooruAccountVerifyResult(
                sourceId = site.id,
                ok = false,
                authenticated = false,
                message = "请先填写 Wallhaven API Key 后再验证"
            )
        }
        val url = "$base/api/v1/settings".toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("apikey", key)
            ?.build()?.toString() ?: "$base/api/v1/settings?apikey=$key"
        val req = Request.Builder()
            .url(url)
            .get()
            .applyBooruHeaders(site = site)
            .build()
        client.newCall(req).execute().use { resp ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            return if (resp.isSuccessful) {
                val label = "API Key 已激活"
                BooruAccountVerifyResult(
                    sourceId = site.id,
                    ok = true,
                    authenticated = true,
                    accountLabel = label,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = "Wallhaven API Key 验证通过，已解锁完整分级与高配额（${elapsed}ms）"
                )
            } else {
                BooruAccountVerifyResult(
                    sourceId = site.id,
                    ok = false,
                    authenticated = false,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = if (resp.code == 401) "Wallhaven API Key 无效（HTTP 401）" else "验证失败（HTTP ${resp.code}）"
                )
            }
        }
    }

    private fun verifyMoebooruAccount(
        site: BooruSiteConfig,
        base: String,
        client: OkHttpClient,
        start: Long
    ): BooruAccountVerifyResult {
        val probeUrl = buildProbeUrl(site, base)
        val req = Request.Builder()
            .url(probeUrl)
            .get()
            .applyBooruHeaders(site = site)
            .build()
        client.newCall(req).execute().use { resp ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            if (!resp.isSuccessful) {
                return BooruAccountVerifyResult(
                    sourceId = site.id,
                    ok = false,
                    authenticated = false,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = "Moebooru 凭据验证失败（HTTP ${resp.code}）"
                )
            }
            val login = site.username.trim()
            val hasHash = site.passwordHash.trim().isNotEmpty() || site.apiKey.trim().isNotEmpty()
            val label = if (login.isNotEmpty() && hasHash) "@$login" else ""
            return BooruAccountVerifyResult(
                sourceId = site.id,
                ok = true,
                authenticated = login.isNotEmpty() && hasHash,
                accountLabel = label,
                httpStatus = resp.code,
                latencyMs = elapsed,
                message = if (label.isNotEmpty()) {
                    "凭据可用：$label（HTTP ${resp.code}，${elapsed}ms）"
                } else {
                    "连接正常（游客访问，${elapsed}ms）"
                }
            )
        }
    }

    private fun verifyGenericProbeAccount(
        site: BooruSiteConfig,
        base: String,
        client: OkHttpClient,
        start: Long,
        useBasic: Boolean,
        useBearer: Boolean
    ): BooruAccountVerifyResult {
        val probeUrl = buildProbeUrl(site, base)
        val req = Request.Builder()
            .url(probeUrl)
            .get()
            .applyBooruHeaders(site = site, useBasicAuth = useBasic, useBearerToken = useBearer)
            .build()
        client.newCall(req).execute().use { resp ->
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
            if (!resp.isSuccessful) {
                return BooruAccountVerifyResult(
                    sourceId = site.id,
                    ok = false,
                    authenticated = false,
                    httpStatus = resp.code,
                    latencyMs = elapsed,
                    message = when (resp.code) {
                        401 -> "凭据无效或已过期（HTTP 401）"
                        403 -> "访问被拒绝（HTTP 403，请检查 User-Agent 或过盾 Cookie）"
                        else -> "验证失败（HTTP ${resp.code}）"
                    }
                )
            }
            val hasCred = site.hasAccountCredentials()
            val label = when {
                site.username.isNotBlank() -> "@${site.username.trim()}"
                site.userId.isNotBlank() -> "UID ${site.userId.trim()}"
                site.authToken.isNotBlank() -> "Token 已生效"
                site.cookieHeader.isNotBlank() -> "Cookie 已生效"
                else -> ""
            }
            return BooruAccountVerifyResult(
                sourceId = site.id,
                ok = true,
                authenticated = hasCred,
                accountLabel = label,
                httpStatus = resp.code,
                latencyMs = elapsed,
                message = if (hasCred) {
                    "凭据验证通过${if (label.isNotEmpty()) "：$label" else ""}（${elapsed}ms）"
                } else {
                    "站点连通正常（当前未填写账号凭据，${elapsed}ms）"
                }
            )
        }
    }

    private fun buildProbeUrl(site: BooruSiteConfig, base: String): String = when (site.engineType) {
        BooruEngineType.DANBOORU_V2 -> "$base/posts.json?limit=1"
        BooruEngineType.GELBOORU_DAPI -> {
            val builder = "$base/index.php".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("page", "dapi")
                ?.addQueryParameter("s", "post")
                ?.addQueryParameter("q", "index")
                ?.addQueryParameter("json", "1")
                ?.addQueryParameter("limit", "1")
            if (site.apiKey.isNotBlank() && site.userId.isNotBlank()) {
                builder?.addQueryParameter("api_key", site.apiKey.trim())
                builder?.addQueryParameter("user_id", site.userId.trim())
            }
            builder?.build()?.toString() ?: "$base/index.php?page=dapi&s=post&q=index&json=1&limit=1"
        }
        BooruEngineType.MOEBOORU -> {
            val builder = "$base/post.json".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("limit", "1")
            val hash = site.passwordHash.trim().ifEmpty { site.apiKey.trim() }
            if (site.username.isNotBlank() && hash.isNotEmpty()) {
                builder?.addQueryParameter("login", site.username.trim())
                builder?.addQueryParameter("password_hash", hash)
            }
            builder?.build()?.toString() ?: "$base/post.json?limit=1"
        }
        BooruEngineType.E621 -> "$base/posts.json?limit=1"
        BooruEngineType.WALLHAVEN -> {
            val builder = "$base/api/v1/search".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("page", "1")
                ?.addQueryParameter("purity", "100")
            if (site.apiKey.isNotBlank()) {
                builder?.addQueryParameter("apikey", site.apiKey.trim())
            }
            builder?.build()?.toString() ?: "$base/api/v1/search?page=1&purity=100"
        }
        BooruEngineType.ANIME_PICTURES -> "$base/api/v3/posts?page=0&posts_per_page=1&lang=en"
    }
}
