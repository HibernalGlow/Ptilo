package org.nsh07.pomodoro.ui.source

import kotlinx.serialization.Serializable
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.extractPixivIllustId
import org.ptilo.core.domain.workspace.ProviderCapabilities
import org.ptilo.core.domain.workspace.ProviderCapabilityRegistry

/**
 * 跨图源强类型作者标识：
 * - Pixiv 作者以 `(sourceId = "pixiv", nativeId = userId)` 标识；
 * - Booru 作者以 `(sourceId = site.id, tag = artistTag)` 标识；
 * 彻底替代「正数 = Pixiv、负数 = Booru」的隐式 ID 约定，可安全序列化与跨重启恢复。
 */
@Serializable
data class SharedAuthorRef(
    val sourceId: String,
    val nativeId: String = "",
    val tag: String = "",
    val name: String,
    val avatarUrl: String = ""
) {
    val isPixiv: Boolean get() = sourceId == SourceIds.PIXIV

    fun pixivUserIdOrNull(): Long? = if (isPixiv) nativeId.toLongOrNull()?.takeIf { it > 0L } else null

    fun effectiveQueryTag(): String = tag.ifBlank { name }.trim()

    fun canonicalKey(): String {
        val identity = nativeId.ifBlank { tag.lowercase() }.ifBlank { name.lowercase() }
        return "$sourceId:$identity"
    }

    companion object {
        fun pixiv(userId: Long, name: String, avatarUrl: String = ""): SharedAuthorRef =
            SharedAuthorRef(
                sourceId = SourceIds.PIXIV,
                nativeId = userId.toString(),
                tag = "",
                name = name,
                avatarUrl = avatarUrl
            )

        fun booru(
            sourceId: String,
            artistTag: String,
            displayName: String = artistTag.replace('_', ' '),
            avatarUrl: String = ""
        ): SharedAuthorRef =
            SharedAuthorRef(
                sourceId = sourceId,
                nativeId = artistTag.trim().lowercase(),
                tag = artistTag.trim(),
                name = displayName.ifBlank { artistTag.trim() },
                avatarUrl = avatarUrl
            )
    }
}

/** Pixiv 专属元数据。 */
data class PtiloPixivMeta(
    val illustId: Long,
    val authorId: Long,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val isUgoira: Boolean = false,
    val isAi: Boolean = false,
    val isR18: Boolean = false,
    val totalBookmarks: Int = 0,
    val totalViews: Int = 0
)

/** Booru / 非 Pixiv 图源专属元数据。 */
data class PtiloBooruMeta(
    val sourceDisplayName: String,
    val rating: ContentRating = ContentRating.UNKNOWN,
    val score: Int = 0,
    val favoriteCount: Int = 0,
    val sourceUrl: String? = null,
    val pixivOriginIllustId: Long? = null,
    val parentId: String? = null,
    val hasChildren: Boolean = false,
    val siteConfig: BooruSiteConfig? = null,
    val unifiedArtwork: UnifiedArtwork
)

/**
 * 方案 B 统一展示模型：
 * 以 [MediaKey] 为唯一主键，显式携带 [ProviderCapabilities] 与可选的 [pixivMeta] / [booruMeta]，
 * 让发现流、搜索、详情面板、工作区气泡与多选下载在不依赖任何全局内存旁路表的情况下完全平权运行。
 */
