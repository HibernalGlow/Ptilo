package org.ptilo.core.application

import kotlinx.coroutines.CancellationException
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.PtiloAiTagRules
import org.ptilo.core.domain.ShaftAiMode
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchOptionsResponse
import org.ptilo.core.domain.accepts
import org.ptilo.core.domain.acceptsDateRange
import org.ptilo.core.domain.currentTimeMillis

/**
 * 复用 Shaft 原生 [ShaftSearchFilterV3] 的插画搜索与 `/v1/search/options` 用例。
 */
suspend fun PixivUseCases.searchIllustrationsV3(
    query: String,
    filter: ShaftSearchFilterV3,
    todayIso: String,
    limit: Int = 40,
    offset: Int = 0,
    cursor: String? = null,
    filterMuted: Boolean = false
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    val start = currentTimeMillis()
    if (query.isBlank() && cursor.isNullOrBlank()) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "搜索关键词不能为空")
    }
    val settings = settingsRepository.load()
    return runCatching {
        val paged = pixivGateway.searchIllustsV3(
            settings = settings,
            query = query.trim(),
            filter = filter,
            todayIso = todayIso,
            offset = offset,
            cursor = cursor
        )
        val filtered = paged.items.filter { illust ->
            if ((filterMuted || settings.filterMutedInFeeds) && isIllustMuted(illust)) {
                return@filter false
            }
            if (filter.bookmarkFilter && illust.isBookmarked) {
                return@filter false
            }
            if (!filter.contentType.accepts(illust.type)) {
                return@filter false
            }
            if (filter.ratioPattern != null && !filter.ratioPattern!!.accepts(illust.width, illust.height)) {
                return@filter false
            }
            if (filter.resolutionBucket != null && !filter.resolutionBucket!!.accepts(illust.width, illust.height)) {
                return@filter false
            }
            if (!filter.acceptsDateRange(illust.createDate, todayIso)) {
                return@filter false
            }
            // Shaft applies the higher of the API range and the keyword bucket as a local minimum.
            val min = maxOf(filter.bookmarkRange?.min ?: 0, filter.keywordUsersBucket.min)
            val max = filter.bookmarkRange?.max
            if (illust.totalBookmarks < min || (max != null && illust.totalBookmarks > max)) return@filter false
            if (!filter.r18Mode.accepts(illust.xRestrict)) {
                return@filter false
            }
            if (filter.aiMode == ShaftAiMode.All) return@filter true
            val aiTagged = settings.aiTagAssistEnabled && PtiloAiTagRules.hasAiTag(
                tagNames = illust.tags.flatMap { listOfNotNull(it.name, it.translatedName) },
                disabledTags = settings.aiTagDisabledTags,
                customTags = settings.aiTagCustomTags
            )
            val effectiveAiType = if (illust.illustAiType == 2 || aiTagged) 2 else illust.illustAiType
            filter.aiMode.accepts(effectiveAiType)
        }.take(limit)

        PtiloResponse.success(
            data = PagedResult(items = filtered.map { it.toSummaryDto() }, nextCursor = paged.nextCursor),
            meta = PtiloMeta(
                command = "search.illustrations.v3",
                durationMs = currentTimeMillis() - start,
                activeUserId = accountRepository.getActiveAccount()?.userId
            )
        )
    }.getOrElse { err ->
        if (err is CancellationException) throw err
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = err.message ?: "插画搜索失败",
            retryable = true,
            meta = PtiloMeta(command = "search.illustrations.v3", durationMs = currentTimeMillis() - start)
        )
    }
}

suspend fun PixivUseCases.getSearchOptions(word: String = "pixiv"): ShaftSearchOptionsResponse? {
    val settings = settingsRepository.load()
    return runCatching { pixivGateway.getSearchOptions(settings, word) }.getOrElse {
        if (it is CancellationException) throw it
        null
    }
}
