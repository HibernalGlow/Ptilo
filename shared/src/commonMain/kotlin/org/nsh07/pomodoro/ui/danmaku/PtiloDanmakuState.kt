package org.nsh07.pomodoro.ui.danmaku

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.ArtworkDetailSettings
import org.ptilo.core.domain.DanmakuSettings
import org.ptilo.core.domain.DanmakuSourceType
import org.ptilo.core.domain.PtiloSettings

internal val LocalPtiloDanmakuController =
    compositionLocalOf<PtiloDanmakuController?> { null }

@Stable
class PtiloDanmakuController(
    initialSettings: DanmakuSettings,
    initialPtiloSettings: PtiloSettings = PtiloSettings(
        artworkDetail = ArtworkDetailSettings(danmaku = initialSettings),
    ),
    private val translateFn: suspend (List<String>, PtiloSettings) -> Result<List<String>> = ::translateDanmakuTexts,
    private val onActionCallback: (DanmakuAction) -> Unit,
) {
    val scheduler = DanmakuScheduler()

    var settings by mutableStateOf(initialSettings)
        private set

    var ptiloSettings by mutableStateOf(initialPtiloSettings)
        private set

    var activeItems by mutableStateOf<List<ActiveDanmaku>>(emptyList())
        private set

    internal var commentRevision by mutableIntStateOf(0)
        private set

    private var rawComments: List<IllustCommentDto> = emptyList()
    private val translatedCommentsById = linkedMapOf<Long, String>()

    init {
        scheduler.updateSettings(initialSettings)
    }

    fun updateSettings(next: DanmakuSettings) {
        if (settings == next) return
        val filterOrTranslateChanged = settings.filterEmptyComments != next.filterEmptyComments ||
            settings.filterSpamComments != next.filterSpamComments ||
            settings.autoTranslateComments != next.autoTranslateComments
        settings = next
        scheduler.updateSettings(next)
        if (filterOrTranslateChanged && rawComments.isNotEmpty()) {
            rebuildCommentItems()
        }
        activeItems = scheduler.activeItems.toList()
    }

    fun updatePtiloSettings(next: PtiloSettings) {
        val targetLangChanged = ptiloSettings.translateTargetLang != next.translateTargetLang ||
            ptiloSettings.translateEngine != next.translateEngine
        ptiloSettings = next
        if (targetLangChanged) {
            translatedCommentsById.clear()
            if (rawComments.isNotEmpty()) {
                rebuildCommentItems()
            }
        }
        updateSettings(next.artworkDetail.danmaku)
    }

    fun resetForArtwork() {
        rawComments = emptyList()
        translatedCommentsById.clear()
        commentRevision++
        scheduler.clearAll()
        activeItems = emptyList()
    }

    fun updateComments(comments: List<IllustCommentDto>) {
        rawComments = comments
        commentRevision++
        rebuildCommentItems()
    }

    fun emitNewComment(comment: IllustCommentDto) {
        if (settings.filterSpamComments && isSpamCommentForDanmaku(comment.comment)) return
        if (settings.filterEmptyComments && isEmptyOrImageOnlyComment(comment.comment)) return
        val normalized = normalizeCommentText(comment.comment) ?: "[图片/表情评论]"
        scheduler.enqueueUrgent(
            DanmakuItem(
                id = "comment:${comment.id}",
                sourceType = DanmakuSourceType.COMMENTS,
                payload = DanmakuPayload.Comment(
                    commentId = comment.id,
                    userName = comment.userName,
                    avatarUrl = comment.userAvatarUrl,
                    text = normalized,
                    isSelf = true,
                ),
                priority = 10,
            )
        )
    }

    suspend fun translatePendingCommentsIfNeeded() {
        if (!settings.enabled || !settings.isSourceEnabled(DanmakuSourceType.COMMENTS)) return
        if (!settings.autoTranslateComments) return
        val snapshot = rawComments
        if (snapshot.isEmpty()) return

        val targetLang = ptiloSettings.translateTargetLang.ifBlank { "zh-CN" }
        val filtered = filterCommentsForDanmaku(
            comments = snapshot,
            filterEmpty = settings.filterEmptyComments,
            filterSpam = settings.filterSpamComments,
        )
        val pending = filtered.filter { c ->
            !translatedCommentsById.containsKey(c.id) &&
                needsTranslationForTarget(c.comment, targetLang)
        }
        if (pending.isEmpty()) return

        val uniqueTexts = pending.mapNotNull { normalizeCommentText(it.comment) }.distinct()
        if (uniqueTexts.isEmpty()) return

        val result = translateFn(uniqueTexts, ptiloSettings).getOrNull() ?: return
        val textToTranslated = HashMap<String, String>(uniqueTexts.size)
        uniqueTexts.forEachIndexed { idx, original ->
            val translated = result.getOrNull(idx)?.trim()
            if (!translated.isNullOrEmpty() && translated != original) {
                textToTranslated[original] = translated
            }
        }
        if (textToTranslated.isEmpty()) return

        var updated = false
        for (c in pending) {
            val norm = normalizeCommentText(c.comment) ?: continue
            val translated = textToTranslated[norm]
            if (!translated.isNullOrEmpty()) {
                translatedCommentsById[c.id] = translated
                updated = true
            }
        }
        if (updated && rawComments === snapshot) {
            rebuildCommentItems()
            activeItems = scheduler.activeItems.toList()
        }
    }

    private fun rebuildCommentItems() {
        val activeTranslations = if (settings.autoTranslateComments) translatedCommentsById else emptyMap()
        scheduler.setSourceItems(
            DanmakuSourceType.COMMENTS,
            buildCommentDanmakuItems(
                comments = rawComments,
                filterEmpty = settings.filterEmptyComments,
                filterSpam = settings.filterSpamComments,
                translatedById = activeTranslations,
            ),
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
    ptiloSettings: PtiloSettings = PtiloSettings(
        artworkDetail = ArtworkDetailSettings(danmaku = danmakuSettings),
    ),
    onAction: (DanmakuAction) -> Unit,
): PtiloDanmakuController {
    val controller = remember(artworkKey) {
        PtiloDanmakuController(
            initialSettings = danmakuSettings,
            initialPtiloSettings = ptiloSettings,
            onActionCallback = onAction,
        )
    }
    controller.updatePtiloSettings(
        ptiloSettings.copy(
            artworkDetail = ptiloSettings.artworkDetail.copy(danmaku = danmakuSettings),
        )
    )
    LaunchedEffect(
        controller,
        controller.commentRevision,
        danmakuSettings.enabled,
        danmakuSettings.autoTranslateComments,
        danmakuSettings.filterEmptyComments,
        danmakuSettings.filterSpamComments,
        ptiloSettings.translateTargetLang,
        ptiloSettings.translateEngine,
    ) {
        controller.translatePendingCommentsIfNeeded()
    }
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
    ptiloSettings: PtiloSettings = PtiloSettings(
        artworkDetail = ArtworkDetailSettings(danmaku = danmakuSettings),
    ),
    onOpenComments: (Long?) -> Unit,
    onTagClick: (String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
): PtiloDanmakuController {
    val controller = rememberPtiloDanmakuController(
        artworkKey = illust.id,
        danmakuSettings = danmakuSettings,
        ptiloSettings = ptiloSettings,
    ) { action ->
        when (action) {
            is DanmakuAction.OpenComment -> onOpenComments(action.commentId)
            is DanmakuAction.SearchTag -> onTagClick(action.tag)
            is DanmakuAction.OpenArtwork -> onSelectRelated(action.illust)
        }
    }
    LaunchedEffect(illust.id, displayComments) {
        controller.updateComments(displayComments)
    }
    LaunchedEffect(illust.id, displayTags, displayTagStrings) {
        controller.updateTags(displayTags, displayTagStrings)
    }
    LaunchedEffect(illust.id, relatedItems) {
        controller.updateRelatedWorks(relatedItems)
    }
    val artistDanmakuEnabled = danmakuSettings.isSourceEnabled(DanmakuSourceType.ARTIST_WORKS)
    LaunchedEffect(illust.id, illust.authorId, artistDanmakuEnabled) {
        if (artistDanmakuEnabled && illust.authorId > 0L) {
            val artistRes = pixivUseCases.getUserIllustrations(illust.authorId, limit = 16)
            if (artistRes.ok) {
                controller.updateArtistWorks(artistRes.data?.items.orEmpty(), excludeIllustId = illust.id)
            }
        }
    }
    return controller
}
