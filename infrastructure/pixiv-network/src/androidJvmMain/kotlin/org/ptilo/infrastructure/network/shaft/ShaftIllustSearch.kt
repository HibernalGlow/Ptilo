package org.ptilo.infrastructure.network.shaft

import org.ptilo.infrastructure.network.*

import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import org.ptilo.core.domain.IllustContentType
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchTarget
import org.ptilo.core.domain.ShaftSortType
import org.ptilo.core.domain.effectiveWord
import org.ptilo.core.domain.resolvedDateRange
import retrofit2.Retrofit

internal fun shaftIllustSearchApi(host: String, client: OkHttpClient): ShaftIllustSearchApi =
    Retrofit.Builder().baseUrl("$host/").client(client).build().create(ShaftIllustSearchApi::class.java)

/** Adapter from Shaft's filter model to its Retrofit API, using Ptilo's active account. */
internal suspend fun ShaftIllustSearchApi.search(
    query: String,
    filter: ShaftSearchFilterV3,
    todayIso: String,
    isPremium: Boolean,
): ResponseBody {
    val word = filter.effectiveWord(query)
    val sort = ShaftSortType.sanitize(filter.sort) ?: ShaftSortType.POPULAR_DESC
    val (start, end) = filter.resolvedDateRange(todayIso)
    val target = ShaftSearchTarget.toQueryValue(filter.searchTarget.apiValue)
    val bookmark = filter.bookmarkRange
    val ai = filter.aiMode.searchAiType()
    val ratio = filter.ratioPattern?.apiValue
    val content = filter.contentType.takeUnless { it == IllustContentType.IllustAndMangaAndUgoira }?.apiValue
    val size = filter.resolutionBucket
    val includePotentialViolationWorks = false.takeUnless { filter.includePotentialViolationWorks }
    return if (ShaftSortType.usesPopularPreview(sort, isPremium)) {
        popularPreviewLegacy(
            word, start, end, target, bookmark?.min, bookmark?.max, filter.tool, filter.lang, ai,
            ratio, content, size?.widthMin, size?.widthMax, size?.heightMin, size?.heightMax,
            includePotentialViolationWorks,
        )
    } else {
        searchIllust(
            word, sort, start, end, target, bookmark?.min, bookmark?.max, filter.tool, filter.lang, ai,
            ratio, content, size?.widthMin, size?.widthMax, size?.heightMin, size?.heightMax,
            includePotentialViolationWorks,
        )
    }
}
