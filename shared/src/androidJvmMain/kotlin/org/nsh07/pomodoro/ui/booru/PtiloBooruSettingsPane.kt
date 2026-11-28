package org.nsh07.pomodoro.ui.booru

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.readString
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.screens.backupRestore.rememberFilePickerLauncher
import org.nsh07.pomodoro.ui.settingsScreen.screens.backupRestore.rememberFileSaverLauncher
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.BooruEngineType
import org.ptilo.core.domain.source.BooruPresetSites
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruSourcesSettings
import org.ptilo.core.domain.source.BooruTagTranslator
import org.ptilo.infrastructure.booru.BooruDiagnosticResult
import org.ptilo.infrastructure.booru.BooruSourceRegistry
import org.ptilo.infrastructure.booru.GlobalProxyFallback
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
    var defaultUaInput by remember(booru.defaultUserAgent) { mutableStateOf(booru.defaultUserAgent) }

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
                title = { Text("多图源、账号与网络", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                    supportingContent = { Text("点击下方站点即可分别配置网站账号、API Key、过盾 Cookie 与独立代理") },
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

            item(key = "booru-global-network") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text("全局多图源网络策略", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = defaultUaInput,
                            onValueChange = { defaultUaInput = it },
                            label = { Text("默认 User-Agent（单站未覆盖时生效）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("超时与失败自动重试（当前 ${booru.retryCount} 次）", style = typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0, 1, 2, 3).forEach { count ->
                                FilterChip(
                                    selected = booru.retryCount == count,
                                    onClick = { updateBooru { it.copy(retryCount = count) } },
                                    label = { Text(if (count == 0) "不重试" else "重试 $count 次") }
                                )
                            }
                            if (defaultUaInput.trim() != booru.defaultUserAgent) {
                                FilledTonalButton(
                                    onClick = { updateBooru { it.copy(defaultUserAgent = defaultUaInput.trim()) } },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) { Text("应用 UA") }
                            }
                        }
                    }
                }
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
                val configuredAccounts = booru.sites.count { it.hasAccountCredentials() }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "站点实例（${booru.sites.count { it.enabled }} 启用 · $configuredAccounts 已配账号）",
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
                            Text(if (diagnosing) "诊断中..." else "批量诊断", maxLines = 1)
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
                val hasCred = site.hasAccountCredentials()
                SegmentedListItem(
                    onClick = { editingSite = site },
                    content = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = site.displayName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (hasCred) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = site.credentialStatusSummary(),
                                    style = typography.labelSmall,
                                    color = if (hasCred) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    supportingContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${site.engineType.displayName} · ${site.normalizedBaseUrl()}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${site.proxy.mode.displayName} · 超时 ${site.connectTimeoutSeconds}s/${site.readTimeoutSeconds}s · 限流 ${site.effectiveMinRequestIntervalMs()}ms",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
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

            item(key = "booru-tag-dict-import") {
                var dictInput by remember { mutableStateOf("") }
                var dictFeedback by remember { mutableStateOf<String?>(null) }
                val pickDictFile = rememberFilePickerLauncher(mimeType = "*/*") { file ->
                    scope.launch {
                        runCatching { file.readString() }
                            .onSuccess { raw ->
                                val parsed = BooruTagTranslator.parseImportText(raw)
                                if (parsed.isNotEmpty()) {
                                    updateBooru { it.copy(customTagTranslations = it.customTagTranslations + parsed) }
                                    dictFeedback = "已从文件导入 ${parsed.size} 条标签译文"
                                } else {
                                    dictFeedback = "文件中未识别到有效词条（支持 CSV / TSV / JSON）"
                                }
                            }
                            .onFailure { err ->
                                dictFeedback = "读取词库文件失败：${err.message}"
                            }
                    }
                }
                val exportDictFile = rememberFileSaverLauncher(
                    suggestedName = "ptilo-booru-tags",
                    extension = "csv",
                    content = {
                        booru.customTagTranslations.entries.joinToString("\n") { (k, v) -> "$k,$v" }
                    }
                )
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "自定义标签翻译词库（已导入 ${booru.customTagTranslations.size} 条）",
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "支持从本地文件导入或直接粘贴 CSV（tag,译文）、TSV 或 JSON 映射，自动覆盖内置词典。",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { scope.launch { pickDictFile() } },
                                shape = CircleShape
                            ) { Text("从文件导入 (.csv/.json)") }
                            if (booru.customTagTranslations.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { exportDictFile() },
                                    shape = CircleShape
                                ) { Text("导出 CSV") }
                            }
                        }
                        OutlinedTextField(
                            value = dictInput,
                            onValueChange = { dictInput = it },
                            minLines = 2,
                            maxLines = 5,
                            placeholder = { Text("例如：blue_sky,蓝天\nsunset,日落") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        dictFeedback?.let { msg ->
                            Text(msg, style = typography.labelSmall, color = colorScheme.primary)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            OutlinedButton(
                                enabled = booru.customTagTranslations.isNotEmpty(),
                                onClick = {
                                    updateBooru { it.copy(customTagTranslations = emptyMap()) }
                                    dictFeedback = "已清空自定义词库"
                                }
                            ) { Text("清空词库") }
                            Button(
                                enabled = dictInput.isNotBlank(),
                                onClick = {
                                    val parsed = BooruTagTranslator.parseImportText(dictInput)
                                    if (parsed.isNotEmpty()) {
                                        updateBooru { it.copy(customTagTranslations = it.customTagTranslations + parsed) }
                                        dictInput = ""
                                        dictFeedback = "已导入 ${parsed.size} 条标签译文"
                                    } else {
                                        dictFeedback = "未识别到有效词条，请检查 CSV/JSON 格式"
                                    }
                                }
                            ) { Text("导入并合并") }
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
            registry = diagRegistry,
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
