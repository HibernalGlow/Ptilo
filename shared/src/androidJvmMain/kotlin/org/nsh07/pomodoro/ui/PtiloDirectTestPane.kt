package org.nsh07.pomodoro.ui

import org.ptilo.infrastructure.network.shaft.*

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.*

/** Android/Desktop presentation of Shaft's four-target diagnostic sequence. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PtiloDirectTestPane(settings: PtiloSettings, bottomPadding: Dp, onBack: () -> Unit) {
    val engine = remember { ShaftDirectTestEngine() }
    val scope = rememberCoroutineScope()
    val pixiv: PixivUseCases = koinInject()
    val clipboard = LocalClipboardManager.current
    var snapshot by remember { mutableStateOf<DirectTestSnapshot?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var skipImage by rememberSaveable { mutableStateOf(false) }
    var bypassProxy by rememberSaveable { mutableStateOf(false) }
    var illustInput by rememberSaveable { mutableStateOf("") }
    var showLog by rememberSaveable { mutableStateOf(false) }
    var illustReport by remember { mutableStateOf<DirectTargetReport?>(null) }
    var running by remember { mutableStateOf(false) }
    var failureMessage by remember { mutableStateOf<String?>(null) }
    var lastTestSettings by remember { mutableStateOf<PtiloSettings?>(null) }
    var logCopied by remember { mutableStateOf(false) }
    val testSettings = settings.forDirectTest(bypassProxy)
    val invalidId = illustInput.isNotBlank() && (illustInput.toLongOrNull() ?: 0) <= 0
    val reportLog = directTestLog(snapshot, illustReport)
    val settingsChanged = lastTestSettings?.let {
        it.imageNetworkSettings() != testSettings.imageNetworkSettings() || it.appApiProxy != testSettings.appApiProxy
    } ?: false

    fun cancel() {
        engine.cancelAll()
        job?.cancel()
    }

    fun startTest(illustOnly: Boolean = false) {
        val id = illustInput.toLongOrNull()
        if (running || invalidId || (illustOnly && id == null)) return
        val requestSettings = testSettings
        val skipImageDownload = skipImage
        lastTestSettings = requestSettings
        snapshot = null
        illustReport = null
        failureMessage = null
        logCopied = false
        running = true
        job = scope.launch {
            try {
                if (!illustOnly) {
                    snapshot = engine.runFullTest(requestSettings, skipImageDownload) { snapshot = it }
                }
                if (id != null) illustReport = engine.probeIllust(id, requestSettings, pixiv.pixivGateway)
            } catch (cancelled: CancellationException) {
                failureMessage = "测试已取消"
                if (snapshot?.running == true) snapshot = snapshot?.failed("测试已取消")
                throw cancelled
            } catch (error: Exception) {
                failureMessage = "测试失败 · ${error.message ?: error.javaClass.simpleName}"
                if (snapshot?.running == true) snapshot = snapshot?.failed(failureMessage.orEmpty())
            } finally {
                engine.cancelAll()
                running = false
            }
        }
    }

    DisposableEffect(engine) {
        onDispose { cancel() }
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            DetailPaneScaffold(
                title = "网络测试",
                subtitle = "连通性、DNS 与 TLS 诊断",
                bottomPadding = 16.dp,
                onBack = { cancel(); onBack() }
            ) {
                item {
                    DirectTestConfiguration(testSettings)
                    Spacer(Modifier.height(12.dp))
                }
                item {
                    DirectTestToggle(
                        checked = bypassProxy,
                        enabled = !running,
                        title = "绕过应用和系统代理",
                        description = "使用官方地址、直连与安全 DNS 测试",
                        onCheckedChange = { bypassProxy = it }
                    )
                    if (bypassProxy) {
                        Text(
                            "系统 VPN 或 TUN 仍可能转发流量，请结合设备路由判断。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    DirectTestToggle(
                        checked = skipImage,
                        enabled = !running,
                        title = "跳过图片下载",
                        description = "仅检查 DNS、API 与握手连通性",
                        onCheckedChange = { skipImage = it }
                    )
                    Spacer(Modifier.height(12.dp))
                }
                if (running || snapshot != null || failureMessage != null) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                        ) {
                            Column(
                                Modifier.padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite },
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                PtiloSelectionContainer {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            if (running) "测试中…" else snapshot?.overall?.label() ?: failureMessage.orEmpty(),
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        snapshot?.overallSub?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                                        if (failureMessage != null && snapshot?.overallSub != failureMessage && snapshot != null) {
                                            Text(failureMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (settingsChanged) {
                    item {
                        Text(
                            "网络设置已变化，请重新测试。下方保留上次测试结果。",
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }
                item {
                    OutlinedCard(
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("作品 API 探测", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = illustInput,
                                onValueChange = { illustInput = it },
                                enabled = !running,
                                label = { Text("作品 ID（选填，需登录）") },
                                isError = invalidId,
                                supportingText = { if (invalidId) Text("请输入正整数 ID") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                enabled = !running && !invalidId && illustInput.isNotBlank(),
                                onClick = { startTest(illustOnly = true) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text("测试作品 API") }
                        }
                    }
                }
                items(snapshot?.alerts.orEmpty()) { alert ->
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(alert.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                        Text(alert.message, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                items(snapshot?.targets.orEmpty()) { report -> DirectTargetCard(report) }
                snapshot?.imageDownloadReport?.let { report -> item { DirectTargetCard(report) } }
                illustReport?.let { report -> item { DirectTargetCard(report) } }
                if (reportLog.isNotBlank()) {
                    item {
                        PtiloDisableSelection {
                            TextButton(onClick = { showLog = !showLog }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(if (showLog) "收起原始日志" else "展开原始日志")
                            }
                        }
                        if (showLog) PtiloSelectionContainer {
                            Text(reportLog, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PtiloDisableSelection {
                    FlowRow(
                        modifier = Modifier.widthIn(max = PANE_MAX_WIDTH).fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !running && !invalidId,
                            onClick = { startTest() },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(if (lastTestSettings == null) "开始测试" else "重新测试") }
                        if (running) {
                            OutlinedButton(onClick = { cancel() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") }
                        }
                        OutlinedButton(
                            enabled = reportLog.isNotBlank(),
                            onClick = {
                                clipboard.setText(AnnotatedString(reportLog))
                                logCopied = true
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(if (logCopied) "日志已复制" else "复制日志") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectTestToggle(
    checked: Boolean,
    enabled: Boolean,
    title: String,
    description: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PtiloDisableSelection {
            Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
