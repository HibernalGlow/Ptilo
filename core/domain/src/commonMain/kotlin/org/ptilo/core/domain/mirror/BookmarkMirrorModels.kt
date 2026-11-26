package org.ptilo.core.domain.mirror

import kotlinx.serialization.Serializable

/**
 * 镜像的内容类型。[code] 为入库整数值，与 Shaft 保持一致，不可修改。
 */
enum class MirrorContentType(val code: Int, val tag: String) {
    ILLUST(0, "illust"),
    NOVEL(1, "novel"),
    USER(2, "user");

    companion object {
        fun of(code: Int): MirrorContentType? = entries.firstOrNull { it.code == code }
    }
}

/**
 * 收藏/关注可见性。[apiValue] 对应 Pixiv API `restrict` 参数，[code] 为入库值。
 */
enum class MirrorRestrict(val code: Int, val apiValue: String) {
    PUBLIC(0, "public"),
    PRIVATE(1, "private");

    companion object {
        fun of(code: Int): MirrorRestrict? = entries.firstOrNull { it.code == code }
        fun ofApiValue(value: String?): MirrorRestrict =
            if (value.equals("private", ignoreCase = true)) PRIVATE else PUBLIC
    }
}

/**
 * 一个可镜像的「书架」= 账号 × 内容类型 × 可见性。
 * 编码格式 `type:restrict:uid`，与 Shaft 保持一致。
 */
data class BookmarkShelf(
    val ownerUid: Long,
    val contentType: MirrorContentType,
    val restrict: MirrorRestrict
) {
    val key: String = "${contentType.code}:${restrict.code}:$ownerUid"
    val label: String get() = "${contentType.tag}/${restrict.apiValue}#$ownerUid"

    companion object {
        fun parse(key: String): BookmarkShelf? {
            val parts = key.split(':')
            if (parts.size != 3) return null
            val type = parts[0].toIntOrNull()?.let(MirrorContentType::of) ?: return null
            val restrict = parts[1].toIntOrNull()?.let(MirrorRestrict::of) ?: return null
            val uid = parts[2].toLongOrNull() ?: return null
            return BookmarkShelf(uid, type, restrict)
        }

        fun allOf(ownerUid: Long): List<BookmarkShelf> =
            MirrorContentType.entries.flatMap { type ->
                MirrorRestrict.entries.map { restrict -> BookmarkShelf(ownerUid, type, restrict) }
            }
    }
}

object MirrorPhase {
    const val NEVER = 0
    const val BACKFILLING = 1
    const val SYNCED = 2
    const val RESWEEPING = 3

    fun name(phase: Int): String = when (phase) {
        NEVER -> "NEVER"
        BACKFILLING -> "BACKFILLING"
        SYNCED -> "SYNCED"
        RESWEEPING -> "RESWEEPING"
        else -> "UNKNOWN($phase)"
    }
}

object MirrorOrientation {
    const val UNKNOWN = 0
    const val LANDSCAPE = 1
    const val PORTRAIT = 2
    const val SQUARE = 3
}

data class BookmarkMirrorItem(
    val shelfKey: String,
    val targetId: Long,
    val ownerUid: Long,
    val contentType: Int,
    val restrictCode: Int,
    val bookmarkSeq: Long,
    val payloadJson: String,
    val title: String,
    val authorId: Long,
    val authorName: String,
    val workType: String,
    val pageCount: Int,
    val width: Int,
    val height: Int,
    val aspectRatio: Float,
    val orientation: Int,
    val totalBookmarks: Int,
    val totalView: Int,
    val textLength: Int,
    val createDateMs: Long,
    val aiType: Int,
    val xRestrict: Int,
    val sanityLevel: Int,
    val isVisible: Boolean,
    val isMuted: Boolean,
    val seriesId: Long,
    val tagCount: Int,
    val searchText: String,
    val syncedAt: Long,
    val generation: Int
)

