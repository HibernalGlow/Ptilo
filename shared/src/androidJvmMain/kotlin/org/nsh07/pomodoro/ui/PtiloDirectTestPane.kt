package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.ImageHostMode
import org.ptilo.infrastructure.network.*

/** Shared Android/Desktop presentation of Shaft's original four-target diagnostic sequence. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PtiloDirectTestPane(settings: PtiloSettings, bottomPadding: Dp, onBack: () -> Unit) {
    val engine = remember { ShaftDirectTestEngine() }
    val scope = rememberCoroutineScope()
    val pixiv: PixivUseCases = koinInject()
    val clipboard = LocalClipboardManager.current
    var snapshot by remember { mutableStateOf<DirectTestSnapshot?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var skipImage by remember { mutableStateOf(false) }
    var bypassProxy by remember { mutableStateOf(false) }
    var illustInput by remember { mutableStateOf("") }
    var illustReport by remember { mutableStateOf<DirectTargetReport?>(null) }
    var running by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    val invalidId = illustInput.isNotBlank() && (illustInput.toLongOrNull() ?: 0) <= 0

    fun cancel() {
        engine.cancelAll()
        job?.cancel()
    }
    DisposableEffect(engine) {
        onDispose { cancel() }
    }

    DetailPaneScaffold(
        title = "网络测试",
        subtitle = "连通性、DNS 与 TLS 诊断",
        bottomPadding = bottomPadding,
        onBack = { cancel(); onBack() }
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(PlatformDirectConnectBridge.engineName, style = MaterialTheme.typography.titleMedium)
                Text("直连：${if (settings.directConnect) "开" else "关"} · 安全 DNS：${if (settings.useSecureDns) "开" else "关"}")
                Text("PxveAPI：${if (settings.appApiProxy.isBlank()) "关" else "开"} · 图片源：${settings.imageHostMode.displayName}")
                if (settings.directConnect && !PlatformDirectConnectBridge.supportsDirectApi) {
                    Text("当前缺少 QUIC 引擎。桌面可安装支持 HTTP/3 的 curl，并通过 PTILO_CURL 指定路径后重启。",
                        color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Checkbox(checked = bypassProxy, onCheckedChange = { bypassProxy = it }, enabled = !running)
                    Text("绕过应用和系统代理，测试官方地址", modifier = Modifier.padding(top = 12.dp))
                }
                if (bypassProxy) Text("系统 VPN 或 TUN 仍可能转发流量，请结合设备路由判断。", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = illustInput,
                    onValueChange = { illustInput = it },
                    enabled = !running,
                    label = { Text("作品 ID（选填，需登录）") },
                    isError = invalidId,
                    supportingText = { if (invalidId) Text("请输入正整数 ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(enabled = !running && !invalidId && illustInput.isNotBlank(), onClick = {
                    val testSettings = if (bypassProxy) settings.copy(
                        desktopProxyType = ProxyType.DIRECT, appApiProxy = "",
                        imageHostMode = ImageHostMode.PIXIV, customImageHost = "",
                        useSecureDns = true, directConnect = true
                    ) else settings
                    val id = illustInput.toLongOrNull() ?: return@OutlinedButton
                    illustReport = null
                    running = true
                    job = scope.launch {
                        try {
                            illustReport = engine.probeIllust(id, testSettings, pixiv.pixivGateway)
                        } finally {
                            running = false
                        }
                    }
                }) { Text("测试作品 API") }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Checkbox(checked = skipImage, onCheckedChange = { skipImage = it }, enabled = !running)
                    Text("跳过图片下载", modifier = Modifier.padding(top = 12.dp))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !running && !invalidId, onClick = {
                        val testSettings = if (bypassProxy) settings.copy(
                            desktopProxyType = ProxyType.DIRECT, appApiProxy = "",
                            imageHostMode = ImageHostMode.PIXIV, customImageHost = "",
                            useSecureDns = true, directConnect = true
                        ) else settings
                        val id = illustInput.toLongOrNull()
                        illustReport = null
                        snapshot = null
                        running = true
                        job = scope.launch {
                            try {
                                snapshot = engine.runFullTest(testSettings, skipImage) { snapshot = it }
                                if (id != null) illustReport = engine.probeIllust(id, testSettings, pixiv.pixivGateway)
                            } catch (e: CancellationException) {
                                snapshot = snapshot?.failed("测试已取消")
                                throw e
                            } finally {
                                running = false
                            }
                        }
                    }) { Text(if (snapshot == null) "开始测试" else "重新测试") }
                    if (running) OutlinedButton(onClick = { cancel() }) { Text("取消") }
                    if (snapshot != null || illustReport != null) OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(snapshot?.rawLog.orEmpty() + "\n" + illustReport.orEmptyLog()))
                    }) { Text("复制日志") }
                }
                if (running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                snapshot?.let { report ->
                    Text(report.overall?.label() ?: if (running) "测试中…" else "测试未完成",
                        style = MaterialTheme.typography.titleLarge)
                    report.overallSub?.let { Text(it) }
                    if (!bypassProxy && (report.directConnect != settings.directConnect || report.dohEnabled != settings.useSecureDns)) {
                        Text("网络设置已变化，请重新测试。", color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        items(snapshot?.alerts.orEmpty()) { alert ->
            Text("${alert.title}\n${alert.message}", color = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.height(12.dp))
        }
        items(snapshot?.targets.orEmpty()) { report -> DirectTargetCard(report) }
        snapshot?.imageDownloadReport?.let { report -> item { DirectTargetCard(report) } }
        illustReport?.let { report -> item { DirectTargetCard(report) } }
        snapshot?.let { report ->
            item {
                TextButton(onClick = { showLog = !showLog }) { Text(if (showLog) "收起原始日志" else "展开原始日志") }
                if (showLog) SelectionContainer {
                    Text(report.rawLog, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun DirectTargetCard(report: DirectTargetReport) {
    var expanded by remember(report.title) { mutableStateOf(true) }
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text("${report.title} · ${report.statusPillOverride ?: report.status.label()}")
            }
            Text(report.subtitle, style = MaterialTheme.typography.bodySmall)
            if (expanded) report.steps.forEach { step ->
                val color = when (step.status) {
                    DirectStepStatus.FAIL -> MaterialTheme.colorScheme.error
                    DirectStepStatus.WARN, DirectStepStatus.HIGH_LATENCY, DirectStepStatus.EXTREME_LATENCY -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Text("${step.status.label()} ${step.label}", color = color)
                step.detail?.let { SelectionContainer { Text(it, style = MaterialTheme.typography.bodySmall) } }
            }
        }
    }
}

private fun DirectTargetReport?.orEmptyLog(): String = this?.let { report ->
    "${report.title}: ${report.status.label()}\n" + report.steps.joinToString("\n") { "${it.label}: ${it.detail.orEmpty()}" }
}.orEmpty()

private fun DirectOverallStatus.label(): String = when (this) {
    DirectOverallStatus.CLEAN -> "网络通畅"
    DirectOverallStatus.HIGH_LATENCY -> "网络延迟偏高"
    DirectOverallStatus.EXTREME_LATENCY -> "网络延迟过高"
    DirectOverallStatus.DEGRADED -> "部分链路异常"
    DirectOverallStatus.POLLUTED -> "检测到 DNS 污染（请查看绕过结果）"
    DirectOverallStatus.NETWORK_DOWN -> "主 API 不可用"
}

private fun DirectTargetStatus.label(): String = when (this) {
    DirectTargetStatus.RUNNING -> "测试中"
    DirectTargetStatus.OK -> "正常"
    DirectTargetStatus.HIGH_LATENCY -> "高延迟"
    DirectTargetStatus.EXTREME_LATENCY -> "超高延迟"
    DirectTargetStatus.DEGRADED -> "降级"
    DirectTargetStatus.POLLUTED -> "DNS 污染"
    DirectTargetStatus.POLLUTED_BYPASSED -> "污染已绕过"
    DirectTargetStatus.FAILED -> "失败"
}

private fun DirectStepStatus.label(): String = when (this) {
    DirectStepStatus.OK -> "✓"
    DirectStepStatus.FAIL -> "✗"
    DirectStepStatus.RUNNING -> "…"
    DirectStepStatus.INFO -> "·"
    else -> "⚠"
}
