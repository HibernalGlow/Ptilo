package org.nsh07.pomodoro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.dnd
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.search

/**
 * 标签专属的 Expressive 操作菜单组件：
 * 聚合复制、收藏/取消收藏、屏蔽/取消屏蔽、搜索、组合搜索、Pixiv 外部链接等全套操作。
 */
@Composable
fun PtiloTagActionMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    translatedName: String? = null,
    onSearchTag: ((String) -> Unit)? = null,
    isComboActive: Boolean = false,
    onToggleCombo: (() -> Unit)? = null,
    onCopiedFeedback: ((String) -> Unit)? = null
) {
    if (!expanded || tag.isBlank()) return

    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()
    val isMuted = remember(mutedTags, tag) { PtiloMuteStore.isTagMuted(tag) }

    val favoriteTags by PtiloArtistStatusStore.favoriteTags.collectAsState()
    val isFavorite = remember(favoriteTags, tag) { PtiloArtistStatusStore.isTagFavorite(tag) }

    val cleanTag = tag.trim().removePrefix("#")
    val pixivTagUrl = "https://www.pixiv.net/tags/$cleanTag"

    val errContainer = colorScheme.errorContainer
    val onErrContainer = colorScheme.onErrorContainer
    val tertContainer = colorScheme.tertiaryContainer
    val onTertContainer = colorScheme.onTertiaryContainer
    val surfVariant = colorScheme.onSurfaceVariant

    val header = remember(cleanTag, translatedName, isMuted, isFavorite, errContainer, onErrContainer, tertContainer, onTertContainer) {
        val (badgeText, badgeBg, badgeFg) = when {
            isMuted -> Triple("已屏蔽", errContainer, onErrContainer)
            isFavorite -> Triple("已收藏", tertContainer, onTertContainer)
            else -> Triple(null, null, null)
        }

        val subtitle = if (!translatedName.isNullOrBlank() && translatedName != cleanTag) {
            "翻译：$translatedName"
        } else {
            "作品标签"
        }

        PtiloMenuHeaderData(
            title = "#$cleanTag",
            subtitle = subtitle,
            icon = Res.drawable.label,
            badgeText = badgeText,
            badgeContainerColor = badgeBg,
            badgeContentColor = badgeFg
        )
    }

    val groups = remember(
        cleanTag,
        translatedName,
        isMuted,
        isFavorite,
        isComboActive,
        onSearchTag,
        onToggleCombo,
        surfVariant
    ) {
        buildList {
            // Group 1: 常用偏好（收藏 / 屏蔽）
            add(
                PtiloMenuGroupData(
                    label = "偏好与过滤",
                    items = listOf(
                        PtiloMenuItemData(
                            id = "favorite_tag",
                            title = if (isFavorite) "取消收藏标签" else "收藏此标签",
                            subtitle = if (isFavorite) "当前已加入收藏高亮库" else "在列表优先高亮并置顶",
                            icon = if (isFavorite) Res.drawable.favorite else Res.drawable.favorite_border,
                            isEmphasized = isFavorite,
                            onClick = {
                                PtiloArtistStatusStore.toggleFavoriteTag(cleanTag)
                            }
                        ),
                        PtiloMenuItemData(
                            id = "mute_tag",
                            title = if (isMuted) "解除标签屏蔽" else "屏蔽此标签",
                            subtitle = if (isMuted) "恢复展示包含此标签的作品" else "全应用过滤包含此标签的作品",
                            icon = if (isMuted) Res.drawable.check else Res.drawable.dnd,
                            isDestructive = !isMuted,
                            onClick = {
                                if (isMuted) {
                                    PtiloMuteStore.unmuteTag(cleanTag)
                                } else {
                                    PtiloMuteStore.muteTag(cleanTag)
                                }
                            }
                        )
                    )
                )
            )

            // Group 2: 检索与组合搜索
            val searchItems = buildList {
                if (onSearchTag != null) {
                    add(
                        PtiloMenuItemData(
                            id = "search_tag",
                            title = "搜索此标签",
                            subtitle = "检索并浏览相关作品",
                            icon = Res.drawable.search,
                            onClick = {
                                onSearchTag(cleanTag)
                            }
                        )
                    )
                }
                if (onToggleCombo != null) {
                    add(
                        PtiloMenuItemData(
                            id = "combo_tag",
                            title = if (isComboActive) "从组合搜索移除" else "加入多标签组合搜索",
                            subtitle = if (isComboActive) "已选中为筛选条件" else "合并多个标签精确筛选",
                            icon = if (isComboActive) Res.drawable.check else Res.drawable.label,
                            isSelected = isComboActive,
                            onClick = onToggleCombo
                        )
                    )
                }
            }
            if (searchItems.isNotEmpty()) {
                add(PtiloMenuGroupData(label = "搜索与筛选", items = searchItems))
            }

            // Group 3: 复制与外部查看
            add(
                PtiloMenuGroupData(
                    label = "剪贴板与链接",
                    items = buildList {
                        add(
                            PtiloMenuItemData(
                                id = "copy_tag",
                                title = "复制标签原名",
                                subtitle = cleanTag,
                                iconContent = { ExpressiveCopyIcon(color = surfVariant) },
                                onClick = {
                                    clipboard.setText(AnnotatedString(cleanTag))
                                    onCopiedFeedback?.invoke("已复制「$cleanTag」")
                                }
                            )
                        )
                        if (!translatedName.isNullOrBlank() && translatedName != cleanTag) {
                            add(
                                PtiloMenuItemData(
                                    id = "copy_translated_tag",
                                    title = "复制中文翻译",
                                    subtitle = translatedName,
                                    iconContent = { ExpressiveCopyIcon(color = surfVariant) },
                                    onClick = {
                                        clipboard.setText(AnnotatedString(translatedName))
                                        onCopiedFeedback?.invoke("已复制「$translatedName」")
                                    }
                                )
                            )
                        }
                        add(
                            PtiloMenuItemData(
                                id = "open_pixiv_tag",
                                title = "在 Pixiv 网页查看",
                                subtitle = "打开默认浏览器",
                                icon = Res.drawable.open_in_browser,
                                onClick = {
                                    runCatching { uriHandler.openUri(pixivTagUrl) }
                                }
                            )
                        )
                        add(
                            PtiloMenuItemData(
                                id = "copy_pixiv_tag_link",
                                title = "复制 Pixiv 标签链接",
                                subtitle = pixivTagUrl,
                                iconContent = { ExpressiveCopyIcon(color = surfVariant) },
                                onClick = {
                                    clipboard.setText(AnnotatedString(pixivTagUrl))
                                    onCopiedFeedback?.invoke("已复制 Pixiv 标签链接")
                                }
                            )
                        )
                    }
                )
            )
        }
    }

    PtiloExpressiveMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        groups = groups,
        header = header,
        modifier = modifier
    )
}

/**
 * 极细矢量复制图标（跨平台纯 Canvas 绘制，不依赖具体外部矢量资源）。
 */
@Composable
fun ExpressiveCopyIcon(
    color: Color,
    modifier: Modifier = Modifier.size(20.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val corner = CornerRadius(w * 0.18f, w * 0.18f)
        val stroke = Stroke(width = (w * 0.09f).coerceAtLeast(1.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)

        // 底层/后层卡片
        drawRoundRect(
            color = color.copy(alpha = 0.55f),
            topLeft = Offset(w * 0.32f, h * 0.10f),
            size = Size(w * 0.58f, h * 0.58f),
            cornerRadius = corner,
            style = stroke
        )
        // 顶层/前层卡片
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.10f, h * 0.32f),
            size = Size(w * 0.58f, h * 0.58f),
            cornerRadius = corner,
            style = stroke
        )
    }
}
