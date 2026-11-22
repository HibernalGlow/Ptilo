package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.ptilo.core.contracts.IllustSummaryDto

/**
 * 画师与当前用户的关系状态（按视觉优先级排序）：
 * 1. BLOCKED_OR_HAS_BLOCKED_WORKS：已屏蔽画师，或名下有已屏蔽作品
 * 2. FOLLOWED：自己已经关注的画师
 * 3. HAS_BOOKMARKED_WORKS：自己已经有收藏作品的画师
 * 4. NEUTRAL：无任何交互记录的普通画师
 */
enum class ArtistRelationshipState {
    BLOCKED_OR_HAS_BLOCKED_WORKS,
    FOLLOWED,
    HAS_BOOKMARKED_WORKS,
    NEUTRAL
}

data class ArtistStatusSnapshot(
    val state: ArtistRelationshipState,
    val isArtistMuted: Boolean = false,
    val hasMutedWorks: Boolean = false,
    val isFollowed: Boolean = false,
    val hasBookmarkedWorks: Boolean = false
)

enum class TagHighlightKind {
    BLOCKED,
    FAVORITE,
    NORMAL
}

data class ClassifiedCardTag(
    val name: String,
    val kind: TagHighlightKind
)

/**
 * 跨组件共享的画师状态与标签偏好响应式状态中心：
 * - 自动聚合关注列表、收藏作品作者、屏蔽画师/作品（来自 PtiloMuteStore）
 * - 为后续「收藏标签」与「屏蔽标签」提供统一的高亮数据源
 */
object PtiloArtistStatusStore {
    private val _followedArtistIds = MutableStateFlow<Set<Long>>(emptySet())
    val followedArtistIds: StateFlow<Set<Long>> = _followedArtistIds.asStateFlow()

    private val _bookmarkedArtistIds = MutableStateFlow<Set<Long>>(emptySet())
    val bookmarkedArtistIds: StateFlow<Set<Long>> = _bookmarkedArtistIds.asStateFlow()

    private val _artistsWithMutedWorks = MutableStateFlow<Set<Long>>(emptySet())
    val artistsWithMutedWorks: StateFlow<Set<Long>> = _artistsWithMutedWorks.asStateFlow()

    private val _favoriteTags = MutableStateFlow<Set<String>>(emptySet())
    val favoriteTags: StateFlow<Set<String>> = _favoriteTags.asStateFlow()

    fun setFollowed(userId: Long, followed: Boolean) {
        if (userId <= 0L) return
        _followedArtistIds.update { current ->
            if (followed) current + userId else current - userId
        }
    }

    fun seedFollowedUsers(userIds: Iterable<Long>) {
        val valid = userIds.filter { it > 0L }
        if (valid.isEmpty()) return
        _followedArtistIds.update { it + valid }
    }

    fun recordBookmarkedAuthor(authorId: Long) {
        if (authorId <= 0L) return
        _bookmarkedArtistIds.update { it + authorId }
    }

    fun recordMutedWorkAuthor(authorId: Long) {
        if (authorId <= 0L) return
        _artistsWithMutedWorks.update { it + authorId }
    }

    fun addFavoriteTag(tag: String) {
        val normalized = normalizeTagKey(tag)
        if (normalized.isBlank()) return
        _favoriteTags.update { it + normalized }
    }

    fun removeFavoriteTag(tag: String) {
        val normalized = normalizeTagKey(tag)
        if (normalized.isBlank()) return
        _favoriteTags.update { it - normalized }
    }

    fun toggleFavoriteTag(tag: String) {
        val normalized = normalizeTagKey(tag)
        if (normalized.isBlank()) return
        _favoriteTags.update { current ->
            if (normalized in current) current - normalized else current + normalized
        }
    }

    fun isTagFavorite(tag: String): Boolean {
        val normalized = normalizeTagKey(tag)
        return normalized.isNotBlank() && normalized in _favoriteTags.value
    }

