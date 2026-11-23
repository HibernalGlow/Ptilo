package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.infrastructure.sync.PtiloSyncCredentials
import org.ptilo.infrastructure.sync.ReadingSyncKey
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.globe

@Composable
internal fun PtiloReadingSyncSettings(
    accountId: Long?,
    url: String,
    path: String,
    credentials: PtiloSyncCredentials,
    onSave: ((PtiloSyncCredentials) -> PtiloSyncCredentials) -> Unit
) {
    val enabled = accountId != null && credentials.readingSyncAccountId == accountId
    var key by remember(accountId, credentials.readingSyncKey) { mutableStateOf(credentials.readingSyncKey) }
    var notice by remember(accountId) { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val status by PtiloReadingSyncRuntime.status.collectAsState()
    val current = status.takeIf { enabled && it.accountId == accountId }
    PtiloReadingSyncControls(
        enabled, credentials.readingSyncRecommendations, credentials.readingSyncCollections, credentials.readingSyncFeedProgress, accountId != null, key, current?.busy == true,
        notice.ifEmpty { current?.text.orEmpty() }, notice.isNotEmpty() || current?.error == true,
        onKeyChange = { key = it; notice = "" },
        onGenerate = { key = ReadingSyncKey.generate(); notice = "" },
        onCopy = { clipboard.setText(AnnotatedString(key.trim())) },
        onEnable = { checked ->
            notice = when {
                checked && !url.startsWith("https://", ignoreCase = true) -> "请先保存 HTTPS WebDAV 地址"
                checked && !ReadingSyncKey.isValid(key.trim()) -> "请生成恢复密钥，或粘贴原设备的密钥"
                else -> {
                    onSave { old -> if (checked) old.copy(
                        readingSyncKey = key.trim(), readingSyncAccountId = requireNotNull(accountId), readingSyncUrl = url, readingSyncPath = path
                    )
                        else old.copy(readingSyncAccountId = 0) }
                    ""
                }
            }
        },
        onRecommendations = { choice -> onSave { it.copy(readingSyncRecommendations = choice) } },
        onCollections = { choice -> onSave { it.copy(readingSyncCollections = choice) } },
        onFeedProgress = { choice -> onSave { it.copy(readingSyncFeedProgress = choice) } },
        onSync = { if (accountId != null) PtiloReadingSyncRuntime.request(accountId) }
    )
}

@Composable
private fun PtiloReadingSyncControls(
    enabled: Boolean, recommendations: Boolean, collections: Boolean, feedProgress: Boolean, hasAccount: Boolean, key: String, busy: Boolean,
    message: String, error: Boolean,
    onKeyChange: (String) -> Unit, onGenerate: () -> Unit, onCopy: () -> Unit,
    onEnable: (Boolean) -> Unit, onRecommendations: (Boolean) -> Unit, onCollections: (Boolean) -> Unit, onFeedProgress: (Boolean) -> Unit, onSync: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ptilo 阅读与采集同步", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text("复用上方的 WebDAV，采用统一 GZIP 压缩与端到端加密。同步已读标记、回顾进度、推荐历史、统计与热度采集，不上传作品文件，也不写入 Pixiv 或 GitHub。",
            style = MaterialTheme.typography.bodySmall)
        if (hasAccount) {
            if (!enabled) {
                OutlinedTextField(value = key, onValueChange = onKeyChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(), label = { Text("恢复密钥") },
                    supportingText = { Text("首台设备生成；其他设备粘贴同一密钥。请自行保管。") })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!enabled) TextButton(onClick = onGenerate, enabled = key.isBlank()) { Text("生成密钥") }
                if (key.isNotBlank()) TextButton(onClick = onCopy) { Text("复制恢复密钥") }
                if (enabled) FilledTonalButton(onClick = onSync, enabled = !busy) { Text("立即同步") }
            }
            val switchCount = if (enabled) 4 else 1
            ExpressiveSwitchItem(checked = enabled, icon = Res.drawable.globe, title = "同步当前账号的阅读与采集记录",
                description = "应用前台时自动同步；关闭应用后不运行。", index = 0, count = switchCount, onCheckedChange = onEnable)
            if (enabled) {
                ExpressiveSwitchItem(checked = recommendations, icon = Res.drawable.check, title = "同步推荐历史",
                    description = "云端保留近 30 天、最多 100 个批次；关闭后停止传输，不删除云端已有记录。",
                    index = 1, count = switchCount, onCheckedChange = onRecommendations)
                ExpressiveSwitchItem(checked = collections, icon = Res.drawable.check, title = "同步热度采集",
                    description = "去重压缩同步各搜索预设的采集作品与热度快照；关闭后停止传输，不删除云端与本机记录。",
                    index = 2, count = switchCount, onCheckedChange = onCollections)
                ExpressiveSwitchItem(checked = feedProgress, icon = Res.drawable.check, title = "同步瀑布流浏览进度",
                    description = "跨设备同步各流派位置书签与最近浏览进度；关闭后停止传输，不删除云端与本机记录。",
                    index = 3, count = switchCount, onCheckedChange = onFeedProgress)
            }
        } else Text("登录 Pixiv 后，可为当前账号开启阅读与采集同步。", style = MaterialTheme.typography.bodySmall)
        if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Preview(name = "阅读同步 · 已开启", widthDp = 412, heightDp = 460)
@Composable
private fun ReadingSyncEnabledPreview() = TomatoTheme(darkTheme = false, dynamicColor = false) {
    PtiloReadingSyncControls(true, true, true, true, true, "sample", false, "阅读记录已同步", false, {}, {}, {}, {}, {}, {}, {}, {})
}

@Preview(name = "阅读同步 · 恢复密钥", widthDp = 360, heightDp = 540, fontScale = 1.2f)
@Composable
private fun ReadingSyncSetupPreview() = TomatoTheme(darkTheme = true, dynamicColor = false) {
    PtiloReadingSyncControls(false, false, true, true, true, "", false, "请先保存 HTTPS WebDAV 地址", true, {}, {}, {}, {}, {}, {}, {}, {})
}
