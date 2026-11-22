package org.ptilo.core.application

import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationBatchLookup
import org.ptilo.core.domain.RecommendationHistoryRepository
import org.ptilo.core.domain.RecommendationRetention
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.randomUuidString

class RecommendationHistoryUseCase(
    val repository: RecommendationHistoryRepository,
    private val accounts: AccountRepository,
    private val settings: SettingsRepository
) {
    fun accountId(): Long? = accounts.getActiveAccount()?.userId

    suspend fun savePage(
        accountId: Long, batchId: String?, requestCursor: String?, items: List<IllustSummaryDto>, nextCursor: String?
    ): RecommendationBatch? {
        // A response belonging to the account that just left must never enter the new account's history.
        check(this.accountId() == accountId) { "账号已切换，未保存此响应" }
        val now = currentTimeMillis()
        val batch = if (requestCursor == null) {
            repository.createBatch(
                RecommendationBatch(
                    id = randomUuidString(), accountId = accountId, recommendationType = ILLUST,
                    createdAt = now, updatedAt = now, lastFetchedAt = now,
                    status = if (nextCursor.isNullOrBlank()) RecommendationStatus.COMPLETE else RecommendationStatus.PARTIAL,
                    nextCursor = nextCursor?.takeIf { it.isNotBlank() }
                ), items
            )
        } else {
            // Never guess a batch from a global "current" id or a cursor shared by two refreshes.
            requireNotNull(batchId) { "此推荐分页没有关联的历史批次" }
            val previous = repository.getBatch(accountId, batchId) ?: error("此推荐批次已被删除")
            require(previous.recommendationType == ILLUST) { "推荐类型不匹配" }
            repository.appendPage(accountId, batchId, requestCursor, items, nextCursor, now)
                ?: error("此推荐批次已被删除")
        }
        prune(accountId)
        return batch
    }

    suspend fun insertRelatedAfter(
        accountId: Long,
        batchId: String,
        anchorArtworkId: Long,
        items: List<IllustSummaryDto>
    ): RecommendationBatch? {
        if (items.isEmpty()) return repository.getBatch(accountId, batchId)
        check(this.accountId() == accountId) { "账号已切换，未写入相关推荐" }
        return repository.insertItemsAfter(accountId, batchId, anchorArtworkId, items, currentTimeMillis())
    }

    suspend fun prune(accountId: Long) {
        val config = settings.load()
        repository.prune(accountId, RecommendationRetention(
            config.recommendationHistoryMaxBatches, config.recommendationHistoryMaxAgeDays
        ), currentTimeMillis())
    }

    suspend fun saveNovelPage(
        accountId: Long,
        batchId: String?,
        requestCursor: String?,
        items: List<org.ptilo.core.contracts.NovelSummaryDto>,
        nextCursor: String?
    ): RecommendationBatch? {
        check(this.accountId() == accountId) { "账号已切换，未保存此响应" }
        val snapshots = items.map { it.toRecommendationSnapshot() }
        val now = currentTimeMillis()
        val batch = if (requestCursor == null) {
            repository.createBatch(
                RecommendationBatch(
                    id = randomUuidString(), accountId = accountId, recommendationType = NOVEL,
                    createdAt = now, updatedAt = now, lastFetchedAt = now,
                    status = if (nextCursor.isNullOrBlank()) RecommendationStatus.COMPLETE else RecommendationStatus.PARTIAL,
                    nextCursor = nextCursor?.takeIf { it.isNotBlank() }
                ), snapshots
            )
        } else {
            requireNotNull(batchId) { "此推荐分页没有关联的历史批次" }
            val previous = repository.getBatch(accountId, batchId) ?: error("此推荐批次已被删除")
            require(previous.recommendationType == NOVEL) { "推荐类型不匹配" }
            repository.appendPage(accountId, batchId, requestCursor, snapshots, nextCursor, now)
                ?: error("此推荐批次已被删除")
        }
        prune(accountId)
        return batch
    }

    /**
     * 推荐画师按「滚动批次」保存：每次成功刷新第一页都会替换上一批画师，
     * 避免频繁切到动态页时堆积批次、把插画推荐历史挤出保留上限。
     */
    suspend fun saveArtistPage(
        accountId: Long,
        batchId: String?,
        requestCursor: String?,
        users: List<UserSummaryDto>,
        nextCursor: String?
    ): RecommendationBatch? {
        check(this.accountId() == accountId) { "账号已切换，未保存此响应" }
        val snapshots = users.map { it.toRecommendationSnapshot() }
        val now = currentTimeMillis()
        val batch = if (requestCursor == null) {
            repository.createBatch(
                RecommendationBatch(
                    id = randomUuidString(), accountId = accountId, recommendationType = ARTIST,
                    createdAt = now, updatedAt = now, lastFetchedAt = now,
                    status = if (nextCursor.isNullOrBlank()) RecommendationStatus.COMPLETE else RecommendationStatus.PARTIAL,
                    nextCursor = nextCursor?.takeIf { it.isNotBlank() }
                ), snapshots
            )?.also { created -> discardOlderArtistBatches(accountId, created.id) }
        } else {
            requireNotNull(batchId) { "此推荐画师分页没有关联的历史批次" }
            val previous = repository.getBatch(accountId, batchId) ?: error("此推荐画师批次已被删除")
            require(previous.recommendationType == ARTIST) { "推荐类型不匹配" }
            repository.appendPage(accountId, batchId, requestCursor, snapshots, nextCursor, now)
                ?: error("此推荐画师批次已被删除")
        }
        prune(accountId)
        return batch
    }

    private suspend fun discardOlderArtistBatches(accountId: Long, keepId: String) {
        while (true) {
            val stale = listBatchesByType(accountId, ARTIST).filter { it.id != keepId }
            if (stale.isEmpty()) return
            stale.forEach { repository.deleteBatch(accountId, it.id) }
        }
    }

    suspend fun listBatches(accountId: Long, offset: Int = 0, lookup: RecommendationBatchLookup? = null) =
        if (lookup == null) repository.listBatches(accountId, 30, offset)
        else repository.searchBatches(accountId, lookup, 30, offset)
    suspend fun listItems(accountId: Long, batchId: String, offset: Int = 0) = repository.listItems(accountId, batchId, 60, offset)

    companion object {
        const val ILLUST = "illust"
        const val MANGA = "manga"
        const val NOVEL = "novel"
        const val ARTIST = "artist"
    }
}

