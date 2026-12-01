package org.nsh07.pomodoro.ui.source

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.PtiloArtworkFeedLayout
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.domain.MuteFilterContext
import org.ptilo.core.domain.PtiloSettings

/**
 * 收藏库「站点本地收藏」视图：
 * 统一展示所有 Booru / 非 Pixiv 图源的本地持久化收藏，支持按站点筛选、查看详情与一键取消收藏。
 */
@Composable
internal fun PtiloLocalSourceBookmarksSection(
    settings: PtiloSettings,
    selectedId: Long?,
    selectedArtworkKey: MediaKey? = null,
    bottomPadding: Dp,
    minCardWidth: Dp,
    spacing: Dp,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onSelectArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onQuickDownloadArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val allRecords by PtiloLocalSourceBookmarkStore.bookmarks.collectAsState()
    var selectedSourceId by rememberSaveable { mutableStateOf<String?>(null) }

    val sourceCounts = remember(allRecords) {
        allRecords.groupBy { it.key.sourceId }
            .map { (sid, list) ->
                val displayName = list.firstOrNull()?.sourceDisplayName?.ifBlank { sid } ?: sid
                Triple(sid, displayName, list.size)
            }
            .sortedByDescending { it.third }
    }

    val filteredItems = remember(allRecords, selectedSourceId, settings) {
        val target = selectedSourceId
        allRecords
            .filter { target == null || it.key.sourceId == target }
            .map { it.toPtiloArtworkItem(settings) }
    }

    if (allRecords.isEmpty()) {
        ExpressiveEmptyCard(
            title = "还没有站点本地收藏",
            subtitle = "在任意 Booru 站点的「发现」「动态」「搜索」或详情页点击爱心，即可永久保存到本地收藏库。",
            actionLabel = null,
            onAction = {},
            bottomPadding = bottomPadding,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = selectedSourceId == null,
                onClick = { selectedSourceId = null },
                label = { Text("全部站点 (${allRecords.size})", style = typography.labelMedium) },
                shape = CircleShape
            )
            sourceCounts.forEach { (sid, name, count) ->
                FilterChip(
                    selected = selectedSourceId == sid,
                    onClick = { selectedSourceId = if (selectedSourceId == sid) null else sid },
                    label = { Text("$name ($count)", style = typography.labelMedium) },
                    shape = CircleShape
                )
            }
            Text(
                text = "已持久化到本地",
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp)
            )
        }

        PtiloArtworkFeedLayout(
            items = filteredItems,
            settings = settings,
            layoutMode = settings.libraryFeedLayout,
            selectedKey = selectedArtworkKey ?: selectedId?.let { id ->
                filteredItems.firstOrNull { it.toIllustSummaryDto().id == id }?.key
            },
            bottomPadding = bottomPadding,
            minCardWidth = minCardWidth,
            spacing = spacing,
            onSelectArtwork = { item ->
                onSelectArtwork?.invoke(item) ?: onSelectIllust(item.toIllustSummaryDto())
            },
            onQuickDownload = { item ->
                onQuickDownloadArtwork?.invoke(item) ?: onQuickDownload(item.toIllustSummaryDto())
            },
            muteContext = MuteFilterContext.LIBRARY,
            modifier = Modifier.weight(1f)
        )
    }
}
