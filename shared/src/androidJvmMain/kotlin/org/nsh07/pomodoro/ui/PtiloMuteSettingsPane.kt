package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.MuteFilterContext
import org.ptilo.core.domain.PtiloSettings
import java.text.SimpleDateFormat
import java.util.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.search

enum class MuteCategoryTab(val label: String) {
    TAGS("标签屏蔽"),
    ARTISTS("画师屏蔽"),
    WORKS("作品屏蔽")
}

private val PRESET_MUTE_TAGS = listOf("R-18", "R-18G", "AI", "腐", "猎奇", "BL", "百合", "男同", "女装")

/**
 * 设置页中的「屏蔽管理 (Mute Settings)」独立详情面板：
 * - 统一配置标签黑名单、画师黑名单与特定作品单品黑名单
 * - 支持快速预设填充、实时搜索检索与批量清空
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MuteSettingsDetailPane(
    settings: PtiloSettings = PtiloSettings(),
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    managementHeader: (@Composable () -> Unit)? = null,
    embedded: Boolean = false,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null
) {
    val updateSettings = onUpdateSettings ?: LocalPtiloUpdateSettings.current
    val muteFilter = settings.browsing.muteFilter
    val orderedCategories = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.MUTE_CATEGORY)
            .mapNotNull { key -> MuteCategoryTab.entries.find { it.name == key } }
    }
    var selectedCategory by remember { mutableStateOf(orderedCategories.firstOrNull() ?: MuteCategoryTab.TAGS) }
    var searchQuery by remember { mutableStateOf("") }

    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()
    val mutedUsers by PtiloMuteStore.mutedUsers.collectAsState()
    val mutedWorks by PtiloMuteStore.mutedWorks.collectAsState()

    var newTagInput by remember { mutableStateOf("") }
    var newUserIdInput by remember { mutableStateOf("") }
    var newUserNameInput by remember { mutableStateOf("") }
    var newWorkIdInput by remember { mutableStateOf("") }
    var newWorkTitleInput by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    val listContent: LazyListScope.() -> Unit = {
        if (!embedded && managementHeader != null) item(key = "management-header") { managementHeader() }
        if (updateSettings != null) {
            item(key = "mute-context-scope") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("启用内容屏蔽过滤", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "命中屏蔽标签、画师或作品时，按所选上下文自动隐藏",
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = muteFilter.enabled,
                                onCheckedChange = { checked ->
                                    updateSettings(
                                        settings.copy(
                                            browsing = settings.browsing.copy(
                                                muteFilter = muteFilter.copy(enabled = checked)
                                            )
                                        )
                                    )
                                }
                            )
                        }
                        AnimatedVisibility(visible = muteFilter.enabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "按上下文分别控制是否过滤：",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MuteFilterContext.entries.forEach { ctx ->
                                        val active = muteFilter.isEnabledFor(ctx)
                                        FilterChip(
                                            selected = active,
                                            onClick = {
                                                updateSettings(
                                                    settings.copy(
                                                        browsing = settings.browsing.copy(
                                                            muteFilter = muteFilter.withContext(ctx, !active)
                                                        )
                                                    )
                                                )
                                            },
                                            label = { Text(ctx.displayName, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        // 分段导航切换 Tab
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PtiloConnectedTabGroup(
                    items = orderedCategories,
                    selectedItem = selectedCategory,
                    label = { tab ->
                        val count = when (tab) {
                            MuteCategoryTab.TAGS -> mutedTags.size
                            MuteCategoryTab.ARTISTS -> mutedUsers.size
                            MuteCategoryTab.WORKS -> mutedWorks.size
                        }
                        "${tab.label} ($count)"
                    },
                    onSelect = { tab ->
                        selectedCategory = tab
                        searchQuery = ""
                    },
                    fillWidth = true,
                    wrapWhenNarrow = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (feedbackMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedbackMessage!!,
                            style = typography.bodySmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        when (selectedCategory) {
            MuteCategoryTab.TAGS -> {
                // 1. 添加标签输入区
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("添加标签黑名单", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MuteFilledTextField(
                                    value = newTagInput,
                                    onValueChange = { newTagInput = it },
                                    placeholder = "输入要屏蔽的标签...",
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val tag = newTagInput.trim()
                                        if (tag.isNotBlank()) {
                                            PtiloMuteStore.muteTag(tag)
                                            feedbackMessage = "已添加标签「$tag」至黑名单"
                                            newTagInput = ""
                                        }
                                    },
                                    enabled = newTagInput.isNotBlank(),
                                    shape = CircleShape
                                ) {
                                    Icon(painterResource(Res.drawable.add), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("添加")
                                }
                            }

                            // 常见预设标签
                            Text("常见一键预设：", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PRESET_MUTE_TAGS.forEach { preset ->
                                    val isMuted = mutedTags.any { it.tag.equals(preset, ignoreCase = true) }
                                    MuteTagPreset(preset, isMuted) {
                                        if (isMuted) {
                                            PtiloMuteStore.unmuteTag(preset)
                                            feedbackMessage = "已移出标签「$preset」"
                                        } else {
                                            PtiloMuteStore.muteTag(preset)
                                            feedbackMessage = "已屏蔽标签「$preset」"
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. 列表过滤与批量清空
                if (mutedTags.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MuteFilledTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "搜索已屏蔽标签...",
                                leadingSearchIcon = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { showClearDialog = true },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer
                                ),
                                shape = CircleShape
                            ) {
                                Text("清空")
                            }
                        }
                    }
                }

                val filteredTags = if (searchQuery.isBlank()) mutedTags else mutedTags.filter { it.tag.contains(searchQuery.trim(), ignoreCase = true) }
                if (filteredTags.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.surfaceContainerLowest,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        ) {
                            Text(
                                text = if (mutedTags.isEmpty()) "尚未添加任何屏蔽标签" else "未找到匹配的标签",
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(filteredTags, key = { _, item -> "tag_${item.tag}" }) { index, item ->
                        SegmentedListItem(
                            shapes = segmentedListItemShapes(index, filteredTags.size),
                            colors = listItemColors,
                            leadingContent = {
                                val palette = colorScheme.tagStatusColors(TagHighlightKind.BLOCKED)
                                Surface(shape = shapes.extraSmall, color = palette.container, modifier = Modifier.size(32.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        TagStatusMark(TagHighlightKind.BLOCKED, palette.content, 16.dp)
                                    }
                                }
                            },
                            trailingContent = {
                                IconButton(onClick = {
                                    PtiloMuteStore.unmuteTag(item.tag)
                                    feedbackMessage = "已解除标签「${item.tag}」屏蔽"
                                }) {
                                    Icon(painterResource(Res.drawable.delete), contentDescription = "解除屏蔽 ${item.tag}", tint = colorScheme.error)
                                }
                            },
                            supportingContent = {
                                Text("添加时间: ${dateFormatter.format(Date(item.createdAt))}", style = typography.bodySmall)
                            }
                        ) {
                            Text(item.tag, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            MuteCategoryTab.ARTISTS -> {
                // 1. 添加画师输入区
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("添加画师黑名单", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MuteFilledTextField(
                                    value = newUserIdInput,
                                    onValueChange = { newUserIdInput = it },
                                    placeholder = "画师 UID",
                                    modifier = Modifier.weight(1f)
                                )
                                MuteFilledTextField(
                                    value = newUserNameInput,
                                    onValueChange = { newUserNameInput = it },
                                    placeholder = "名称 (选填)",
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val uid = newUserIdInput.trim().toLongOrNull()
                                        if (uid != null && uid > 0) {
                                            PtiloMuteStore.muteUser(uid, newUserNameInput.trim().ifBlank { "User #$uid" })
                                            feedbackMessage = "已屏蔽画师 UID: $uid"
                                            newUserIdInput = ""
                                            newUserNameInput = ""
                                        } else {
                                            feedbackMessage = "请输入合法的纯数字画师 UID"
                                        }
                                    },
                                    enabled = newUserIdInput.isNotBlank(),
                                    shape = CircleShape
                                ) {
                                    Icon(painterResource(Res.drawable.add), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("添加")
                                }
                            }
                        }
                    }
                }

                // 2. 列表与清空
                if (mutedUsers.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MuteFilledTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "搜索画师/UID...",
                                leadingSearchIcon = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { showClearDialog = true },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer
                                ),
                                shape = CircleShape
                            ) {
                                Text("清空")
                            }
                        }
                    }
                }

                val filteredUsers = if (searchQuery.isBlank()) mutedUsers else mutedUsers.filter {
                    it.userName.contains(searchQuery.trim(), ignoreCase = true) || it.userId.toString().contains(searchQuery.trim())
                }
                if (filteredUsers.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.surfaceContainerLowest,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        ) {
                            Text(
                                text = if (mutedUsers.isEmpty()) "尚未添加任何屏蔽画师" else "未找到匹配的画师",
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(filteredUsers, key = { _, item -> "user_${item.userId}" }) { index, item ->
                        SegmentedListItem(
                            shapes = segmentedListItemShapes(index, filteredUsers.size),
                            colors = listItemColors,
                            leadingContent = {
                                Surface(shape = CircleShape, color = colorScheme.errorContainer.copy(alpha = 0.6f), modifier = Modifier.size(32.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(painterResource(Res.drawable.gavel), contentDescription = null, tint = colorScheme.error, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            trailingContent = {
                                IconButton(onClick = {
                                    PtiloMuteStore.unmuteUser(item.userId)
                                    feedbackMessage = "已解除画师「${item.userName}」屏蔽"
                                }) {
                                    Icon(painterResource(Res.drawable.delete), contentDescription = "删除", tint = colorScheme.error)
                                }
                            },
                            supportingContent = {
                                Text("UID: ${item.userId} · 添加于 ${dateFormatter.format(Date(item.createdAt))}", style = typography.bodySmall)
                            }
                        ) {
                            Text(item.userName, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            MuteCategoryTab.WORKS -> {
                // 1. 添加作品输入区
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("添加作品单品黑名单", style = typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MuteFilledTextField(
                                    value = newWorkIdInput,
                                    onValueChange = { newWorkIdInput = it },
                                    placeholder = "作品 ID",
                                    modifier = Modifier.weight(1f)
                                )
                                MuteFilledTextField(
                                    value = newWorkTitleInput,
                                    onValueChange = { newWorkTitleInput = it },
                                    placeholder = "备注 (选填)",
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        val id = newWorkIdInput.trim().toLongOrNull()
                                        if (id != null && id > 0) {
                                            PtiloMuteStore.muteWork(id, newWorkTitleInput.trim().ifBlank { "Work #$id" })
                                            feedbackMessage = "已屏蔽单品插画 ID: $id"
                                            newWorkIdInput = ""
                                            newWorkTitleInput = ""
                                        } else {
                                            feedbackMessage = "请输入合法的纯数字插画 ID"
                                        }
                                    },
                                    enabled = newWorkIdInput.isNotBlank(),
                                    shape = CircleShape
                                ) {
                                    Icon(painterResource(Res.drawable.add), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("添加")
                                }
                            }
                        }
                    }
                }

                // 2. 列表与清空
                if (mutedWorks.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MuteFilledTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "搜索标题/ID...",
                                leadingSearchIcon = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { showClearDialog = true },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer
                                ),
                                shape = CircleShape
                            ) {
                                Text("清空")
                            }
                        }
                    }
                }

                val filteredWorks = if (searchQuery.isBlank()) mutedWorks else mutedWorks.filter {
                    it.title.contains(searchQuery.trim(), ignoreCase = true) || it.workId.toString().contains(searchQuery.trim())
                }
                if (filteredWorks.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.surfaceContainerLowest,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        ) {
                            Text(
                                text = if (mutedWorks.isEmpty()) "尚未添加任何屏蔽作品" else "未找到匹配的作品",
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(filteredWorks, key = { _, item -> "work_${item.workId}" }) { index, item ->
                        SegmentedListItem(
                            shapes = segmentedListItemShapes(index, filteredWorks.size),
                            colors = listItemColors,
                            leadingContent = {
                                Surface(shape = CircleShape, color = colorScheme.errorContainer.copy(alpha = 0.6f), modifier = Modifier.size(32.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(painterResource(Res.drawable.gavel), contentDescription = null, tint = colorScheme.error, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            trailingContent = {
                                IconButton(onClick = {
                                    PtiloMuteStore.unmuteWork(item.workId)
                                    feedbackMessage = "已解除作品 #${item.workId} 屏蔽"
                                }) {
                                    Icon(painterResource(Res.drawable.delete), contentDescription = "删除", tint = colorScheme.error)
                                }
                            },
                            supportingContent = {
                                Text("ID: ${item.workId} · 添加于 ${dateFormatter.format(Date(item.createdAt))}", style = typography.bodySmall)
                            }
                        ) {
                            Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (embedded) {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
            modifier = Modifier.fillMaxSize(),
            content = listContent
        )
    } else {
        DetailPaneScaffold(
            title = if (managementHeader == null) "屏蔽管理" else LocalPtiloStrings.current.catMuteTitle,
            subtitle = "过滤不感兴趣的标签、画师或单品插画",
            bottomPadding = bottomPadding,
            onBack = onBack,
            content = listContent
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清空全部${selectedCategory.label}？") },
            text = { Text("确定要清除所有已屏蔽的${selectedCategory.label}吗？此操作不可逆。") },
            confirmButton = {
                Button(
                    onClick = {
                        when (selectedCategory) {
                            MuteCategoryTab.TAGS -> PtiloMuteStore.clearAllTags()
                            MuteCategoryTab.ARTISTS -> PtiloMuteStore.clearAllUsers()
                            MuteCategoryTab.WORKS -> PtiloMuteStore.clearAllWorks()
                        }
                        showClearDialog = false
                        feedbackMessage = "已清空${selectedCategory.label}"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                ) {
                    Text("清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun MuteFilledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingSearchIcon: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHighest,
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = if (leadingSearchIcon) {
                {
                    Icon(
                        painterResource(Res.drawable.search),
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else null,
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
