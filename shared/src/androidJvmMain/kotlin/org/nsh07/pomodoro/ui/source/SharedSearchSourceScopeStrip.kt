package org.nsh07.pomodoro.ui.source

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.booru.PtiloSubscriptionCenterDialog
import org.nsh07.pomodoro.ui.booru.PtiloTagWorkspaceDialog
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.infrastructure.booru.MultiSourceSubscriptionEngine
import org.ptilo.infrastructure.booru.UnifiedMultiSourceSearchEngine

/**
 * 紧凑的图源下拉列表选择器（替代平铺一长排站点 Chip），供发现页、动态页、搜索页共用。
 */
@Composable
internal fun SharedSourceSelectorDropdown(
    activeSourceId: String,
    includePixiv: Boolean,
    includeUnified: Boolean,
    enabledBooruSites: List<BooruSiteConfig>,
    onSelectSource: (String) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val hasAnySource = includePixiv || enabledBooruSites.isNotEmpty()
    val activeLabel = remember(activeSourceId, includePixiv, includeUnified, enabledBooruSites) {
        if (!hasAnySource) {
            "无可用图源"
        } else when (activeSourceId) {
            SourceIds.PIXIV -> if (includePixiv) "Pixiv" else enabledBooruSites.firstOrNull()?.displayName ?: "选择图源"
            SHARED_UNIFIED_SOURCE_ID -> if (includeUnified && enabledBooruSites.isNotEmpty()) "跨源统一" else "选择图源"
            else -> enabledBooruSites.firstOrNull { it.id == activeSourceId }?.displayName
                ?: if (includePixiv) "Pixiv" else enabledBooruSites.firstOrNull()?.displayName ?: "选择图源"
        }
    }

    Box(modifier = modifier) {
        FilledTonalButton(
            onClick = { expanded = true },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 14.dp, vertical = 0.dp),
            modifier = Modifier.height(if (compact) 32.dp else 36.dp)
        ) {
            Text(
                text = activeLabel,
                style = if (compact) typography.labelMedium else typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(if (compact) 3.dp else 4.dp))
            Text("▾", style = if (compact) typography.labelSmall else typography.labelMedium)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (includePixiv) {
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (activeSourceId == SourceIds.PIXIV) "✓ Pixiv" else "Pixiv",
                                fontWeight = if (activeSourceId == SourceIds.PIXIV) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectSource(SourceIds.PIXIV)
                    }
                )
            }
            if (includeUnified && enabledBooruSites.isNotEmpty()) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (activeSourceId == SHARED_UNIFIED_SOURCE_ID) "✓ 跨源统一（全部启用）" else "跨源统一（全部启用）",
                            fontWeight = if (activeSourceId == SHARED_UNIFIED_SOURCE_ID) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectSource(SHARED_UNIFIED_SOURCE_ID)
                    }
                )
            }
            if ((includePixiv || includeUnified) && enabledBooruSites.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            }
            enabledBooruSites.forEach { site ->
                val selected = activeSourceId == site.id
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = if (selected) "✓ ${site.displayName}" else site.displayName,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${site.engineType.displayName} · ${site.credentialStatusSummary()}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectSource(site.id)
                    }
                )
            }
        }
    }
}

/**
 * 共享搜索页内的紧凑工具行：列表下拉选择器切换图源 + 媒体类型筛选（全部/图片/动图/视频）+ 标签工作台 / 订阅快捷入口。
 */
