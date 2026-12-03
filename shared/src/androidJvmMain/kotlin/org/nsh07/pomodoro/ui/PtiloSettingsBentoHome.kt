package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.view_day

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSettingsBentoHome(
    settings: PtiloSettings,
    appTheme: String,
    blackTheme: Boolean,
    appLanguage: String,
    selectedSection: PtiloSettingSection,
    showSelectionHighlight: Boolean,
    bottomPadding: Dp,
    onSelectSection: (PtiloSettingSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val activePresetName = remember(settings.activeThemePresetId, settings.themePresets) {
        (BUILT_IN_THEME_PRESETS + settings.themePresets)
            .find { it.id == settings.activeThemePresetId }
            ?.name
            ?: settings.themePaletteStyle.displayName
    }
    val isSelected: (PtiloSettingSection) -> Boolean = { section ->
        showSelectionHighlight && selectedSection == section
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = bottomPadding + 18.dp,
            start = 16.dp,
            end = 16.dp
        ),
        modifier = modifier.fillMaxSize()
    ) {
        // Row 1-2: 非对称 MD3E Bento 主视觉拼图（高饱和 Hero 画框画廊 + 雕塑配色卡 + 排版九宫格卡）
        item(key = "bento-hero-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().height(254.dp)
            ) {
                CardsHeroBentoTile(
                    settings = settings,
                    selected = isSelected(PtiloSettingSection.CARDS),
                    onClick = { onSelectSection(PtiloSettingSection.CARDS) },
                    modifier = Modifier.weight(1.06f).fillMaxHeight()
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(0.94f).fillMaxHeight()
                ) {
                    ThemeBentoTile(
                        presetName = activePresetName,
                        appTheme = appTheme,
                        blackTheme = blackTheme,
                        selected = isSelected(PtiloSettingSection.THEME),
                        onClick = { onSelectSection(PtiloSettingSection.THEME) },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                    ReaderBentoTile(
                        settings = settings,
                        selected = isSelected(PtiloSettingSection.READER),
                        onClick = { onSelectSection(PtiloSettingSection.READER) },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                }
            }
        }

        // Row 3: 导航与气泡 + 外观与详情（对比色调 + 真实 Expressive 形状）
        item(key = "bento-layout-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().height(136.dp)
            ) {
                NavigationBentoTile(
                    settings = settings,
                    selected = isSelected(PtiloSettingSection.NAVIGATION),
                    onClick = { onSelectSection(PtiloSettingSection.NAVIGATION) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AppearanceBentoTile(
                    settings = settings,
                    appLanguage = appLanguage,
                    selected = isSelected(PtiloSettingSection.APPEARANCE),
                    onClick = { onSelectSection(PtiloSettingSection.APPEARANCE) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        // Row 4: 通知与脉搏中枢（专用 Bento 入口）
        item(key = "bento-pulse-hub-banner") {
            PulseHubBannerBentoTile(
                settings = settings,
                selected = isSelected(PtiloSettingSection.PULSE_HUB),
                onClick = { onSelectSection(PtiloSettingSection.PULSE_HUB) },
                modifier = Modifier.fillMaxWidth().height(80.dp)
            )
        }

        // Row 5: 快速回顾（大圆角胶囊感通栏横幅）
        item(key = "bento-quick-review-banner") {
            QuickReviewBannerBentoTile(
                settings = settings,
                selected = isSelected(PtiloSettingSection.QUICK_REVIEW),
                onClick = { onSelectSection(PtiloSettingSection.QUICK_REVIEW) },
                modifier = Modifier.fillMaxWidth().height(86.dp)
            )
        }

        // Row 5b: 卡片栈回顾正式设置入口
        item(key = "bento-stack-review-banner") {
            StackReviewBannerBentoTile(
                enabled = settings.ptiloExtensions.quickReviewUseStackMode,
                selected = isSelected(PtiloSettingSection.STACK_REVIEW),
                onClick = { onSelectSection(PtiloSettingSection.STACK_REVIEW) },
                modifier = Modifier.fillMaxWidth().height(80.dp)
            )
        }

        // Row 5c: 通用手势命令设置入口
        item(key = "bento-gesture-commands-banner") {
            GestureCommandsBannerBentoTile(
                selected = isSelected(PtiloSettingSection.GESTURE_COMMANDS),
                onClick = { onSelectSection(PtiloSettingSection.GESTURE_COMMANDS) },
                modifier = Modifier.fillMaxWidth().height(80.dp)
            )
        }

        // Row 5: 3 列 Expressive 异形徽章方卡（浏览过滤 / 翻译与 AI / 屏蔽管理）
        item(key = "bento-quick-trio") {
            val activeFilterCount = listOf(
                settings.filterRankBookmarked,
                settings.filterRecmdBookmarked,
                settings.searchFilterBookmarked,
                settings.filterComment
            ).count { it }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(106.dp)
            ) {
                CompactExpressiveBentoTile(
                    title = "浏览过滤",
                    caption = if (activeFilterCount > 0) "已开 $activeFilterCount 项" else "足迹与收藏",
                    icon = Res.drawable.bookmark,
                    badgeShape = TopicShape.CLOVER_4_LEAF,
                    badgePressedShape = TopicShape.SOFT_BURST,
                    accentContainer = colorScheme.secondaryContainer,
                    accentContent = colorScheme.onSecondaryContainer,
                    selected = isSelected(PtiloSettingSection.BROWSE),
                    onClick = { onSelectSection(PtiloSettingSection.BROWSE) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                CompactExpressiveBentoTile(
                    title = "翻译与 AI",
                    caption = "识图与规则",
                    icon = Res.drawable.bolt,
                    badgeShape = TopicShape.SOFT_BURST,
                    badgePressedShape = TopicShape.SUNNY,
                    accentContainer = colorScheme.tertiaryContainer,
                    accentContent = colorScheme.onTertiaryContainer,
                    selected = isSelected(PtiloSettingSection.AI_TRANSLATE),
                    onClick = { onSelectSection(PtiloSettingSection.AI_TRANSLATE) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                CompactExpressiveBentoTile(
                    title = LocalPtiloStrings.current.catMuteTitle,
                    caption = "标签、画师与作品",
                    icon = Res.drawable.gavel,
                    badgeShape = TopicShape.COOKIE_7_SIDED,
                    badgePressedShape = TopicShape.FLOWER,
                    accentContainer = colorScheme.errorContainer,
                    accentContent = colorScheme.onErrorContainer,
                    selected = isSelected(PtiloSettingSection.MUTE),
                    onClick = { onSelectSection(PtiloSettingSection.MUTE) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        // Section 2 Header: 连接、存储与系统
        item(key = "bento-system-header") {
            Text(
                text = "连接、存储与系统",
                style = typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                modifier = Modifier.padding(start = 8.dp, top = 6.dp)
            )
        }

        // Row 6: 网络与直连 + 下载配置（无边框纯色调层级 + 异形徽章）
        item(key = "bento-net-download-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().height(110.dp)
            ) {
                NetworkBentoTile(
                    settings = settings,
                    selected = isSelected(PtiloSettingSection.NETWORK),
                    onClick = { onSelectSection(PtiloSettingSection.NETWORK) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                DownloadBentoTile(
                    settings = settings,
                    selected = isSelected(PtiloSettingSection.DOWNLOAD),
                    onClick = { onSelectSection(PtiloSettingSection.DOWNLOAD) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        // Row 6b: 多图源与 Booru 站点管理
        item(key = "bento-booru-sources-banner") {
            BooruSourcesBannerBentoTile(
                settings = settings,
                selected = isSelected(PtiloSettingSection.BOORU_SOURCES),
                onClick = { onSelectSection(PtiloSettingSection.BOORU_SOURCES) },
                modifier = Modifier.fillMaxWidth().height(80.dp)
            )
        }

        // Row 7: 同步与备份 + 关于 Ptilo
        item(key = "bento-backup-about-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().height(78.dp)
            ) {
                BackupBentoTile(
                    selected = isSelected(PtiloSettingSection.BACKUP),
                    onClick = { onSelectSection(PtiloSettingSection.BACKUP) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                AboutBentoTile(
                    selected = isSelected(PtiloSettingSection.ABOUT),
                    onClick = { onSelectSection(PtiloSettingSection.ABOUT) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BentoTileSurface(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    pressedCornerRadius: Dp = 16.dp,
    containerColor: Color = colorScheme.surfaceContainerHigh,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable () -> Unit
) {
    val isPressed by interactionSource.collectIsPressedAsState()
    val animatedRadius by animateDpAsState(
        targetValue = if (isPressed) pressedCornerRadius else cornerRadius,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "bentoRadius"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "bentoScale"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) colorScheme.primaryContainer else containerColor,
        label = "bentoBg"
    )
    val shape = RoundedCornerShape(animatedRadius)

    Surface(
        shape = shape,
        color = bg,
        border = if (selected) BorderStroke(2.5.dp, colorScheme.primary) else null,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CompactExpressiveBentoTile(
    title: String,
    caption: String,
    icon: DrawableResource,
    badgeShape: TopicShape,
    badgePressedShape: TopicShape,
    accentContainer: Color,
    accentContent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val morphShape = rememberExpressiveMorphShape(
        target = if (isPressed) badgePressedShape else badgeShape
    )

    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 24.dp,
        pressedCornerRadius = 14.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        interactionSource = interactionSource,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(morphShape)
                    .background(accentContainer)
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = accentContent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = title,
                style = typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = caption,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NetworkBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusText = buildString {
        append(if (settings.directConnect) "直连开" else "直连关")
        if (settings.useSecureDns) append(" · DoH")
    }
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(TopicShape.COOKIE_9_SIDED.toShape())
                        .background(colorScheme.primaryContainer)
                ) {
                    Icon(
                        painterResource(Res.drawable.globe),
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (settings.directConnect) colorScheme.primary else colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = statusText,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (settings.directConnect) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "网络与直连",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = settings.imageHostMode.displayName,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DownloadBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ugoiraLabel = when (settings.ugoiraSaveFormat) {
        1 -> "GIF"
        2 -> "WebP"
        else -> "ZIP"
    }
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(TopicShape.ARCH.toShape())
                        .background(colorScheme.secondaryContainer)
                ) {
                    Icon(
                        painterResource(Res.drawable.folder),
                        contentDescription = null,
                        tint = colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                    Text(
                        text = "${settings.downloadConcurrentTasks} 线程 · $ugoiraLabel",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "下载配置",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = if (settings.r18DivideSave || settings.AIDivideSave) "已开启分类分流保存" else "目录、命名模板与动图",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BackupBentoTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 24.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(TopicShape.FLOWER.toShape())
                    .background(colorScheme.tertiaryContainer)
            ) {
                Icon(
                    painterResource(Res.drawable.backup),
                    contentDescription = null,
                    tint = colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "同步与备份",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "WebDAV · GitHub",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AboutBentoTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 24.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            PtiloExpressiveLogo(size = 36.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "关于 Ptilo",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "致谢与开源协议",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PulseHubBannerBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nav = settings.navigation
    val statusBadge = if (!nav.pulseHubEnabled) {
        "已关闭"
    } else if (nav.pulseHubAutoCarousel) {
        "轮播中 · ${nav.pulseHubCarouselIntervalSeconds}s"
    } else {
        "已开启"
    }
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 26.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(TopicShape.SUNNY.toShape())
                    .background(colorScheme.secondaryContainer)
            ) {
                Icon(
                    painterResource(Res.drawable.refresh),
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "通知与脉搏中枢",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "桌面侧栏中部通知 · 移动端顶栏微胶囊与按钮堆叠",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = if (nav.pulseHubEnabled) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = statusBadge,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (nav.pulseHubEnabled) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun StackReviewBannerBentoTile(
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 26.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(TopicShape.COOKIE_7_SIDED.toShape())
                    .background(colorScheme.tertiaryContainer)
            ) {
                Icon(
                    painterResource(Res.drawable.view_day),
                    contentDescription = null,
                    tint = colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "卡片栈回顾",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "空间堆叠浏览、双阈值展开与物理参数设置",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = if (enabled) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = if (enabled) "已启用" else "未启用",
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun BooruSourcesBannerBentoTile(
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val booru = settings.ptiloExtensions.booru
    val activeCount = booru.enabledSites().size
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 26.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(TopicShape.CLOVER_4_LEAF.toShape())
                    .background(colorScheme.primaryContainer)
            ) {
                Icon(
                    painterResource(Res.drawable.globe),
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "多图源与 Booru",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Danbooru / Gelbooru / Moebooru / e621 · 独立代理与黑名单",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = if (activeCount > 0) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = if (activeCount > 0) "已启用 $activeCount 站" else "未启用",
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (activeCount > 0) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun GestureCommandsBannerBentoTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs by org.nsh07.pomodoro.ui.gesture.PtiloGestureCommandStore.state.collectAsState()
    val boundCount = prefs.engineConfig.bindings.count { it.enabled }
    BentoTileSurface(
        selected = selected,
        onClick = onClick,
        cornerRadius = 26.dp,
        containerColor = colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(TopicShape.SOFT_BURST.toShape())
                    .background(colorScheme.primaryContainer)
            ) {
                Icon(
                    painterResource(Res.drawable.bolt),
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "手势命令",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "○ 收藏 · > 回顶 · V 稍后再看 · ← 返回 · 测试与录制",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = if (prefs.enabled) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest
            ) {
                Text(
                    text = if (prefs.enabled) "已绑 $boundCount 项" else "已关闭",
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (prefs.enabled) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}
