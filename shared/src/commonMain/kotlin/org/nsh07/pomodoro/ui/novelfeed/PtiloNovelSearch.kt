package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.SearchSortType

val novelSearchSorts = listOf(SearchSortType.DATE_DESC, SearchSortType.DATE_ASC, SearchSortType.POPULAR_DESC)
fun compatibleNovelSort(sort: SearchSortType): SearchSortType =
    sort.takeIf { it in novelSearchSorts } ?: SearchSortType.POPULAR_DESC

@Composable
fun PtiloNovelSearchSort(sort: SearchSortType, onSortChange: (SearchSortType) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        novelSearchSorts.forEach { option ->
            FilterChip(selected = compatibleNovelSort(sort) == option, onClick = { onSortChange(option) },
                label = { Text(option.displayName) })
        }
    }
}

@Composable
fun PtiloNovelSearchResults(
    query: String,
    state: CursorFeedState<NovelFeedSource, NovelFeedEntry>,
    pixiv: PixivUseCases,
    accountId: Long?,
    bottomPadding: Dp,
    onSearch: (String) -> Unit,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null
) {
    if (query.isBlank()) {
        PtiloNovelTrendingTags(pixiv, accountId, bottomPadding, onSearch)
    } else {
        PtiloNovelFeedList(state.snapshot, bottomPadding, state::refresh, state::retry, state::loadMore,
            onOpenNovel, onOpenAuthor, onSearch)
    }
}

@Composable
internal fun PtiloNovelTrendingTags(
    pixiv: PixivUseCases,
    accountId: Long?,
    bottomPadding: Dp,
    onSearch: (String) -> Unit
) {
    val store = LocalNovelNavigation.current?.feedStore
    var localTags by remember(pixiv, accountId) { mutableStateOf<List<TrendingTagDto>>(emptyList()) }
    var localError by remember(pixiv, accountId) { mutableStateOf<String?>(null) }
    var localLoading by remember(pixiv, accountId) { mutableStateOf(store == null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, pixiv, accountId, retry) {
        if (store != null) {
            store.loadTrendingTags(force = retry > 0)
            return@LaunchedEffect
        }
        localLoading = true
        localError = null
        try {
            val response = pixiv.getTrendingNovelTags()
            coroutineContext.ensureActive()
            if (pixiv.accountRepository.getActiveAccount()?.userId != accountId) return@LaunchedEffect
            if (response.ok) localTags = response.data.orEmpty().distinctBy { it.tag }
            else localError = response.error?.message ?: "小说热门标签加载失败"
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { localError = failure.message ?: "小说热门标签加载失败" }
        finally { localLoading = false }
    }
    val tags = store?.trendingTags ?: localTags
    val error = store?.trendingTagsError ?: localError
    val loading = store?.trendingTagsLoading ?: localLoading
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("小说热门标签", style = MaterialTheme.typography.titleMedium)
        if (loading && tags.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error != null && tags.isEmpty()) {
            ExpressiveEmptyCard("小说热门标签加载失败", error, "重试", onAction = { retry++ })
        } else if (!loading && tags.isEmpty()) {
            ExpressiveEmptyCard("暂无小说热门标签", "", "刷新", onAction = { retry++ })
        } else {
            androidx.compose.foundation.lazy.LazyColumn(contentPadding = PaddingValues(bottom = bottomPadding)) {
                items(tags.size, key = { tags[it].tag }) { index ->
                    val tag = tags[index]
                    ListItem(
                        headlineContent = { Text("#${tag.tag}") },
                        supportingContent = tag.translatedName?.let { translated -> { Text(translated) } },
                        modifier = Modifier.fillMaxWidth().clickable { onSearch(tag.tag) }
                    )
                }
            }
        }
    }
}
