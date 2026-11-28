package org.nsh07.pomodoro.ui.booru

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.MultiSourceSubscription
import org.ptilo.core.domain.source.SubscriptionCadenceMode
import org.ptilo.core.domain.source.SubscriptionPolicyEngine
import org.ptilo.core.domain.source.SubscriptionSettings
import org.ptilo.core.domain.source.SubscriptionTargetKind
import org.ptilo.infrastructure.booru.MultiSourceSubscriptionEngine

/**
 * 统一跨图源订阅中心弹窗（Phase 2）：
 * - 管理画师/角色/标签组合/系列订阅；
 * - 支持一键增量检查、活跃度自适应频率显示、暂停/恢复与低转化率质量优化建议。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSubscriptionCenterDialog(
    settings: PtiloSettings,
    availableSourceIds: List<String>,
    siteById: Map<String, BooruSiteConfig>,
    subscriptionEngine: MultiSourceSubscriptionEngine,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenSubscriptionQuery: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val subSettings = settings.ptiloExtensions.subscriptions
    val tagGroups = settings.ptiloExtensions.tagWorkspace.tagGroups

    var checking by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showCreateForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newQuery by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf(SubscriptionTargetKind.CHARACTER) }
    var newCadence by remember { mutableStateOf(SubscriptionCadenceMode.ADAPTIVE) }
    var newSources by remember(availableSourceIds) { mutableStateOf(availableSourceIds) }

    fun saveSubscriptions(next: SubscriptionSettings) {
        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(subscriptions = next)
            )
        )
    }

    fun runCheckAll() {
        if (checking || subSettings.subscriptions.isEmpty()) return
        scope.launch {
            checking = true
            statusBanner = "正在增量检查 ${subSettings.subscriptions.count { !it.paused }} 条订阅…"
            val batch = subscriptionEngine.checkAllSubscriptions(
                settings = subSettings,
                booruSettings = settings.ptiloExtensions.booru,
                tagWorkspaceSettings = settings.ptiloExtensions.tagWorkspace,
                defaultSourceIds = availableSourceIds,
                onlyDue = false
            )
            saveSubscriptions(batch.updatedSettings)
            statusBanner = "检查完成：本次共发现 ${batch.totalNewCount} 条新增作品"
            checking = false
        }
    }

    fun runCheckSingle(target: MultiSourceSubscription) {
        if (checking) return
        scope.launch {
            checking = true
            statusBanner = "正在检查「${target.name}」…"
            val outcome = subscriptionEngine.checkSubscription(
                subscription = target,
                booruSettings = settings.ptiloExtensions.booru,
                tagWorkspaceSettings = settings.ptiloExtensions.tagWorkspace,
                defaultSourceIds = availableSourceIds,
                maxSeenKeys = subSettings.maxSeenKeysPerSubscription
            )
            val updatedList = subSettings.subscriptions.map {
                if (it.id == target.id) outcome.updatedSubscription else it
            }
            saveSubscriptions(subSettings.copy(subscriptions = updatedList))
            statusBanner = "「${target.name}」检查完成：新增 ${outcome.newArtworks.size} 条"
            checking = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 700.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "统一订阅中心 (${subSettings.subscriptions.size})",
                            style = typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "跨图源增量追踪 · 活跃度自适应周期 · 质量反馈",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        shape = CircleShape,
                        enabled = !checking && subSettings.subscriptions.isNotEmpty(),
                        onClick = { runCheckAll() }
                    ) { Text(if (checking) "检查中…" else "立即检查全部") }
                    FilledTonalButton(
                        shape = CircleShape,
                        onClick = { showCreateForm = !showCreateForm }
                    ) { Text(if (showCreateForm) "收起新建" else "+ 新建订阅") }
                }

                statusBanner?.let { banner ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = banner,
                            style = typography.bodySmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (showCreateForm) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it },
                                singleLine = true,
                                label = { Text("订阅名称（如：白面鸮新作）") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = newQuery,
                                onValueChange = { newQuery = it },
                                singleLine = true,
                                label = { Text("订阅查询词 / 标签组合（支持 -排除）") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (tagGroups.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(tagGroups.take(6), key = { "grp:${it.id}" }) { group ->
                                        AssistChip(
                                            onClick = {
                                                if (newName.isBlank()) newName = group.name
                                                newQuery = group.toQueryString()
                                            },
                                            label = { Text("填入标签组: ${group.name}", maxLines = 1) }
                                        )
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(SubscriptionTargetKind.entries, key = { it.name }) { kind ->
                                    FilterChip(
                                        selected = newKind == kind,
                                        onClick = { newKind = kind },
                                        label = { Text(kind.displayName, maxLines = 1) }
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(SubscriptionCadenceMode.entries, key = { it.name }) { cadence ->
                                    FilterChip(
                                        selected = newCadence == cadence,
                                        onClick = { newCadence = cadence },
                                        label = { Text(cadence.displayName, maxLines = 1) }
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(availableSourceIds, key = { "src:$it" }) { sid ->
                                    val selected = sid in newSources
                                    val label = if (sid == SourceIds.PIXIV) "Pixiv" else siteById[sid]?.displayName ?: sid
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            newSources = if (selected) newSources - sid else newSources + sid
                                        },
                                        label = { Text(label, maxLines = 1) }
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    shape = CircleShape,
                                    enabled = newName.isNotBlank() && newQuery.isNotBlank(),
                                    onClick = {
                                        val created = MultiSourceSubscription(
                                            id = "sub_${currentTimeMillis()}",
                                            name = newName.trim(),
                                            kind = newKind,
                                            query = newQuery.trim(),
                                            sourceIds = newSources.ifEmpty { availableSourceIds },
                                            cadenceMode = newCadence,
                                            effectiveIntervalMinutes = newCadence.fixedIntervalMinutes ?: 360
                                        )
                                        saveSubscriptions(
                                            subSettings.copy(subscriptions = listOf(created) + subSettings.subscriptions)
                                        )
                                        newName = ""
                                        newQuery = ""
                                        showCreateForm = false
                                    }
                                ) { Text("保存订阅") }
                            }
                        }
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                ) {
                    if (subSettings.subscriptions.isEmpty()) {
                        item(key = "sub-empty") {
                            Text(
                                text = "还没有跨图源订阅。点击「+ 新建订阅」把喜欢的角色、画师或标签组合变成持续更新的信息流。",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    } else {
                        items(subSettings.subscriptions, key = { it.id }) { sub ->
                            val advice = remember(sub) { SubscriptionPolicyEngine.evaluateQualityAdvice(sub) }
                            val intervalHours = (sub.effectiveIntervalMinutes / 60).coerceAtLeast(1)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (sub.paused) colorScheme.surfaceContainer else colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${sub.name} · ${sub.kind.displayName}",
                                                style = typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "查询: ${sub.query} · 周期: 每 ${intervalHours}h (${sub.cadenceMode.displayName})",
                                                style = typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (sub.unreadNewCount > 0) {
                                            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                                                Text(
                                                    text = "+${sub.unreadNewCount} 新",
                                                    style = typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = "累计发现 ${sub.totalDiscoveredCount} · 留存 ${sub.totalKeptCount}" +
                                            (if (sub.paused) " · 已暂停" else "") +
                                            (sub.lastError?.let { " · 告警: $it" }.orEmpty()),
                                        style = typography.labelSmall,
                                        color = if (sub.lastError != null) colorScheme.error else colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (advice != null) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colorScheme.tertiaryContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "订阅质量建议：${advice.message}",
                                                    style = typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colorScheme.onTertiaryContainer
                                                )
                                                Text(
                                                    text = advice.suggestedAction,
                                                    style = typography.labelSmall,
                                                    color = colorScheme.onTertiaryContainer
                                                )
                                            }
                                        }
                                    }

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        contentPadding = PaddingValues(top = 2.dp)
                                    ) {
                                        item(key = "check") {
                                            FilledTonalButton(
                                                shape = CircleShape,
                                                enabled = !checking,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                onClick = { runCheckSingle(sub) }
                                            ) { Text("检查", style = typography.labelSmall) }
                                        }
                                        item(key = "browse") {
                                            FilledTonalButton(
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                onClick = {
                                                    val cleared = subSettings.subscriptions.map {
                                                        if (it.id == sub.id) it.copy(unreadNewCount = 0) else it
                                                    }
                                                    saveSubscriptions(subSettings.copy(subscriptions = cleared))
                                                    onOpenSubscriptionQuery(sub.query)
                                                    onDismiss()
                                                }
                                            ) { Text("去浏览", style = typography.labelSmall) }
                                        }
                                        item(key = "pause") {
                                            TextButton(
                                                onClick = {
                                                    val toggled = subSettings.subscriptions.map {
                                                        if (it.id == sub.id) it.copy(paused = !it.paused) else it
                                                    }
                                                    saveSubscriptions(subSettings.copy(subscriptions = toggled))
                                                }
                                            ) { Text(if (sub.paused) "恢复" else "暂停", style = typography.labelSmall) }
                                        }
                                        item(key = "delete") {
                                            TextButton(
                                                onClick = {
                                                    saveSubscriptions(
                                                        subSettings.copy(subscriptions = subSettings.subscriptions.filterNot { it.id == sub.id })
                                                    )
                                                }
                                            ) { Text("删除", style = typography.labelSmall) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
