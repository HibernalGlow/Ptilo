package org.nsh07.pomodoro.ui.booru

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import org.ptilo.infrastructure.booru.BooruDiagnosticResult
import org.ptilo.infrastructure.booru.BooruSourceRegistry
import org.ptilo.infrastructure.booru.GlobalProxyFallback
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruPresetSites
import org.ptilo.core.domain.source.BooruProxyConfig
import org.ptilo.core.domain.source.BooruProxyMode
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.globe

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
internal fun BooruSourcesSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val booru = settings.ptiloExtensions.booru
    val scope = rememberCoroutineScope()
    val diagRegistry = remember(settings.desktopProxyType, settings.desktopProxyHost, settings.desktopProxyPort) {
        BooruSourceRegistry(
            globalProxyProvider = {
                GlobalProxyFallback(
                    type = settings.desktopProxyType,
                    host = settings.desktopProxyHost,
                    port = settings.desktopProxyPort
                )
            }
        )
    }
    var diagResults by remember { mutableStateOf<Map<String, BooruDiagnosticResult>>(emptyMap()) }
    var diagnosing by remember { mutableStateOf(false) }
    var editingSite by remember { mutableStateOf<BooruSiteConfig?>(null) }
    var creatingNewSite by remember { mutableStateOf(false) }
    var blacklistInput by remember(booru.globalBlacklistTags) {
        mutableStateOf(booru.globalBlacklistTags.joinToString("\n"))
    }

    fun updateBooru(transform: (BooruSourcesSettings) -> BooruSourcesSettings) {
        val next = transform(booru)
        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(booru = next)
            )
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        FilledTonalIconButton(
                            onClick = onBack,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp).size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                        }
                    }
                },
                title = { Text("多图源与 Booru", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = detailPaneTopBarColors
            )
        },
        containerColor = detailPaneTopBarColors.containerColor
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = bottomPadding + 24.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "booru-master-toggle") {
                SegmentedListItem(
                    onClick = { updateBooru { it.copy(enabled = !it.enabled) } },
                    leadingContent = { Icon(painterResource(Res.drawable.globe), contentDescription = null) },
                    content = { Text("启用 Booru 多图源浏览与搜索") },
                    supportingContent = { Text("开启后可在搜索页顶部一键切换 Pixiv 与已启用的 Booru 站点") },
                    trailingContent = {
                        Switch(
                            checked = booru.enabled,
                            onCheckedChange = { checked -> updateBooru { it.copy(enabled = checked) } }
                        )
                    },
                    colors = listItemColors,
                    shapes = segmentedListItemShapes(0, 1)
                )
            }

            item(key = "booru-default-rating") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("全局最高内容分级", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ContentRating.GENERAL,
                                ContentRating.SENSITIVE,
                                ContentRating.QUESTIONABLE,
                                ContentRating.EXPLICIT
                            ).forEach { rating ->
                                FilterChip(
                                    selected = booru.defaultMaxRating == rating,
                                    onClick = { updateBooru { it.copy(defaultMaxRating = rating) } },
                                    label = { Text(rating.displayName) }
                                )
                            }
                        }
                    }
                }
            }

            item(key = "booru-sites-header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "站点实例（${booru.sites.count { it.enabled }} / ${booru.sites.size} 已启用）",
                        style = typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            enabled = !diagnosing && booru.sites.any { it.enabled },
                            onClick = {
                                scope.launch {
                                    diagnosing = true
                                    val next = LinkedHashMap(diagResults)
                                    for (target in booru.sites.filter { it.enabled }) {
                                        next[target.id] = diagRegistry.diagnoseSafely(target)
                                    }
                                    diagResults = next
                                    diagnosing = false
                                }
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(if (diagnosing) "诊断中..." else "连接诊断", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { creatingNewSite = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("添加站点", maxLines = 1)
                        }
                    }
                }
            }

            itemsIndexed(booru.sites, key = { _, site -> site.id }) { index, site ->
                val diag = diagResults[site.id]
                SegmentedListItem(
                    onClick = { editingSite = site },
                    content = {
                        Text(
                            text = site.displayName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${site.engineType.displayName} · ${site.normalizedBaseUrl()} · ${site.proxy.mode.displayName}",
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (diag != null) {
                                Text(
                                    text = diag.message,
                                    style = typography.labelSmall,
                                    color = if (diag.ok) colorScheme.primary else colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    trailingContent = {
                        Switch(
                            checked = site.enabled,
                            onCheckedChange = { checked ->
                                updateBooru { current ->
                                    current.copy(
                                        sites = current.sites.map {
                                            if (it.id == site.id) it.copy(enabled = checked) else it
                                        }
                                    )
                                }
                            }
                        )
                    },
                    colors = listItemColors,
                    shapes = segmentedListItemShapes(index, booru.sites.size)
                )
            }

            item(key = "booru-global-blacklist") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("全局标签黑名单（每行一条规则）", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "单行空格分隔表示同时命中（AND），支持 -tag 排除与 rating:e 元标签。",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = blacklistInput,
                            onValueChange = { blacklistInput = it },
                            minLines = 3,
                            maxLines = 6,
                            placeholder = { Text("例如：comic monochrome") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    updateBooru { it.copy(sites = BooruPresetSites.defaults()) }
                                }
                            ) {
                                Text("恢复内置预设")
                            }
                            Button(
                                onClick = {
                                    val parsed = blacklistInput.lines()
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .distinct()
                                    updateBooru { it.copy(globalBlacklistTags = parsed) }
                                }
                            ) {
                                Text("保存黑名单")
                            }
                        }
                    }
                }
            }
        }
    }

    val activeDialogSite = editingSite ?: if (creatingNewSite) {
        BooruSiteConfig(
            id = "booru.custom_${System.currentTimeMillis()}",
            displayName = "",
            engineType = BooruEngineType.DANBOORU_V2,
            baseUrl = "https://",
            enabled = true,
            builtIn = false
        )
    } else null

    if (activeDialogSite != null) {
        BooruSiteEditorDialog(
            initial = activeDialogSite,
            isNew = creatingNewSite,
            onDismiss = {
                editingSite = null
                creatingNewSite = false
            },
            onSave = { saved ->
                updateBooru { current ->
                    val exists = current.sites.any { it.id == saved.id }
                    val nextSites = if (exists) {
                        current.sites.map { if (it.id == saved.id) saved else it }
                    } else {
                        current.sites + saved
                    }
                    current.copy(sites = nextSites)
                }
                editingSite = null
                creatingNewSite = false
            },
            onDelete = if (!activeDialogSite.builtIn && !creatingNewSite) {
                {
                    updateBooru { current ->
                        current.copy(sites = current.sites.filterNot { it.id == activeDialogSite.id })
                    }
                    editingSite = null
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BooruSiteEditorDialog(
    initial: BooruSiteConfig,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (BooruSiteConfig) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var displayName by remember(initial) { mutableStateOf(initial.displayName) }
    var baseUrl by remember(initial) { mutableStateOf(initial.baseUrl) }
    var engineType by remember(initial) { mutableStateOf(initial.engineType) }
    var username by remember(initial) { mutableStateOf(initial.username) }
    var userId by remember(initial) { mutableStateOf(initial.userId) }
    var apiKey by remember(initial) { mutableStateOf(initial.apiKey) }
    var customUa by remember(initial) { mutableStateOf(initial.customUserAgent) }
    var maxRating by remember(initial) { mutableStateOf(initial.maxRating) }
    var proxyMode by remember(initial) { mutableStateOf(initial.proxy.mode) }
    var proxyHost by remember(initial) { mutableStateOf(initial.proxy.host) }
    var proxyPort by remember(initial) { mutableStateOf(initial.proxy.port.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "添加自定义 Booru 站点" else "编辑站点：${initial.displayName}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            ) {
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
                Text("最高内容分级", style = typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(ContentRating.GENERAL, ContentRating.SENSITIVE, ContentRating.QUESTIONABLE, ContentRating.EXPLICIT).forEach { r ->
                        FilterChip(
                            selected = maxRating == r,
                            onClick = { maxRating = r },
                            label = { Text(r.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("账号 Login（Danbooru / e621 可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = userId,
                    onValueChange = { userId = it },
                    label = { Text("User ID（Gelbooru DAPI 必填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key（可选 / Gelbooru 必填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customUa,
                    onValueChange = { customUa = it },
                    label = { Text("自定义 User-Agent（留空使用 Ptilo 默认）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("分站点代理", style = typography.labelLarge)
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
                            label = { Text("主机") },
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
                onClick = {
                    onSave(
                        initial.copy(
                            displayName = displayName.trim(),
                            baseUrl = baseUrl.trim().trimEnd('/'),
                            engineType = engineType,
                            username = username.trim(),
                            userId = userId.trim(),
                            apiKey = apiKey.trim(),
                            customUserAgent = customUa.trim(),
                            maxRating = maxRating,
                            proxy = BooruProxyConfig(
                                mode = proxyMode,
                                host = proxyHost.trim(),
                                port = proxyPort.toIntOrNull()?.coerceIn(1, 65535) ?: 7890
                            )
                        )
                    )
                }
            ) {
                Text("保存")
            }
        }
    )
}
