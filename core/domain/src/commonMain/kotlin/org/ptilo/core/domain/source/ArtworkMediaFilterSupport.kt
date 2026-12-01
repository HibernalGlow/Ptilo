package org.ptilo.core.domain.source

import org.ptilo.core.contracts.UnifiedArtwork

enum class ClassifiedMediaKind {
    IMAGE,
    ANIMATED_GIF,
    VIDEO
}

data class MediaFilterTranslation(
    val remoteTokens: List<String> = emptyList(),
    val supportedBySite: Boolean = true,
    val warning: String? = null
)

/**
 * 跨图源媒体类型识别与查询语法翻译：
 * - 服务端：按各 Booru 引擎原生语法下发（如 Danbooru `filetype:`、e621 `type:`、Gelbooru 标签）；
 * - 客户端：结合 `mimeType`、文件扩展名、`extMetadata` 与动图/视频标签进行确定性后置过滤兜底；
 * - 透明降级：对仅收录静态图的站点（如 Wallhaven）或无原生视频的站点给出清晰提示。
 */
object ArtworkMediaFilterSupport {
    private val videoExts = setOf("mp4", "webm", "mov", "mkv", "m4v", "ogv")
    private val gifExts = setOf("gif", "apng")
    private val videoTags = setOf("video", "webm", "mp4", "sound", "has_sound", "video_with_sound")
    private val gifTags = setOf("animated_gif", "gif", "ugoira", "animated_png", "apng", "animated_webp")

    fun classify(artwork: UnifiedArtwork): ClassifiedMediaKind {
        val extMetaType = artwork.extMetadata["type"]?.trim()?.lowercase().orEmpty()
        if (extMetaType == "ugoira") return ClassifiedMediaKind.ANIMATED_GIF
        if (extMetaType == "video") return ClassifiedMediaKind.VIDEO

        val metaExt = artwork.extMetadata["ext"]?.trim()?.trimStart('.')?.lowercase().orEmpty()
        if (metaExt in videoExts) return ClassifiedMediaKind.VIDEO
        if (metaExt in gifExts) return ClassifiedMediaKind.ANIMATED_GIF

        val mimes = artwork.mediaAssets.map { it.mimeType.trim().lowercase() }.filter { it.isNotEmpty() }
        if (mimes.any { it.startsWith("video/") }) return ClassifiedMediaKind.VIDEO
        if (mimes.any { it == "image/gif" || it == "image/apng" }) return ClassifiedMediaKind.ANIMATED_GIF

        val urlExts = artwork.mediaAssets.mapNotNull { extractUrlExtension(it.url) }
        if (urlExts.any { it in videoExts }) return ClassifiedMediaKind.VIDEO
        if (urlExts.any { it in gifExts }) return ClassifiedMediaKind.ANIMATED_GIF

        val tagNames = artwork.tags.map { it.name.trim().lowercase() }.toSet()
        if (tagNames.any { it in videoTags }) return ClassifiedMediaKind.VIDEO
        if (tagNames.any { it in gifTags }) return ClassifiedMediaKind.ANIMATED_GIF
        if ("animated" in tagNames && urlExts.any { it == "webp" }) return ClassifiedMediaKind.ANIMATED_GIF

        return ClassifiedMediaKind.IMAGE
    }

    fun matches(artwork: UnifiedArtwork, filter: ArtworkMediaFilter): Boolean = when (filter) {
        ArtworkMediaFilter.ALL -> true
        ArtworkMediaFilter.IMAGE -> classify(artwork) == ClassifiedMediaKind.IMAGE
        ArtworkMediaFilter.ANIMATED_GIF -> classify(artwork) == ClassifiedMediaKind.ANIMATED_GIF
        ArtworkMediaFilter.VIDEO -> classify(artwork) == ClassifiedMediaKind.VIDEO
    }

