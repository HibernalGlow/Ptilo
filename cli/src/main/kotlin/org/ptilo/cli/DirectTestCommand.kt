package org.ptilo.cli

import org.ptilo.infrastructure.network.shaft.*

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.options.*
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.infrastructure.network.*

@Serializable
data class CliDirectTestResult(
    val snapshot: DirectTestSnapshot,
    val illustProbe: DirectTargetReport? = null
)

/**
 * 移植自原版 Pixiv-Shaft 的完整网络直连测试（DNS 污染 / DoH / TCP / ICMP / 5s 握手采样 / CDN trace / 图片下载 / 作品 API）。
 * 可通过 `ptilo direct-test` 或 `ptilo settings direct-test` 直接执行，方便校验网络直连代码。
 */
class SettingsDirectTestCommand(
    private val engine: ShaftDirectTestEngine = ShaftDirectTestEngine(),
    private val runTest: suspend (org.ptilo.core.domain.PtiloSettings, Boolean, (DirectTestSnapshot) -> Unit) -> DirectTestSnapshot = { settings, skip, progress ->
        engine.runFullTest(settings, skip, progress)
    }
) : CliktCommand(name = "direct-test") {
    override fun help(context: Context) = "运行原版 Shaft 完整网络直连诊断（DNS 污染、DoH、握手采样、CDN 节点、图片下载与作品 API 探测）"

    private val rt by requireObject<CliRuntime>()
    private val directOverride by option("--direct", help = "覆盖直连开关（--direct / --no-direct）").nullableFlag("--no-direct")
    private val dohOverride by option("--doh", help = "覆盖安全 DNS (DoH) 开关（--doh / --no-doh）").nullableFlag("--no-doh")
    private val skipImage by option("--skip-image", help = "跳过样例插画与头像下载探测").flag(default = false)
    private val noProxy by option("--no-proxy", help = "仅本次绕过应用和系统代理并探测官方地址，系统 TUN 仍由设备路由决定").flag()
    private val illustId by option("--illust", help = "顺带对指定作品 ID 执行 /v1/illust/detail API 探测").long()
    private val rawLog by option("--raw-log", help = "附带打印完整原始诊断日志").flag(default = false)
    private val timeoutSeconds by option("--timeout", help = "完整测试的时间上限（秒）").int().default(120)

    override fun run() = runBlocking {
        if ((illustId != null && illustId!! <= 0) || timeoutSeconds !in 1..600) {
            rt.emit(PtiloResponse.failure<CliDirectTestResult>(ErrorCode.INVALID_ARGUMENT,
                "作品 ID 必须为正数，--timeout 须在 1..600 秒之间"), CliDirectTestResult.serializer()) { "" }
            return@runBlocking
        }
        val baseSettings = rt.pixiv.settingsRepository.load()
        val effectiveSettings = baseSettings.copy(
            network = baseSettings.network.copy(
                directConnect = directOverride ?: baseSettings.directConnect,
                useSecureDns = dohOverride ?: baseSettings.useSecureDns,
                desktopProxyType = if (noProxy) org.ptilo.core.domain.ProxyType.DIRECT else baseSettings.desktopProxyType,
                appApiProxy = if (noProxy) "" else baseSettings.appApiProxy,
                imageHostMode = if (noProxy) org.ptilo.core.domain.ImageHostMode.PIXIV else baseSettings.imageHostMode,
                customImageHost = if (noProxy) "" else baseSettings.customImageHost,
            ),
        )

        val latest = java.util.concurrent.atomic.AtomicReference(DirectTestSnapshot(
            directConnect = effectiveSettings.directConnect,
            dohEnabled = effectiveSettings.useSecureDns,
            proxyType = effectiveSettings.desktopProxyType
        ))
        val payload = coroutineScope {
            val worker = async(Dispatchers.IO) {
                val snapshot = runTest(effectiveSettings, skipImage, latest::set)
                val illustReport = illustId?.let { id ->
                    engine.probeIllust(id, effectiveSettings, rt.pixiv.pixivGateway)
                }
                CliDirectTestResult(snapshot, illustReport)
            }
            try {
                withTimeout(timeoutSeconds * 1000L) { worker.await() }
            } catch (e: TimeoutCancellationException) {
                CliDirectTestResult(latest.get().failed(
                    "测试超过 ${timeoutSeconds} 秒，已取消", DirectOverallStatus.NETWORK_DOWN
                ))
            } finally {
                engine.cancelAll()
                worker.cancel()
            }
        }
        val isHealthy = payload.snapshot.overall in setOf(DirectOverallStatus.CLEAN, DirectOverallStatus.HIGH_LATENCY) ||
            (payload.snapshot.overall == DirectOverallStatus.POLLUTED && payload.snapshot.pollutionBypassed)
        val success = isHealthy && payload.illustProbe?.status != DirectTargetStatus.FAILED
        val response = PtiloResponse(
            ok = success,
            data = payload,
            error = if (success) null else org.ptilo.core.contracts.PtiloError(
                ErrorCode.NETWORK_ERROR, payload.snapshot.overallSub ?: "网络测试未通过", retryable = true)
        )

        // Human output also retains the report when the command exits with NETWORK_ERROR.
        if (!success && !rt.jsonOutput && !rt.quiet) rt.echo(formatDirectTestHuman(payload, rawLog), false)
        rt.emit(response, CliDirectTestResult.serializer()) { res ->
            formatDirectTestHuman(res, includeRawLog = rawLog)
        }
    }
}

