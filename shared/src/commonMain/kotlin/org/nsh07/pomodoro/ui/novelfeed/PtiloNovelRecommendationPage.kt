package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.PtiloAdaptiveSegmentedTabs
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloPlatformBackHandler
import org.nsh07.pomodoro.ui.PtiloSegmentedTab
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.mobile_text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PtiloNovelRecommendationPage(
    navigation: NovelNavigation,
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    contentSwitch: (@Composable () -> Unit)? = null
) {
    val accountId = navigation.accountId
    if (accountId == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            if (onBack != null || contentSwitch != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (onBack != null) TextButton(onClick = onBack) { Text("返回发现") } else Spacer(Modifier.width(1.dp))
                    contentSwitch?.invoke()
                }
            }
            ExpressiveEmptyCard("登录后浏览小说", "", "登录", navigation.login)
        }
        return
    }

    val hotTagsFirst = settings.shaftNative.recommendHotTagsFirst
    var showTags by rememberSaveable(accountId, hotTagsFirst) {
        mutableStateOf(hotTagsFirst)
    }
    var showRank by rememberSaveable(accountId) { mutableStateOf(false) }
    val feed = navigation.feedStore.feedFor(NovelFeedSource.Recommended)
    LaunchedEffect(feed, showTags) {
        if (!showTags) feed.loadIfNeeded(NovelFeedSource.Recommended)
    }
    PtiloPlatformBackHandler(enabled = showRank, predictiveEnabled = settings.predictiveBackEnabled) { showRank = false }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        when {
            showRank -> {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = { showRank = false }) { Text("返回小说推荐") }
                    contentSwitch?.invoke()
                }
                PtiloNovelRanking(navigation, bottomPadding, showR18 = settings.showR18TabInRecommend)
            }
            else -> {
                if (onBack != null) TextButton(onClick = onBack) { Text("返回发现") }
                val order = if (hotTagsFirst) listOf(true, false) else listOf(false, true)
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PtiloAdaptiveSegmentedTabs(
                        tabs = order.map { tags ->
                            PtiloSegmentedTab(
                                label = if (tags) "热门标签" else "推荐小说",
                                icon = if (tags) Res.drawable.label else Res.drawable.mobile_text,
                                selected = showTags == tags,
                                onClick = { showTags = tags }
                            )
                        },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.weight(1f))
                    contentSwitch?.invoke()
                }
                if (showTags) {
                    PtiloNovelTrendingTags(navigation.pixiv, accountId, bottomPadding, navigation.search)
                } else {
                    PtiloNovelFeedList(
                        snapshot = feed.snapshot,
                        bottomPadding = bottomPadding,
                        onRefresh = navigation.feedStore::refreshRecommended,
                        onRetry = feed::retry,
                        onLoadMore = feed::loadMore,
                        onOpenNovel = navigation.selectNovel,
                        onOpenAuthor = navigation.author,
                        onSearchTag = navigation.search,
                        onOpenRanking = { showRank = true }
                    )
                }
            }
        }
    }
}

private val novelRankModes = listOf(
    "day" to "日榜", "week" to "周榜", "day_male" to "男性向",
    "day_female" to "女性向", "week_rookie" to "新人", "day_r18" to "R-18"
)

@Composable
internal fun PtiloNovelRanking(
    navigation: NovelNavigation,
    bottomPadding: Dp,
    showR18: Boolean,
    selectedDate: String? = null,
    onOpenDatePicker: (() -> Unit)? = null,
    onClearDate: (() -> Unit)? = null,
    contentSwitch: (@Composable () -> Unit)? = null
) {
    var mode by rememberSaveable(navigation.accountId, showR18) { mutableStateOf("day") }
    val visibleModes = novelRankModes.filter { (value, _) -> showR18 || value != "day_r18" }
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        org.nsh07.pomodoro.ui.PtiloConnectedTabGroup(
            items = visibleModes,
            selectedItem = visibleModes.firstOrNull { it.first == mode } ?: visibleModes.first(),
            label = { it.second },
            onSelect = { mode = it.first },
            scrollable = true,
            modifier = Modifier.weight(1f)
        )
        if (!selectedDate.isNullOrBlank() && onClearDate != null) {
            TextButton(onClick = onClearDate) { Text("今日") }
        }
        if (onOpenDatePicker != null) {
            TextButton(onClick = onOpenDatePicker) {
                Text(selectedDate?.takeIf { it.isNotBlank() } ?: "时光机")
            }
        }
        contentSwitch?.invoke()
    }
    PtiloNovelFeed(
        NovelFeedSource.Ranking(mode, selectedDate), navigation.pixiv, navigation.accountId, bottomPadding,
        onOpenNovel = navigation.selectNovel, onOpenAuthor = navigation.author, onSearchTag = navigation.search
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NovelRankingPreview(
    novels: List<NovelSummaryDto>,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenRanking: () -> Unit,
    settings: PtiloSettings? = LocalNovelNavigation.current?.settings
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("小说排行榜", style = MaterialTheme.typography.titleLargeEmphasized)
            TextButton(onClick = onOpenRanking) { Text("查看完整榜单") }
        }
        LazyRow(contentPadding = PaddingValues(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(novels.take(15), key = { _, novel -> novel.id }) { index, novel ->
                Card(
                    onClick = { onOpenNovel(novel) },
                    modifier = Modifier.width(168.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(106.dp)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            if (novel.coverUrl.isNotBlank() && settings != null) {
                                PtiloAsyncImage(
                                    url = novel.coverUrl,
                                    settings = settings,
                                    contentDescription = novel.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    painter = painterResource(Res.drawable.mobile_text),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                                modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(novel.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(novel.authorName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
