package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.domain.PixivNovel

data class NovelRecommendationFeed(
    val page: PagedResult<NovelSummaryDto>,
    val rankingPreview: List<NovelSummaryDto>
)

suspend fun PixivUseCases.loadNovelRecommendations(
    cursor: String? = null,
    recommendationBatchId: String? = null
): NovelRecommendationFeed {
    val accountId = accountRepository.getActiveAccount()?.userId
    val settings = settingsRepository.load()
    val result = pixivGateway.getNovelRecommendations(settings, cursor)
    coroutineContext.ensureActive()
    if (accountRepository.getActiveAccount()?.userId != accountId) {
        throw CancellationException("账号已切换")
    }
    fun visible(novels: List<PixivNovel>): List<NovelSummaryDto> = novels
        .filterNot { settings.filterMutedInFeeds && isNovelMuted(it) }
        .map { it.toSummaryDto() }

    val items = visible(result.page.items)
    var batchId = recommendationBatchId.takeIf { cursor != null }
    var warning: String? = null
    if (accountId != null && recommendationHistory != null &&
        (items.isNotEmpty() || cursor != null && recommendationBatchId != null)) {
        try {
            batchId = recommendationHistory.saveNovelPage(
                accountId = accountId,
                batchId = recommendationBatchId,
                requestCursor = cursor,
                items = items,
                nextCursor = result.page.nextCursor
            )?.id
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            warning = "小说推荐历史保存失败：${error.message}"
        }
    }

    return NovelRecommendationFeed(
        PagedResult(
            items = items,
            nextCursor = result.page.nextCursor,
            recommendationBatchId = batchId,
            persistenceWarning = warning
        ),
        if (cursor == null) visible(result.rankingPreview) else emptyList()
    )
}
