package org.nsh07.pomodoro.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.nsh07.pomodoro.ui.DiscoverShelfModule
import org.nsh07.pomodoro.ui.PixivisionCard
import org.nsh07.pomodoro.ui.PrimeTagCard
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloDiscoverBentoGrid
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.ShaftDiscoverSubChannel
import org.nsh07.pomodoro.ui.discoverCategoryEntries
import org.nsh07.pomodoro.ui.discoverRankEntries
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.new_label
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.recommend
import tomato.shared.generated.resources.view_day

val DEFAULT_DISCOVER_WIDGET_PLACEMENTS: List<WidgetPlacement> = listOf(
    WidgetPlacement(DiscoverShelfModule.HERO_ENTRY.name, cols = 4, rows = 1, visible = true),
    WidgetPlacement(DiscoverShelfModule.PIXIVISION.name, cols = 2, rows = 2, visible = true),
    WidgetPlacement(DiscoverShelfModule.PRIME_TAGS.name, cols = 2, rows = 2, visible = true),
    WidgetPlacement(DiscoverShelfModule.LATEST.name, cols = 4, rows = 2, visible = true),
    WidgetPlacement(DiscoverShelfModule.RECENT_HOT.name, cols = 4, rows = 2, visible = true),
    WidgetPlacement(DiscoverShelfModule.SITE_RECOMMEND.name, cols = 4, rows = 2, visible = true),
    WidgetPlacement(DiscoverShelfModule.CATEGORIES.name, cols = 2, rows = 2, visible = true),
    WidgetPlacement(DiscoverShelfModule.SHAFT_RANKS.name, cols = 2, rows = 2, visible = true),
    WidgetPlacement(DiscoverShelfModule.PLAZA.name, cols = 4, rows = 1, visible = true)
)

private val DISCOVER_ENTRY_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1
)

