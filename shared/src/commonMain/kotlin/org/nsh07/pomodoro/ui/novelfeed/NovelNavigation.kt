package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.DiscoverChannel
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.RankingPeriod
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType

internal class NovelNavigation(
    val pixiv: PixivUseCases,
    val accountId: Long?,
    val settings: PtiloSettings,
    val feedStore: NovelFeedStore,
    val selectNovel: (NovelSummaryDto) -> Unit,
    val open: (Long?, Int?) -> Unit,
    val author: (Long, String) -> Unit,
    val search: (String) -> Unit,
    val login: () -> Unit,
    val updateSearchBookmark: (Long, Boolean) -> Unit = { _, _ -> }
) {
    fun withSelection(selectNovel: (NovelSummaryDto) -> Unit): NovelNavigation =
        NovelNavigation(pixiv, accountId, settings, feedStore, selectNovel, open, author, search, login, updateSearchBookmark)

    fun updateBookmark(novel: NovelSummaryDto) {
        feedStore.updateBookmark(novel.id, novel.isBookmarked)
        updateSearchBookmark(novel.id, novel.isBookmarked)
    }
}

internal val LocalNovelNavigation = staticCompositionLocalOf<NovelNavigation?> { null }

@Composable
internal fun PeerNovelContent(
    novel: @Composable (NovelNavigation) -> Unit,
    pictures: @Composable () -> Unit
) {
    val navigation = LocalNovelNavigation.current
    if (navigation == null) {
        pictures()
        return
    }
    var type by rememberSaveable { mutableStateOf(PtiloContentType.PICTURES) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp)) {
            PtiloContentSwitch(type) { type = it }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (type == PtiloContentType.NOVELS) novel(navigation) else pictures()
        }
    }
}

@Composable
internal fun PeerNovelDiscovery(
    navigation: NovelNavigation,
    channel: DiscoverChannel,
    period: RankingPeriod,
    bottomPadding: Dp
) {
    var currentChannel by rememberSaveable(channel) { mutableStateOf(if (channel == DiscoverChannel.MYPIXIV) DiscoverChannel.RECOMMENDED else channel) }
    var currentPeriod by rememberSaveable(period) { mutableStateOf(period.takeIf { it in novelRankingPeriods } ?: RankingPeriod.DAY) }
    var restrict by rememberSaveable { mutableStateOf("all") }
    if (navigation.accountId == null) {
        ExpressiveEmptyCard("登录后浏览小说", "推荐、动态和排行榜来自 Pixiv。", "登录", navigation.login)
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        NovelDiscoveryControls(currentChannel, { currentChannel = it }, currentPeriod, { currentPeriod = it }, restrict, { restrict = it })
        val source = novelDiscoverSource(currentChannel, currentPeriod, restrict) ?: return@Column
        PtiloNovelFeed(source, navigation.pixiv, navigation.accountId, bottomPadding,
            onOpenNovel = navigation.selectNovel, onOpenAuthor = navigation.author, onSearchTag = navigation.search)
    }
}

private val novelRankingPeriods = listOf(RankingPeriod.DAY, RankingPeriod.WEEK, RankingPeriod.MONTH)

private val novelChannelLabels = mapOf(
    DiscoverChannel.RECOMMENDED to "推荐", DiscoverChannel.FOLLOWING to "动态",
    DiscoverChannel.RANKING to "排行", DiscoverChannel.NEW_ILLUSTS to "最新"
)

@Composable
private fun NovelDiscoveryControls(
    channel: DiscoverChannel,
    selectChannel: (DiscoverChannel) -> Unit,
    period: RankingPeriod,
    selectPeriod: (RankingPeriod) -> Unit,
    restrict: String,
    selectRestrict: (String) -> Unit
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        novelChannelLabels.forEach { (option, label) ->
            FilterChip(channel == option, { selectChannel(option) }, { Text(label) })
        }
    }
    if (channel == DiscoverChannel.FOLLOWING) PtiloFollowingRestrict(restrict, selectRestrict)
    if (channel == DiscoverChannel.RANKING) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            novelRankingPeriods.forEach { option -> FilterChip(period == option, { selectPeriod(option) }, { Text(option.label) }) }
        }
    }
}

internal const val NOVEL_SEARCH_MODE = 2
internal fun searchModeId(key: String?): Int = when (key) {
    "USER" -> 1
    "NOVEL" -> NOVEL_SEARCH_MODE
    else -> 0
}

@Composable
internal fun PeerNovelSearch(
    source: NovelFeedSource.Search?,
    sort: SearchSortType,
    bottomPadding: Dp,
    onSortChange: (SearchSortType) -> Unit,
    onSearch: (String) -> Unit,
    searchFeed: CursorFeedState<NovelFeedSource, NovelFeedEntry>? = null
) {
    val navigation = LocalNovelNavigation.current ?: return
    if (navigation.accountId == null) {
        ExpressiveEmptyCard("登录后搜索小说", "登录 Pixiv 后可搜索小说和浏览热门标签。", "登录", navigation.login)
        return
    }
    val feed = searchFeed ?: if (source != null) navigation.feedStore.feedFor(source)
        else rememberNovelFeedState(navigation.pixiv, navigation.accountId)
    if (searchFeed == null) {
        LaunchedEffect(feed, source) { if (source != null) feed.loadIfNeeded(source) }
    }
    Column(Modifier.fillMaxSize()) {
        PtiloNovelSearchSort(sort, onSortChange)
        PtiloNovelSearchResults(source?.query.orEmpty(), feed, navigation.pixiv, navigation.accountId, bottomPadding,
            onSearch, navigation.selectNovel, navigation.author)
    }
}
