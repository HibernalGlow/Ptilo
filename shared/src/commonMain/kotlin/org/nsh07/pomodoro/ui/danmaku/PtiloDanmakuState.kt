package org.nsh07.pomodoro.ui.danmaku

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DanmakuSettings
import org.ptilo.core.domain.DanmakuSourceType

internal val LocalPtiloDanmakuController =
    compositionLocalOf<PtiloDanmakuController?> { null }

@Stable
class PtiloDanmakuController(
    initialSettings: DanmakuSettings,
    private val onActionCallback: (DanmakuAction) -> Unit,
) {
    val scheduler = DanmakuScheduler()

    var settings by mutableStateOf(initialSettings)
        private set

    var activeItems by mutableStateOf<List<ActiveDanmaku>>(emptyList())
        private set

    init {
        scheduler.updateSettings(initialSettings)
    }

    fun updateSettings(next: DanmakuSettings) {
        if (settings == next) return
        settings = next
        scheduler.updateSettings(next)
        activeItems = scheduler.activeItems.toList()
    }

    fun resetForArtwork() {
        scheduler.clearAll()
        activeItems = emptyList()
    }

    fun updateComments(comments: List<IllustCommentDto>) {
        val items = comments
            .asSequence()
            .filter { it.comment.isNotBlank() }
            .map { c ->
                DanmakuItem(
                    id = "comment:${c.id}",
                    sourceType = DanmakuSourceType.COMMENTS,
                    payload = DanmakuPayload.Comment(
                        commentId = c.id,
                        userName = c.userName,
                        avatarUrl = c.userAvatarUrl,
                        text = c.comment.trim().replace(Regex("\\s+"), " "),
                    ),
                )
            }
            .toList()
        scheduler.setSourceItems(DanmakuSourceType.COMMENTS, items)
    }

    fun emitNewComment(comment: IllustCommentDto) {
        if (comment.comment.isBlank()) return
        scheduler.enqueueUrgent(
            DanmakuItem(
                id = "comment:${comment.id}",
                sourceType = DanmakuSourceType.COMMENTS,
                payload = DanmakuPayload.Comment(
                    commentId = comment.id,
                    userName = comment.userName,
                    avatarUrl = comment.userAvatarUrl,
                    text = comment.comment.trim().replace(Regex("\\s+"), " "),
                    isSelf = true,
                ),
                priority = 10,
            )
        )
    }

    fun updateTags(
        detailTags: List<WorkTagDto>,
        fallbackTags: List<String>,
        bookmarkedTags: Set<String> = emptySet(),
    ) {
        val items = if (detailTags.isNotEmpty()) {
            detailTags.mapNotNull { tag ->
                val raw = tag.name.trim()
                if (raw.isEmpty()) null else DanmakuItem(
                    id = "tag:$raw",
                    sourceType = DanmakuSourceType.TAGS,
                    payload = DanmakuPayload.Tag(
                        rawTag = raw,
                        translatedTag = tag.translatedName?.takeIf { it.isNotBlank() && it != raw },
                        isBookmarked = bookmarkedTags.contains(raw),
                    ),
                )
            }
        } else {
            fallbackTags.mapNotNull { raw ->
                val clean = raw.trim()
                if (clean.isEmpty()) null else DanmakuItem(
                    id = "tag:$clean",
                    sourceType = DanmakuSourceType.TAGS,
                    payload = DanmakuPayload.Tag(
                        rawTag = clean,
                        translatedTag = null,
                        isBookmarked = bookmarkedTags.contains(clean),
                    ),
                )
            }
        }
        scheduler.setSourceItems(DanmakuSourceType.TAGS, items)
    }

    fun updateRelatedWorks(items: List<IllustSummaryDto>) {
        val mapped = items.map { work ->
            DanmakuItem(
                id = "related:${work.id}",
                sourceType = DanmakuSourceType.RELATED_WORKS,
                payload = DanmakuPayload.ArtworkCard(
                    illust = work,
                    badge = "推荐",
                ),
            )
        }
        scheduler.setSourceItems(DanmakuSourceType.RELATED_WORKS, mapped)
    }

    fun updateArtistWorks(
        items: List<IllustSummaryDto>,
        excludeIllustId: Long,
    ) {
        val mapped = items
            .asSequence()
            .filter { it.id != excludeIllustId }
            .map { work ->
                DanmakuItem(
                    id = "artist:${work.id}",
                    sourceType = DanmakuSourceType.ARTIST_WORKS,
                    payload = DanmakuPayload.ArtworkCard(
                        illust = work,
                        badge = "作者",
                    ),
                )
            }
            .toList()
        scheduler.setSourceItems(DanmakuSourceType.ARTIST_WORKS, mapped)
    }

    fun stepFrame(deltaNanos: Long) {
        val next = scheduler.advanceFrame(deltaNanos)
        activeItems = next.toList()
    }

    fun dispatchAction(action: DanmakuAction) {
        onActionCallback(action)
    }
}

@Composable
fun rememberPtiloDanmakuController(
    artworkKey: Any?,
    danmakuSettings: DanmakuSettings,
    onAction: (DanmakuAction) -> Unit,
): PtiloDanmakuController {
    val controller = remember(artworkKey) {
        PtiloDanmakuController(danmakuSettings, onAction)
    }
    controller.updateSettings(danmakuSettings)
    return controller
}

@Composable
fun rememberDetailDanmakuController(
    illust: IllustSummaryDto,
    displayTags: List<WorkTagDto>,
    displayTagStrings: List<String>,
    displayComments: List<IllustCommentDto>,
    relatedItems: List<IllustSummaryDto>,
    danmakuSettings: DanmakuSettings,
    pixivUseCases: org.ptilo.core.application.PixivUseCases,
    onOpenComments: (Long?) -> Unit,
    onTagClick: (String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
): PtiloDanmakuController {
    val controller = rememberPtiloDanmakuController(
        artworkKey = illust.id,
        danmakuSettings = danmakuSettings,
    ) { action ->
        when (action) {
            is DanmakuAction.OpenComment -> onOpenComments(action.commentId)
            is DanmakuAction.SearchTag -> onTagClick(action.tag)
            is DanmakuAction.OpenArtwork -> onSelectRelated(action.illust)
        }
    }
    androidx.compose.runtime.LaunchedEffect(illust.id, displayComments) {
        controller.updateComments(displayComments)
    }
    androidx.compose.runtime.LaunchedEffect(illust.id, displayTags, displayTagStrings) {
        controller.updateTags(displayTags, displayTagStrings)
    }
    androidx.compose.runtime.LaunchedEffect(illust.id, relatedItems) {
        controller.updateRelatedWorks(relatedItems)
    }
    val artistDanmakuEnabled = danmakuSettings.isSourceEnabled(DanmakuSourceType.ARTIST_WORKS)
    androidx.compose.runtime.LaunchedEffect(illust.id, illust.authorId, artistDanmakuEnabled) {
        if (artistDanmakuEnabled && illust.authorId > 0L) {
            val artistRes = pixivUseCases.getUserIllustrations(illust.authorId, limit = 16)
            if (artistRes.ok) {
                controller.updateArtistWorks(artistRes.data?.items.orEmpty(), excludeIllustId = illust.id)
            }
        }
    }
    return controller
}