data class PtiloArtworkItem(
    val key: MediaKey,
    val title: String,
    val author: SharedAuthorRef?,
    val width: Int,
    val height: Int,
    val pageCount: Int,
    val previewUrl: String,
    val pageUrls: List<String>,
    val tags: List<NormalizedTag>,
    val createDate: String = "",
    val mediaType: String = "illust",
    val capabilities: ProviderCapabilities,
    val pixivMeta: PtiloPixivMeta? = null,
    val booruMeta: PtiloBooruMeta? = null,
    val mediaHeaders: Map<String, String> = emptyMap(),
    val isBookmarked: Boolean = false
) {
    val isPixiv: Boolean get() = key.isPixiv
    val canonicalKey: String get() = key.toCanonicalString()
    val sourceId: String get() = key.sourceId
    val sourceDisplayName: String
        get() = booruMeta?.sourceDisplayName ?: if (isPixiv) "Pixiv" else key.sourceId

    val isR18: Boolean
        get() = pixivMeta?.isR18 ?: (booruMeta?.rating == ContentRating.EXPLICIT)

    val isAi: Boolean
        get() = pixivMeta?.isAi ?: tags.any {
            it.name.equals("ai_generated", ignoreCase = true) ||
                it.name.equals("ai-generated", ignoreCase = true)
        }

    fun withBookmarked(bookmarked: Boolean): PtiloArtworkItem = copy(isBookmarked = bookmarked)

    /**
     * 向既有纯视觉渲染组件（如 `PtiloIllustMasonryCard`、`IllustMediaShowcase`）提供的无状态投影。
     * 注意：此投影仅用于展示，不再注册或查询任何内存旁路表。
     */
    fun toIllustSummaryDto(): IllustSummaryDto {
        val pixivId = pixivMeta?.illustId ?: key.pixivIdOrNull()
        val effectiveId = pixivId ?: stablePresentationId(canonicalKey)
        val effectiveAuthorId = pixivMeta?.authorId ?: author?.pixivUserIdOrNull() ?: 0L
        return IllustSummaryDto(
            id = effectiveId,
            title = title,
            authorId = effectiveAuthorId,
            authorName = author?.name ?: sourceDisplayName,
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1),
            pageCount = pageCount.coerceAtLeast(1),
            totalBookmarks = pixivMeta?.totalBookmarks ?: booruMeta?.favoriteCount ?: booruMeta?.score ?: 0,
            totalViews = pixivMeta?.totalViews ?: booruMeta?.score ?: 0,
            isBookmarked = isBookmarked,
            isAi = isAi,
            isR18 = isR18,
            tags = tags.map { it.name },
            previewUrl = previewUrl,
            pageUrls = pageUrls,
            type = mediaType,
            authorAvatarUrl = author?.avatarUrl.orEmpty(),
            tagDetails = tags.map { WorkTagDto(name = it.name, translatedName = it.translatedName) },
            seriesId = pixivMeta?.seriesId,
            seriesTitle = pixivMeta?.seriesTitle,
            createDate = createDate
        )
    }

    companion object {
        internal fun stablePresentationId(seed: String): Long {
            var h = -3750763034362895579L
            for (ch in seed) {
                h = h xor ch.code.toLong()
                h *= 1099511628211L
            }
            val positive = (h and Long.MAX_VALUE).let { if (it == 0L) 1L else it }
            return -positive
        }
    }
}

/** 零侵入将 Pixiv [IllustSummaryDto] 转换为 [PtiloArtworkItem]。 */
fun IllustSummaryDto.toPtiloArtworkItem(
    capabilities: ProviderCapabilities = ProviderCapabilityRegistry.forProvider(SourceIds.PIXIV)
): PtiloArtworkItem {
    val normalizedTags = if (tagDetails.isNotEmpty()) {
        tagDetails.map { NormalizedTag(name = it.name, translatedName = it.translatedName) }
    } else {
        tags.map { NormalizedTag(name = it) }
    }
    val authorRef = if (authorId > 0L || authorName.isNotBlank()) {
        SharedAuthorRef.pixiv(
            userId = authorId,
            name = authorName,
            avatarUrl = authorAvatarUrl
        )
    } else null
    return PtiloArtworkItem(
        key = MediaKey.pixiv(id),
        title = title,
        author = authorRef,
        width = width,
        height = height,
        pageCount = maxOf(pageCount, 1),
        previewUrl = previewUrl,
        pageUrls = pageUrls,
        tags = normalizedTags,
        createDate = createDate,
        mediaType = type.ifBlank { "illust" },
        capabilities = capabilities,
        pixivMeta = PtiloPixivMeta(
            illustId = id,
            authorId = authorId,
            seriesId = seriesId,
            seriesTitle = seriesTitle,
            isUgoira = type.equals("ugoira", ignoreCase = true),
            isAi = isAi,
            isR18 = isR18,
            totalBookmarks = totalBookmarks,
            totalViews = totalViews
        ),
        booruMeta = null,
        isBookmarked = isBookmarked
    )
}

