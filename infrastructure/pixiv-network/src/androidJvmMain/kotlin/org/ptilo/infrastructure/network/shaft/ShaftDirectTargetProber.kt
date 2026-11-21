package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.ConnectionPool
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.APP_API_HOST
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.EXTREME_LATENCY_MS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.HIGH_LATENCY_MS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.PIXIV_CIDRS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.SAMPLE_ILLUST_ID
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.TRACE_PATH
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.TRACE_TIMEOUT_SECONDS
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.WEB_USER_AGENT
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.analyzeSysDns
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.isIpInCidr
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.isPixivDomain
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.maskProxyUrl
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.maskTraceIps
import org.ptilo.infrastructure.network.shaft.ShaftNetworkDiagnosticsUtils.parseCdnTrace
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal enum class TargetKind { APP_API, IMAGE, PIXSHAFT, WEB_API }

internal data class TargetConfig(
    val host: String,
    val subtitle: String,
    val cidrs: List<String>?,
    val kind: TargetKind,
    val plainHttp: Boolean = false,
    val rootUrl: String? = null,
    val displayName: String? = null
)

internal data class HandshakeResult(val ok: Boolean, val avgMs: Int, val maxMs: Int)

internal class ShaftDirectTargetProber(
    private val activeClients: MutableSet<OkHttpClient>,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val createAppApiClient: (PtiloSettings) -> OkHttpClient = { PixivNetworkFactory.createApiClient(it) },
    private val createOAuthClient: (PtiloSettings) -> OkHttpClient = PixivNetworkFactory::createOAuthClient
) {

    fun buildAppApiConfig(proxyRoot: String?): TargetConfig {
        if (proxyRoot != null) {
            val url = AppApiProxyRewriter.parseProxyRoot(proxyRoot)
            if (url != null) {
                val defaultPort = if (url.scheme == "http") 80 else 443
                val host = url.host + if (url.port != defaultPort) ":${url.port}" else ""
                val masked = maskProxyUrl(proxyRoot)
                return TargetConfig(
                    host = host,
                    subtitle = "App API 代理 · $masked",
                    cidrs = null,
                    kind = TargetKind.APP_API,
                    rootUrl = proxyRoot,
                    displayName = masked
                )
            }
        }
        return TargetConfig(
            host = APP_API_HOST,
            subtitle = "Pixiv 主 API（插画/关注/搜索）",
            cidrs = PIXIV_CIDRS,
            kind = TargetKind.APP_API
        )
    }

    suspend fun testTarget(
        idx: Int,
        cfg: TargetConfig,
        settings: PtiloSettings,
        proxyEnabled: Boolean,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        setStatus: (Int, DirectTargetStatus) -> Unit,
        appendLatency: (Int, Int, Int) -> Unit,
        onFakeIp: () -> Unit,
        onWebProbeResult: (String?, String?) -> Unit,
        log: (String) -> Unit
    ): Pair<Boolean, Boolean> {
        val doh = settings.useSecureDns
        val direct = settings.directConnect
        log("========== ${cfg.displayName ?: cfg.host} ==========")

        if (cfg.kind == TargetKind.IMAGE && cfg.plainHttp) {
            addStep(idx, DirectTestStep("跳过连通性探测", "自定义反代为 http:// 明文地址，将以图片下载结果为准", DirectStepStatus.INFO))
            setStatus(idx, DirectTargetStatus.OK)
            log("图片目标为 http 反代，跳过握手，以图片下载探测为准\n")
            return false to true
        }

        val dnsHost = cfg.host.substringBefore(':')
        val connPort = cfg.host.substringAfter(':', "443").toIntOrNull() ?: 443

        val sysAddrs = try {
            InetAddress.getAllByName(dnsHost).toList()
        } catch (e: UnknownHostException) {
            addStep(idx, DirectTestStep("系统 DNS 解析", "解析失败：${e.message}", DirectStepStatus.FAIL))
            log("系统 DNS 解析失败: ${e.message}")
            // A failed system resolver must not prevent testing Cronet/DoH's bypass.
            emptyList()
        }

        val dns = analyzeSysDns(sysAddrs, cfg.cidrs)
        val ipv4 = dns.ipv4
        if (dns.hasFakeIp) {
            addStep(idx, DirectTestStep("系统 DNS 解析", "检测到代理 fake-ip：${dns.fakeIps.joinToString()}（跳过 DNS/Ping）", DirectStepStatus.WARN))
            log("检测到 fake-ip: ${dns.fakeIps.joinToString()}，跳过 DNS/Ping，使用当前网络设置探测 HTTPS")
            onFakeIp()
            val hs = httpsHandshakeSampled(idx, cfg, settings, addStep, updateStep, log)
            val webDegraded = cfg.kind == TargetKind.WEB_API && hs.ok &&
                !probeWebEndpoint(idx, cfg, settings, addStep, updateStep, onWebProbeResult, log)
            setStatus(
                idx,
                when {
                    !hs.ok -> DirectTargetStatus.FAILED
                    hs.maxMs > EXTREME_LATENCY_MS -> DirectTargetStatus.EXTREME_LATENCY
                    hs.avgMs > HIGH_LATENCY_MS -> DirectTargetStatus.HIGH_LATENCY
                    webDegraded -> DirectTargetStatus.DEGRADED
                    else -> DirectTargetStatus.OK
                }
            )
            if (hs.ok) appendLatency(idx, hs.avgMs, hs.maxMs)
            log("")
            return false to hs.ok
        }

        log("DNS: " + dns.all.joinToString(", ") { it.hostAddress ?: "?" })

        val pixivPublicIpv6 = !proxyEnabled && isPixivDomain(dnsHost) && dns.hasPublicIpv6
        if (pixivPublicIpv6) {
            log("官方 Pixiv 域名返回公网 IPv6，直接判 DNS 污染")
        }
        var polluted = pixivPublicIpv6

        val cidrHits = cfg.cidrs?.let { cidrs ->
            ipv4.map { a -> a to cidrs.firstOrNull { isIpInCidr(a.hostAddress ?: "", it) } }
        }
        val cleanV4 = if (cidrHits != null) cidrHits.filter { it.second != null }.map { it.first } else ipv4
        val cleanCount = cleanV4.size

        if (cidrHits != null) {
            val sb = StringBuilder()
            for ((a, hit) in cidrHits) {
                val ip = a.hostAddress ?: continue
                if (hit != null) sb.appendLine("✓ $ip（命中官方段 $hit）")
                else sb.appendLine("✗ $ip（不在官方段，疑似污染）")
            }
            dns.ipv6.forEach { addr ->
                if (pixivPublicIpv6 && addr in dns.publicIpv6) {
                    sb.appendLine("✗ ${addr.hostAddress}（官方域出现公网 IPv6，判污染）")
                } else {
                    sb.appendLine("• ${addr.hostAddress}（IPv6 跳过）")
                }
            }
            polluted = (ipv4.isNotEmpty() && cleanCount == 0) || polluted
            val st = when {
                polluted -> DirectStepStatus.FAIL
                ipv4.isEmpty() -> DirectStepStatus.WARN
                cleanCount < ipv4.size -> DirectStepStatus.WARN
                else -> DirectStepStatus.OK
            }
            addStep(idx, DirectTestStep("系统 DNS 解析 · ${dns.all.size} 条", sb.toString().trimEnd(), st))
        } else {
            addStep(
                idx,
                DirectTestStep(
                    "系统 DNS 解析 · ${dns.all.size} 条",
                    dns.all.joinToString("\n") { "• ${it.hostAddress}" },
                    if (dns.all.isEmpty()) DirectStepStatus.WARN else DirectStepStatus.OK
                )
            )
        }

        var appIp: Inet4Address? = null
        if ((doh || direct) && cfg.cidrs != null) {
            try {
                val appAddrs = DoHDnsResolver(useSecureDns = doh, directConnect = direct, bypassProxy = settings.desktopProxyType == ProxyType.DIRECT).lookup(cfg.host)
                val appV4 = appAddrs.filterIsInstance<Inet4Address>()
                val sb = StringBuilder()
                var appClean = 0
                for (a in appV4) {
                    val ip = a.hostAddress ?: continue
                    val hit = cfg.cidrs.firstOrNull { isIpInCidr(ip, it) }
                    if (hit != null) {
                        appClean++
                        sb.appendLine("✓ $ip（命中 $hit）")
                    } else {
                        sb.appendLine("✗ $ip（不在官方段）")
                    }
                }
                val appPolluted = appV4.isNotEmpty() && appClean == 0
                val st = when {
                    appV4.isEmpty() -> DirectStepStatus.WARN
                    appPolluted -> DirectStepStatus.FAIL
                    appClean < appV4.size -> DirectStepStatus.WARN
                    else -> DirectStepStatus.OK
                }
                addStep(idx, DirectTestStep("应用内解析 · DoH/直连 · ${appAddrs.size} 条", sb.toString().trimEnd(), st))
                log("DoH/Direct DNS: " + appAddrs.joinToString(", ") { it.hostAddress ?: "?" })
                appIp = appV4.firstOrNull { a -> cfg.cidrs.any { isIpInCidr(a.hostAddress ?: "", it) } }
            } catch (e: Exception) {
                addStep(idx, DirectTestStep("应用内解析 · DoH/直连", "解析失败：${e.message}", DirectStepStatus.WARN))
            }
        }

        val targetIp: Inet4Address? = cleanV4.firstOrNull() ?: appIp
        if (targetIp == null) {
            addStep(idx, DirectTestStep("无可用 IPv4 样本", "跳过 IP 探测，HTTPS 继续使用当前应用网络配置", DirectStepStatus.WARN))
            log("无可用 IPv4 样本，继续通过正式客户端探测 HTTPS")
        } else {
            tcpPing(idx, targetIp.hostAddress ?: "", connPort, addStep, log)
            if (direct) icmpPing(idx, targetIp, addStep, log)
        }

        val hs = httpsHandshakeSampled(idx, cfg, settings, addStep, updateStep, log)

        var webDegraded = false
        if (cfg.kind == TargetKind.WEB_API && hs.ok) {
            webDegraded = !probeWebEndpoint(idx, cfg, settings, addStep, updateStep, onWebProbeResult, log)
        }

        val status = when {
            polluted && !hs.ok -> DirectTargetStatus.POLLUTED
            webDegraded -> DirectTargetStatus.DEGRADED
            polluted -> DirectTargetStatus.POLLUTED_BYPASSED
            !hs.ok -> DirectTargetStatus.FAILED
            hs.maxMs > EXTREME_LATENCY_MS -> DirectTargetStatus.EXTREME_LATENCY
            hs.avgMs > HIGH_LATENCY_MS -> DirectTargetStatus.HIGH_LATENCY
            cfg.cidrs != null && cleanV4.size < ipv4.size -> DirectTargetStatus.DEGRADED
            else -> DirectTargetStatus.OK
        }
        setStatus(idx, status)
        if (hs.ok) appendLatency(idx, hs.avgMs, hs.maxMs)
        log("")
        return polluted to hs.ok
    }

    private fun tcpPing(
        idx: Int,
        ip: String,
        port: Int,
        addStep: (Int, DirectTestStep) -> Int,
        log: (String) -> Unit
    ) {
        try {
            val t0 = System.currentTimeMillis()
            Socket().use { it.connect(InetSocketAddress(ip, port), 3000) }
            val ms = System.currentTimeMillis() - t0
            if (ms <= 10) {
                addStep(idx, DirectTestStep("TCP $port 连通性", "连通 · ${ms}ms（延迟极低，可能被本地代理/防火墙抢答）", DirectStepStatus.WARN))
            } else {
                addStep(idx, DirectTestStep("TCP $port 连通性", "连通 · ${ms}ms ($ip:$port)", DirectStepStatus.OK))
            }
            log("TCP $port ($ip): ${ms}ms")
        } catch (e: Exception) {
            addStep(idx, DirectTestStep("TCP $port 连通性", "不可达：${e.message}", DirectStepStatus.FAIL))
            log("TCP $port 不可达: ${e.message}")
        }
    }

    private fun icmpPing(
        idx: Int,
        ip: Inet4Address,
        addStep: (Int, DirectTestStep) -> Int,
        log: (String) -> Unit
    ) {
        val samples = mutableListOf<Long>()
        repeat(3) {
            runCatching {
                val t0 = System.currentTimeMillis()
                if (ip.isReachable(2000)) samples.add(System.currentTimeMillis() - t0)
            }
        }
        if (samples.isNotEmpty()) {
            val avg = samples.average().toInt()
            addStep(idx, DirectTestStep("ICMP/echo Ping · 直连", "${samples.size}/3 可达 · 平均 ${avg}ms", DirectStepStatus.OK))
            log("ICMP: ${samples.size}/3 avg ${avg}ms")
        } else {
            addStep(idx, DirectTestStep("ICMP/echo Ping · 直连", "0/3（目标或运营商可能禁 Ping，不影响 HTTPS）", DirectStepStatus.WARN))
            log("ICMP: 0/3")
        }
    }

    private fun buildHandshakeClient(cfg: TargetConfig, settings: PtiloSettings): OkHttpClient {
        val base = when (cfg.kind) {
            TargetKind.APP_API -> PixivNetworkFactory.createApiClient(settings)
            TargetKind.WEB_API -> PixivNetworkFactory.createWebClient(settings)
            TargetKind.IMAGE -> PixivNetworkFactory.createImageClient(settings)
            TargetKind.PIXSHAFT -> OkHttpClient.Builder().apply {
                PixivNetworkFactory.applyProxy(this, settings)
            }.build()
        }
        return base.newBuilder()
            .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build().also { activeClients.add(it) }
    }

    private suspend fun httpsHandshakeSampled(
        idx: Int,
        cfg: TargetConfig,
        settings: PtiloSettings,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        log: (String) -> Unit
    ): HandshakeResult {
        val stepIdx = addStep(
            idx, DirectTestStep("HTTPS 握手 · 当前应用配置", "采样中（5 秒）...", DirectStepStatus.RUNNING)
        )
        val client = try {
            buildHandshakeClient(cfg, settings)
        } catch (e: Exception) {
            log("握手客户端构建失败: ${e.javaClass.simpleName}: ${e.message}")
            updateStep(idx, stepIdx, "客户端构建失败：${e.javaClass.simpleName}: ${e.message}", DirectStepStatus.FAIL)
            return HandshakeResult(false, 0, 0)
        }

        val request = Request.Builder().url("https://${cfg.host}/").head().build()
        val samples = mutableListOf<Long>()
        var fail = 0
        var tls: String? = null
        var cipher: String? = null
        var proto: String? = null
        var firstErr: String? = null

        try {
            val deadline = System.currentTimeMillis() + 5000L
            var n = 0
            while (System.currentTimeMillis() < deadline && n < 15 && currentCoroutineContext().isActive) {
                n++
                val t0 = System.currentTimeMillis()
                try {
                    client.newCall(request).execute().use { resp ->
                        samples.add(System.currentTimeMillis() - t0)
                        proto = resp.transportDescription()
                        resp.handshake?.let {
                            tls = it.tlsVersion.javaName
                            cipher = it.cipherSuite.javaName
                        }
                    }
                } catch (e: Exception) {
                    fail++
                    if (firstErr == null) firstErr = e.javaClass.simpleName + (e.message?.let { ": $it" } ?: "")
                }
                updateStep(idx, stepIdx, formatHandshakeDetail(samples, fail, tls, cipher, proto, firstErr), DirectStepStatus.RUNNING)
            }

            if (cfg.kind == TargetKind.APP_API && cfg.rootUrl == null && currentCoroutineContext().isActive) {
                probeCdnTrace(idx, cfg, client, addStep, updateStep, log)
            }
        } finally {
            activeClients.remove(client)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }

        val ok = samples.isNotEmpty()
        val avgMs = if (ok) samples.average().toInt() else 0
        val maxMs = if (ok) samples.max().toInt() else 0
        val st = when {
            !ok -> DirectStepStatus.FAIL
            fail > 0 -> DirectStepStatus.WARN
            else -> DirectStepStatus.OK
        }
        updateStep(idx, stepIdx, formatHandshakeDetail(samples, fail, tls, cipher, proto, firstErr), st)
        log(
            "HTTPS: 成功 ${samples.size} / 失败 $fail" +
                if (ok) " · min ${samples.min()} avg $avgMs max ${samples.max()} ms · ${tls ?: proto}"
                else " · ${firstErr ?: ""}"
        )
        return HandshakeResult(ok, avgMs, maxMs)
    }

    private fun formatHandshakeDetail(
        samples: List<Long>,
        fail: Int,
        tls: String?,
        cipher: String?,
        proto: String?,
        firstErr: String?
    ): String = buildString {
        if (samples.isNotEmpty()) {
            val min = samples.min()
            val max = samples.max()
            val avg = samples.average().toInt()
            append("成功 ${samples.size} 次")
            if (fail > 0) append(" / 失败 $fail 次")
            append("\nmin ${min}ms · avg ${avg}ms · max ${max}ms · 抖动 ${max - min}ms")
            if (tls != null) {
                append("\n$tls · $proto")
                cipher?.let { append(" · $it") }
            } else if (proto != null) {
                append("\n协议 $proto")
            }
        } else {
            append("全部失败（$fail 次）")
            firstErr?.let { append("\n首错：$it") }
            append("\n常见原因：SNI RST 阻断、代理未开启或端口超时")
        }
    }

    private fun probeCdnTrace(
        idx: Int,
        cfg: TargetConfig,
        client: OkHttpClient,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        log: (String) -> Unit
    ) {
        val stepIdx = addStep(idx, DirectTestStep("Cloudflare 边缘节点", "查询 /cdn-cgi/trace ...", DirectStepStatus.RUNNING))
        val traceClient = client.newBuilder().callTimeout(TRACE_TIMEOUT_SECONDS, TimeUnit.SECONDS).build()
        try {
            val req = Request.Builder().url("https://${cfg.host}$TRACE_PATH").get().build()
            traceClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val info = parseCdnTrace(body)
                log("CDN trace(${cfg.host}): HTTP ${resp.code}")
                if (info.loc != null || info.colo != null) {
                    log(maskTraceIps(body.trimEnd()))
                }
                val detail = when {
                    !resp.isSuccessful || info.colo == null -> "未获取到边缘节点（不影响连通性判定）"
                    info.loc != null -> "${info.loc} → ${info.colo}"
                    else -> info.colo
                }
                val st = if (resp.isSuccessful && info.colo != null) DirectStepStatus.OK else DirectStepStatus.INFO
                updateStep(idx, stepIdx, detail, st)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            updateStep(idx, stepIdx, "未获取到边缘节点（不影响连通性判定）", DirectStepStatus.INFO)
            log("CDN trace 失败: ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    fun probeAppApiEndpoints(
        idx: Int,
        cfg: TargetConfig,
        settings: PtiloSettings,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        setStatus: (Int, DirectTargetStatus) -> Unit,
        log: (String) -> Unit
    ) {
        if (cfg.rootUrl != null) {
            probePxveEndpoints(idx, cfg, settings, addStep, updateStep, setStatus, log)
            return
        }
        val appApiOk = probeOfficialEndpoint(
            idx, createAppApiClient(settings), "App API · 官方推荐",
            Request.Builder().url("https://$PIXIV_APP_API_HOST/v1/walkthrough/illusts").build(),
            addStep, updateStep, log
        ) { response -> response.isSuccessful && jsonFields(response)?.get("illusts") is JsonArray }
        val oauthOk = probeOfficialEndpoint(
            idx, createOAuthClient(settings), "OAuth · 官方令牌端点（无凭据）",
            Request.Builder().url("https://$PIXIV_OAUTH_HOST/auth/token")
                .post(FormBody.Builder().add("grant_type", "ptilo_transport_smoke_test").build()).build(),
            addStep, updateStep, log
        ) { response -> response.code in setOf(400, 401) && jsonFields(response)?.get("error") != null }
        if (!appApiOk) setStatus(idx, DirectTargetStatus.FAILED)
        else if (!oauthOk) setStatus(idx, DirectTargetStatus.DEGRADED)
    }

    private fun jsonFields(response: Response): JsonObject? = runCatching {
        json.parseToJsonElement(response.peekBody(1024L * 1024).string()) as? JsonObject
    }.getOrNull()

    private fun probeOfficialEndpoint(
        idx: Int,
        client: OkHttpClient,
        label: String,
        request: Request,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        log: (String) -> Unit,
        matches: (Response) -> Boolean
    ): Boolean {
        val stepIdx = addStep(idx, DirectTestStep(label, "请求中...", DirectStepStatus.RUNNING))
        activeClients.add(client)
        return try {
            client.newCall(request).execute().use { response ->
                val ok = matches(response)
                val detail = "HTTP ${response.code} · ${response.transportDescription()}" +
                    if (ok) "" else " · 未收到预期的 Pixiv 应用响应"
                updateStep(idx, stepIdx, detail, if (ok) DirectStepStatus.OK else DirectStepStatus.FAIL)
                log("$label: $detail")
                ok
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val detail = "请求失败：${e.javaClass.simpleName}: ${e.message}"
            updateStep(idx, stepIdx, detail, DirectStepStatus.FAIL)
            log("$label: $detail")
            false
        } finally {
            activeClients.remove(client)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    private fun probePxveEndpoints(
        idx: Int,
        cfg: TargetConfig,
        settings: PtiloSettings,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        setStatus: (Int, DirectTargetStatus) -> Unit,
        log: (String) -> Unit
    ) {
        val root = requireNotNull(cfg.rootUrl).trimEnd('/')
        val client = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .apply { PixivNetworkFactory.applyProxy(this, settings) }
            .build()
        activeClients.add(client)
        try {
            val appApiOk = probePxveEndpoint(
                idx = idx,
                client = client,
                label = "PxveAPI 转发 · /pixiv-app-api",
                request = Request.Builder()
                    .url("$root/pixiv-app-api/v1/illust/detail?illust_id=$SAMPLE_ILLUST_ID")
                    .get()
                    .build(),
                expectSuccess = true,
                addStep = addStep,
                updateStep = updateStep,
                log = log
            )
            val oauthOk = probePxveEndpoint(
                idx = idx,
                client = client,
                label = "PxveAPI 转发 · /pixiv-oauth",
                request = Request.Builder()
                    .url("$root/pixiv-oauth/auth/token")
                    .post("".toRequestBody(null))
                    .build(),
                expectSuccess = false,
                addStep = addStep,
                updateStep = updateStep,
                log = log
            )
            if (!appApiOk && !oauthOk) {
                setStatus(idx, DirectTargetStatus.FAILED)
                log("PxveAPI 转发失败：两条路径均不可达")
            }
        } finally {
            activeClients.remove(client)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    /** 返回是否拿到 HTTP 响应；转发路径只要代理有回包即视为可达。 */
    private fun probePxveEndpoint(
        idx: Int,
        client: OkHttpClient,
        label: String,
        request: Request,
        expectSuccess: Boolean,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        log: (String) -> Unit
    ): Boolean {
        val stepIdx = addStep(idx, DirectTestStep(label, "请求中...", DirectStepStatus.RUNNING))
        return try {
            val t0 = System.currentTimeMillis()
            client.newCall(request).execute().use { resp ->
                val ms = System.currentTimeMillis() - t0
                val reachable = resp.code > 0
                val ok = expectSuccess && resp.code in 200..299
                val detail = if (ok || reachable && !expectSuccess) {
                    "HTTP ${resp.code} · ${ms}ms"
                } else {
                    "HTTP ${resp.code} · ${ms}ms（转发有回包，但状态异常）"
                }
                val st = when {
                    ok -> DirectStepStatus.OK
                    reachable && !expectSuccess -> DirectStepStatus.OK
                    else -> DirectStepStatus.WARN
                }
                updateStep(idx, stepIdx, detail, st)
                log("$label: HTTP ${resp.code} ${ms}ms")
                reachable
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            updateStep(idx, stepIdx, "请求失败：${e.javaClass.simpleName}: ${e.message}", DirectStepStatus.FAIL)
            log("$label 失败: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun probeWebEndpoint(
        idx: Int,
        cfg: TargetConfig,
        settings: PtiloSettings,
        addStep: (Int, DirectTestStep) -> Int,
        updateStep: (Int, Int, String?, DirectStepStatus) -> Unit,
        onWebProbeResult: (String?, String?) -> Unit,
        log: (String) -> Unit
    ): Boolean {
        val stepIdx = addStep(idx, DirectTestStep("网页接口探测 · #$SAMPLE_ILLUST_ID", "请求中...", DirectStepStatus.RUNNING))
        var client: OkHttpClient? = null
        var ok = false
        try {
            client = buildHandshakeClient(cfg, settings)
            val t0 = System.currentTimeMillis()
            val req = Request.Builder().url("https://www.pixiv.net/ajax/illust/$SAMPLE_ILLUST_ID?lang=zh")
                .header("User-Agent", WEB_USER_AGENT).header("Referer", "https://www.pixiv.net/").build()
            client.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - t0
                val root = runCatching { json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject }.getOrNull()
                val error = root?.get("error")?.jsonPrimitive?.booleanOrNull ?: true
                val bodyObj = root?.get("body")?.jsonObject
                val urls = bodyObj?.get("urls")?.jsonObject
                val url = urls?.get("small")?.jsonPrimitive?.content
                    ?: urls?.get("thumb")?.jsonPrimitive?.content
                    ?: urls?.get("regular")?.jsonPrimitive?.content
                val uid = bodyObj?.get("userId")?.jsonPrimitive?.content
                onWebProbeResult(url, uid)
                ok = resp.code in 200..299 && !error && !url.isNullOrBlank()
                if (ok) {
                    updateStep(idx, stepIdx, "HTTP ${resp.code} · ${ms}ms · 已解析样例作品 #$SAMPLE_ILLUST_ID", DirectStepStatus.OK)
                    log("网页请求: HTTP ${resp.code} ${ms}ms url=$url")
                } else {
                    updateStep(idx, stepIdx, "HTTP ${resp.code} · error=$error（网页接口降级）", DirectStepStatus.WARN)
                    log("网页请求异常: HTTP ${resp.code} error=$error")
                }
            }
        } catch (e: Exception) {
            updateStep(idx, stepIdx, "请求失败：${e.javaClass.simpleName}: ${e.message}", DirectStepStatus.WARN)
            log("网页请求失败: ${e.message}")
        } finally {
            client?.let {
                activeClients.remove(it)
                it.connectionPool.evictAll()
                it.dispatcher.executorService.shutdown()
            }
        }
        return ok
    }

}
