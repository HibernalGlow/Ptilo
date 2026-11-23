package org.nsh07.pomodoro.ui.recall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.quickreview.QuickReviewExpressiveHeader
import org.nsh07.pomodoro.ui.quickreview.QuickReviewPageState
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallItem
import org.ptilo.core.domain.recall.RecallItemKey
import org.ptilo.core.domain.recall.RecallItemSnapshot

@Composable
internal fun ArtistRecallContent(
    settings: PtiloSettings,
    bottomPadding: Dp,
    title: String,
    items: List<RecallItem>,
    listState: LazyListState,
    busy: Boolean,
    error: String?,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    resolveArtist: (RecallItem) -> UserSummaryDto?,
    onOpenArtist: (UserSummaryDto) -> Unit,
    onTogglePresentation: (() -> Unit)?,
    onMinimize: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    topBarTrailingSlot: (@Composable () -> Unit)? = null
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = bottomPadding + 16.dp)) {
        QuickReviewExpressiveHeader(
            state = QuickReviewPageState(busy = busy, error = error, sourceLabel = title),
            activeBatch = null,
            settings = settings,
            hasAccount = true,
            isPhone = true,
            enabled = !busy,
            onOpenSettings = null,
            isBubble = onMinimize != null,
            onTogglePresentation = onTogglePresentation,
            topBarTrailingSlot = topBarTrailingSlot
        )
        RecallHeterogeneousFeedList(
            items = items,
            settings = settings,
            bottomPadding = 0.dp,
            resolveIllust = { null }, resolveNovel = { null }, resolveArtist = resolveArtist,
            onOpenIllust = {}, onOpenNovel = {}, onOpenArtist = onOpenArtist,
            modifier = Modifier.weight(1f), listState = listState
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onMinimize != null) TextButton(onClick = onMinimize) { Text("收起") }
            if (onClose != null) TextButton(onClick = onClose) { Text("关闭") }
            if (canGoBack) TextButton(onClick = onPrevious, enabled = !busy) { Text("上一批") }
            if (canGoForward) Button(onClick = onNext, enabled = !busy) { Text(if (items.isEmpty()) "继续查找" else "下一批") }
        }
    }
}

@Preview(name = "Artist recall — compact dark bubble", widthDp = 360, heightDp = 760)
@Composable
private fun ArtistRecallPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        ArtistRecallContent(
            settings = PtiloSettings(), bottomPadding = 16.dp,
            title = "画师搜索 · 一个需要截断的搜索关键词",
            items = (1L..4L).map { id -> RecallItem("artist-$id", RecallItemKey.artist(id), RecallItemSnapshot("示例画师 $id", "@$id")) },
            listState = rememberLazyListState(), busy = false, error = null,
            canGoBack = true, canGoForward = true, onPrevious = {}, onNext = {},
            resolveArtist = { null }, onOpenArtist = {}, onTogglePresentation = {}, onMinimize = {}, onClose = {}
        )
    }
}
