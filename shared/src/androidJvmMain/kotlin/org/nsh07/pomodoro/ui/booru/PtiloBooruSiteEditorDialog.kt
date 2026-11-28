package org.nsh07.pomodoro.ui.booru

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruProxyConfig
import org.ptilo.core.domain.source.BooruProxyMode
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.infrastructure.booru.BooruAccountVerifyResult
import org.ptilo.infrastructure.booru.BooruDiagnosticResult
import org.ptilo.infrastructure.booru.BooruPasswordHashHelper
import org.ptilo.infrastructure.booru.BooruSourceRegistry

private enum class SiteEditorTab(val label: String) {
    BASIC("基础信息"),
    ACCOUNT("账号与凭据"),
    NETWORK("网络与代理")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BooruSiteEditorDialog(
    initial: BooruSiteConfig,
    isNew: Boolean,
    registry: BooruSourceRegistry,
    onDismiss: () -> Unit,
    onSave: (BooruSiteConfig) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(SiteEditorTab.BASIC) }

    var displayName by remember(initial) { mutableStateOf(initial.displayName) }
    var baseUrl by remember(initial) { mutableStateOf(initial.baseUrl) }
    var engineType by remember(initial) { mutableStateOf(initial.engineType) }
    var maxRating by remember(initial) { mutableStateOf(initial.maxRating) }

    // Account & credentials
    var username by remember(initial) { mutableStateOf(initial.username) }
    var userId by remember(initial) { mutableStateOf(initial.userId) }
    var apiKey by remember(initial) { mutableStateOf(initial.apiKey) }
    var passwordHash by remember(initial) { mutableStateOf(initial.passwordHash) }
    var authToken by remember(initial) { mutableStateOf(initial.authToken) }
    var accountDisplayName by remember(initial) { mutableStateOf(initial.accountDisplayName) }
    var cookieHeader by remember(initial) { mutableStateOf(initial.cookieHeader) }
    var plainPasswordHelper by remember { mutableStateOf("") }
    var showSecrets by remember { mutableStateOf(false) }
    var showWebVerify by remember { mutableStateOf(false) }
    var verifyingAccount by remember { mutableStateOf(false) }
    var verifyResult by remember { mutableStateOf<BooruAccountVerifyResult?>(null) }

