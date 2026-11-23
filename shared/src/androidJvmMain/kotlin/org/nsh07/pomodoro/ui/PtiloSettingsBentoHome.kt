package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe

private val BentoTileShape = RoundedCornerShape(24.dp)
private val BentoCompactTileShape = RoundedCornerShape(20.dp)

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
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(
            top = 8.dp,
            bottom = bottomPadding + 16.dp,
            start = 16.dp,
            end = 16.dp
        ),
        modifier = modifier.fillMaxSize()
    ) {
        // Row 1-2: 非对称 Bento 主视觉拼图（左高卡画框画廊 + 右双叠卡主题配色与阅读器）
        item(key = "bento-hero-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(238.dp)
            ) {
                CardsHeroBentoTile(
                    settings = settings,
                    selected = isSelected(PtiloSettingSection.CARDS),
                    onClick = { onSelectSection(PtiloSettingSection.CARDS) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight()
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

        // Row 3: 导航与气泡 + 外观与详情（2 列微缩骨架可视化卡）
        item(key = "bento-layout-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(126.dp)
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

        // Row 4: 快速回顾（通栏横幅预览卡）
        item(key = "bento-quick-review-banner") {
            QuickReviewBannerBentoTile(
                settings = settings,
                selected = isSelected(PtiloSettingSection.QUICK_REVIEW),
                onClick = { onSelectSection(PtiloSettingSection.QUICK_REVIEW) },
                modifier = Modifier.fillMaxWidth().height(80.dp)
            )
        }

        // Row 5: 3 列紧凑快捷方卡（浏览与过滤 / 翻译与 AI / 屏蔽管理）
        item(key = "bento-quick-trio") {
            val activeFilterCount = listOf(
                settings.filterRankBookmarked,
                settings.filterRecmdBookmarked,
                settings.searchFilterBookmarked,
                settings.filterComment
            ).count { it }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(96.dp)
            ) {
                CompactSquareBentoTile(
                    title = "浏览过滤",
                    caption = if (activeFilterCount > 0) "已开 $activeFilterCount 项" else "足迹与收藏",
                    icon = Res.drawable.bookmark,
                    accentContainer = colorScheme.secondaryContainer,
                    accentContent = colorScheme.onSecondaryContainer,
                    selected = isSelected(PtiloSettingSection.BROWSE),
                    onClick = { onSelectSection(PtiloSettingSection.BROWSE) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                CompactSquareBentoTile(
                    title = "翻译与 AI",
                    caption = "识图与规则",
                    icon = Res.drawable.bolt,
                    accentContainer = colorScheme.tertiaryContainer,
                    accentContent = colorScheme.onTertiaryContainer,
                    selected = isSelected(PtiloSettingSection.AI_TRANSLATE),
                    onClick = { onSelectSection(PtiloSettingSection.AI_TRANSLATE) },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                CompactSquareBentoTile(
                    title = "屏蔽管理",
                    caption = "标签与画师",
                    icon = Res.drawable.gavel,
                    accentContainer = colorScheme.errorContainer.copy(alpha = 0.75f),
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
                style = typography.labelLarge,
                color = colorScheme.primary,
                modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
            )
        }

        // Row 6: 网络与直连 + 下载配置（2 列状态卡）
        item(key = "bento-net-download-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(104.dp)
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

        // Row 7: 同步与备份 + 关于 Ptilo
        item(key = "bento-backup-about-row") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(74.dp)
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

@Composable
internal fun BentoTileSurface(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = BentoTileShape,
    containerColor: Color = colorScheme.surfaceContainerLow,
    content: @Composable () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) colorScheme.primaryContainer.copy(alpha = 0.55f) else containerColor,
        label = "bentoTileBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.outlineVariant.copy(alpha = 0.34f),
        label = "bentoTileBorder"
    )
    Surface(
        shape = shape,
        color = bg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        content()
    }
}

@Composable
private fun CompactSquareBentoTile(
    title: String,
    caption: String,
    icon: DrawableResource,
    accentContainer: Color,
    accentContent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BentoTileSurface(selected = selected, onClick = onClick, shape = BentoCompactTileShape, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentContainer)
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = accentContent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = title,
                style = typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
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
    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colorScheme.primaryContainer)
                ) {
                    Icon(
                        painterResource(Res.drawable.globe),
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (settings.directConnect) colorScheme.primary.copy(alpha = 0.14f) else colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = statusText,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (settings.directConnect) colorScheme.primary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "网络与直连",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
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
    BentoTileSurface(selected = selected, onClick = onClick, modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colorScheme.secondaryContainer)
                ) {
                    Icon(
                        painterResource(Res.drawable.folder),
                        contentDescription = null,
                        tint = colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest) {
                    Text(
                        text = "${settings.downloadConcurrentTasks} 线程 · $ugoiraLabel",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "下载配置",
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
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
    BentoTileSurface(selected = selected, onClick = onClick, shape = BentoCompactTileShape, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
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
                    style = typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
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
    BentoTileSurface(selected = selected, onClick = onClick, shape = BentoCompactTileShape, modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            PtiloExpressiveLogo(size = 32.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "关于 Ptilo",
                    style = typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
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
