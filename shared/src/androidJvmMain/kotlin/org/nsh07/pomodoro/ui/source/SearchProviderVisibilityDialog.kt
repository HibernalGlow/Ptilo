package org.nsh07.pomodoro.ui.source

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.SearchHistoryEntry
import org.nsh07.pomodoro.ui.buildScopedSearchHistoryEntries
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchProviderVisibilityMode
import org.ptilo.core.domain.isProviderInWorkspace
import org.ptilo.core.domain.resolveProviderSearchVisibility
import org.ptilo.core.domain.resolvedPinnedSearchesByProvider
import org.ptilo.core.domain.resolvedSearchHistoryByProvider
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.withSearchEntryVisibility
import org.ptilo.core.domain.withSearchHistoryVisibility
import org.ptilo.core.domain.workspace.WorkspaceDefinition

internal data class ResolvedSearchProviderScope(
    val activeWorkspace: WorkspaceDefinition,
    val allEnabledBooruSites: List<BooruSiteConfig>,
    val visibilityOverrideCount: Int,
    val workspaceHasPixiv: Boolean,
    val enabledBooruSites: List<BooruSiteConfig>,
    val hasAnyVisibleSearchEntry: Boolean,
    val visibleHistoryProviderIds: Set<String>,
    val scopedHistoryEntries: List<SearchHistoryEntry>
)

@Composable
internal fun rememberResolvedSearchProviderScope(
    settings: PtiloSettings,
    query: String
): ResolvedSearchProviderScope {
    val activeWorkspace = remember(settings.ptiloExtensions.workspaces) {
        settings.ptiloExtensions.workspaces.activeWorkspace()
    }
    val allEnabledBooruSites = remember(settings.ptiloExtensions.booru) {
        settings.ptiloExtensions.booru.enabledSites()
    }
    val entryOverrides = settings.search.searchEntryVisibilityByProvider
    val historyOverrides = settings.search.searchHistoryVisibilityByProvider
    val visibilityOverrideCount = entryOverrides.size + historyOverrides.size
    val workspaceHasPixiv = remember(activeWorkspace, entryOverrides) {
        resolveProviderSearchVisibility(
            instanceId = SourceIds.PIXIV,
            inWorkspace = isProviderInWorkspace(activeWorkspace, SourceIds.PIXIV),
            overrides = entryOverrides
        )
    }
    val enabledBooruSites = remember(activeWorkspace, allEnabledBooruSites, entryOverrides) {
        allEnabledBooruSites.filter { site ->
            resolveProviderSearchVisibility(
                instanceId = site.id,
                inWorkspace = isProviderInWorkspace(activeWorkspace, site.id),
                overrides = entryOverrides
            )
        }
    }
    val historyShowsPixiv = remember(activeWorkspace, historyOverrides) {
        resolveProviderSearchVisibility(
            instanceId = SourceIds.PIXIV,
            inWorkspace = isProviderInWorkspace(activeWorkspace, SourceIds.PIXIV),
            overrides = historyOverrides
        )
    }
    val historyVisibleBooruSites = remember(activeWorkspace, allEnabledBooruSites, historyOverrides) {
        allEnabledBooruSites.filter { site ->
            resolveProviderSearchVisibility(
                instanceId = site.id,
                inWorkspace = isProviderInWorkspace(activeWorkspace, site.id),
                overrides = historyOverrides
            )
        }
    }
    val visibleHistoryProviderIds = remember(historyShowsPixiv, historyVisibleBooruSites) {
        buildSet {
            if (historyShowsPixiv) add(SourceIds.PIXIV)
            historyVisibleBooruSites.forEach { add(it.id) }
            if (historyVisibleBooruSites.isNotEmpty()) add(SHARED_UNIFIED_SOURCE_ID)
        }
    }
    val providerLabels = remember(allEnabledBooruSites) {
        buildMap {
            put(SourceIds.PIXIV, "Pixiv")
            put(SHARED_UNIFIED_SOURCE_ID, "跨源")
            allEnabledBooruSites.forEach { put(it.id, it.displayName) }
        }
    }
    val resolvedPinnedByProvider = remember(settings.search) {
        settings.search.resolvedPinnedSearchesByProvider()
    }
    val resolvedHistoryByProvider = remember(settings.search) {
        settings.search.resolvedSearchHistoryByProvider()
    }
    val scopedHistoryEntries = remember(
        resolvedPinnedByProvider,
        resolvedHistoryByProvider,
        visibleHistoryProviderIds,
        providerLabels,
        query
    ) {
        buildScopedSearchHistoryEntries(
            pinnedByProvider = resolvedPinnedByProvider,
            historyByProvider = resolvedHistoryByProvider,
            visibleProviderIds = visibleHistoryProviderIds,
            providerLabels = providerLabels,
            query = query
        )
    }
    return ResolvedSearchProviderScope(
        activeWorkspace = activeWorkspace,
        allEnabledBooruSites = allEnabledBooruSites,
        visibilityOverrideCount = visibilityOverrideCount,
        workspaceHasPixiv = workspaceHasPixiv,
        enabledBooruSites = enabledBooruSites,
        hasAnyVisibleSearchEntry = workspaceHasPixiv || enabledBooruSites.isNotEmpty(),
        visibleHistoryProviderIds = visibleHistoryProviderIds,
        scopedHistoryEntries = scopedHistoryEntries
    )
}

