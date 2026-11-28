package org.nsh07.pomodoro.ui.booru

import java.awt.Desktop
import java.net.URI
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.infrastructure.booru.BooruSourceRegistry

@Composable
internal actual fun PtiloBooruWebVerifyDialog(
    site: BooruSiteConfig,
    onDismiss: () -> Unit,
    onApplyCredentials: (cookieHeader: String, userAgent: String) -> Unit
) {
    val embeddedLauncher = LocalPtiloDesktopWebVerifyLauncher.current
    val scope = rememberCoroutineScope()
    val diagRegistry = remember { BooruSourceRegistry() }
    var cookieInput by remember(site.id) { mutableStateOf(site.cookieHeader) }
    var uaInput by remember(site.id) { mutableStateOf(site.customUserAgent) }
    var statusHint by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("网页过盾与 Cookie 同步：${site.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "推荐使用内置浏览器完成 Cloudflare 验证或站点登录，一键自动提取完整 Cookie（含 cf_clearance）与 User-Agent。",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                if (embeddedLauncher != null) {
                    Button(
                        onClick = {
                            statusIsError = false
                            statusHint = "正在启动内置浏览器..."
                            embeddedLauncher.open(
                                siteName = site.displayName,
                                targetUrl = site.normalizedBaseUrl(),
                                onExtracted = { extractedCookie, extractedUa ->
                                    cookieInput = extractedCookie
                                    if (extractedUa.isNotBlank()) uaInput = extractedUa
                                    statusIsError = extractedCookie.isBlank()
                                    statusHint = if (extractedCookie.isNotBlank()) {
                                        val count = extractedCookie.split(';').count { it.contains('=') }
                                        "已自动同步 $count 项 Cookie 与 User-Agent，可直接测试或保存"
                                    } else {
                                        "未捕获到 Cookie，请确认已在内置浏览器完成加载或登录"
                                    }
                                },
                                onError = { msg ->
                                    statusIsError = true
                                    statusHint = msg
                                }
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("内置浏览器过盾并自动提取 Cookie")
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = {
                            val opened = runCatching {
                                if (Desktop.isDesktopSupported()) {
                                    Desktop.getDesktop().browse(URI(site.normalizedBaseUrl()))
                                    true
                                } else false
                            }.getOrDefault(false)
                            statusIsError = !opened
                            statusHint = if (opened) "已在系统浏览器打开 ${site.normalizedBaseUrl()}" else "请手动访问 ${site.normalizedBaseUrl()}"
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("系统浏览器打开")
                    }
                    OutlinedButton(
                        enabled = !testing,
                        onClick = {
                            scope.launch {
                                testing = true
                                statusIsError = false
                                statusHint = "正在使用当前 Cookie/UA 测试连通性..."
                                val candidate = site.copy(
                                    cookieHeader = cookieInput.trim(),
                                    customUserAgent = uaInput.trim().ifBlank { site.customUserAgent }
                                )
                                val result = diagRegistry.diagnoseSafely(candidate)
                                statusIsError = !result.ok
                                statusHint = result.message
                                testing = false
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (testing) "检测中..." else "即时连通性检测")
                    }
                }

                statusHint?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (statusIsError) colorScheme.errorContainer else colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            style = typography.labelMedium,
                            color = if (statusIsError) colorScheme.onErrorContainer else colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = cookieInput,
                    onValueChange = { cookieInput = it },
                    label = { Text("Cookie 请求头（如 cf_clearance=...）") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = uaInput,
                    onValueChange = { uaInput = it },
                    label = { Text("匹配的 User-Agent（留空保持原配置）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            Button(
                shape = CircleShape,
                onClick = {
                    onApplyCredentials(cookieInput.trim(), uaInput.trim())
                }
            ) {
                Text("保存凭据")
            }
        }
    )
}