/**
 * 画师快照复用插画快照表：id/名字/头像分别落在作品 id、标题与预览地址上，
 * 账号放在 tags 里随批次一起持久化。
 */
fun UserSummaryDto.toRecommendationSnapshot(): IllustSummaryDto = IllustSummaryDto(
    id = id,
    title = name,
    authorId = id,
    authorName = name,
    width = 0,
    height = 0,
    pageCount = 0,
    totalBookmarks = 0,
    totalViews = 0,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = listOfNotNull(account.takeIf { it.isNotBlank() }),
    previewUrl = avatarUrl,
    type = RecommendationHistoryUseCase.ARTIST,
    authorAvatarUrl = avatarUrl
)

fun IllustSummaryDto.toUserSummaryFromSnapshot(): UserSummaryDto = UserSummaryDto(
    id = id,
    name = authorName.ifBlank { title },
    account = tags.firstOrNull().orEmpty(),
    avatarUrl = previewUrl.ifBlank { authorAvatarUrl },
    isFollowed = false
)

fun org.ptilo.core.contracts.NovelSummaryDto.toRecommendationSnapshot(): IllustSummaryDto = IllustSummaryDto(
    id = id,
    title = title,
    authorId = authorId,
    authorName = authorName,
    width = textLength,
    height = 0,
    pageCount = 1,
    totalBookmarks = totalBookmarks,
    totalViews = 0,
    isBookmarked = isBookmarked,
    isAi = false,
    isR18 = tags.any { it.equals("R-18", ignoreCase = true) || it.equals("R-18G", ignoreCase = true) },
    tags = tags,
    tagDetails = tagDetails,
    previewUrl = coverUrl,
    seriesId = seriesId,
    seriesTitle = seriesTitle,
    type = RecommendationHistoryUseCase.NOVEL
)

fun IllustSummaryDto.toNovelSummaryFromSnapshot(): org.ptilo.core.contracts.NovelSummaryDto =
    org.ptilo.core.contracts.NovelSummaryDto(
        id = id,
        title = title,
        authorId = authorId,
        authorName = authorName,
        textLength = width.coerceAtLeast(0),
        totalBookmarks = totalBookmarks,
        isBookmarked = isBookmarked,
        seriesId = seriesId,
        seriesTitle = seriesTitle,
        tags = tags,
        tagDetails = tagDetails,
        coverUrl = previewUrl
    )
