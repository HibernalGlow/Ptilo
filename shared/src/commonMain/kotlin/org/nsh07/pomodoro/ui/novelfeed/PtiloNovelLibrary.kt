package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelSummaryDto

@Composable
fun PtiloNovelLibrary(
    pixiv: PixivUseCases,
    accountId: Long?,
    bottomPadding: Dp,
    refreshKey: Int,
    onOpenLocal: () -> Unit,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null,
    onSearchTag: ((String) -> Unit)? = null,
    onOpenMarker: ((NovelFeedEntry) -> Unit)? = null,
    contentSwitch: (@Composable () -> Unit)? = null,
    recommendationHistoryContent: (@Composable () -> Unit)? = null,
    showRecommendationHistoryInitially: Boolean = false
) {
    var tab by remember(accountId, showRecommendationHistoryInitially) {
        mutableStateOf(if (showRecommendationHistoryInitially) NovelLibraryTab.RECOMMENDATION_HISTORY else NovelLibraryTab.BOOKMARKS)
    }
    var clearVersion by remember(accountId) { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NovelLibraryTabs(tab, { tab = it }, contentSwitch)
        if (tab != NovelLibraryTab.RECOMMENDATION_HISTORY) Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(onClick = onOpenLocal) { Text("导入本地 TXT") }
            if (tab == NovelLibraryTab.HISTORY) {
                TextButton(onClick = { confirmClear = true }) { Text("清空浏览历史") }
            }
        }
        if (tab == NovelLibraryTab.RECOMMENDATION_HISTORY) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (recommendationHistoryContent != null) recommendationHistoryContent()
                else org.nsh07.pomodoro.ui.ExpressiveEmptyCard("推荐历史暂不可用", "请稍后重试。", null, {})
            }
        } else {
            PtiloNovelFeed(requireNotNull(tab.source), pixiv, accountId, bottomPadding, refreshKey + clearVersion,
                onOpenNovel, onOpenAuthor, onSearchTag, onOpenMarker)
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空浏览历史？") },
            text = { Text("当前历史存储为插画、漫画和小说共用。此操作会清空所有浏览历史，不会删除收藏或阅读书签。") },
            confirmButton = { TextButton(onClick = {
                pixiv.clearBrowseHistory()
                confirmClear = false
                clearVersion++
            }) { Text("清空全部历史") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}