    // Network & proxy
    var proxyMode by remember(initial) { mutableStateOf(initial.proxy.mode) }
    var proxyHost by remember(initial) { mutableStateOf(initial.proxy.host) }
    var proxyPort by remember(initial) { mutableStateOf(initial.proxy.port.toString()) }
    var proxyUser by remember(initial) { mutableStateOf(initial.proxy.username) }
    var proxyPass by remember(initial) { mutableStateOf(initial.proxy.password) }
    var connectTimeout by remember(initial) { mutableStateOf(initial.connectTimeoutSeconds.toString()) }
    var readTimeout by remember(initial) { mutableStateOf(initial.readTimeoutSeconds.toString()) }
    var minIntervalMs by remember(initial) { mutableStateOf(initial.minRequestIntervalMs.toString()) }
    var customUa by remember(initial) { mutableStateOf(initial.customUserAgent) }
    var customReferer by remember(initial) { mutableStateOf(initial.customReferer) }
    var imageProxyPrefix by remember(initial) { mutableStateOf(initial.imageProxyPrefix) }
    var customHeadersText by remember(initial) {
        mutableStateOf(initial.customHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" })
    }
    var testingNetwork by remember { mutableStateOf(false) }
    var networkDiag by remember { mutableStateOf<BooruDiagnosticResult?>(null) }

    fun buildDraftSite(): BooruSiteConfig {
        val parsedHeaders = LinkedHashMap<String, String>()
        customHeadersText.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) parsedHeaders[k] = v
            }
        }
        return initial.copy(
            displayName = displayName.trim().ifEmpty { initial.displayName },
            baseUrl = baseUrl.trim().trimEnd('/'),
            engineType = engineType,
            username = username.trim(),
            userId = userId.trim(),
            apiKey = apiKey.trim(),
            passwordHash = passwordHash.trim(),
            authToken = authToken.trim(),
            accountDisplayName = accountDisplayName.trim(),
            customUserAgent = customUa.trim(),
            cookieHeader = cookieHeader.trim(),
            customReferer = customReferer.trim(),
            imageProxyPrefix = imageProxyPrefix.trim(),
            customHeaders = parsedHeaders,
            connectTimeoutSeconds = connectTimeout.toIntOrNull()?.coerceIn(5, 120) ?: 15,
            readTimeoutSeconds = readTimeout.toIntOrNull()?.coerceIn(5, 180) ?: 20,
            minRequestIntervalMs = minIntervalMs.toLongOrNull()?.coerceIn(100L, 10_000L) ?: 250L,
            maxRating = maxRating,
            proxy = BooruProxyConfig(
                mode = proxyMode,
                host = proxyHost.trim(),
                port = proxyPort.toIntOrNull()?.coerceIn(1, 65535) ?: 7890,
                username = proxyUser.trim(),
                password = proxyPass
            )
        )
    }

    val secretTransform = if (showSecrets) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "添加自定义 Booru 站点" else "配置站点：${initial.displayName}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    SiteEditorTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label, maxLines = 1) },
                            shape = CircleShape
                        )
                    }
                }

                when (activeTab) {
                    SiteEditorTab.BASIC -> {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("站点名称") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Base URL（如 https://safebooru.donmai.us）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("协议引擎", style = typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BooruEngineType.entries.forEach { engine ->
                                FilterChip(
                                    selected = engineType == engine,
                                    onClick = { engineType = engine },
                                    label = { Text(engine.displayName) }
                                )
                            }
                        }
                        Text("站点最高内容分级", style = typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                ContentRating.GENERAL,
                                ContentRating.SENSITIVE,
                                ContentRating.QUESTIONABLE,
                                ContentRating.EXPLICIT
                            ).forEach { r ->
                                FilterChip(
                                    selected = maxRating == r,
                                    onClick = { maxRating = r },
                                    label = { Text(r.displayName) }
                                )
                            }
                        }
                    }

                    SiteEditorTab.ACCOUNT -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Text(
                                    text = "${engineType.displayName} 账号鉴权说明",
                                    style = typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = engineAuthGuide(engineType),
                                    style = typography.bodySmall,
                                    color = colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        when (engineType) {
                            BooruEngineType.DANBOORU_V2, BooruEngineType.E621 -> {
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = { Text("用户名 Login") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = { Text("API Key") },
                                    singleLine = true,
                                    visualTransformation = secretTransform,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            BooruEngineType.GELBOORU_DAPI -> {
                                OutlinedTextField(
                                    value = userId,
                                    onValueChange = { userId = it },
                                    label = { Text("User ID（账号页 API Access 获取）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = { Text("API Key") },
                                    singleLine = true,
                                    visualTransformation = secretTransform,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            BooruEngineType.MOEBOORU -> {
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = { Text("用户名 Login") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = passwordHash,
                                    onValueChange = { passwordHash = it },
                                    label = { Text("Password Hash（40 位 SHA-1）") },
                                    singleLine = true,
                                    visualTransformation = secretTransform,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = plainPasswordHelper,
                                    onValueChange = { plainPasswordHelper = it },
                                    label = { Text("明文密码转换器（仅本地计算 Hash，不保存明文）") },
                                    singleLine = true,
                                    visualTransformation = secretTransform,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        enabled = plainPasswordHelper.isNotEmpty(),
                                        onClick = {
                                            passwordHash = BooruPasswordHashHelper.computeMoebooruHash(plainPasswordHelper)
                                            plainPasswordHelper = ""
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) { Text("生成标准 Hash", maxLines = 1) }
                                    OutlinedButton(
                                        enabled = plainPasswordHelper.isNotEmpty(),
                                        onClick = {
                                            passwordHash = BooruPasswordHashHelper.computeMoebooruHash(
                                                plainPasswordHelper,
                                                "So-I-Heard-You-Like-Mupkids-?--%s--"
                                            )
                                            plainPasswordHelper = ""
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) { Text("Konachan 盐值", maxLines = 1) }
                                }
                            }

                            BooruEngineType.WALLHAVEN -> {
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = { Text("Wallhaven API Key（解锁完整分级与高配额）") },
                                    singleLine = true,
                                    visualTransformation = secretTransform,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            BooruEngineType.ANIME_PICTURES -> {
                                OutlinedTextField(
                                    value = authToken,
                                    onValueChange = { authToken = it },
                                    label = { Text("Bearer / Session Token") },
                                    singleLine = true,
                                    visualTransformation = secretTransform,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it },
                                    label = { Text("账号备注名（可选）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        OutlinedTextField(
                            value = cookieHeader,
                            onValueChange = { cookieHeader = it },
                            label = { Text("Cookie 请求头（过盾或网页登录同步）") },
                            minLines = 1,
                            maxLines = 3,
                            visualTransformation = secretTransform,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showSecrets = !showSecrets },
                                shape = CircleShape,
                                modifier = Modifier.weight(1f)
                            ) { Text(if (showSecrets) "隐藏密文" else "显示密文", maxLines = 1) }
                            FilledTonalButton(
                                enabled = baseUrl.trim().startsWith("http"),
                                onClick = { showWebVerify = true },
                                shape = CircleShape,
                                modifier = Modifier.weight(1.4f)
                            ) { Text("网页过盾 / 同步 Cookie", maxLines = 1) }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                enabled = !verifyingAccount && baseUrl.trim().startsWith("http"),
                                onClick = {
                                    scope.launch {
                                        verifyingAccount = true
                                        val res = registry.verifyAccountSafely(buildDraftSite())
                                        verifyResult = res
                                        if (res.authenticated && res.accountLabel.isNotBlank()) {
                                            accountDisplayName = res.accountLabel
                                        }
                                        verifyingAccount = false
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier.weight(1.3f)
                            ) {
                                Text(if (verifyingAccount) "正在验证..." else "测试账号登录", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    username = ""
                                    userId = ""
                                    apiKey = ""
                                    passwordHash = ""
                                    authToken = ""
                                    cookieHeader = ""
                                    accountDisplayName = ""
                                    verifyResult = null
                                },
                                shape = CircleShape,
                                modifier = Modifier.weight(0.9f)
                            ) { Text("清空凭据", maxLines = 1) }
                        }

                        verifyResult?.let { res ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (res.ok && res.authenticated) colorScheme.primaryContainer else if (res.ok) colorScheme.surfaceContainerHighest else colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = res.message,
                                    style = typography.bodySmall,
                                    color = if (res.ok && res.authenticated) colorScheme.onPrimaryContainer else if (res.ok) colorScheme.onSurface else colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    SiteEditorTab.NETWORK -> {
                        Text("分站点代理策略", style = typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BooruProxyMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = proxyMode == mode,
                                    onClick = { proxyMode = mode },
                                    label = { Text(mode.displayName) }
                                )
                            }
                        }
                        if (proxyMode == BooruProxyMode.HTTP || proxyMode == BooruProxyMode.SOCKS5) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = proxyHost,
                                    onValueChange = { proxyHost = it },
                                    label = { Text("代理主机") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                                OutlinedTextField(
                                    value = proxyPort,
                                    onValueChange = { proxyPort = it.filter(Char::isDigit) },
                                    label = { Text("端口") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = proxyUser,
                                    onValueChange = { proxyUser = it },
                                    label = { Text("代理账号（可选）") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = proxyPass,
                                    onValueChange = { proxyPass = it },
                                    label = { Text("代理密码（可选）") },
                                    singleLine = true,
                                    visualTransformation = secretTransform,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = connectTimeout,
                                onValueChange = { connectTimeout = it.filter(Char::isDigit) },
                                label = { Text("连接超时(秒)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = readTimeout,
                                onValueChange = { readTimeout = it.filter(Char::isDigit) },
                                label = { Text("读取超时(秒)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = minIntervalMs,
                                onValueChange = { minIntervalMs = it.filter(Char::isDigit) },
                                label = { Text("限流间隔(ms)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = customUa,
                            onValueChange = { customUa = it },
                            label = { Text("自定义 User-Agent（留空使用全局默认）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customReferer,
                            onValueChange = { customReferer = it },
                            label = { Text("自定义 Referer（留空默认站点根域名）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = imageProxyPrefix,
                            onValueChange = { imageProxyPrefix = it },
                            label = { Text("图片反代/镜像前缀（可选，如 https://proxy.example/）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customHeadersText,
                            onValueChange = { customHeadersText = it },
                            label = { Text("额外 HTTP 请求头（每行 Key: Value）") },
                            minLines = 2,
                            maxLines = 4,
                            placeholder = { Text("X-Custom-Header: value") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        FilledTonalButton(
                            enabled = !testingNetwork && baseUrl.trim().startsWith("http"),
                            onClick = {
                                scope.launch {
                                    testingNetwork = true
                                    networkDiag = registry.diagnoseSafely(buildDraftSite())
                                    testingNetwork = false
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (testingNetwork) "正在诊断站点网络..." else "测试当前代理与网络连通性")
                        }

                        networkDiag?.let { diag ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (diag.ok) colorScheme.primaryContainer else colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = diag.message,
                                    style = typography.bodySmall,
                                    color = if (diag.ok) colorScheme.onPrimaryContainer else colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("删除", color = colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
        confirmButton = {
            Button(
                enabled = displayName.isNotBlank() && baseUrl.trim().startsWith("http"),
                onClick = { onSave(buildDraftSite()) }
            ) {
                Text("保存")
            }
        }
    )

    if (showWebVerify) {
        PtiloBooruWebVerifyDialog(
            site = buildDraftSite(),
            onDismiss = { showWebVerify = false },
            onApplyCredentials = { syncedCookie, syncedUa ->
                if (syncedCookie.isNotBlank()) cookieHeader = syncedCookie
                if (syncedUa.isNotBlank()) customUa = syncedUa
                showWebVerify = false
            }
        )
    }
}

private fun engineAuthGuide(engine: BooruEngineType): String = when (engine) {
    BooruEngineType.DANBOORU_V2 ->
        "在站点「My Account → API Key」创建密钥，填写用户名与 API Key（使用 HTTP Basic Auth），支持通过 /profile.json 一键校验账号等级。"
    BooruEngineType.GELBOORU_DAPI ->
        "在站点「My Account → Options → API Access Credentials」复制 User ID 与 API Key，系统将自动附加到 DAPI 查询参数。"
    BooruEngineType.MOEBOORU ->
        "填写用户名与 40 位 SHA-1 Password Hash；也可在下方输入明文密码由本地一次性生成对应盐值的 Hash（明文不会落盘）。"
    BooruEngineType.E621 ->
        "在账号设置中启用 API Key 并填写 Login + API Key；建议同时在「网络与代理」设置含用户名的自定义 User-Agent。"
    BooruEngineType.WALLHAVEN ->
        "在 Wallhaven Account Settings 复制 API Key，可解锁完整内容分级与更高每分钟请求配额。"
    BooruEngineType.ANIME_PICTURES ->
        "可通过网页过盾同步登录 Cookie，或填写 Bearer/Session Token 保持已登录状态。"
}
