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

suspend fun PixivUseCases.loadNovelRecommendations(cursor: String? = null): NovelRecommendationFeed {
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

    return NovelRecommendationFeed(
        PagedResult(visible(result.page.items), result.page.nextCursor),
        if (cursor == null) visible(result.rankingPreview) else emptyList()
    )
}
