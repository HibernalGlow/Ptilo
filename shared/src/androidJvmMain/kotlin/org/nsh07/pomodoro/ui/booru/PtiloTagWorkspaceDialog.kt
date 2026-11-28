package org.nsh07.pomodoro.ui.booru

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.source.BooruTagTranslator
import org.ptilo.core.domain.source.TagGroup
import org.ptilo.core.domain.source.TagGroupCategory
import org.ptilo.core.domain.source.TagWorkspaceEngine

private enum class TagWorkspaceTab(val label: String) {
    FAVORITES("常用与历史"),
    GROUPS("标签组"),
    COOCCURRENCE("共现探索"),
    BLACKLIST("黑名单")
}

/**
 * Material 3 Expressive 标签工作台弹窗（Phase 1）：
 * - Favorite Tags & 最近使用频率统计
 * - 分类标签组（角色/画风/服装/构图/主题）多选一键组合查询
 * - 基于当前作品集的标签共现占比探索 + 内置/自定义标签关系
 * - 全局黑名单与分图源独立黑名单管理
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PtiloTagWorkspaceDialog(
    settings: PtiloSettings,
    currentQuery: String,
    loadedArtworks: List<UnifiedArtwork>,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onApplyQuery: (String) -> Unit,
    onAppendTag: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val workspace = settings.ptiloExtensions.tagWorkspace
    val booru = settings.ptiloExtensions.booru
    val customDict = booru.customTagTranslations
    var activeTab by remember { mutableStateOf(TagWorkspaceTab.FAVORITES) }

    var newFavInput by remember { mutableStateOf("") }
    var selectedGroupIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var newGroupCategory by remember { mutableStateOf(TagGroupCategory.CHARACTER) }
    var newGroupInclude by remember { mutableStateOf("") }
    var newGroupExclude by remember { mutableStateOf("") }

    var coAnchor by remember(currentQuery) {
        mutableStateOf(
            currentQuery.trim().split(Regex("\\s+")).firstOrNull { it.isNotBlank() && !it.startsWith("-") }
                ?: workspace.favoriteTags.firstOrNull().orEmpty()
        )
    }

    var blacklistTargetSiteId by remember { mutableStateOf<String?>(null) } // null = 全局
    var newBlacklistRule by remember { mutableStateOf("") }

    fun updateTagWorkspace(transform: (org.ptilo.core.domain.source.TagWorkspaceSettings) -> org.ptilo.core.domain.source.TagWorkspaceSettings) {
        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(
                    tagWorkspace = transform(settings.ptiloExtensions.tagWorkspace)
                )
            )
        )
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
                .heightIn(max = 680.dp)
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
                            text = "标签工作台",
                            style = typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "常用标签 · 组合查询 · 共现探索 · 分源黑名单",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(TagWorkspaceTab.entries, key = { it.name }) { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }

                when (activeTab) {
                    TagWorkspaceTab.FAVORITES -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = newFavInput,
                                onValueChange = { newFavInput = it },
                                singleLine = true,
                                placeholder = { Text("添加常用标签（如 blue_eyes / 白面鸮）", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                shape = CircleShape,
                                onClick = {
                                    val clean = newFavInput.trim()
                                    if (clean.isNotEmpty()) {
                                        updateTagWorkspace { tw ->
                                            tw.copy(favoriteTags = (listOf(clean) + tw.favoriteTags).distinct())
                                        }
                                        newFavInput = ""
                                    }
                                }
                            ) { Text("收藏") }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                        ) {
                            item(key = "fav-list") {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Text(
                                            text = "常用标签 (${workspace.favoriteTags.size}) · 点击追加检索",
                                            style = typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (workspace.favoriteTags.isEmpty()) {
                                            Text(
                                                text = "暂无常用标签，可在上方输入添加。",
                                                style = typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                workspace.favoriteTags.forEach { tag ->
                                                    val display = BooruTagTranslator.formatLabel(tag, customOverrides = customDict)
                                                    AssistChip(
                                                        onClick = { onAppendTag(tag) },
                                                        label = { Text(display, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                        trailingIcon = {
                                                            Text(
                                                                text = "×",
                                                                style = typography.labelMedium,
                                                                modifier = Modifier.clickable {
                                                                    updateTagWorkspace { tw ->
                                                                        tw.copy(favoriteTags = tw.favoriteTags.filterNot { it == tag })
                                                                    }
                                                                }.padding(horizontal = 4.dp)
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "recent-history") {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Text(
                                            text = "最近使用与频率 (${workspace.recentTagHistory.size})",
                                            style = typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (workspace.recentTagHistory.isEmpty()) {
                                            Text(
                                                text = "在跨源搜索执行检索后，这里会自动统计高频标签。",
                                                style = typography.bodySmall,
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                workspace.recentTagHistory.take(24).forEach { entry ->
                                                    AssistChip(
                                                        onClick = { onAppendTag(entry.tag) },
                                                        label = { Text("${entry.tag} · ${entry.count}次", maxLines = 1) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    TagWorkspaceTab.GROUPS -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "多选标签组后可一键生成组合查询",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FilledTonalButton(
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                onClick = { showCreateGroup = !showCreateGroup }
                            ) { Text(if (showCreateGroup) "收起新建" else "+ 新建标签组") }
                        }

                        if (showCreateGroup) {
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
                                        value = newGroupName,
                                        onValueChange = { newGroupName = it },
                                        singleLine = true,
                                        label = { Text("组名（如：白面鸮 / 校服厚涂）") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(TagGroupCategory.entries, key = { it.name }) { cat ->
                                            FilterChip(
                                                selected = newGroupCategory == cat,
                                                onClick = { newGroupCategory = cat },
                                                label = { Text(cat.displayName, maxLines = 1) }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = newGroupInclude,
                                        onValueChange = { newGroupInclude = it },
                                        singleLine = true,
                                        label = { Text("包含标签（空格分隔）") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = newGroupExclude,
                                        onValueChange = { newGroupExclude = it },
                                        singleLine = true,
                                        label = { Text("排除标签（可选，空格分隔）") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            shape = CircleShape,
                                            enabled = newGroupName.isNotBlank() && newGroupInclude.isNotBlank(),
                                            onClick = {
                                                val created = TagGroup(
                                                    id = "tg_${currentTimeMillis()}",
                                                    name = newGroupName.trim(),
                                                    category = newGroupCategory,
                                                    includeTags = newGroupInclude.trim().split(Regex("\\s+")).filter { it.isNotEmpty() },
                                                    excludeTags = newGroupExclude.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                                                )
                                                updateTagWorkspace { tw ->
                                                    tw.copy(tagGroups = listOf(created) + tw.tagGroups)
                                                }
                                                newGroupName = ""
                                                newGroupInclude = ""
                                                newGroupExclude = ""
                                                showCreateGroup = false
                                            }
                                        ) { Text("保存标签组") }
                                    }
                                }
                            }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                        ) {
                            if (workspace.tagGroups.isEmpty()) {
                                item(key = "empty-groups") {
                                    Text(
                                        text = "还没有标签组。可按角色、画风、服装、构图分别建组，再勾选用作组合查询。",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                }
                            } else {
                                items(workspace.tagGroups, key = { it.id }) { group ->
                                    val isChecked = group.id in selectedGroupIds
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isChecked) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable {
                                                selectedGroupIds = if (isChecked) selectedGroupIds - group.id else selectedGroupIds + group.id
                                            }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = "${if (isChecked) "✓ " else ""}[${group.category.displayName}] ${group.name}",
                                                    style = typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isChecked) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = group.toQueryString(),
                                                    style = typography.bodySmall,
                                                    color = if (isChecked) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            TextButton(
                                                onClick = {
                                                    selectedGroupIds = selectedGroupIds - group.id
                                                    updateTagWorkspace { tw ->
                                                        tw.copy(tagGroups = tw.tagGroups.filterNot { it.id == group.id })
                                                    }
                                                }
                                            ) { Text("删除") }
                                        }
                                    }
                                }
                            }
                        }

                        if (selectedGroupIds.isNotEmpty()) {
                            val chosenGroups = workspace.tagGroups.filter { it.id in selectedGroupIds }
                            val composed = TagWorkspaceEngine.composeGroupsQuery(chosenGroups)
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = composed,
                                        style = typography.bodySmall,
                                        color = colorScheme.onSecondaryContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        shape = CircleShape,
                                        onClick = {
                                            onApplyQuery(composed)
                                            onDismiss()
                                        }
                                    ) { Text("组合搜索") }
                                }
                            }
                        }
                    }

                    TagWorkspaceTab.COOCCURRENCE -> {
                        OutlinedTextField(
                            value = coAnchor,
                            onValueChange = { coAnchor = it },
                            singleLine = true,
                            label = { Text("锚点标签（分析与它共现的关联标签）") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        val coItems = remember(coAnchor, loadedArtworks, customDict) {
                            TagWorkspaceEngine.computeCooccurrence(
                                anchorTag = coAnchor,
                                artworks = loadedArtworks,
                                limit = 20,
                                customTranslations = customDict
                            )
                        }
                        val relations = remember(coAnchor, workspace) {
                            val clean = coAnchor.trim().lowercase()
                            if (clean.isEmpty()) emptyList()
                            else TagWorkspaceEngine.allRelations(workspace).filter {
                                it.sourceTag.equals(clean, ignoreCase = true) ||
                                    it.targetTag.equals(clean, ignoreCase = true)
                            }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                        ) {
                            if (relations.isNotEmpty()) {
                                item(key = "rel-section") {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Text("标签关系（父子 / 同义 / 关联）", style = typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                relations.forEach { rel ->
                                                    val target = if (rel.sourceTag.equals(coAnchor.trim(), ignoreCase = true)) rel.targetTag else rel.sourceTag
                                                    AssistChip(
                                                        onClick = {
                                                            coAnchor = target
                                                            onAppendTag(target)
                                                        },
                                                        label = { Text("${rel.kind.displayName}: $target", maxLines = 1) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (coItems.isEmpty()) {
                                item(key = "co-empty") {
                                    Text(
                                        text = if (loadedArtworks.isEmpty()) {
                                            "当前结果流为空，先执行一次搜索后即可基于作品集自动统计共现标签。"
                                        } else {
                                            "当前已加载的 ${loadedArtworks.size} 张作品中未命中「$coAnchor」的共现数据。"
                                        },
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                items(coItems, key = { it.tag }) { item ->
                                    val label = BooruTagTranslator.formatLabel(item.tag, item.translatedName, customDict)
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable { onAppendTag(item.tag) }
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "${item.percentage}% (${item.cooccurrenceCount}/${item.totalAnchorWorks})",
                                                    style = typography.labelSmall,
                                                    color = colorScheme.primary
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { item.ratio },
                                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    TagWorkspaceTab.BLACKLIST -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item(key = "bl-global") {
                                FilterChip(
                                    selected = blacklistTargetSiteId == null,
                                    onClick = { blacklistTargetSiteId = null },
                                    label = { Text("全局黑名单 (${booru.globalBlacklistTags.size})", maxLines = 1) }
                                )
                            }
                            items(booru.enabledSites(), key = { it.id }) { site ->
                                FilterChip(
                                    selected = blacklistTargetSiteId == site.id,
                                    onClick = { blacklistTargetSiteId = site.id },
                                    label = { Text("${site.displayName} (${site.blacklistTags.size})", maxLines = 1) }
                                )
                            }
                        }

                        val currentRules = if (blacklistTargetSiteId == null) {
                            booru.globalBlacklistTags
                        } else {
                            booru.sites.firstOrNull { it.id == blacklistTargetSiteId }?.blacklistTags.orEmpty()
                        }

                        fun saveRules(nextRules: List<String>) {
                            val clean = nextRules.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                            val nextBooru = if (blacklistTargetSiteId == null) {
                                booru.copy(globalBlacklistTags = clean)
                            } else {
                                booru.copy(
                                    sites = booru.sites.map { s ->
                                        if (s.id == blacklistTargetSiteId) s.copy(blacklistTags = clean) else s
                                    }
                                )
                            }
                            onUpdateSettings(
                                settings.copy(
                                    ptiloExtensions = settings.ptiloExtensions.copy(booru = nextBooru)
                                )
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = newBlacklistRule,
                                onValueChange = { newBlacklistRule = it },
                                singleLine = true,
                                placeholder = { Text("支持多标签 AND / -排除 / rating:e", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                shape = CircleShape,
                                onClick = {
                                    if (newBlacklistRule.isNotBlank()) {
                                        saveRules(listOf(newBlacklistRule.trim()) + currentRules)
                                        newBlacklistRule = ""
                                    }
                                }
                            ) { Text("添加") }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f, fill = false).fillMaxWidth()
                        ) {
                            if (currentRules.isEmpty()) {
                                item(key = "bl-empty") {
                                    Text(
                                        text = "当前范围暂无黑名单规则。",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                items(currentRules, key = { it }) { rule ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = rule,
                                                style = typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = { saveRules(currentRules.filterNot { it == rule }) }
                                            ) { Text("移除") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