data class BookmarkMirrorTag(
    val shelfKey: String,
    val targetId: Long,
    val tagName: String,
    val displayName: String,
    val translatedName: String
)

data class MirrorRow(
    val row: BookmarkMirrorItem,
    val tags: List<BookmarkMirrorTag>
)

data class BookmarkMirrorState(
    val shelfKey: String,
    val ownerUid: Long,
    val contentType: Int,
    val restrictCode: Int,
    val phase: Int,
    val nextUrl: String?,
    val generation: Int,
    val nextBackfillSeq: Long,
    val headSeqCursor: Long,
    val headBlockCeiling: Long,
    val pagesThisRun: Int,
    val itemsThisRun: Int,
    val firstCompletedAt: Long,
    val lastSyncedAt: Long,
    val lastFullSweepAt: Long,
    val lastErrorAt: Long,
    val lastError: String?,
    val consecutiveFailures: Int,
    val cooldownUntil: Long,
    val updatedAt: Long
) {
    val shelf: BookmarkShelf? get() = BookmarkShelf.parse(shelfKey)
    val isFirstSyncDone: Boolean get() = firstCompletedAt > 0L
}

data class MirrorIdSeq(val targetId: Long, val bookmarkSeq: Long)

data class BookmarkTagFacet(
    val tagName: String,
    val displayName: String,
    val translatedName: String,
    val hitCount: Int
)

data class BookmarkAuthorFacet(
    val authorId: Long,
    val authorName: String,
    val hitCount: Int
)

data class BookmarkYearFacet(
    val year: Int,
    val hitCount: Int
)

/**
 * 镜像专用的插画/漫画载荷（保留完整筛选元数据及渲染所需全部字段）。
 */
@Serializable
data class MirrorIllustPayload(
    val id: Long,
    val title: String = "",
    val type: String = "illust",
    val authorId: Long = 0L,
    val authorName: String = "",
    val authorAvatarUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val pageCount: Int = 1,
    val totalBookmarks: Int = 0,
    val totalViews: Int = 0,
    val isBookmarked: Boolean = true,
    val aiType: Int = 0,
    val xRestrict: Int = 0,
    val sanityLevel: Int = 0,
    val visible: Boolean = true,
    val isMuted: Boolean = false,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val previewUrl: String = "",
    val pageUrls: List<String> = emptyList(),
    val createDate: String = "",
    val tags: List<MirrorTagPayload> = emptyList()
)

/**
 * 镜像专用的小说载荷。
 */
@Serializable
data class MirrorNovelPayload(
    val id: Long,
    val title: String = "",
    val caption: String = "",
    val authorId: Long = 0L,
    val authorName: String = "",
    val authorAvatarUrl: String = "",
    val textLength: Int = 0,
    val pageCount: Int = 1,
    val totalBookmarks: Int = 0,
    val totalViews: Int = 0,
    val isBookmarked: Boolean = true,
    val aiType: Int = 0,
    val xRestrict: Int = 0,
    val visible: Boolean = true,
    val isMuted: Boolean = false,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val coverUrl: String = "",
    val createDate: String = "",
    val tags: List<MirrorTagPayload> = emptyList()
)

@Serializable
data class MirrorTagPayload(
    val name: String,
    val translatedName: String = ""
)

@Serializable
data class MirrorUserPreviewWork(
    val id: Long,
    val title: String = "",
    val imageUrl: String = "",
    val isNovel: Boolean = false,
    val createDate: String = "",
    val tags: List<MirrorTagPayload> = emptyList()
)

/**
 * 镜像专用的关注用户载荷（对齐 Shaft UserPreview）。
 */
@Serializable
data class MirrorUserPreviewPayload(
    val userId: Long,
    val name: String = "",
    val account: String = "",
    val avatarUrl: String = "",
    val isFollowed: Boolean = true,
    val isMuted: Boolean = false,
    val previewWorks: List<MirrorUserPreviewWork> = emptyList()
)
