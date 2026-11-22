package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UserSummaryDto

/**
 * 获取一页推荐画师，并把它保存为「画师」推荐历史批次。
 * 历史写入失败只附带 [PagedResult.persistenceWarning]，不会影响已成功获取的列表。
 */
suspend fun PixivUseCases.getRecommendedArtistsPage(
    cursor: String? = null,
    batchId: String? = null,
    limit: Int = 30
): PtiloResponse<PagedResult<UserSummaryDto>> {
    val accountId = accountRepository.getActiveAccount()?.userId
    val response = getRecommendedUsers(limit = limit, cursor = cursor)
    val page = response.data ?: return response
    if (page.items.isEmpty() || accountId == null) return response
    // 账号在请求期间切换时，响应既不能写入旧账号历史，也不能冒充新账号的数据。
    if (accountRepository.getActiveAccount()?.userId != accountId) return response
    val history = recommendationHistory ?: return response
    return try {
        val persisted = history.saveArtistPage(accountId, batchId, cursor, page.items, page.nextCursor)
        response.copy(data = page.copy(recommendationBatchId = persisted?.id))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        response.copy(data = page.copy(persistenceWarning = "推荐画师历史保存失败：${error.message}"))
    }
}
