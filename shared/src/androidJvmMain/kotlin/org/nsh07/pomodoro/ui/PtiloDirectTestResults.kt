package org.nsh07.pomodoro.ui

import org.ptilo.infrastructure.network.shaft.*

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.ProxyType
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectTestConfiguration(settings: PtiloSettings) {
    Card(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(PlatformDirectConnectBridge.engineName, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("直连 ${if (settings.directConnect) "开" else "关"}")
                Text("安全 DNS ${if (settings.useSecureDns) "开" else "关"}")
                Text("PxveAPI ${if (settings.appApiProxy.isBlank()) "关" else "开"}")
            }
            Text("图片源 · ${settings.imageHostMode.displayName}", style = MaterialTheme.typography.bodyMedium)
            Text(
                "代理 · ${when (settings.desktopProxyType) {
                    ProxyType.DIRECT -> "直连（无代理）"
                    ProxyType.SYSTEM -> "跟随系统"
                    ProxyType.HTTP -> "HTTP"
                    ProxyType.SOCKS5 -> "SOCKS5"
                }}",
                style = MaterialTheme.typography.bodyMedium
            )
            if (settings.directConnect && !PlatformDirectConnectBridge.supportsDirectApi) {
                Text(
                    "当前缺少 QUIC 引擎。桌面可安装支持 HTTP/3 的 curl，并通过 PTILO_CURL 指定路径后重启。",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
internal fun DirectTargetCard(report: DirectTargetReport) {
    var expanded by remember(report.title) { mutableStateOf(true) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()
    )
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
    ) {
        Column(
            Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(report.title, style = MaterialTheme.typography.titleMedium)
                    Text(report.statusPillOverride ?: report.status.label(), style = MaterialTheme.typography.labelLarge)
                }
                Icon(painterResource(Res.drawable.arrow_down), contentDescription = null, modifier = Modifier.rotate(rotation))
            }
            Text(report.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            report.extraPill?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
            if (expanded) report.steps.forEach { step ->
                val color = when (step.status) {
                    DirectStepStatus.FAIL -> MaterialTheme.colorScheme.error
                    DirectStepStatus.WARN, DirectStepStatus.HIGH_LATENCY, DirectStepStatus.EXTREME_LATENCY -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${step.status.label()} · ${step.label}", color = color, style = MaterialTheme.typography.labelLarge)
                    step.detail?.let {
                        SelectionContainer { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
        }
    }
}

internal fun directTestLog(snapshot: DirectTestSnapshot?, illustReport: DirectTargetReport?): String = buildString {
    if (snapshot != null) append(snapshot.rawLog.trimEnd())
    if (illustReport != null) {
        if (isNotEmpty()) append("\n\n")
        appendLine("${illustReport.title} · ${illustReport.status.label()}")
        appendLine(illustReport.subtitle)
        illustReport.steps.forEach { step ->
            appendLine("${step.status.label()} · ${step.label}")
            step.detail?.let { appendLine(it) }
        }
    }
}.trimEnd()

internal fun DirectOverallStatus.label(): String = when (this) {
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
    DirectStepStatus.OK -> "通过"
    DirectStepStatus.FAIL -> "失败"
    DirectStepStatus.RUNNING -> "进行中"
    DirectStepStatus.INFO -> "信息"
    DirectStepStatus.WARN -> "注意"
    DirectStepStatus.HIGH_LATENCY -> "高延迟"
    DirectStepStatus.EXTREME_LATENCY -> "超高延迟"
}
