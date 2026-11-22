package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.*

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShelfSectionHeader(
    title: String,
    subtitle: String? = null,
    actionText: String = "查看全部",
    onActionClick: (() -> Unit)? = null,
    accentIndex: Int = 0,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PtiloTomatoSectionTitle(
            title = title,
            subtitle = subtitle,
            style = typography.titleMediumEmphasized,
            accentRole = ExpressiveShapeRole.MEDIA_ACCENT,
            accentGroupKey = "discover_shelf_section",
            accentIndex = accentIndex,
            accentColor = when (accentIndex % 3) {
                0 -> colorScheme.primary
                1 -> colorScheme.secondary
                else -> colorScheme.tertiary
            },
            useBrandFont = false,
            modifier = Modifier.weight(1f)
        )
        if (onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(start = 12.dp, top = 6.dp, end = 8.dp, bottom = 6.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp, minWidth = 48.dp).semantics { role = Role.Button }
            ) {
                Text(actionText, style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = colorScheme.primary, maxLines = 1)
                Spacer(Modifier.width(2.dp))
                Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, modifier = Modifier.size(18.dp), tint = colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DiscoverHeroModuleCard(
    title: String,
    subtitle: String,
    icon: DrawableResource,
    containerColor: Color,
    contentColor: Color,
    iconBgColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    heroIndex: Int = 0
) {
    val provider = LocalExpressiveShapeProvider.current
    val interactionSource = remember { MutableInteractionSource() }
    val heroIconShape = if (provider.settings.shapeApplyHero) {
        rememberInteractiveRoleMorphShape(
            role = ExpressiveShapeRole.HERO_DECOR,
            interactionSource = interactionSource,
            groupKey = "discover_hero_card",
            index = heroIndex
        )
    } else {
        shapes.largeIncreased
    }
    val arrowShape = if (provider.settings.shapeApplyBadges) {
        rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = "discover_hero_arrow",
            index = heroIndex
        )
    } else {
        RoundedCornerShape(10.dp)
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier.defaultMinSize(minHeight = 92.dp).semantics { role = Role.Button },
        shape = shapes.extraLargeIncreased,
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 2.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 210.dp
            if (compact) {
                // 窄卡片（手机双列）：异形 Hero 图标与箭头独占首行，标题/副标题独占完整宽度，避免被截断。
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(heroIconShape).background(iconBgColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(21.dp), tint = iconTint)
                        }
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier.size(30.dp).clip(arrowShape).background(contentColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(title, style = typography.titleMediumEmphasized, color = contentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = typography.bodySmall, color = contentColor.copy(alpha = 0.84f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier.size(52.dp).clip(heroIconShape).background(iconBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(24.dp), tint = iconTint)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = typography.titleMediumEmphasized, color = contentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(subtitle, style = typography.bodySmall, color = contentColor.copy(alpha = 0.84f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(
                        modifier = Modifier.size(34.dp).clip(arrowShape).background(contentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PrimeTagCard(
    item: PrimeTagIndexItem,
    settings: PtiloSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardIndex: Int = 0
) {
    val provider = LocalExpressiveShapeProvider.current
    val accentShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.MEDIA_ACCENT,
        groupKey = "prime_tag_accent",
        index = cardIndex
    )
    Surface(
        onClick = onClick,
        // 固定高度而非 heightIn(min) + fillMaxSize：内容的图片行与标题行高度固定，
        // 用固定高度可避免在无界/反馈式父布局（如可自适应高度的小组件网格）中被无限拉高。
        modifier = modifier.width(160.dp).height(148.dp).semantics {
            role = Role.Button
            contentDescription = "搜索标签 ${item.displayName}"
        },
        shape = shapes.largeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.fillMaxWidth().height(76.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val urls = item.previewSquareUrls.take(3)
                for (i in 0 until 3) {
                    val url = urls.getOrNull(i).orEmpty()
                    val tileShape = if (i == 0) RoundedCornerShape(14.dp) else RoundedCornerShape(10.dp)
                    Box(
                        modifier = Modifier
                            .weight(if (i == 0) 1.3f else 0.9f)
                            .fillMaxHeight()
                            .clip(tileShape)
                            .background(colorScheme.surfaceContainerHighest)
                    ) {
                        if (url.isNotBlank()) {
                            PtiloAsyncImage(url = url, contentDescription = null, contentScale = ContentScale.Crop, settings = settings, modifier = Modifier.fillMaxSize())
                        } else {
                            Box(modifier = Modifier.fillMaxSize().background(colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                                Icon(painterResource(Res.drawable.palette), contentDescription = null, tint = colorScheme.onSurfaceVariant.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (provider.settings.shapeApplyMediaAccents) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(accentShape)
                            .background(
                                when (cardIndex % 3) {
                                    0 -> colorScheme.primary
                                    1 -> colorScheme.secondary
                                    else -> colorScheme.tertiary
                                }
                            )
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(item.displayName, style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val originalName = item.tag.name
                    val hasDistinctTranslation = !item.tag.translated_name.isNullOrBlank() && item.tag.translated_name != originalName
                    val secondaryLabel = if (hasDistinctTranslation) "#$originalName" else "标签"
                    Text(secondaryLabel, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixivisionCard(
    article: SpotlightArticleDto,
    settings: PtiloSettings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardModifier = if (modifier == Modifier) Modifier.width(268.dp) else modifier
    val mediaShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 12.dp, bottomEnd = 12.dp)
    Surface(
        onClick = onClick,
        modifier = cardModifier.semantics {
            role = Role.Button
            contentDescription = "特辑：${article.title}"
        },
        shape = shapes.extraLarge,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(mediaShape).background(colorScheme.surfaceContainerHighest)
            ) {
                if (article.thumbnailUrl.isNotBlank()) {
                    PtiloAsyncImage(url = article.thumbnailUrl, contentDescription = article.title, contentScale = ContentScale.Crop, settings = settings, modifier = Modifier.fillMaxSize())
                }
                val categoryText = article.subcategoryLabel.ifBlank { article.category }
                if (categoryText.isNotBlank()) {
                    Surface(
                        color = colorScheme.tertiaryContainer.copy(alpha = 0.94f),
                        contentColor = colorScheme.onTertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(10.dp).align(Alignment.TopStart)
                    ) {
                        Text(categoryText, style = typography.labelSmall.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(article.title, style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (article.publishDate.isNotBlank()) {
                    val date = article.publishDate.substringBefore("T")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(painterResource(Res.drawable.clocks), contentDescription = null, tint = colorScheme.primary.copy(alpha = 0.85f), modifier = Modifier.size(12.dp))
                        Text(date, style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/**
 * 发现页书架中的作品卡片。
 *
 * 只负责书架侧的固定宽度，视觉与交互完全复用 [PtiloIllustMasonryCard]：
 * 卡片圆角、信息栏样式、徽章、收藏态与快捷操作都跟随用户设置，不再单独实现一套。
 */
@Composable
fun DiscoverIllustHorizontalCard(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClick: () -> Unit,
    onQuickDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.width(180.dp)) {
        PtiloIllustMasonryCard(
            illust = illust,
            settings = settings,
            selected = false,
            onClick = onClick,
            onDownload = onQuickDownload
        )
    }
}

private fun iconForDiscoverChannel(channel: ShaftDiscoverSubChannel): DrawableResource = when (channel) {
    ShaftDiscoverSubChannel.WALKTHROUGH -> Res.drawable.globe
    ShaftDiscoverSubChannel.ARTLISTS -> Res.drawable.list_view
    ShaftDiscoverSubChannel.FOLLOWING_NOVELS, ShaftDiscoverSubChannel.NOVEL_LENGTH_RANK -> Res.drawable.mobile_text
    ShaftDiscoverSubChannel.DISCOVERY_FEED -> Res.drawable.bolt
    ShaftDiscoverSubChannel.WEB_DISCOVERY, ShaftDiscoverSubChannel.CORPUS_LIBRARY -> Res.drawable.search
    ShaftDiscoverSubChannel.NICE_FRIENDS, ShaftDiscoverSubChannel.DAILY_RECOMMENDATIONS -> Res.drawable.recommend
    ShaftDiscoverSubChannel.TRENDING_ARTISTS, ShaftDiscoverSubChannel.ARTIST_RANK, ShaftDiscoverSubChannel.ARTIST_AVG_RANK -> Res.drawable.pfp
    ShaftDiscoverSubChannel.WEB_HOME -> Res.drawable.globe
    ShaftDiscoverSubChannel.FANBOX -> Res.drawable.open_in_browser
    ShaftDiscoverSubChannel.VIEW_RANK -> Res.drawable.monitoring
    ShaftDiscoverSubChannel.BOOKMARK_RANK -> Res.drawable.bookmark
    ShaftDiscoverSubChannel.AI_RANK -> Res.drawable.contrast
    ShaftDiscoverSubChannel.YEAR_RANK, ShaftDiscoverSubChannel.MONTH_RANK -> Res.drawable.clocks
    ShaftDiscoverSubChannel.TAG_RANK -> Res.drawable.label
    ShaftDiscoverSubChannel.WALLPAPER_RANK -> Res.drawable.palette
    ShaftDiscoverSubChannel.SERIES_RANK -> Res.drawable.folder
    ShaftDiscoverSubChannel.SFW_RANK -> Res.drawable.check
    ShaftDiscoverSubChannel.UGOIRA_RANK -> Res.drawable.autoplay
    else -> Res.drawable.style
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DiscoverChipGroupCard(
    title: String,
    subtitle: String,
    entries: List<Pair<ShaftDiscoverSubChannel, String>>,
    chipContainerColor: Color,
    chipContentColor: Color,
    onSelectChannel: (ShaftDiscoverSubChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ShelfSectionHeader(title = title, subtitle = subtitle, accentIndex = 2, modifier = Modifier.padding(horizontal = 14.dp))

            val pairs = entries.chunked(2)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(pairs) { pair ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (channel, label) ->
                            val icon = iconForDiscoverChannel(channel)
                            Surface(
                                onClick = { onSelectChannel(channel) },
                                shape = RoundedCornerShape(14.dp),
                                color = chipContainerColor,
                                contentColor = chipContentColor,
                                modifier = Modifier.heightIn(min = 40.dp).semantics {
                                    role = Role.Button
                                    contentDescription = "频道：$label"
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp), tint = chipContentColor.copy(alpha = 0.85f))
                                    Text(label, style = typography.labelLarge, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DiscoverPlazaBannerCard(
    onOpenPlaza: () -> Unit,
    modifier: Modifier = Modifier
) {
    val provider = LocalExpressiveShapeProvider.current
    val plazaIconShape = if (provider.settings.shapeApplyHero) {
        rememberRoleMorphShape(ExpressiveShapeRole.HERO_DECOR, groupKey = "discover_plaza_icon", index = 2)
    } else {
        shapes.largeIncreased
    }
    Surface(
        onClick = onOpenPlaza,
        shape = shapes.extraLargeIncreased,
        color = colorScheme.tertiaryContainer.copy(alpha = 0.72f),
        contentColor = colorScheme.onTertiaryContainer,
        modifier = modifier.fillMaxWidth().semantics {
            role = Role.Button
            contentDescription = "动态广场与交流：漫步探索随机精选，发现同好正在关注的作品"
        },
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(plazaIconShape).background(colorScheme.tertiary),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(Res.drawable.globe), contentDescription = null, tint = colorScheme.onTertiary, modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("动态广场与交流", style = typography.titleMediumEmphasized, color = colorScheme.onTertiaryContainer)
                Text(
                    "漫步探索随机精选，发现同好正在关注的作品",
                    style = typography.bodySmall,
                    color = colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onOpenPlaza,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colorScheme.tertiary, contentColor = colorScheme.onTertiary),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text("进入广场", style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, softWrap = false)
            }
        }
    }
}
