package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloConnectedTabGroup
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthLoginStartDto
import org.ptilo.infrastructure.network.OAuthConfigStore
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.pfp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AuthManageDialog(
    accounts: List<AccountSummaryDto>,
    activeAccount: AccountSummaryDto?,
    onStartPkce: () -> AuthLoginStartDto?,
    onCompletePkce: suspend (String, String) -> Pair<Boolean, String>,
    onRefreshTokenLogin: suspend (String) -> Pair<Boolean, String>,
    onCopyRefreshToken: (Long) -> String?,
    onSwitch: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val clipboardManager = LocalClipboardManager.current
    val oauthLauncher = LocalPtiloOAuthLauncher.current
    var pkce by remember { mutableStateOf<AuthLoginStartDto?>(null) }
    var codeInput by remember { mutableStateOf("") }
    var refreshInput by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var lastHandledCallback by remember { mutableStateOf("") }

    fun submitPkce(rawCallback: String, session: AuthLoginStartDto) {
        if (busy || rawCallback.isBlank()) return
        busy = true
        feedback = "正在与 Pixiv OAuth 交换凭据..."
        scope.launch {
            val (ok, msg) = onCompletePkce(rawCallback, session.codeVerifier)
            feedback = msg
            busy = false
            if (ok) onDismiss()
        }
    }

    // 1. 监听系统级 pixiv:// URL Scheme / Android Deep Link 回调
    LaunchedEffect(pkce) {
        val session = pkce ?: return@LaunchedEffect
        PtiloOAuthCallbackBus.callbacks.collect { uri ->
            if (uri != lastHandledCallback && PtiloOAuthCallbackBus.isPixivCallback(uri)) {
                lastHandledCallback = uri
                codeInput = uri
                submitPkce(uri, session)
            }
        }
    }

    // 2. 剪贴板自动识别（未注册 pixiv:// 时，复制回调链接即自动完成登录）
    LaunchedEffect(pkce) {
        val session = pkce ?: return@LaunchedEffect
        val initialClip = runCatching { clipboardManager.getText()?.text.orEmpty() }.getOrDefault("")
        while (true) {
            delay(800L)
            if (busy) continue
            val clip = runCatching { clipboardManager.getText()?.text.orEmpty().trim() }.getOrDefault("")
            if (clip.isNotBlank() && clip != initialClip && clip != lastHandledCallback && PtiloOAuthCallbackBus.isPixivCallback(clip)) {
                lastHandledCallback = clip
                codeInput = clip
                submitPkce(clip, session)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.expressiveDialogEntrance(),
        shape = shapes.extraLargeIncreased,
        title = { Text("Pixiv 账号登录与切换", style = typography.titleLargeEmphasized) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (accounts.isNotEmpty()) {
                    Text("已保存账号（与 CLI 共享）", style = typography.labelLarge, color = colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        accounts.forEachIndexed { index, acc ->
                            val isCur = activeAccount?.userId == acc.userId
                            SegmentedListItem(
                                onClick = { onSwitch(acc.userId) },
                                selected = isCur,
                                leadingContent = { Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(24.dp)) },
                                content = { Text(acc.userName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("@${acc.userAccount} • UID ${acc.userId}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            FilledTonalButton(
                                                onClick = {
                                                    val token = onCopyRefreshToken(acc.userId)
                                                    if (token.isNullOrBlank()) {
                                                        feedback = "该账号暂无可复制的 Refresh Token"
                                                    } else {
                                                        clipboardManager.setText(AnnotatedString(token))
                                                        feedback = "已复制 ${acc.userName} 的 Refresh Token"
                                                    }
                                                },
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) { Text("复制 RT", style = typography.labelSmall, maxLines = 1) }
                                            TextButton(
                                                onClick = { onRemove(acc.userId) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) { Text("移除", style = typography.labelSmall, maxLines = 1) }
                                        }
                                    }
                                },
                                colors = listItemColors,
                                shapes = segmentedListItemShapes(index, accounts.size)
                            )
                        }
                    }
                    HorizontalDivider()
                }

                PtiloConnectedTabGroup(
                    items = listOf(1, 0),
                    selectedItem = mode,
                    label = { m -> if (m == 1) "浏览器 PKCE 登录" else "Refresh Token 登录" },
                    onSelect = { mode = it },
                    fillWidth = true,
                    wrapWhenNarrow = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (mode == 0) {
                    OutlinedTextField(
                        value = refreshInput,
                        onValueChange = { refreshInput = it },
                        label = { Text("Pixiv Refresh Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (busy) return@Button
                            busy = true
                            feedback = "正在验证 Refresh Token..."
                            scope.launch {
                                val (ok, msg) = onRefreshTokenLogin(refreshInput)
                                feedback = msg
                                busy = false
                                if (ok) onDismiss()
                            }
                        },
                        enabled = !busy && refreshInput.isNotBlank(),
                        shape = CircleShape
                    ) { Text(if (busy) "登录中..." else "登录并激活") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (oauthLauncher != null) {
                            Button(
                                onClick = {
                                    val session = onStartPkce()
                                    pkce = session
                                    if (session != null) {
                                        feedback = "正在打开内置浏览器，登录完成后会自动拦截回调..."
                                        oauthLauncher.openLogin(
                                            loginUrl = session.loginUrl,
                                            onCallbackCaptured = { uri ->
                                                codeInput = uri
                                                submitPkce(uri, session)
                                            },
                                            onError = { err -> feedback = err }
                                        )
                                    }
                                },
                                enabled = !busy,
                                shape = CircleShape
                            ) { Text("内置浏览器登录（推荐）") }
                        }

                        FilledTonalButton(
                            onClick = {
                                val session = onStartPkce()
                                pkce = session
                                if (session != null) {
                                    runCatching { uriHandler.openUri(session.loginUrl) }
                                    feedback = "已在系统浏览器打开，登录后将自动拦截 pixiv:// 回调或识别剪贴板"
                                }
                            },
                            enabled = !busy,
                            shape = CircleShape
                        ) { Text(if (oauthLauncher != null) "外部浏览器" else "浏览器 PKCE 登录") }
                    }

                    pkce?.let { session ->
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            label = { Text("自动捕获或手动粘贴 pixiv:// 回调 URL / code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { submitPkce(codeInput, session) },
                            enabled = !busy && codeInput.isNotBlank(),
                            shape = CircleShape
                        ) { Text(if (busy) "正在交换 OAuth Token..." else "完成 PKCE 登录") }
                    }
                }

                var showOAuthConfig by remember { mutableStateOf(!OAuthConfigStore.isConfigured()) }
                var clientIdInput by remember { mutableStateOf(OAuthConfigStore.loadAppId()) }
                var clientSecretInput by remember { mutableStateOf(OAuthConfigStore.loadAppKey()) }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (OAuthConfigStore.isConfigured()) "OAuth 客户端参数（已配置）" else "首次登录需配置 Pixiv OAuth 客户端参数",
                        style = typography.labelLarge,
                        color = if (OAuthConfigStore.isConfigured()) colorScheme.onSurfaceVariant else colorScheme.error
                    )
                    TextButton(onClick = { showOAuthConfig = !showOAuthConfig }) {
                        Text(if (showOAuthConfig) "收起" else "编辑")
                    }
                }
                if (showOAuthConfig) {
                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = { clientIdInput = it },
                        label = { Text("Client ID (PTILO_OAUTH_APP_ID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = clientSecretInput,
                        onValueChange = { clientSecretInput = it },
                        label = { Text("Client Secret (PTILO_OAUTH_APP_KEY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                OAuthConfigStore.save(clientIdInput, clientSecretInput)
                                showOAuthConfig = false
                                feedback = "已保存至 ~/.ptilo/oauth.properties（桌面端与 CLI 通用）"
                            },
                            enabled = clientIdInput.isNotBlank() && clientSecretInput.isNotBlank(),
                            shape = CircleShape
                        ) { Text("保存配置") }

                        val activeSession = pkce
                        if (activeSession != null && codeInput.isNotBlank()) {
                            Button(
                                onClick = {
                                    OAuthConfigStore.save(clientIdInput, clientSecretInput)
                                    showOAuthConfig = false
                                    submitPkce(codeInput, activeSession)
                                },
                                enabled = !busy && clientIdInput.isNotBlank() && clientSecretInput.isNotBlank(),
                                shape = CircleShape
                            ) { Text("保存并完成登录") }
                        }
                    }
                }

                feedback?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(it, style = typography.bodySmall, color = colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}
