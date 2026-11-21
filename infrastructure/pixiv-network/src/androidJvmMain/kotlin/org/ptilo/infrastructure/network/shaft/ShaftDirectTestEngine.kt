package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.PIXIV_CIDRS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.PXIMG_CIDRS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.maskProxyUrl
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Adapts Shaft's NetworkTestViewModel and CfBlockDetector diagnostics for CMP and CLI.
 * Android uses the upstream Cronet adapter. Desktop uses HTTP/3 curl for API transport.
 * The compatibility path retains standard HTTPS certificate and hostname verification.
 */
class ShaftDirectTestEngine {

    private val json = Json { ignoreUnknownKeys = true }
    private val activeClients = Collections.newSetFromMap(ConcurrentHashMap<OkHttpClient, Boolean>())
    private val imageProber = ShaftDirectImageProber(activeClients, json)
    private val targetProber = ShaftDirectTargetProber(activeClients, json)

    fun cancelAll() {
        activeClients.forEach { runCatching { it.dispatcher.cancelAll() } }
        activeClients.clear()
    }

    suspend fun runFullTest(
        settings: PtiloSettings,
        skipImageDownload: Boolean = false,
        onProgress: (DirectTestSnapshot) -> Unit = {}
    ): DirectTestSnapshot = withContext(Dispatchers.IO) {
        val doh = settings.useSecureDns
        val direct = settings.directConnect
        val proxyRoot = settings.appApiProxy.trim().trimEnd('/').takeIf { it.isNotBlank() }
        val imageHostLabel = imageProber.imageHostShortLabel(settings)

        val work = mutableListOf<DirectTargetReport>()
        val alerts = mutableListOf<DirectNetworkAlert>()
        val rawBuilder = StringBuilder()

        var overall: DirectOverallStatus? = null
        var overallSub: String? = null
        var imageDownloadReport: DirectTargetReport? = null
        var imageDownloadSlow = false
        var imageDimensionFailed = false
        var pollutionBypassed = false
        var imageTargetFailed = false
        var imageDownloadFailed = false
        var imageDownloadLatency: DirectTargetStatus? = null
        var fakeIpDialogShown = false
        var fakeIpDetected = false
        var probeIllustUrl: String? = null
        var probeUserId: String? = null

        fun snapshot(running: Boolean): DirectTestSnapshot = DirectTestSnapshot(
            running = running,
            engineName = PlatformDirectConnectBridge.engineName,
            supportsNativeCronet = PlatformDirectConnectBridge.supportsNativeCronet,
            supportsDirectApi = PlatformDirectConnectBridge.supportsDirectApi,
            dohEnabled = doh,
            directConnect = direct,
            proxyType = settings.desktopProxyType,
            proxyRootMasked = proxyRoot?.let(::maskProxyUrl),
            imageHostLabel = imageHostLabel,
            targets = work.toList(),
            overall = overall,
            overallSub = overallSub,
            imageDownloadReport = imageDownloadReport,
            imageDownloadSlow = imageDownloadSlow,
            imageDimensionFailed = imageDimensionFailed,
            pollutionBypassed = pollutionBypassed,
            imageTargetFailed = imageTargetFailed,
            alerts = alerts.toList(),
            rawLog = rawBuilder.toString()
        )

        fun publish(running: Boolean = true) = onProgress(snapshot(running))

        fun log(line: String) {
            rawBuilder.append(line).append('\n')
        }

        fun addTarget(report: DirectTargetReport): Int {
            work.add(report)
            publish()
            return work.size - 1
        }

        fun addStep(idx: Int, step: DirectTestStep): Int {
            work[idx] = work[idx].copy(steps = work[idx].steps + step)
            publish()
            return work[idx].steps.lastIndex
        }

        fun updateStep(idx: Int, stepIdx: Int, detail: String?, status: DirectStepStatus) {
            val report = work[idx]
            if (stepIdx !in report.steps.indices) return
            val next = report.steps.toMutableList()
            next[stepIdx] = next[stepIdx].copy(detail = detail, status = status)
            work[idx] = report.copy(steps = next)
            publish()
        }

        fun setStatus(idx: Int, status: DirectTargetStatus) {
            work[idx] = work[idx].copy(status = status)
            publish()
        }

        fun appendLatency(idx: Int, avgMs: Int, maxMs: Int) {
            work[idx] = work[idx].copy(subtitle = "${work[idx].subtitle} · avg ${avgMs}ms · max ${maxMs}ms")
            publish()
        }

        try {
            publish(running = true)
            log(
                "环境: 引擎 ${PlatformDirectConnectBridge.engineName} · 安全 DNS(DoH) ${onOff(doh)} · " +
                    "直连 ${onOff(direct)} · App API 代理 ${proxyRoot?.let(::maskProxyUrl) ?: "关"} · 图床 $imageHostLabel"
            )
            log("")

            org.ptilo.core.domain.network.PixivNetworkTarget.entries.forEach { target ->
                val plan = PixivNetworkDispatcher.plan(settings, target)
                log("策略 ${target.displayName}: ${plan.requestedMode.name} · ${plan.reason}（配置，非握手结果）")
            }

            val appApiCfg = targetProber.buildAppApiConfig(proxyRoot)
            val appApiTitle = appApiCfg.displayName ?: appApiCfg.host
            val imageProxy = imageProber.imageProxyDomain(settings)
            val imagePlainHttp = settings.imageHostMode == ImageHostMode.CUSTOM &&
                settings.customImageHost.trim().startsWith("http://", ignoreCase = true)

            val imageCfg = if (imageProxy != null) {
                val display = if (settings.imageHostMode == ImageHostMode.CUSTOM) maskProxyUrl(imageProxy) else imageProxy
                TargetConfig(
                    host = imageProxy,
                    subtitle = "图片反代 · $display",
                    cidrs = null,
                    kind = TargetKind.IMAGE,
                    plainHttp = imagePlainHttp,
                    displayName = display
                )
            } else {
                TargetConfig(
                    host = "i.pximg.net",
                    subtitle = "官方图片服务器 · i.pximg.net",
                    cidrs = PXIMG_CIDRS,
                    kind = TargetKind.IMAGE
                )
            }
            val imageTitle = imageCfg.displayName ?: imageCfg.host

            val configs = listOf(
                appApiCfg,
                TargetConfig(
                    host = "www.pixiv.net",
                    subtitle = "Pixiv 网页与 Ajax 接口",
                    cidrs = PIXIV_CIDRS,
                    kind = TargetKind.WEB_API
                ),
                imageCfg,
                TargetConfig(
                    host = "pixshaft.com",
                    subtitle = "PixShaft 辅助服务（系统 DNS）",
                    cidrs = null,
                    kind = TargetKind.PIXSHAFT
                )
            )

            val polluted = mutableListOf<String>()
            val bypassOk = mutableListOf<Boolean>()

            for (cfg in configs) {
                currentCoroutineContext().ensureActive()
                val idx = addTarget(DirectTargetReport(cfg.displayName ?: cfg.host, cfg.subtitle))
                val plainHttpProxy = cfg.kind == TargetKind.APP_API &&
                    cfg.rootUrl?.startsWith("http://", ignoreCase = true) == true
                if (plainHttpProxy) {
                    log("PxveAPI 为 http 明文代理，跳过 HTTPS 握手，只测转发路径")
                    addStep(
                        idx,
                        DirectTestStep(
                            "跳过 HTTPS 握手（HTTP 代理）",
                            "明文代理不测 TLS，直接校验 /pixiv-app-api 与 /pixiv-oauth 转发路径",
                            DirectStepStatus.INFO
                        )
                    )
                    targetProber.probeAppApiEndpoints(idx, cfg, settings, ::addStep, ::updateStep, ::setStatus, ::log)
                    if (work[idx].status == DirectTargetStatus.RUNNING) {
                        setStatus(idx, DirectTargetStatus.OK)
                    }
                } else {
                    val result = targetProber.testTarget(
                        idx = idx,
                        cfg = cfg,
                        settings = settings,
                        proxyEnabled = proxyRoot != null,
                        addStep = ::addStep,
                        updateStep = ::updateStep,
                        setStatus = ::setStatus,
                        appendLatency = ::appendLatency,
                        onFakeIp = {
                            fakeIpDetected = true
                            if (!fakeIpDialogShown) {
                                fakeIpDialogShown = true
                                alerts.add(
                                    DirectNetworkAlert(
                                        title = "检测到代理 fake-ip 环境",
                                        message = "本机 DNS 返回了代理保留段 IP（如 198.18.x.x）。安全 DNS 可避开虚拟地址，但系统 VPN 或 TUN 仍可能转发测试流量，结果不能证明已绕过隧道。"
                                    )
                                )
                            }
                        },
                        onWebProbeResult = { url, uid ->
                            if (url != null) probeIllustUrl = url
                            if (uid != null) probeUserId = uid
                        },
                        log = ::log
                    )
                    if (cfg.kind == TargetKind.APP_API && result.second) {
                        targetProber.probeAppApiEndpoints(idx, cfg, settings, ::addStep, ::updateStep, ::setStatus, ::log)
                    }
                    if (result.first) {
                        polluted.add(cfg.host)
                        bypassOk.add(result.second)
                    }
                }
            }

            if (!skipImageDownload && currentCoroutineContext().isActive) {
                val dlOutcome = imageProber.runImageDownloadPhase(
                    settings = settings,
                    initialIllustUrl = probeIllustUrl,
                    initialUserId = probeUserId,
                    onReport = { report ->
                        imageDownloadReport = report
                        publish()
                    },
                    log = ::log
                )
                imageDownloadSlow = dlOutcome.downloadSlow
                imageDimensionFailed = dlOutcome.dimensionProbeFailed
                imageDownloadFailed = dlOutcome.imageTargetFailed
                val cardStatus = dlOutcome.report.status
                imageDownloadLatency = if (cardStatus == DirectTargetStatus.HIGH_LATENCY || cardStatus == DirectTargetStatus.EXTREME_LATENCY) cardStatus else null
                if (imagePlainHttp) {
                    val imageIdx = work.indexOfFirst { it.title == imageTitle }
                    if (imageIdx >= 0) {
                        val override = if (cardStatus == DirectTargetStatus.OK) "跳过" else null
                        work[imageIdx] = work[imageIdx].copy(status = cardStatus, statusPillOverride = override)
                        publish()
                    }
                }
            }

            val anyFailed = work.any { it.status == DirectTargetStatus.FAILED }
            val anyHighLatency = work.any { it.status == DirectTargetStatus.HIGH_LATENCY } ||
                imageDownloadLatency == DirectTargetStatus.HIGH_LATENCY
            val anyExtremeLatency = work.any { it.status == DirectTargetStatus.EXTREME_LATENCY } ||
                imageDownloadLatency == DirectTargetStatus.EXTREME_LATENCY
            val anyDegraded = work.any { it.status == DirectTargetStatus.DEGRADED } || imageDownloadFailed

            val appApiFailed = work.any {
                it.title == appApiTitle &&
                    (it.status == DirectTargetStatus.FAILED || it.status == DirectTargetStatus.POLLUTED)
            }
            imageTargetFailed = work.any {
                it.title == imageTitle &&
                    (it.status == DirectTargetStatus.FAILED || it.status == DirectTargetStatus.POLLUTED)
            }
            pollutionBypassed = polluted.isNotEmpty() && bypassOk.all { it } && !appApiFailed && !imageTargetFailed

            val latencyHosts = work.filter {
                it.status == DirectTargetStatus.HIGH_LATENCY || it.status == DirectTargetStatus.EXTREME_LATENCY
            }.map { it.title }
            val imageHighLatency = latencyHosts.contains(imageTitle) || imageDownloadLatency != null
            val otherHighLatency = latencyHosts.any { it != imageTitle }

            overall = when {
                appApiFailed -> DirectOverallStatus.NETWORK_DOWN
                polluted.isNotEmpty() -> DirectOverallStatus.POLLUTED
                anyFailed || anyDegraded -> DirectOverallStatus.DEGRADED
                anyExtremeLatency -> DirectOverallStatus.EXTREME_LATENCY
                anyHighLatency -> DirectOverallStatus.HIGH_LATENCY
                else -> DirectOverallStatus.CLEAN
            }

            val imageHint = "图片服务器延迟高或不可达，建议在「设置 → 网络」切换其他图片反代镜像。"
            overallSub = when (overall) {
                DirectOverallStatus.NETWORK_DOWN -> {
                    val base = if (appApiCfg.rootUrl != null) {
                        "主 API 代理（${maskProxyUrl(appApiCfg.rootUrl)}）不可达或转发路径异常。"
                    } else if (!PlatformDirectConnectBridge.supportsDirectApi && direct) {
                        "主 API (app-api.pixiv.net) 握手失败。当前缺少可用的 QUIC 引擎；桌面/CLI 可通过 PTILO_CURL 指定支持 HTTP/3 的 curl，或配置代理。"
                    } else {
                        "主 API (app-api.pixiv.net) 不可达，请检查直连 / 安全 DNS 或代理配置。"
                    }
                    if (imageTargetFailed) "$base\n$imageHint" else base
                }
                DirectOverallStatus.HIGH_LATENCY, DirectOverallStatus.EXTREME_LATENCY -> {
                    val generic = "部分端点握手延迟偏高，浏览和加载可能出现卡顿。"
                    when {
                        imageHighLatency && otherHighLatency -> "$generic\n$imageHint"
                        imageHighLatency -> imageHint
                        else -> generic
                    }
                }
                DirectOverallStatus.CLEAN -> {
                    val segs = mutableListOf<String>()
                    if (!fakeIpDetected) segs.add("DNS 解析正常")
                    segs.add("HTTPS 握手通畅")
                    if (!skipImageDownload) {
                        if (!imageDimensionFailed) segs.add("尺寸探测正常")
                        segs.add(if (imageDownloadSlow) "图片下载缓慢" else "图片下载正常")
                    }
                    var base = segs.joinToString(" · ")
                    if (!skipImageDownload && imageDimensionFailed) {
                        base += "\n尺寸探测失败不影响浏览，仅瀑布流预估比例可能偏慢。"
                    }
                    base
                }
                DirectOverallStatus.DEGRADED -> {
                    val base = "部分非核心端点连通性或下载存在异常，请展开下方卡片查看详情。"
                    if (imageTargetFailed) "$base\n$imageHint" else base
                }
                DirectOverallStatus.POLLUTED -> {
                    val base = if (pollutionBypassed) {
                        "本机 DNS 被污染，但已通过安全 DNS / 直连成功绕过，主链路握手正常。"
                    } else {
                        "检测到本机 DNS 污染，且绕过路径未完全生效，请检查安全 DNS (DoH) 与直连开关。"
                    }
                    if (imageTargetFailed) "$base\n$imageHint" else base
                }
                null -> null
            }

            val imageIdx = work.indexOfFirst { it.title == imageTitle }
            if (imageIdx >= 0 && imageTargetFailed) {
                work[imageIdx] = work[imageIdx].copy(statusPillOverride = "图片无法加载")
            }

            log("总体判定: $overall")
            log("总览说明: $overallSub")

            if (polluted.isNotEmpty()) {
                val tail = when {
                    doh && direct -> "\n\n当前已同时开启直连模式和「安全 DNS（DoH）」，已尝试绕过污染，具体效果请以实际握手为准。"
                    direct -> "\n\n当前已开启直连模式，但 DNS 污染仍在，建议同时开启「安全 DNS（DoH）」。"
                    else -> "\n\n建议在「设置 → 网络」同时开启直连模式和「安全 DNS（DoH）」来绕过污染。"
                }
                alerts.add(
                    DirectNetworkAlert(
                        title = "检测到本机 DNS 污染",
                        message = "以下域名的系统 DNS 解析结果不在官方 IP 段内：\n" +
                            polluted.joinToString("\n") { "• $it" } + tail
                    )
                )
            }

            val finalSnapshot = snapshot(running = false)
            onProgress(finalSnapshot)
            finalSnapshot
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("测试异常终止: ${e.javaClass.simpleName}: ${e.message}")
            val finalSnapshot = snapshot(running = false).failed(
                "测试过程发生异常：${e.javaClass.simpleName}: ${e.message}"
            )
            onProgress(finalSnapshot)
            finalSnapshot
        }
    }

