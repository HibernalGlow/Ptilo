package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.FALLBACK_AVATAR_URL
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.FALLBACK_ILLUST_URL
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.IMAGE_TTFB_EXTREME_MS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.IMAGE_TTFB_HIGH_MS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.MAX_IMAGE_DOWNLOAD_BYTES
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.MIN_SPEED_SAMPLE_BYTES
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.SAMPLE_ILLUST_ID
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.SLOW_THROUGHPUT_KBS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.WEB_USER_AGENT
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.maskProxyUrl
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

internal data class ImageDownloadOutcome(
    val report: DirectTargetReport,
    val downloadSlow: Boolean,
    val dimensionProbeFailed: Boolean,
    val imageTargetFailed: Boolean
)

internal class ShaftDirectImageProber(
    private val activeClients: MutableSet<OkHttpClient>,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {

    suspend fun runImageDownloadPhase(
        settings: PtiloSettings,
        initialIllustUrl: String?,
        initialUserId: String?,
        onReport: (DirectTargetReport) -> Unit,
        log: (String) -> Unit
    ): ImageDownloadOutcome {
        val title = "图片下载探测"
        val sub = "样例作品 #$SAMPLE_ILLUST_ID（插画 + 头像）"
        val steps = mutableListOf<DirectTestStep>()

        fun push(step: DirectTestStep) {
            steps.add(step)
            onReport(DirectTargetReport(title, sub, DirectTargetStatus.RUNNING, steps.toList()))
        }

        fun replaceLast(step: DirectTestStep) {
            if (steps.isNotEmpty()) steps[steps.lastIndex] = step
            onReport(DirectTargetReport(title, sub, DirectTargetStatus.RUNNING, steps.toList()))
        }

        onReport(DirectTargetReport(title, sub, DirectTargetStatus.RUNNING, emptyList()))
        var dimOk = false
        var downloadSlow = false
        try {
            push(DirectTestStep("准备样例地址", "获取中...", DirectStepStatus.RUNNING))
            var illustUrl = initialIllustUrl
            var avatarUrl: String? = null
            var dimSource = "复用网页探测"
            if (illustUrl != null) {
                avatarUrl = initialUserId?.let { fetchAvatarUrl(it, settings) }
            } else {
                val fetched = fetchSampleUrls(settings)
                illustUrl = fetched.first
                avatarUrl = fetched.second
                dimSource = if (illustUrl != null) "实时抓取" else "内置兜底"
            }
            if (illustUrl == null) illustUrl = FALLBACK_ILLUST_URL
            if (avatarUrl == null) avatarUrl = FALLBACK_AVATAR_URL
            replaceLast(
                DirectTestStep(
                    "准备样例地址",
                    "来源：$dimSource",
                    if (dimSource == "内置兜底") DirectStepStatus.WARN else DirectStepStatus.OK
                )
            )
            log("图片下载地址($dimSource): illust=$illustUrl, avatar=$avatarUrl")
            currentCoroutineContext().ensureActive()

            push(DirectTestStep("探测图片尺寸", "请求 /pages ...", DirectStepStatus.RUNNING))
            val (dimStep, dimProbeOk) = probeImageDimensions(dimSource, settings, log)
            dimOk = dimProbeOk
            replaceLast(dimStep)
            currentCoroutineContext().ensureActive()

            val routeDesc = imageHostRouteDesc(settings)
            log("图片代理路由: $routeDesc")
            push(DirectTestStep("当前图片路由", routeDesc, DirectStepStatus.INFO))

            push(DirectTestStep("下载样例插画", "下载中...", DirectStepStatus.RUNNING))
            val (illustStep, illustSlow) = downloadImageStep("下载样例插画", illustUrl, settings, judgeSpeed = true, log = log)
            replaceLast(illustStep)
            currentCoroutineContext().ensureActive()

            push(DirectTestStep("下载画师头像", "下载中...", DirectStepStatus.RUNNING))
            val (avatarStep, avatarSlow) = downloadImageStep("下载画师头像", avatarUrl, settings, judgeSpeed = false, log = log)
            replaceLast(avatarStep)

            downloadSlow = illustSlow || avatarSlow
            val anyFailed = illustStep.status == DirectStepStatus.FAIL || avatarStep.status == DirectStepStatus.FAIL
            val anyExtreme = illustStep.status == DirectStepStatus.EXTREME_LATENCY || avatarStep.status == DirectStepStatus.EXTREME_LATENCY
            val anyHigh = illustStep.status == DirectStepStatus.HIGH_LATENCY || avatarStep.status == DirectStepStatus.HIGH_LATENCY

            val finalStatus = when {
                anyFailed -> DirectTargetStatus.FAILED
                downloadSlow || anyExtreme -> DirectTargetStatus.EXTREME_LATENCY
                anyHigh -> DirectTargetStatus.HIGH_LATENCY
                else -> DirectTargetStatus.OK
            }
            val pill = if (finalStatus == DirectTargetStatus.OK) "下载正常" else if (downloadSlow) "速度慢" else null
            val finalReport = DirectTargetReport(title, sub, finalStatus, steps.toList(), extraPill = pill)
            onReport(finalReport)
            return ImageDownloadOutcome(
                report = finalReport,
                downloadSlow = downloadSlow,
                dimensionProbeFailed = !dimOk,
                imageTargetFailed = anyFailed
            )
        } catch (e: Exception) {
            log("图片下载探测异常: ${e.message}")
            val failReport = DirectTargetReport(
                title, sub, DirectTargetStatus.FAILED,
                steps + DirectTestStep("异常中断", "${e.javaClass.simpleName}: ${e.message}", DirectStepStatus.FAIL)
            )
            onReport(failReport)
            return ImageDownloadOutcome(failReport, downloadSlow = false, dimensionProbeFailed = true, imageTargetFailed = true)
        }
    }

    fun buildImageDownloadClient(settings: PtiloSettings): OkHttpClient {
        return PixivNetworkFactory.createImageClient(settings).newBuilder()
            .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build().also { activeClients.add(it) }
    }

    fun buildWebProbeClient(settings: PtiloSettings): OkHttpClient {
        val builder = PixivNetworkFactory.createWebClient(settings).newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
        builder.interceptors().add(0, okhttp3.Interceptor { chain ->
            chain.proceed(chain.request().newBuilder()
                .header("User-Agent", WEB_USER_AGENT)
                .header("Referer", "https://www.pixiv.net/").build())
        })
        return builder.build().also { activeClients.add(it) }
    }

    fun downloadImageStep(
        label: String,
        rawUrl: String,
        settings: PtiloSettings,
        judgeSpeed: Boolean,
        log: (String) -> Unit
    ): Pair<DirectTestStep, Boolean> {
        val realUrl = ImageUrlRewriter.rewrite(rawUrl, settings.imageHostMode, settings.customImageHost)
        val isCustom = settings.imageHostMode == ImageHostMode.CUSTOM
        val displayUrl = if (isCustom) maskProxyUrl(realUrl) else realUrl
        val client = buildImageDownloadClient(settings)
        val t0 = System.currentTimeMillis()
        return try {
            val nonce = PixivHeaderCompat.createNonce()
            val req = Request.Builder()
                .url(rawUrl)
                .header("Referer", "https://app-api.pixiv.net/")
                .header("User-Agent", PixivHeaderCompat.USER_AGENT)
                .header("X-Client-Time", nonce.clientTime)
                .header("X-Client-Hash", nonce.clientHash)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val ttfb = System.currentTimeMillis() - t0
                val code = resp.code
                val body = resp.body ?: return DirectTestStep(label, "HTTP $code 无响应体", DirectStepStatus.FAIL) to false
                val (data, truncated) = readCapped(body.byteStream(), MAX_IMAGE_DOWNLOAD_BYTES)
                val totalMs = System.currentTimeMillis() - t0
                val format = imageMagic(data)
                val sizeTxt = formatBytes(data.size) + if (truncated) "+" else ""
                val transferMs = (totalMs - ttfb).coerceAtLeast(0L)
                val speedKBs = if (transferMs > 0L) data.size * 1000L / transferMs / 1024L else -1L
                val speedTxt = if (speedKBs >= 0L) "${speedKBs}KB/s" else "-"
                val host = realUrl.substringAfter("://").substringBefore('/')
                val displayHost = if (isCustom) maskProxyUrl(host) else host
                val ok = code in 200..299 && format != null
                val slow = judgeSpeed && data.size >= MIN_SPEED_SAMPLE_BYTES && speedKBs in 0 until SLOW_THROUGHPUT_KBS

                val tags = buildList {
                    if (ok) {
                        if (ttfb > IMAGE_TTFB_EXTREME_MS) add("超高延迟")
                        else if (ttfb > IMAGE_TTFB_HIGH_MS) add("高延迟")
                        if (slow) add("下载缓慢")
                    }
                }
                val tagTxt = if (tags.isNotEmpty()) " · ${tags.joinToString(" · ")}" else ""
                log("$label: HTTP $code · ${data.size}B · TTFB ${ttfb}ms · 传输 ${transferMs}ms · $speedTxt · $format$tagTxt · $displayUrl")
                val st = when {
                    !ok -> DirectStepStatus.FAIL
                    ttfb > IMAGE_TTFB_EXTREME_MS -> DirectStepStatus.EXTREME_LATENCY
                    ttfb > IMAGE_TTFB_HIGH_MS || slow -> DirectStepStatus.HIGH_LATENCY
                    else -> DirectStepStatus.OK
                }
                val detail = if (ok) {
                    "HTTP $code · $sizeTxt · TTFB ${ttfb}ms · $speedTxt · $format · $displayHost$tagTxt"
                } else {
                    "HTTP $code · ${data.size}B · $displayHost (格式解析: ${format ?: "非图片"})"
                }
                DirectTestStep(label, detail, st) to slow
            }
        } catch (e: Exception) {
            val ms = System.currentTimeMillis() - t0
            log("$label 失败(${ms}ms): ${e.javaClass.simpleName}: ${e.message} · $displayUrl")
            DirectTestStep(label, "失败(${ms}ms)：${e.javaClass.simpleName}: ${e.message}", DirectStepStatus.FAIL) to false
        } finally {
            activeClients.remove(client)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    fun fetchSampleUrls(settings: PtiloSettings): Pair<String?, String?> {
        val client = buildWebProbeClient(settings)
        return try {
            val req = Request.Builder().url("https://www.pixiv.net/ajax/illust/$SAMPLE_ILLUST_ID?lang=zh").get().build()
            var illustUrl: String? = null
            var userId: String? = null
            client.newCall(req).execute().use { resp ->
                val bodyObj = runCatching { json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject["body"]?.jsonObject }.getOrNull()
                val urls = bodyObj?.get("urls")?.jsonObject
                illustUrl = urls?.get("small")?.jsonPrimitive?.content
                    ?: urls?.get("thumb")?.jsonPrimitive?.content
                    ?: urls?.get("regular")?.jsonPrimitive?.content
                userId = bodyObj?.get("userId")?.jsonPrimitive?.content
            }
            val avatarUrl = userId?.let { fetchAvatarUrl(it, settings, client) }
            illustUrl to avatarUrl
        } catch (_: Exception) {
            null to null
        } finally {
            activeClients.remove(client)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    fun fetchAvatarUrl(userId: String, settings: PtiloSettings, shared: OkHttpClient? = null): String? {
        val client = shared ?: buildWebProbeClient(settings)
        return try {
            client.newCall(Request.Builder().url("https://www.pixiv.net/ajax/user/$userId?full=1&lang=zh").get().build()).execute().use { resp ->
                val bodyObj = runCatching { json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject["body"]?.jsonObject }.getOrNull()
                bodyObj?.get("image")?.jsonPrimitive?.content
            }
        } catch (_: Exception) {
            null
        } finally {
            if (shared == null) {
                activeClients.remove(client)
                client.connectionPool.evictAll()
                client.dispatcher.executorService.shutdown()
            }
        }
    }

    fun probeImageDimensions(
        source: String,
        settings: PtiloSettings,
        log: (String) -> Unit
    ): Pair<DirectTestStep, Boolean> {
        val client = buildWebProbeClient(settings)
        val t0 = System.currentTimeMillis()
        return try {
            val req = Request.Builder().url("https://www.pixiv.net/ajax/illust/$SAMPLE_ILLUST_ID/pages?lang=zh").get().build()
            client.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - t0
                val root = runCatching { json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject }.getOrNull()
                val error = root?.get("error")?.jsonPrimitive?.booleanOrNull ?: true
                val firstPage = root?.get("body")?.jsonArray?.firstOrNull()?.jsonObject
                val w = firstPage?.get("width")?.jsonPrimitive?.intOrNull
                val h = firstPage?.get("height")?.jsonPrimitive?.intOrNull
                if (!error && w != null && h != null && w > 0 && h > 0) {
                    log("探测图片尺寸: ${w}x${h} ($source · ${ms}ms)")
                    DirectTestStep("探测图片尺寸", "宽 $w × 高 $h · 第一页 · $source · ${ms}ms", DirectStepStatus.OK) to true
                } else {
                    log("探测图片尺寸失败: HTTP ${resp.code} · ${ms}ms")
                    DirectTestStep("探测图片尺寸", "HTTP ${resp.code} · ${ms}ms · 未拿到第一页宽高", DirectStepStatus.WARN) to false
                }
            }
        } catch (e: Exception) {
            log("探测图片尺寸失败: ${e.javaClass.simpleName}: ${e.message}")
            DirectTestStep("探测图片尺寸", "探测失败：${e.javaClass.simpleName}: ${e.message}", DirectStepStatus.WARN) to false
        } finally {
            activeClients.remove(client)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    fun imageHostShortLabel(settings: PtiloSettings): String = when (settings.imageHostMode) {
        ImageHostMode.PIXIV -> "官方 i.pximg.net"
        ImageHostMode.PIXIV_CAT -> "i.pixiv.cat"
        ImageHostMode.PIXIV_RE -> "i.pixiv.re"
        ImageHostMode.PIXIV_NL -> "i.pixiv.nl"
        ImageHostMode.CUSTOM -> settings.customImageHost.trim().takeIf { it.isNotEmpty() }?.let(::maskProxyUrl) ?: "自定义反代"
    }

    fun imageHostRouteDesc(settings: PtiloSettings): String = when (settings.imageHostMode) {
        ImageHostMode.PIXIV -> "Pixiv 官方 · i.pximg.net${if (settings.directConnect) "（直连）" else ""}"
        ImageHostMode.PIXIV_CAT -> "反代镜像 · i.pixiv.cat"
        ImageHostMode.PIXIV_RE -> "反代镜像 · i.pixiv.re"
        ImageHostMode.PIXIV_NL -> "反代镜像 · i.pixiv.nl"
        ImageHostMode.CUSTOM -> {
            val h = settings.customImageHost.trim()
            if (h.isEmpty()) "自定义反代（未填写地址）" else "自定义反代 · ${maskProxyUrl(h)}"
        }
    }

    fun imageProxyDomain(settings: PtiloSettings): String? = when (settings.imageHostMode) {
        ImageHostMode.PIXIV -> null
        ImageHostMode.PIXIV_CAT -> "i.pixiv.cat"
        ImageHostMode.PIXIV_RE -> "i.pixiv.re"
        ImageHostMode.PIXIV_NL -> "i.pixiv.nl"
        ImageHostMode.CUSTOM -> settings.customImageHost.trim()
            .takeIf { it.isNotEmpty() }
            ?.substringAfter("://")
            ?.substringBefore('/')
            ?.substringBefore('?')
    }

    private fun readCapped(input: InputStream, max: Int): Pair<ByteArray, Boolean> {
        val out = ByteArrayOutputStream(minOf(max, 8192))
        val buf = ByteArray(8192)
        var truncated = false
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (total + n > max) {
                out.write(buf, 0, max - total)
                truncated = true
                break
            }
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray() to truncated
    }

    private fun imageMagic(b: ByteArray): String? {
        if (b.size >= 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()) return "JPEG"
        if (b.size >= 8 && b[0] == 0x89.toByte() && b[1] == 0x50.toByte() && b[2] == 0x4E.toByte() && b[3] == 0x47.toByte()) return "PNG"
        if (b.size >= 12 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte() &&
            b[8] == 'W'.code.toByte() && b[9] == 'E'.code.toByte() && b[10] == 'B'.code.toByte() && b[11] == 'P'.code.toByte()
        ) return "WebP"
        if (b.size >= 4 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() && b[3] == '8'.code.toByte()) return "GIF"
        return null
    }

    private fun formatBytes(n: Int): String = when {
        n >= 1024 * 1024 -> String.format("%.1fMB", n / 1024f / 1024f)
        n >= 1024 -> "${n / 1024}KB"
        else -> "${n}B"
    }
}