@Composable
internal fun SharedSearchSourceScopeStrip(
    activeSourceId: String,
    workspaceHasPixiv: Boolean,
    enabledBooruSites: List<BooruSiteConfig>,
    onSelectSource: (String) -> Unit,
    onOpenTagWorkspace: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenLocalPools: (() -> Unit)? = null,
    visibilityOverrideCount: Int = 0,
    onOpenVisibilitySettings: (() -> Unit)? = null,
    mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter = org.ptilo.core.domain.source.ArtworkMediaFilter.ALL,
    onSelectMediaFilter: ((org.ptilo.core.domain.source.ArtworkMediaFilter) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SharedSourceSelectorDropdown(
                activeSourceId = activeSourceId,
                includePixiv = workspaceHasPixiv,
                includeUnified = enabledBooruSites.isNotEmpty(),
                enabledBooruSites = enabledBooruSites,
                onSelectSource = onSelectSource
            )
            if (onOpenLocalPools != null) {
                AssistChip(
                    onClick = onOpenLocalPools,
                    label = { Text("本地采集池", maxLines = 1) },
                    shape = CircleShape
                )
            }
            if (onOpenVisibilitySettings != null) {
                AssistChip(
                    onClick = onOpenVisibilitySettings,
                    label = {
                        Text(
                            text = if (visibilityOverrideCount > 0) "图源显隐 ($visibilityOverrideCount)" else "图源显隐",
                            maxLines = 1
                        )
                    },
                    shape = CircleShape
                )
            }
            AssistChip(
                onClick = onOpenTagWorkspace,
                label = { Text("标签工作台", maxLines = 1) },
                shape = CircleShape
            )
            AssistChip(
                onClick = onOpenSubscriptions,
                label = { Text("关注与订阅", maxLines = 1) },
                shape = CircleShape
            )
        }
        if (onSelectMediaFilter != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                org.ptilo.core.domain.source.ArtworkMediaFilter.entries.forEach { option ->
                    androidx.compose.material3.FilterChip(
                        selected = mediaFilter == option,
                        onClick = { onSelectMediaFilter(option) },
                        label = {
                            Text(
                                text = option.shortLabel,
                                style = typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier.height(32.dp)
                    )
                }
            }
        }
    }
}

/**
 * 能力限制与降级透明提示条（如 Danbooru 匿名 2 标签上限转为本地后置过滤、跨源单站异常隔离）。
 */
@Composable
internal fun SharedSearchWarningsBanner(
    warnings: List<String>,
    modifier: Modifier = Modifier
) {
    if (warnings.isEmpty()) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.medium,
        color = colorScheme.secondaryContainer.copy(alpha = 0.72f),
        contentColor = colorScheme.onSecondaryContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            warnings.take(3).forEach { msg ->
                Text(
                    text = msg,
                    style = typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SharedSearchMultiSourceOverlays(
    showTagWorkspace: Boolean,
    showSubscriptions: Boolean,
    settings: PtiloSettings,
    query: String,
    artworkItems: List<PtiloArtworkItem> = emptyList(),
    workspaceHasPixiv: Boolean,
    enabledBooruSites: List<BooruSiteConfig>,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onDismissTagWorkspace: () -> Unit,
    onDismissSubscriptions: () -> Unit,
    showLocalPools: Boolean = false,
    activeSourceId: String = SourceIds.PIXIV,
    onSelectArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    onDismissLocalPools: () -> Unit = {}
) {
    if (showTagWorkspace) {
        val loadedUnified = remember(artworkItems) {
            artworkItems.mapNotNull { it.booruMeta?.unifiedArtwork }
        }
        PtiloTagWorkspaceDialog(
            settings = settings,
            currentQuery = query,
            loadedArtworks = loadedUnified,
            onUpdateSettings = onUpdateSettings,
            onApplyQuery = { applied ->
                onDismissTagWorkspace()
                onSearch(applied)
            },
            onAppendTag = { tag ->
                val next = if (query.isBlank()) tag else "$query $tag"
                onQueryChange(next)
            },
            onDismiss = onDismissTagWorkspace
        )
    }

    if (showSubscriptions) {
        val availableSourceIds = remember(workspaceHasPixiv, enabledBooruSites) {
            buildList {
                if (workspaceHasPixiv) add(SourceIds.PIXIV)
                enabledBooruSites.forEach { add(it.id) }
            }
        }
        val siteById = remember(enabledBooruSites) {
            enabledBooruSites.associateBy { it.id }
        }
        val subEngine = remember {
            MultiSourceSubscriptionEngine(
                unifiedSearchEngine = UnifiedMultiSourceSearchEngine(
                    booruRegistry = SharedMultiSourceSearchAdapter.booruRegistry
                )
            )
        }
        PtiloSubscriptionCenterDialog(
            settings = settings,
            availableSourceIds = availableSourceIds,
            siteById = siteById,
            subscriptionEngine = subEngine,
            onUpdateSettings = onUpdateSettings,
            onOpenSubscriptionQuery = { q ->
                onDismissSubscriptions()
                onSearch(q)
            },
            onDismiss = onDismissSubscriptions
        )
    }

    if (showLocalPools) {
        SharedLocalCollectionPoolDialog(
            settings = settings,
            activeSourceId = activeSourceId,
            currentQuery = query,
            enabledBooruSites = enabledBooruSites,
            onSelectArtwork = { item ->
                onDismissLocalPools()
                onSelectArtwork?.invoke(item)
            },
            onDismiss = onDismissLocalPools
        )
    }
}