    /**
     * 独立「作品 API 探测」：测试 `/v1/illust/detail` 耗时与作品元数据完整性。
     */
    suspend fun probeIllust(
        illustId: Long,
        settings: PtiloSettings,
        pixivGateway: PixivGateway
    ): DirectTargetReport = withContext(Dispatchers.IO) {
        val title = "作品 API 探测 · #$illustId"
        val sub = "/v1/illust/detail"
        val steps = mutableListOf<DirectTestStep>()
        val t0 = System.currentTimeMillis()
        try {
            val il = pixivGateway.getIllustDetail(settings, illustId)
            val ms = System.currentTimeMillis() - t0
            steps.add(DirectTestStep("API 响应", "成功 · ${ms}ms", DirectStepStatus.OK))
            steps.add(DirectTestStep("标题与类型", "${il.title.ifBlank { "—" }} · ${il.type.ifBlank { "illust" }}", DirectStepStatus.INFO))
            val captionLen = il.caption.replace(Regex("<[^>]*>"), "").trim().length
            steps.add(
                DirectTestStep(
                    "简介内容",
                    if (captionLen > 0) "已获取（$captionLen 字符）" else "无简介",
                    if (captionLen > 0) DirectStepStatus.OK else DirectStepStatus.INFO
                )
            )
            steps.add(DirectTestStep("页数与分辨率", "${il.pageCount}P · ${il.width} × ${il.height}", DirectStepStatus.INFO))
            val origUrl = il.pageUrls.firstOrNull() ?: il.largeUrl.takeIf { it.isNotBlank() } ?: il.previewUrl.takeIf { it.isNotBlank() }
            val ext = origUrl?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }?.uppercase() ?: "未知"
            steps.add(
                DirectTestStep(
                    "原图地址与格式",
                    if (origUrl != null) "已解析 · $ext" else "未返回原图地址",
                    if (origUrl != null) DirectStepStatus.OK else DirectStepStatus.WARN
                )
            )
            val flags = buildList {
                if (il.isAi) add("AI 作品")
                if (il.xRestrict > 0) add("R-18")
                if (il.isBookmarked) add("已收藏")
            }
            steps.add(DirectTestStep("作品属性", if (flags.isEmpty()) "普通全年龄作品" else flags.joinToString(" · "), DirectStepStatus.INFO))
            DirectTargetReport(title, sub, DirectTargetStatus.OK, steps)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val ms = System.currentTimeMillis() - t0
            steps.add(DirectTestStep("API 响应", "失败 · ${ms}ms · ${e.javaClass.simpleName}: ${e.message}", DirectStepStatus.FAIL))
            DirectTargetReport(title, sub, DirectTargetStatus.FAILED, steps)
        }
    }

    private fun onOff(v: Boolean): String = if (v) "开" else "关"
}
