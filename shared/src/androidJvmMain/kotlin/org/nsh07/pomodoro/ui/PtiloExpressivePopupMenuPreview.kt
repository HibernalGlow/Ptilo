package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.dnd
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.search

/**
 * 离线静态菜单内容展示器，用于在 IDE Preview 中无交互状态下直接静态渲染菜单卡片。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StaticExpressiveMenuPreviewCard(
    header: PtiloMenuHeaderData?,
    groups: List<PtiloMenuGroupData>,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.widthIn(min = 220.dp, max = 320.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (header != null) {
                PtiloExpressiveMenuHeader(header = header)
            }

            val validGroups = groups.filter { it.items.isNotEmpty() }
            val groupCount = validGroups.size

            validGroups.forEachIndexed { groupIndex, group ->
                val groupShape = MenuDefaults.groupShape(groupIndex, groupCount)
                DropdownMenuGroup(shapes = groupShape) {
                    if (!group.label.isNullOrBlank()) {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    val itemCount = group.items.size
                    group.items.forEachIndexed { itemIndex, item ->
                        val itemShape = resolveMenuItemShape(itemIndex, itemCount)
                        PtiloExpressiveMenuItemRow(
                            item = item,
                            shape = itemShape,
                            onItemClick = {}
                        )
                    }
                }

                if (groupIndex < groupCount - 1) {
                    Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                }
            }
        }
    }
}

@Preview(name = "Expressive Tag Action Menu - Light 400dp", widthDp = 400, heightDp = 890)
@Composable
private fun PtiloTagActionMenuPreviewLight() {
    PtiloTomatoTheme(darkTheme = false, seedColor = Color.White, blackTheme = false) {
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "系统通用 Expressive 菜单 · 标签操作",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.primary
                )

                // 交互标签样例行
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DetailExpressiveTagChip(
                        tag = "オリジナル",
                        copyText = "オリジナル",
                        translatedName = "原创",
                        onClick = {}
                    )
                    DetailExpressiveTagChip(
                        tag = "星空",
                        copyText = "星空",
                        selectable = true,
                        selected = true,
                        onClick = {}
                    )
                }

                // 静态渲染标签长按弹出的一系列操作菜单预览
                StaticExpressiveMenuPreviewCard(
                    header = PtiloMenuHeaderData(
                        title = "#オリジナル",
                        subtitle = "翻译：原创",
                        icon = Res.drawable.label,
                        badgeText = "已收藏",
                        badgeContainerColor = colorScheme.tertiaryContainer,
                        badgeContentColor = colorScheme.onTertiaryContainer
                    ),
                    groups = listOf(
                        PtiloMenuGroupData(
                            label = "偏好与过滤",
                            items = listOf(
                                PtiloMenuItemData(
                                    id = "fav",
                                    title = "取消收藏标签",
                                    subtitle = "当前已加入收藏高亮库",
                                    icon = Res.drawable.favorite,
                                    isEmphasized = true,
                                    onClick = {}
                                ),
                                PtiloMenuItemData(
                                    id = "mute",
                                    title = "屏蔽此标签",
                                    subtitle = "全应用过滤包含此标签的作品",
                                    icon = Res.drawable.dnd,
                                    isDestructive = true,
                                    onClick = {}
                                )
                            )
                        ),
                        PtiloMenuGroupData(
                            label = "搜索与筛选",
                            items = listOf(
                                PtiloMenuItemData(
                                    id = "search",
                                    title = "搜索此标签",
                                    subtitle = "检索并浏览相关作品",
                                    icon = Res.drawable.search,
                                    onClick = {}
                                ),
                                PtiloMenuItemData(
                                    id = "combo",
                                    title = "加入多标签组合搜索",
                                    subtitle = "合并多个标签精确筛选",
                                    icon = Res.drawable.label,
                                    onClick = {}
                                )
                            )
                        ),
                        PtiloMenuGroupData(
                            label = "剪贴板与链接",
                            items = listOf(
                                PtiloMenuItemData(
                                    id = "copy_name",
                                    title = "复制标签原名",
                                    subtitle = "オリジナル",
                                    iconContent = { ExpressiveCopyIcon(color = colorScheme.onSurfaceVariant) },
                                    onClick = {}
                                ),
                                PtiloMenuItemData(
                                    id = "copy_trans",
                                    title = "复制中文翻译",
                                    subtitle = "原创",
                                    iconContent = { ExpressiveCopyIcon(color = colorScheme.onSurfaceVariant) },
                                    onClick = {}
                                ),
                                PtiloMenuItemData(
                                    id = "open_pixiv",
                                    title = "在 Pixiv 网页查看",
                                    subtitle = "打开默认浏览器",
                                    icon = Res.drawable.open_in_browser,
                                    onClick = {}
                                )
                            )
                        )
                    )
                )
            }
        }
    }
}

@Preview(name = "Expressive Tag Action Menu - Dark 360dp", widthDp = 360, heightDp = 780)
@Composable
private fun PtiloTagActionMenuPreviewDarkNarrow() {
    PtiloTomatoTheme(darkTheme = true, seedColor = Color.White, blackTheme = false) {
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "360dp 窄屏基线 · 暗黑主题验证",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.primary
                )

                StaticExpressiveMenuPreviewCard(
                    header = PtiloMenuHeaderData(
                        title = "#女の子",
                        subtitle = "翻译：女孩子",
                        icon = Res.drawable.label,
                        badgeText = "已屏蔽",
                        badgeContainerColor = colorScheme.errorContainer,
                        badgeContentColor = colorScheme.onErrorContainer
                    ),
                    groups = listOf(
                        PtiloMenuGroupData(
                            label = "偏好与过滤",
                            items = listOf(
                                PtiloMenuItemData(
                                    id = "fav",
                                    title = "收藏此标签",
                                    subtitle = "在列表优先高亮并置顶",
                                    icon = Res.drawable.favorite,
                                    onClick = {}
                                ),
                                PtiloMenuItemData(
                                    id = "unmute",
                                    title = "解除标签屏蔽",
                                    subtitle = "当前已被屏蔽",
                                    icon = Res.drawable.check,
                                    onClick = {}
                                )
                            )
                        ),
                        PtiloMenuGroupData(
                            label = "检索",
                            items = listOf(
                                PtiloMenuItemData(
                                    id = "search",
                                    title = "搜索此标签",
                                    subtitle = "检索并浏览相关作品",
                                    icon = Res.drawable.search,
                                    onClick = {}
                                )
                            )
                        ),
                        PtiloMenuGroupData(
                            label = "快捷操作",
                            items = listOf(
                                PtiloMenuItemData(
                                    id = "copy",
                                    title = "复制标签原名",
                                    subtitle = "女の子",
                                    iconContent = { ExpressiveCopyIcon(color = colorScheme.onSurfaceVariant) },
                                    onClick = {}
                                )
                            )
                        )
                    )
                )
            }
        }
    }
}