    fun translateForEngine(
        engineType: BooruEngineType?,
        siteDisplayName: String,
        filter: ArtworkMediaFilter
    ): MediaFilterTranslation {
        if (filter == ArtworkMediaFilter.ALL) return MediaFilterTranslation()
        return when (engineType) {
            BooruEngineType.DANBOORU_V2 -> when (filter) {
                ArtworkMediaFilter.VIDEO -> MediaFilterTranslation(remoteTokens = listOf("filetype:mp4,webm"))
                ArtworkMediaFilter.ANIMATED_GIF -> MediaFilterTranslation(remoteTokens = listOf("filetype:gif"))
                ArtworkMediaFilter.IMAGE -> MediaFilterTranslation(remoteTokens = listOf("-video", "-animated_gif"))
                ArtworkMediaFilter.ALL -> MediaFilterTranslation()
            }

            BooruEngineType.E621 -> when (filter) {
                ArtworkMediaFilter.VIDEO -> MediaFilterTranslation(remoteTokens = listOf("type:webm,mp4"))
                ArtworkMediaFilter.ANIMATED_GIF -> MediaFilterTranslation(remoteTokens = listOf("type:gif"))
                ArtworkMediaFilter.IMAGE -> MediaFilterTranslation(remoteTokens = listOf("-animated"))
                ArtworkMediaFilter.ALL -> MediaFilterTranslation()
            }

            BooruEngineType.GELBOORU_DAPI -> when (filter) {
                ArtworkMediaFilter.VIDEO -> MediaFilterTranslation(remoteTokens = listOf("video"))
                ArtworkMediaFilter.ANIMATED_GIF -> MediaFilterTranslation(remoteTokens = listOf("animated_gif"))
                ArtworkMediaFilter.IMAGE -> MediaFilterTranslation(remoteTokens = listOf("-video", "-animated_gif"))
                ArtworkMediaFilter.ALL -> MediaFilterTranslation()
            }

            BooruEngineType.MOEBOORU -> when (filter) {
                ArtworkMediaFilter.VIDEO -> MediaFilterTranslation(
                    remoteTokens = emptyList(),
                    supportedBySite = true,
                    warning = "$siteDisplayName（Moebooru）以静态图为主，已按本地视频格式尝试筛选"
                )
                ArtworkMediaFilter.ANIMATED_GIF -> MediaFilterTranslation(
                    remoteTokens = listOf("animated"),
                    supportedBySite = true,
                    warning = "$siteDisplayName 已结合 animated 标签与本地动图识别过滤"
                )
                ArtworkMediaFilter.IMAGE -> MediaFilterTranslation(remoteTokens = emptyList())
                ArtworkMediaFilter.ALL -> MediaFilterTranslation()
            }

            BooruEngineType.ANIME_PICTURES -> when (filter) {
                ArtworkMediaFilter.VIDEO -> MediaFilterTranslation(
                    supportedBySite = false,
                    warning = "$siteDisplayName（Anime-Pictures）仅收录图片与动图，不支持视频筛选"
                )
                ArtworkMediaFilter.ANIMATED_GIF -> MediaFilterTranslation(
                    remoteTokens = emptyList(),
                    supportedBySite = true
                )
                ArtworkMediaFilter.IMAGE -> MediaFilterTranslation(remoteTokens = emptyList())
                ArtworkMediaFilter.ALL -> MediaFilterTranslation()
            }

            BooruEngineType.WALLHAVEN -> when (filter) {
                ArtworkMediaFilter.VIDEO,
                ArtworkMediaFilter.ANIMATED_GIF -> MediaFilterTranslation(
                    supportedBySite = false,
                    warning = "$siteDisplayName（Wallhaven）仅收录静态壁纸，不支持${filter.displayName}筛选"
                )
                ArtworkMediaFilter.IMAGE,
                ArtworkMediaFilter.ALL -> MediaFilterTranslation()
            }

            null -> when (filter) {
                ArtworkMediaFilter.VIDEO -> MediaFilterTranslation(
                    supportedBySite = false,
                    warning = "Pixiv 仅支持插画与动图（Ugoira），不包含 MP4/WebM 视频"
                )
                ArtworkMediaFilter.ANIMATED_GIF -> MediaFilterTranslation(
                    remoteTokens = emptyList(),
                    supportedBySite = true,
                    warning = "Pixiv 已在结果中筛选动图（Ugoira）作品"
                )
                ArtworkMediaFilter.IMAGE,
                ArtworkMediaFilter.ALL -> MediaFilterTranslation()
            }
        }
    }

    fun inferMimeFromUrlOrExt(url: String?, ext: String? = null): String {
        val resolvedExt = ext?.trim()?.trimStart('.')?.lowercase()?.takeIf { it.isNotEmpty() }
            ?: extractUrlExtension(url)
            ?: return ""
        return when (resolvedExt) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "ogv" -> "video/ogg"
            "gif" -> "image/gif"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "image/$resolvedExt"
        }
    }

    private fun extractUrlExtension(url: String?): String? {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val path = raw.substringBefore('?').substringBefore('#')
        val lastSeg = path.substringAfterLast('/')
        val dot = lastSeg.lastIndexOf('.')
        if (dot <= 0 || dot >= lastSeg.lastIndex) return null
        return lastSeg.substring(dot + 1).lowercase().takeIf { it.length in 2..5 }
    }
}
