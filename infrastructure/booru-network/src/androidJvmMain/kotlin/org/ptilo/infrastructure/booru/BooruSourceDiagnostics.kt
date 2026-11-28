package org.ptilo.infrastructure.booru

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/**
 * 分站点连接诊断工具（对齐 BooruFlow Connection Diagnostics 能力）：
 * 测量单站点延迟、代理连通性、HTTP 状态码与鉴权状态（如 Gelbooru 401）。
 */
object BooruSourceDiagnostics {
    suspend fun diagnose(
        site: BooruSiteConfig,
        client: OkHttpClient
    ): BooruDiagnosticResult = withContext(Dispatchers.IO) {
        val base = site.normalizedBaseUrl()
        val probeUrl = when (site.engineType) {
            BooruEngineType.DANBOORU_V2 -> "$base/posts.json?limit=1"
            BooruEngineType.GELBOORU_DAPI -> buildString {
                append("$base/index.php?page=dapi&s=post&q=index&json=1&limit=1")
                if (site.apiKey.isNotBlank() && site.userId.isNotBlank()) {
                    append("&api_key=${site.apiKey.trim()}&user_id=${site.userId.trim()}")
                }
            }
            BooruEngineType.MOEBOORU -> "$base/post.json?limit=1"
            BooruEngineType.E621 -> "$base/posts.json?limit=1"
            BooruEngineType.WALLHAVEN -> buildString {
                append("$base/api/v1/search?page=1&purity=100")
                if (site.apiKey.isNotBlank()) append("&apikey=${site.apiKey.trim()}")
            }
            BooruEngineType.ANIME_PICTURES -> "$base/api/v3/posts?page=0&posts_per_page=1&lang=en"
        }
        val start = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder()
                .url(probeUrl)
                .get()
                .header("User-Agent", site.effectiveUserAgent())
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(0L)
                val msg = when {
                    resp.isSuccessful -> "连接正常（HTTP ${resp.code}，${elapsed}ms）"
                    resp.code == 401 -> "需要凭据授权（HTTP 401，请填写 API Key / User ID）"
                    resp.code == 403 -> "访问被拦截（HTTP 403，可尝试切换代理或自定义 User-Agent）"
                    resp.code == 429 || resp.code == 503 -> "触发上游限流（HTTP ${resp.code}）"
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
}