    fun observeIllustSignals(illust: IllustSummaryDto, isBookmarked: Boolean, isWorkOrTagMuted: Boolean) {
        if (illust.authorId <= 0L) return
        if (isBookmarked) {
            recordBookmarkedAuthor(illust.authorId)
        }
        if (isWorkOrTagMuted) {
            recordMutedWorkAuthor(illust.authorId)
        }
    }

    fun resolveStatus(
        authorId: Long,
        followedIds: Set<Long> = _followedArtistIds.value,
        bookmarkedIds: Set<Long> = _bookmarkedArtistIds.value,
        mutedUserIds: Set<Long> = PtiloMuteStore.mutedUsers.value.map { it.userId }.toSet(),
        mutedWorkArtistIds: Set<Long> = _artistsWithMutedWorks.value
    ): ArtistStatusSnapshot {
        if (authorId <= 0L) {
            return ArtistStatusSnapshot(state = ArtistRelationshipState.NEUTRAL)
        }
        val artistMuted = authorId in mutedUserIds
        val hasMutedWorks = authorId in mutedWorkArtistIds
        val followed = authorId in followedIds
        val hasBookmarked = authorId in bookmarkedIds
        val state = when {
            artistMuted || hasMutedWorks -> ArtistRelationshipState.BLOCKED_OR_HAS_BLOCKED_WORKS
            followed -> ArtistRelationshipState.FOLLOWED
            hasBookmarked -> ArtistRelationshipState.HAS_BOOKMARKED_WORKS
            else -> ArtistRelationshipState.NEUTRAL
        }
        return ArtistStatusSnapshot(
            state = state,
            isArtistMuted = artistMuted,
            hasMutedWorks = hasMutedWorks,
            isFollowed = followed,
            hasBookmarkedWorks = hasBookmarked
        )
    }
}

@Composable
internal fun rememberArtistStatus(authorId: Long): ArtistStatusSnapshot {
    val followedIds by PtiloArtistStatusStore.followedArtistIds.collectAsState()
    val bookmarkedIds by PtiloArtistStatusStore.bookmarkedArtistIds.collectAsState()
    val mutedWorkArtistIds by PtiloArtistStatusStore.artistsWithMutedWorks.collectAsState()
    val mutedUsers by PtiloMuteStore.mutedUsers.collectAsState()
    return remember(authorId, followedIds, bookmarkedIds, mutedWorkArtistIds, mutedUsers) {
        PtiloArtistStatusStore.resolveStatus(
            authorId = authorId,
            followedIds = followedIds,
            bookmarkedIds = bookmarkedIds,
            mutedUserIds = mutedUsers.map { it.userId }.toSet(),
            mutedWorkArtistIds = mutedWorkArtistIds
        )
    }
}

internal fun normalizeTagKey(tag: String): String =
    tag.trim().trimStart('#').lowercase()

/**
 * 瀑布流标签重排与分类：
 * 展示优先级：屏蔽标签（Blocked） > 收藏标签（Favorite） > 普通标签（Normal）
 */
internal fun classifyAndSortCardTags(
    tags: List<String>,
    mutedTagKeys: Set<String>,
    favoriteTagKeys: Set<String>
): List<ClassifiedCardTag> {
    val cleaned = tags.asSequence()
        .map { it.trim().trimStart('#') }
        .filter { it.isNotBlank() && !it.equals("R-18", ignoreCase = true) }
        .distinctBy { it.lowercase() }
        .toList()

    val blocked = mutableListOf<ClassifiedCardTag>()
    val favorite = mutableListOf<ClassifiedCardTag>()
    val normal = mutableListOf<ClassifiedCardTag>()

    for (tag in cleaned) {
        val key = tag.lowercase()
        when {
            key in mutedTagKeys -> blocked += ClassifiedCardTag(tag, TagHighlightKind.BLOCKED)
            key in favoriteTagKeys -> favorite += ClassifiedCardTag(tag, TagHighlightKind.FAVORITE)
            else -> normal += ClassifiedCardTag(tag, TagHighlightKind.NORMAL)
        }
    }
    return blocked + favorite + normal
}