private val DISCOVER_FEED_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2,
    WidgetSpan.EXPANDED_4X2
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
internal fun buildDiscoverWidgetDescriptors(
    shelves: ShaftDiscoverShelvesDto,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onOpenManga: () -> Unit,
    onOpenNovels: () -> Unit,
    onOpenSubChannel: (ShaftDiscoverSubChannel) -> Unit,
    onOpenPrimeTagsDialog: () -> Unit,
    onSelectTagSearch: (String) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onArticleClick: (SpotlightArticleDto) -> Unit
): Map<String, PtiloWidgetDescriptor> = mapOf(
    DiscoverShelfModule.HERO_ENTRY.name to PtiloWidgetDescriptor(
        id = DiscoverShelfModule.HERO_ENTRY.name,
        title = DiscoverShelfModule.HERO_ENTRY.title,
        subtitle = DiscoverShelfModule.HERO_ENTRY.subtitle,
        defaultSpan = WidgetSpan.BANNER_4X1,
        supportedSpans = DISCOVER_ENTRY_SPANS,
        accentRole = PtiloWidgetAccentRole.PRIMARY
    ) {
        PtiloWidgetCardShell(
            scope = this,
            icon = Res.drawable.palette,
            title = "漫画与小说",
            subtitle = if (!isCompact) "官方连载漫画与精选阅读" else null,
            accentRole = PtiloWidgetAccentRole.PRIMARY,
            index = 0
        ) {
            Spacer(Modifier.weight(1f))
            if (isCompact) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WidgetSelectablePill("漫画", false, { if (!isEditing) onOpenManga() }, Modifier.weight(1f))
                    WidgetSelectablePill("小说", false, { if (!isEditing) onOpenNovels() }, Modifier.weight(1f))
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val narrowTwoCol = windowTier == PtiloWindowTier.PHONE
                    FilledTonalButton(
                        onClick = { if (!isEditing) onOpenManga() },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = if (narrowTwoCol) 10.dp else 16.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Text(
                            text = if (narrowTwoCol) "推荐漫画" else "推荐漫画 · 官方连载",
                            style = typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = { if (!isEditing) onOpenNovels() },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = if (narrowTwoCol) 10.dp else 16.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Text(
                            text = if (narrowTwoCol) "推荐小说" else "推荐小说 · 精选阅读",
                            style = typography.labelLarge,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    },

    DiscoverShelfModule.PIXIVISION.name to PtiloWidgetDescriptor(
        id = DiscoverShelfModule.PIXIVISION.name,
        title = DiscoverShelfModule.PIXIVISION.title,
        subtitle = DiscoverShelfModule.PIXIVISION.subtitle,
        defaultSpan = WidgetSpan.SQUARE_2X2,
        supportedSpans = DISCOVER_FEED_SPANS,
        accentRole = PtiloWidgetAccentRole.SECONDARY,
        flexibleHeight = true
    ) {
        val articles = shelves.spotlightArticles
        PtiloWidgetCardShell(
            scope = this,
            icon = Res.drawable.view_day,
            title = "特辑 pixivision",
            subtitle = if (!isCompact) "${articles.size} 篇官方精选专题" else null,
            accentRole = PtiloWidgetAccentRole.SECONDARY,
            index = 1,
            onCardClick = if (isCompact) ({ onOpenSubChannel(ShaftDiscoverSubChannel.PIVISION) }) else null,
            onOpenFullView = if (!isCompact) ({ onOpenSubChannel(ShaftDiscoverSubChannel.PIVISION) }) else null
        ) {
            when {
                isCompact -> {
                    Spacer(Modifier.height(4.dp))
                    Text("${articles.size}", style = typography.headlineSmallEmphasized, color = colorScheme.secondary)
                    Text(articles.firstOrNull()?.title ?: "精选专题", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                isWide -> {
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        articles.take(3).forEach { article ->
                            WidgetSelectablePill(article.title, false, { if (!isEditing) onArticleClick(article) }, Modifier.weight(1f))
                        }
                    }
                }
                else -> {
                    if (articles.isEmpty()) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.CenterStart) {
                            Text("暂无特辑内容", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val safeArticles = articles.distinctBy { it.id }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(safeArticles.size, key = { idx -> "${safeArticles[idx].id}_$idx" }) { idx ->
                                val article = safeArticles[idx]
                                PixivisionCard(article = article, settings = settings, onClick = { if (!isEditing) onArticleClick(article) })
                            }
                        }
                    }
                }
            }
        }
    },

    DiscoverShelfModule.PRIME_TAGS.name to PtiloWidgetDescriptor(
        id = DiscoverShelfModule.PRIME_TAGS.name,
        title = DiscoverShelfModule.PRIME_TAGS.title,
        subtitle = DiscoverShelfModule.PRIME_TAGS.subtitle,
        defaultSpan = WidgetSpan.SQUARE_2X2,
        supportedSpans = DISCOVER_FEED_SPANS,
        accentRole = PtiloWidgetAccentRole.TERTIARY,
        flexibleHeight = true
    ) {
        val tags = shelves.primeTags
        PtiloWidgetCardShell(
            scope = this,
            icon = Res.drawable.label,
            title = "热度标签",
            subtitle = if (!isCompact) "${tags.size} 个精选热门标签" else null,
            accentRole = PtiloWidgetAccentRole.TERTIARY,
            index = 2,
            onCardClick = if (isCompact) onOpenPrimeTagsDialog else null,
            onOpenFullView = if (!isCompact) onOpenPrimeTagsDialog else null
        ) {
            when {
                isCompact -> {
                    Spacer(Modifier.height(4.dp))
                    Text("${tags.size}", style = typography.headlineSmallEmphasized, color = colorScheme.tertiary)
                    Text(tags.firstOrNull()?.tag?.name?.let { "#$it" } ?: "热门标签", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                isWide -> {
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.take(4).forEach { item ->
                            WidgetSelectablePill("#${item.tag.name}", false, { if (!isEditing) onSelectTagSearch(item.tag.name) }, Modifier.weight(1f))
                        }
                    }
                }
                else -> {
                    if (tags.isEmpty()) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.CenterStart) {
                            Text("暂无热度标签", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val safeTags = tags.distinctBy { it.tag.name }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(safeTags.size, key = { idx -> "${safeTags[idx].tag.name}_$idx" }) { idx ->
                                val item = safeTags[idx]
                                PrimeTagCard(
                                    item = item,
                                    settings = settings,
                                    cardIndex = idx,
                                    onClick = { if (!isEditing) onSelectTagSearch(item.tag.name) }
                                )
                            }
                        }
                    }
                }
            }
        }
    },

    DiscoverShelfModule.LATEST.name to illustShelfDescriptor(
        id = DiscoverShelfModule.LATEST.name,
        title = "最新作品",
        subtitle = "全站最新投稿插画",
        icon = Res.drawable.new_label,
        illusts = shelves.latest,
        settings = settings,
        windowTier = windowTier,
        accentRole = PtiloWidgetAccentRole.PRIMARY,
        index = 3,
        onOpenChannel = { onOpenSubChannel(ShaftDiscoverSubChannel.LATEST) },
        onSelectIllust = onSelectIllust,
        onQuickDownload = onQuickDownload
    ),

    DiscoverShelfModule.RECENT_HOT.name to illustShelfDescriptor(
        id = DiscoverShelfModule.RECENT_HOT.name,
        title = "当前最热",
        subtitle = "实时被大量收藏的人气作品",
        icon = Res.drawable.favorite,
        illusts = shelves.recentHot,
        settings = settings,
        windowTier = windowTier,
        accentRole = PtiloWidgetAccentRole.SECONDARY,
        index = 4,
        onOpenChannel = { onOpenSubChannel(ShaftDiscoverSubChannel.RECENT_HOT) },
        onSelectIllust = onSelectIllust,
        onQuickDownload = onQuickDownload
    ),

    DiscoverShelfModule.SITE_RECOMMEND.name to illustShelfDescriptor(
        id = DiscoverShelfModule.SITE_RECOMMEND.name,
        title = "本月收藏",
        subtitle = "站长推荐 · 月度高质量精选",
        icon = Res.drawable.recommend,
        illusts = shelves.siteRecommend,
        settings = settings,
        windowTier = windowTier,
        accentRole = PtiloWidgetAccentRole.TERTIARY,
        index = 5,
        onOpenChannel = { onOpenSubChannel(ShaftDiscoverSubChannel.SITE_RECOMMEND) },
        onSelectIllust = onSelectIllust,
        onQuickDownload = onQuickDownload
    ),

    DiscoverShelfModule.CATEGORIES.name to chipGroupWidgetDescriptor(
        id = DiscoverShelfModule.CATEGORIES.name,
        title = "更多分类",
        subtitle = "漫步、连载画单与算法发现",
        icon = Res.drawable.grid_view,
        entries = discoverCategoryEntries,
        accentRole = PtiloWidgetAccentRole.NEUTRAL,
        index = 6,
        onOpenSubChannel = onOpenSubChannel
    ),

    DiscoverShelfModule.SHAFT_RANKS.name to chipGroupWidgetDescriptor(
        id = DiscoverShelfModule.SHAFT_RANKS.name,
        title = "Shaft 榜单",
        subtitle = "画师、收藏、壁纸等 12 个维度",
        icon = Res.drawable.monitoring,
        entries = discoverRankEntries,
        accentRole = PtiloWidgetAccentRole.SECONDARY,
        index = 7,
        onOpenSubChannel = onOpenSubChannel
    ),

    DiscoverShelfModule.PLAZA.name to PtiloWidgetDescriptor(
        id = DiscoverShelfModule.PLAZA.name,
        title = "动态广场",
        subtitle = "大家都在看 · 漫步探索随机精选",
        defaultSpan = WidgetSpan.BANNER_4X1,
        supportedSpans = DISCOVER_ENTRY_SPANS,
        accentRole = PtiloWidgetAccentRole.PRIMARY
    ) {
        PtiloWidgetCardShell(
            scope = this,
            icon = Res.drawable.mobile_text,
            title = "动态广场与漫步",
            subtitle = if (!isCompact) "大家都在看 · 漫步探索随机精选" else null,
            accentRole = PtiloWidgetAccentRole.PRIMARY,
            index = 8,
            onCardClick = { onOpenSubChannel(ShaftDiscoverSubChannel.WALKTHROUGH) },
            onOpenFullView = if (!isCompact) ({ onOpenSubChannel(ShaftDiscoverSubChannel.WALKTHROUGH) }) else null
        ) {
            Spacer(Modifier.weight(1f))
            if (isCompact) {
                Text("漫步探索", style = typography.titleSmallEmphasized, color = colorScheme.primary)
                Text("点击进入随机精选", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WidgetSelectablePill("漫步探索", true, { if (!isEditing) onOpenSubChannel(ShaftDiscoverSubChannel.WALKTHROUGH) }, Modifier.weight(1f))
                    WidgetSelectablePill("每日推荐", false, { if (!isEditing) onOpenSubChannel(ShaftDiscoverSubChannel.DAILY_RECOMMENDATIONS) }, Modifier.weight(1f))
                    WidgetSelectablePill("算法发现", false, { if (!isEditing) onOpenSubChannel(ShaftDiscoverSubChannel.DISCOVERY_FEED) }, Modifier.weight(1f))
                }
            }
        }
    }
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun illustShelfDescriptor(
    id: String,
    title: String,
    subtitle: String,
    icon: DrawableResource,
    illusts: List<IllustSummaryDto>,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    accentRole: PtiloWidgetAccentRole,
    index: Int,
    onOpenChannel: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
): PtiloWidgetDescriptor = PtiloWidgetDescriptor(
    id = id,
    title = title,
    subtitle = subtitle,
    defaultSpan = WidgetSpan.EXPANDED_4X2,
    supportedSpans = DISCOVER_FEED_SPANS,
    accentRole = accentRole,
    flexibleHeight = true
) {
    PtiloWidgetCardShell(
        scope = this,
        icon = icon,
        title = title,
        subtitle = if (!isCompact) "$subtitle · ${illusts.size} 张" else null,
        accentRole = accentRole,
        index = index,
        onCardClick = if (isCompact) onOpenChannel else null,
        onOpenFullView = if (!isCompact) onOpenChannel else null
    ) {
        when {
            isCompact -> {
                Spacer(Modifier.height(4.dp))
                Text("${illusts.size}", style = typography.headlineSmallEmphasized, color = colorScheme.primary)
                Text(illusts.firstOrNull()?.title ?: "点击查看全部", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            isWide -> {
                Spacer(Modifier.height(4.dp))
                val safePreview = illusts.distinctBy { it.id }.take(8)
                LazyRow(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(safePreview.size, key = { idx -> "${safePreview[idx].id}_$idx" }) { idx ->
                        val work = safePreview[idx]
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).clickable { if (!isEditing) onSelectIllust(work) }
                        ) {
                            if (work.previewUrl.isNotBlank()) {
                                PtiloAsyncImage(url = work.previewUrl, settings = settings, contentDescription = work.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
            else -> {
                if (illusts.isEmpty()) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.CenterStart) {
                        Text("暂无${title}内容", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                } else {
                    PtiloDiscoverBentoGrid(
                        illusts = illusts,
                        settings = settings,
                        windowTier = windowTier,
                        onSelectIllust = { if (!isEditing) onSelectIllust(it) },
                        onQuickDownload = { if (!isEditing) onQuickDownload(it) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
private fun chipGroupWidgetDescriptor(
    id: String,
    title: String,
    subtitle: String,
    icon: DrawableResource,
    entries: List<Pair<ShaftDiscoverSubChannel, String>>,
    accentRole: PtiloWidgetAccentRole,
    index: Int,
    onOpenSubChannel: (ShaftDiscoverSubChannel) -> Unit
): PtiloWidgetDescriptor = PtiloWidgetDescriptor(
    id = id,
    title = title,
    subtitle = subtitle,
    defaultSpan = WidgetSpan.SQUARE_2X2,
    supportedSpans = DISCOVER_FEED_SPANS,
    accentRole = accentRole,
    flexibleHeight = true
) {
    PtiloWidgetCardShell(
        scope = this,
        icon = icon,
        title = title,
        subtitle = if (!isCompact) subtitle else null,
        accentRole = accentRole,
        index = index,
        onCardClick = if (isCompact) ({ onOpenSubChannel(entries.first().first) }) else null
    ) {
        when {
            isCompact -> {
                Spacer(Modifier.height(4.dp))
                Text("${entries.size} 频道", style = typography.titleSmallEmphasized, color = colorScheme.primary)
                Text(entries.take(2).joinToString(" · ") { it.second }, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            isWide -> {
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(entries, key = { it.first.name }) { (channel, label) ->
                        AssistChip(
                            onClick = { if (!isEditing) onOpenSubChannel(channel) },
                            label = { Text(label, style = typography.labelSmall) },
                            shape = CircleShape
                        )
                    }
                }
            }
            else -> {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    entries.forEach { (channel, label) ->
                        AssistChip(
                            onClick = { if (!isEditing) onOpenSubChannel(channel) },
                            label = { Text(label, style = typography.labelSmall) },
                            shape = CircleShape
                        )
                    }
                }
            }
        }
    }
}