internal data class SearchProviderScopeItem(
    val instanceId: String,
    val displayName: String,
    val subtitle: String,
    val inWorkspace: Boolean
)

internal fun buildSearchProviderScopeItems(
    settings: PtiloSettings,
    activeWorkspace: WorkspaceDefinition
): List<SearchProviderScopeItem> {
    val enabledBooru = settings.ptiloExtensions.booru.enabledSites()
    val pixivInWorkspace = isProviderInWorkspace(activeWorkspace, SourceIds.PIXIV)
    return buildList {
        add(
            SearchProviderScopeItem(
                instanceId = SourceIds.PIXIV,
                displayName = "Pixiv",
                subtitle = if (pixivInWorkspace) "当前工作空间默认启用" else "未在当前工作空间启用",
                inWorkspace = pixivInWorkspace
            )
        )
        enabledBooru.forEach { site ->
            val inWs = isProviderInWorkspace(activeWorkspace, site.id)
            add(
                SearchProviderScopeItem(
                    instanceId = site.id,
                    displayName = site.displayName,
                    subtitle = "${site.engineType.displayName} · ${if (inWs) "当前空间默认启用" else "未在当前空间"}",
                    inWorkspace = inWs
                )
            )
        }
    }
}

@Composable
internal fun SearchProviderVisibilityDialog(
    settings: PtiloSettings,
    activeWorkspace: WorkspaceDefinition,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val items = buildSearchProviderScopeItems(settings, activeWorkspace)
    val entryOverrides = settings.search.searchEntryVisibilityByProvider
    val historyOverrides = settings.search.searchHistoryVisibilityByProvider
    val hasOverrides = entryOverrides.isNotEmpty() || historyOverrides.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "搜索空间图源显隐",
                style = typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "默认自动跟随「${activeWorkspace.name}」工作空间的图源；也可分别强制显示或隐藏特定图源的「搜索入口」与「搜索历史」。",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                items.forEach { item ->
                    val entryMode = entryOverrides[item.instanceId] ?: SearchProviderVisibilityMode.FOLLOW_WORKSPACE
                    val historyMode = historyOverrides[item.instanceId] ?: SearchProviderVisibilityMode.FOLLOW_WORKSPACE
                    val entryEffective = resolveProviderSearchVisibility(item.instanceId, item.inWorkspace, entryOverrides)
                    val historyEffective = resolveProviderSearchVisibility(item.instanceId, item.inWorkspace, historyOverrides)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (entryEffective || historyEffective) {
                                        colorScheme.secondaryContainer
                                    } else {
                                        colorScheme.surfaceContainerHighest
                                    }
                                ) {
                                    Text(
                                        text = when {
                                            entryEffective && historyEffective -> "入口+历史"
                                            entryEffective -> "仅入口"
                                            historyEffective -> "仅历史"
                                            else -> "已隐藏"
                                        },
                                        style = typography.labelSmall,
                                        color = if (entryEffective || historyEffective) {
                                            colorScheme.onSecondaryContainer
                                        } else {
                                            colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            VisibilityTriStateRow(
                                label = "搜索入口",
                                selectedMode = entryMode,
                                onSelectMode = { mode ->
                                    onUpdateSettings(
                                        settings.copy(
                                            search = settings.search.withSearchEntryVisibility(item.instanceId, mode)
                                        )
                                    )
                                }
                            )

                            VisibilityTriStateRow(
                                label = "搜索历史",
                                selectedMode = historyMode,
                                onSelectMode = { mode ->
                                    onUpdateSettings(
                                        settings.copy(
                                            search = settings.search.withSearchHistoryVisibility(item.instanceId, mode)
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (hasOverrides) {
                TextButton(
                    onClick = {
                        onUpdateSettings(
                            settings.copy(
                                search = settings.search.copy(
                                    searchEntryVisibilityByProvider = emptyMap(),
                                    searchHistoryVisibilityByProvider = emptyMap()
                                )
                            )
                        )
                    }
                ) {
                    Text("全部跟随空间")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("完成")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisibilityTriStateRow(
    label: String,
    selectedMode: SearchProviderVisibilityMode,
    onSelectMode: (SearchProviderVisibilityMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = typography.labelMedium,
            color = colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SearchProviderVisibilityMode.entries.forEach { mode ->
                val shortLabel = when (mode) {
                    SearchProviderVisibilityMode.FOLLOW_WORKSPACE -> "跟随空间"
                    SearchProviderVisibilityMode.FORCE_SHOW -> "强制显示"
                    SearchProviderVisibilityMode.FORCE_HIDE -> "强制隐藏"
                }
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { onSelectMode(mode) },
                    label = {
                        Text(
                            text = shortLabel,
                            style = typography.labelSmall,
                            maxLines = 1
                        )
                    },
                    shape = CircleShape
                )
            }
        }
    }
}
