package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.contextmenu.ptiloTagMenuClickable
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.data.TopicShape
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.dnd
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.gavel

/**
 * Material 3 Expressive 画师身份行（统一用于瀑布流、社交卡片、画师推荐条等所有展示头像与名字的位置）：
 * 1. 已关注：Full Pill 胶囊容器（primaryContainer）+ primary 头像外圈 + Check 角标
 * 2. 有收藏作品：无背景胶囊 + SoftBurst 异形 tertiaryContainer 星/心角标 + tertiary 点缀
 * 3. 无交互：零容器、正圆头像 + 中性文字
 * 4. 已屏蔽 / 含屏蔽作品：8dp 硬朗小圆角容器（errorContainer）+ 降透明或警示角标
 */
@Composable
internal fun PtiloArtistIdentityRow(
    authorId: Long,
    authorName: String,
    authorAvatarUrl: String,
    settings: PtiloSettings,
    showAvatar: Boolean,
    displayText: String,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 22.dp,
    overlay: Boolean = false,
    textStyle: TextStyle = typography.bodySmall,
    statusOverride: ArtistStatusSnapshot? = null,
    onClick: (() -> Unit)? = null
) {
    val status = statusOverride ?: rememberArtistStatus(authorId)

    val containerShape: Shape = when (status.state) {
        ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS -> RoundedCornerShape(6.dp)
        ArtistRelationshipState.FOLLOWED -> RoundedCornerShape(14.dp)
        ArtistRelationshipState.HAS_BOOKMARKED_WORKS,
        ArtistRelationshipState.NEUTRAL -> RoundedCornerShape(12.dp)
    }

    val targetContainerColor = when (status.state) {
        ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS ->
            if (overlay) colorScheme.errorContainer.copy(alpha = 0.88f) else colorScheme.errorContainer.copy(alpha = 0.72f)
        ArtistRelationshipState.FOLLOWED ->
            if (overlay) colorScheme.primaryContainer.copy(alpha = 0.88f) else colorScheme.primaryContainer.copy(alpha = 0.78f)
        ArtistRelationshipState.HAS_BOOKMARKED_WORKS,
        ArtistRelationshipState.NEUTRAL -> Color.Transparent
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "artistContainerColor"
    )

    val targetTextColor = when (status.state) {
        ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS -> colorScheme.onErrorContainer
        ArtistRelationshipState.FOLLOWED -> colorScheme.onPrimaryContainer
        ArtistRelationshipState.HAS_BOOKMARKED_WORKS ->
            if (overlay) Color.White else colorScheme.onSurface
        ArtistRelationshipState.NEUTRAL ->
            if (overlay) Color.White.copy(alpha = 0.85f) else colorScheme.onSurfaceVariant
    }
    val textColor by animateColorAsState(
        targetValue = targetTextColor,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "artistTextColor"
    )

    val hasTonalContainer = status.state == ArtistRelationshipState.FOLLOWED ||
        status.state == ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS

    val horizontalPad = if (hasTonalContainer) 6.dp else 0.dp
    val verticalPad = if (hasTonalContainer) 2.5.dp else 2.dp

    Surface(
        shape = containerShape,
        color = containerColor,
        modifier = modifier
            .clip(containerShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(
                start = if (hasTonalContainer && showAvatar) 3.dp else horizontalPad,
                end = if (hasTonalContainer) 8.dp else 4.dp,
                top = verticalPad,
                bottom = verticalPad
            )
        ) {
            if (showAvatar) {
                PtiloArtistStateAvatar(
                    avatarUrl = authorAvatarUrl,
                    authorName = authorName,
                    settings = settings,
                    status = status,
                    size = avatarSize,
                    overlay = overlay,
                    authorId = authorId
                )
            }
            if (displayText.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = displayText,
                        style = textStyle.copy(
                            fontWeight = when (status.state) {
                                ArtistRelationshipState.FOLLOWED -> FontWeight.Medium
                                ArtistRelationshipState.HAS_BOOKMARKED_WORKS -> FontWeight.Medium
                                else -> textStyle.fontWeight
                            },
                            textDecoration = if (status.isArtistMuted) TextDecoration.LineThrough else null
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (status.state == ArtistRelationshipState.HAS_BOOKMARKED_WORKS) {
                        Icon(
                            painter = painterResource(Res.drawable.favorite),
                            contentDescription = "已收藏该画师作品",
                            tint = if (overlay) colorScheme.tertiaryContainer else colorScheme.tertiary,
                            modifier = Modifier.size(11.dp)
                        )
                    } else if (status.state == ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS && !showAvatar) {
                        Icon(
                            painter = painterResource(if (status.isArtistMuted) Res.drawable.dnd else Res.drawable.gavel),
                            contentDescription = if (status.isArtistMuted) "已屏蔽画师" else "名下有屏蔽作品",
                            tint = colorScheme.error,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 带 4 种状态微标的画师头像容器，可在任意头像位置独立复用。
 */
@Composable
internal fun PtiloArtistStateAvatar(
    avatarUrl: String,
    authorName: String,
    settings: PtiloSettings,
    status: ArtistStatusSnapshot,
    size: Dp = 22.dp,
    overlay: Boolean = false,
    modifier: Modifier = Modifier,
    authorId: Long = 0L
) {
    val borderColor = when (status.state) {
        ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS -> colorScheme.error
        ArtistRelationshipState.FOLLOWED -> colorScheme.primary
        ArtistRelationshipState.HAS_BOOKMARKED_WORKS -> colorScheme.tertiary.copy(alpha = 0.7f)
        ArtistRelationshipState.NEUTRAL ->
            if (overlay) Color.White.copy(alpha = 0.35f) else colorScheme.outlineVariant.copy(alpha = 0.45f)
    }

    val badgeSize = (size * 0.52f).coerceIn(10.dp, 16.dp)
    val iconSize = (badgeSize * 0.68f).coerceIn(7.dp, 11.dp)
    val stableIndex = if (authorId > 0L) (authorId % 32L).toInt() else ((authorName.hashCode() and 0x7FFFFFFF) % 32)

    Box(modifier = modifier.size(size)) {
        PtiloAuthorAvatar(
            avatarUrl = avatarUrl,
            authorName = authorName,
            settings = settings,
            size = size,
            borderColor = borderColor,
            groupKey = "artist_state_avatar",
            shapeIndex = stableIndex,
            modifier = if (status.isArtistMuted) Modifier.alpha(0.42f) else Modifier
        )

        when (status.state) {
            ArtistRelationshipState.FOLLOWED -> {
                val followedBadgeShape = TopicShape.COOKIE_6_SIDED.toShape()
                Surface(
                    shape = followedBadgeShape,
                    color = colorScheme.primary,
                    border = BorderStroke(1.dp, colorScheme.surface),
                    modifier = Modifier.align(Alignment.BottomEnd).size(badgeSize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(Res.drawable.check),
                            contentDescription = "已关注",
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            }
            ArtistRelationshipState.HAS_BOOKMARKED_WORKS -> {
                val burstShape = TopicShape.SOFT_BURST.toShape()
                Surface(
                    shape = burstShape,
                    color = colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, colorScheme.tertiary),
                    modifier = Modifier.align(Alignment.BottomEnd).size(badgeSize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(Res.drawable.favorite),
                            contentDescription = "有收藏作品",
                            tint = colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            }
            ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS -> {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = colorScheme.error,
                    border = BorderStroke(1.dp, colorScheme.surface),
                    modifier = Modifier.align(Alignment.BottomEnd).size(badgeSize)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(if (status.isArtistMuted) Res.drawable.dnd else Res.drawable.gavel),
                            contentDescription = if (status.isArtistMuted) "已屏蔽画师" else "有屏蔽作品",
                            tint = colorScheme.onError,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            }
            ArtistRelationshipState.NEUTRAL -> Unit
        }
    }
}

/**
 * 瀑布流单行标签条（MD3E 形状与语义高亮）：
 * - 按 收藏标签 > 仅屏蔽标签 > 普通标签 排序；收藏且屏蔽的标签保留警示样式
 * - 根据卡片宽度自动展示 2~3 个标签 + `+N` 原地弹出全部标签与快捷收藏/屏蔽操作
 */
@Composable
internal fun PtiloExpressiveCardTags(
    illust: IllustSummaryDto,
    overlay: Boolean = false,
    onSearchTag: ((String) -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()
    val favoriteTags by PtiloFavoriteTagStore.tags.collectAsState()

    val mutedKeys = remember(mutedTags) { mutedTags.map { normalizeTagKey(it.tag) }.toSet() }
    val classified = remember(illust.tags, mutedKeys, favoriteTags) {
        classifyAndSortCardTags(illust.tags, mutedKeys, favoriteTags.keys)
    }
    if (classified.isEmpty()) return

    val accountId = org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation.current?.accountId
    val favoriteSource = remember(illust.id, illust.title, illust.previewUrl, accountId) {
        TagFavoriteSource(accountId, illust.tagRepresentative(TagRepresentative.Origin.SAVED_FROM))
    }
    var showAllPopover by remember(illust.id) { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxVisible = if (compact) 1 else if (maxWidth < 210.dp) 2 else 3
        val visibleTags = classified.take(maxVisible)
        val overflowCount = (classified.size - visibleTags.size).coerceAtLeast(0)
        val chipMaxWidth = if (compact) (maxWidth * 0.40f).coerceIn(52.dp, 108.dp) else (maxWidth * 0.46f).coerceIn(64.dp, 136.dp)

        Box {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                visibleTags.forEach { tag ->
                    PtiloTagPill(
                        tag = tag,
                        overlay = overlay,
                        maxChipWidth = chipMaxWidth,
                        favoriteSource = favoriteSource,
                        onClick = onSearchTag?.let { search -> { search(tag.name) } }
                    )
                }
                if (overflowCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = if (overlay) Color.White.copy(alpha = 0.22f) else colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showAllPopover = true }
                    ) {
                        Text(
                            text = "+$overflowCount",
                            style = typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                            color = if (overlay) Color.White else colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = showAllPopover,
                onDismissRequest = { showAllPopover = false },
                shape = shapes.large,
                containerColor = colorScheme.surfaceContainerHigh
            ) {
                Column(
                    modifier = Modifier.widthIn(min = 200.dp, max = 300.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "全部标签 (${classified.size})",
                        style = typography.labelMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        classified.forEach { tag ->
                            PtiloTagPill(
                                tag = tag,
                                overlay = false,
                                maxChipWidth = 240.dp,
                                favoriteSource = favoriteSource,
                                // 「全部标签」本身就是标签选择器：点选即搜索并关闭，避免在弹层里再叠一层菜单。
                                enableContextMenu = false,
                                onClick = {
                                    showAllPopover = false
                                    onSearchTag?.invoke(tag.name)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 卡片上的标签胶囊。交互：
 * - 可打开菜单时：单击（触屏）/ 长按（触屏）/ 右键（桌面）都直接打开标签操作菜单，搜索、收藏、屏蔽都在菜单里完成。
 * - 关闭菜单时：单击执行调用方给出的 [onClick]。
 */
@Composable
internal fun PtiloTagPill(
    tag: ClassifiedCardTag,
    overlay: Boolean,
    maxChipWidth: Dp,
    onClick: (() -> Unit)? = null,
    enableContextMenu: Boolean = true,
    favoriteSource: TagFavoriteSource? = null
) {
    var showMenu by remember { mutableStateOf(false) }

    val shape: Shape = when (tag.kind) {
        TagHighlightKind.BLOCKED -> RoundedCornerShape(5.dp)
        TagHighlightKind.FAVORITE -> CircleShape
        TagHighlightKind.NORMAL -> RoundedCornerShape(6.dp)
    }
    val palette = colorScheme.tagStatusColors(tag.kind)
    val containerColor = when (tag.kind) {
        TagHighlightKind.BLOCKED -> palette.container.copy(alpha = if (overlay) 0.94f else 0.88f)
        TagHighlightKind.FAVORITE -> palette.container.copy(alpha = if (overlay) 0.94f else 0.92f)
        TagHighlightKind.NORMAL -> if (overlay) Color.Black.copy(alpha = 0.48f) else palette.container
    }
    val contentColor = if (overlay && tag.kind == TagHighlightKind.NORMAL) Color.White.copy(alpha = 0.90f) else palette.content
    val border = if (tag.kind == TagHighlightKind.BLOCKED) BorderStroke(1.dp, palette.accent) else null

    PtiloDisableSelection {
        Box {
            Surface(
                shape = shape,
                color = containerColor,
                border = border,
                modifier = Modifier
                    .widthIn(max = maxChipWidth)
                    .clip(shape)
                    .ptiloTagMenuClickable(
                        onClick = if (enableContextMenu) {
                            { showMenu = true }
                        } else {
                            { onClick?.invoke() }
                        },
                        onOpenMenu = if (enableContextMenu) { { showMenu = true } } else null,
                        onClickLabel = if (enableContextMenu) "打开标签菜单" else null
                    )
                    .semantics { stateDescription = tag.kind.statusLabel }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    TagStatusMark(tag.kind, contentColor, 10.dp, showHash = false)
                    Text(
                        text = "#${tag.name}",
                        style = typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (tag.kind == TagHighlightKind.NORMAL) FontWeight.Normal else FontWeight.Medium
                        ),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (enableContextMenu && showMenu) {
                val tagRouter = LocalTagSearchRouter.current
                CompositionLocalProvider(LocalTagFavoriteSource provides (favoriteSource ?: LocalTagFavoriteSource.current)) {
                    PtiloTagActionMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        tag = tag.name,
                        onSearchTag = tagRouter?.let { r -> { r.onMenuSearchTag(tag.name) } } ?: onClick?.let { search -> { search() } }
                    )
                }
            }
        }
    }
}

@Preview
@Composable
private fun PtiloArtistAndTagStatesPreview() {
    PtiloTomatoTheme(darkTheme = false, seedColor = Color.White, blackTheme = false) {
        Surface(color = colorScheme.surface) {
            Column(
                modifier = Modifier.padding(16.dp).width(280.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PtiloArtistIdentityRow(
                    authorId = 1L,
                    authorName = "已关注画师",
                    authorAvatarUrl = "",
                    settings = PtiloSettings(),
                    showAvatar = true,
                    displayText = "已关注画师 · 收藏 1.2k",
                    statusOverride = ArtistStatusSnapshot(ArtistRelationshipState.FOLLOWED, isFollowed = true)
                )
                PtiloArtistIdentityRow(
                    authorId = 2L,
                    authorName = "有收藏画师",
                    authorAvatarUrl = "",
                    settings = PtiloSettings(),
                    showAvatar = true,
                    displayText = "有收藏画师 · 收藏 840",
                    statusOverride = ArtistStatusSnapshot(ArtistRelationshipState.HAS_BOOKMARKED_WORKS, hasBookmarkedWorks = true)
                )
                PtiloArtistIdentityRow(
                    authorId = 3L,
                    authorName = "普通画师",
                    authorAvatarUrl = "",
                    settings = PtiloSettings(),
                    showAvatar = true,
                    displayText = "普通画师 · 收藏 320",
                    statusOverride = ArtistStatusSnapshot(ArtistRelationshipState.NEUTRAL)
                )
                PtiloArtistIdentityRow(
                    authorId = 4L,
                    authorName = "已屏蔽画师",
                    authorAvatarUrl = "",
                    settings = PtiloSettings(),
                    showAvatar = true,
                    displayText = "已屏蔽画师",
                    statusOverride = ArtistStatusSnapshot(ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS, isArtistMuted = true)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PtiloTagPill(ClassifiedCardTag("屏蔽标签", TagHighlightKind.BLOCKED), overlay = false, maxChipWidth = 100.dp)
                    PtiloTagPill(ClassifiedCardTag("收藏标签", TagHighlightKind.FAVORITE), overlay = false, maxChipWidth = 100.dp)
                    PtiloTagPill(ClassifiedCardTag("普通标签", TagHighlightKind.NORMAL), overlay = false, maxChipWidth = 100.dp)
                }
            }
        }
    }
}