private fun formatDirectTestHuman(res: CliDirectTestResult, includeRawLog: Boolean): String = buildString {
    val snap = res.snapshot
    appendLine("=== Ptilo 直连测试 (Shaft NetworkTest) ===")
    appendLine(
        "引擎: ${snap.engineName} | 直连: ${if (snap.directConnect) "开" else "关"} | " +
            "DoH: ${if (snap.dohEnabled) "开" else "关"} | " +
            "API 代理: ${snap.proxyRootMasked ?: "关"} | 连接: ${snap.proxyType} | 图床: ${snap.imageHostLabel}"
    )
    val overallLabel = when (snap.overall) {
        DirectOverallStatus.CLEAN -> "[OK] 网络通畅"
        DirectOverallStatus.HIGH_LATENCY -> "[WARN] 有端点高延迟"
        DirectOverallStatus.EXTREME_LATENCY -> "[FAIL] 有端点超高延迟"
        DirectOverallStatus.DEGRADED -> "[WARN] 部分异常"
        DirectOverallStatus.POLLUTED -> if (snap.pollutionBypassed) "[WARN] DNS 污染（已绕过·勉强可用）" else "[FAIL] DNS 污染"
        DirectOverallStatus.NETWORK_DOWN -> "[FAIL] 网络不可用"
        null -> "[INFO] 未完成"
    }
    appendLine("总览: $overallLabel")
    snap.overallSub?.takeIf { it.isNotBlank() }?.let { appendLine("说明: $it") }
    appendLine()

    fun appendReport(report: DirectTargetReport) {
        val statusTag = report.statusPillOverride ?: when (report.status) {
            DirectTargetStatus.OK -> "正常"
            DirectTargetStatus.HIGH_LATENCY -> "高延迟"
            DirectTargetStatus.EXTREME_LATENCY -> "超高延迟"
            DirectTargetStatus.DEGRADED -> "降级"
            DirectTargetStatus.POLLUTED -> "DNS 污染"
            DirectTargetStatus.POLLUTED_BYPASSED -> "已绕过污染"
            DirectTargetStatus.FAILED -> "失败"
            DirectTargetStatus.RUNNING -> "运行中"
        }
        val extra = report.extraPill?.let { " [$it]" }.orEmpty()
        appendLine("▶ ${report.title} ($statusTag)$extra — ${report.subtitle}")
        report.steps.forEach { step ->
            val icon = when (step.status) {
                DirectStepStatus.OK -> "✓"
                DirectStepStatus.WARN, DirectStepStatus.HIGH_LATENCY, DirectStepStatus.EXTREME_LATENCY -> "⚠"
                DirectStepStatus.FAIL -> "✗"
                DirectStepStatus.RUNNING -> "…"
                DirectStepStatus.INFO -> "•"
            }
            appendLine("  $icon ${step.label}")
            step.detail?.takeIf { it.isNotBlank() }?.lineSequence()?.forEach { line ->
                appendLine("      $line")
            }
        }
        appendLine()
    }

    snap.targets.forEach(::appendReport)
    snap.imageDownloadReport?.let(::appendReport)
    res.illustProbe?.let(::appendReport)

    if (snap.alerts.isNotEmpty()) {
        appendLine("--- 诊断提示 ---")
        snap.alerts.forEach { alert ->
            appendLine("⚠ ${alert.title}: ${alert.message.replace("\n", " ")}")
        }
        appendLine()
    }

    if (includeRawLog && snap.rawLog.isNotBlank()) {
        appendLine("--- 原始日志 ---")
        appendLine(snap.rawLog.trimEnd())
    }
}.trimEnd()