/** 零旁路将跨图源 [UnifiedArtwork] 转换为 [PtiloArtworkItem]。 */
fun UnifiedArtwork.toPtiloArtworkItem(
    sourceDisplayName: String,
    siteConfig: BooruSiteConfig? = null,
    capabilities: ProviderCapabilities = siteConfig?.let { ProviderCapabilityRegistry.forBooruSite(it) }
        ?: ProviderCapabilityRegistry.forProvider(key.sourceId),
    mediaHeaders: Map<String, String> = emptyMap()
): PtiloArtworkItem {
    val pixivId = key.pixivIdOrNull()
    val primaryAuthorTag = authors.firstOrNull()?.name?.trim()?.takeIf { it.isNotEmpty() }
        ?: tags.firstOrNull { it.category == TagCategory.ARTIST }?.name?.trim()?.takeIf { it.isNotEmpty() }

    val authorRef = when {
        pixivId != null -> {
            val uid = authors.firstOrNull()?.id?.toLongOrNull() ?: 0L
            SharedAuthorRef.pixiv(
                userId = uid,
                name = primaryAuthorTag ?: "Pixiv",
                avatarUrl = authors.firstOrNull()?.avatarUrl.orEmpty()
            )
        }
        primaryAuthorTag != null -> SharedAuthorRef.booru(
            sourceId = key.sourceId,
            artistTag = primaryAuthorTag,
            displayName = primaryAuthorTag.replace('_', ' '),
            avatarUrl = authors.firstOrNull()?.avatarUrl.orEmpty()
        )
        else -> null
    }

    val rawPreview = previewUrl().ifBlank { sampleUrl().ifBlank { originalUrl() } }
    val rawSample = sampleUrl().ifBlank { originalUrl().ifBlank { previewUrl() } }
    val rawOriginal = originalUrl()

    val resolvedPreview = siteConfig?.effectiveMediaUrl(rawPreview) ?: rawPreview
    val resolvedSample = siteConfig?.effectiveMediaUrl(rawSample) ?: rawSample
    val resolvedOriginal = rawOriginal.takeIf { it.isNotBlank() }?.let { siteConfig?.effectiveMediaUrl(it) ?: it }

    val pages = listOfNotNull(
        resolvedSample.takeIf { it.isNotBlank() },
        resolvedOriginal?.takeIf { it.isNotBlank() && it != resolvedSample }
    ).ifEmpty { listOfNotNull(resolvedPreview.takeIf { it.isNotBlank() }) }

    val primaryMedia = mediaAssets.firstOrNull { it.width > 0 && it.height > 0 }
    val resolvedWidth = primaryMedia?.width?.takeIf { it > 0 } ?: 1000
    val resolvedHeight = primaryMedia?.height?.takeIf { it > 0 } ?: 1000
    val isVideo = mediaAssets.any { it.mimeType.startsWith("video/", ignoreCase = true) }

    return PtiloArtworkItem(
        key = key,
        title = displayTitle().ifBlank { "$sourceDisplayName #${key.nativeId}" },
        author = authorRef,
        width = resolvedWidth,
        height = resolvedHeight,
        pageCount = maxOf(pageCount, 1),
        previewUrl = resolvedPreview,
        pageUrls = pages,
        tags = tags,
        createDate = createdAt,
        mediaType = if (isVideo) "video" else "illust",
        capabilities = capabilities,
        pixivMeta = if (pixivId != null) {
            PtiloPixivMeta(
                illustId = pixivId,
                authorId = authors.firstOrNull()?.id?.toLongOrNull() ?: 0L,
                isR18 = rating == ContentRating.EXPLICIT,
                totalBookmarks = favoriteCount,
                totalViews = score
            )
        } else null,
        booruMeta = if (pixivId == null) {
            PtiloBooruMeta(
                sourceDisplayName = sourceDisplayName,
                rating = rating,
                score = score,
                favoriteCount = favoriteCount,
                sourceUrl = sourceUrl,
                pixivOriginIllustId = extractPixivIllustId(),
                parentId = parentId,
                hasChildren = hasChildren,
                siteConfig = siteConfig,
                unifiedArtwork = this
            )
        } else null,
        mediaHeaders = mediaHeaders,
        isBookmarked = false
    )
}
