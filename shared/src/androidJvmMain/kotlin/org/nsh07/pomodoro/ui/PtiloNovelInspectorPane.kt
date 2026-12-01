package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.quickreview.ObserveReadVisit
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.spatial.SpatialNovelInspector
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getNovelComments
import org.ptilo.core.application.postNovelComment
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.roundToInt

/**
 * 新版小说详情面板：与 [IllustInspectorPane] 共用同一套详情侧栏 / 悬浮居中 / 圆顶抽屉框架，
 * 内部接入 [SpatialNovelInspector]（内容优先、右上角自适应内嵌封面、无外框 Bento 卡片与气泡支持）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NovelInspectorPane(
    novel: NovelSummaryDto,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    bottomPadding: Dp,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    sidebarPinned: Boolean = true,
    isPhone: Boolean,
    isWideOverlay: Boolean,
    sidebarWidthDp: Int,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleSidebarPinned: (Boolean) -> Unit = {},
    onChangeSidebarWidth: (Int) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    onClose: () -> Unit,
    onStartReading: (NovelSummaryDto) -> Unit,
    onPinBubble: ((NovelSummaryDto) -> Unit)? = null,
    onOpenArtist: (Long, String) -> Unit,
    onSelectRelatedNovel: ((NovelSummaryDto) -> Unit)? = null,
    onTagClick: (String) -> Unit,
    onBookmark: (NovelSummaryDto) -> Unit,
    onMessage: (String?) -> Unit,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER
) {
    ObserveReadVisit(novel.id, media = QuickReviewMedia.NOVELS, onFailure = onMessage)
    val scope = rememberCoroutineScope()
    val externalOpener = rememberPtiloExternalOpener()
    val novelNav = LocalNovelNavigation.current
    val motion = motionScheme

    var detail by remember(novel.id) { mutableStateOf(novel) }
    var comments by remember(novel.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var commentsStatus by remember(novel.id) { mutableStateOf(InspectorLoadStatus.Loading) }
    var commentsRefresh by remember(novel.id) { mutableIntStateOf(0) }
    var showFullComments by remember(novel.id) { mutableStateOf(false) }
    var commentDraft by remember(novel.id) { mutableStateOf("") }
    var postingComment by remember(novel.id) { mutableStateOf(false) }
    var initialCommentId by remember(novel.id) { mutableStateOf<Long?>(null) }
    var seriesDialogTarget by remember(novel.id) { mutableStateOf<Pair<Long, String>?>(null) }

    val openComments: (Long?) -> Unit = { commentId ->
        initialCommentId = commentId
        showFullComments = true
    }
    val closeComments = { showFullComments = false }

    LaunchedEffect(novel.id) {
        detail = novel
        pixivUseCases.getNovelDetail(novel.id).data?.let { fresh ->
            detail = fresh.copy(
                coverUrl = fresh.coverUrl.ifBlank { novel.coverUrl },
                caption = fresh.caption.ifBlank { novel.caption },
                authorAvatarUrl = fresh.authorAvatarUrl.ifBlank { novel.authorAvatarUrl },
                tagDetails = fresh.tagDetails.ifEmpty { novel.tagDetails }
            )
        }
    }

    LaunchedEffect(novel.id, commentsRefresh) {
        commentsStatus = InspectorLoadStatus.Loading
        val result = pixivUseCases.getNovelComments(novel.id)
        if (result.ok) comments = result.data?.items.orEmpty().distinctBy { it.id }
        commentsStatus = if (result.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    LaunchedEffect(novel.isBookmarked) {
        if (detail.id == novel.id && detail.isBookmarked != novel.isBookmarked) {
            detail = detail.copy(isBookmarked = novel.isBookmarked)
        }
    }

    val cleanCaption = remember(detail.caption) { stripNovelHtmlCaption(detail.caption) }

    // 一键翻译（标题 / 作者 / 简介 / 标签 / 评论），与插画详情页保持一致
    val translation = rememberPtiloTextTranslationState()
    LaunchedEffect(novel.id) { translation.restore() }
    suspend fun runTranslation() {
        val targetId = novel.id
        val fields = buildNovelInspectorFields(detail, comments, cleanCaption)
        val finalState = translation.translate(fields, settings.translateTargetLang) { texts ->
            translateInspectorTexts(texts, settings)
        }
        if (novel.id != targetId) {
            translation.restore()
            return
        }
        if (finalState == TranslationDisplayState.Failed) {
            onMessage(translation.error ?: "翻译失败，请重试")
        }
    }
    fun onTranslateClick() {
        when (translation.state) {
            TranslationDisplayState.Translated -> translation.restore()
            TranslationDisplayState.Translating -> Unit
            TranslationDisplayState.Hidden, TranslationDisplayState.Failed -> scope.launch { runTranslation() }
        }
    }
    LaunchedEffect(detail.tagDetails, comments, cleanCaption) {
        if (translation.state == TranslationDisplayState.Translated) runTranslation()
    }

    val translateStyle = settings.translateDisplayStyle
    val displayNovel = detail.copy(
        title = translation.translated(fieldKeyNovelTitle(detail.id), detail.title, translateStyle),
        authorName = translation.translated(fieldKeyAuthor(detail.authorId), detail.authorName, translateStyle, bilingualSeparator = " · ")
    )
    val displayTags = detail.tagDetails.map { it.withTranslatedText(translation, translateStyle) }
    val displayComments = comments.map { it.withTranslatedText(translation, translateStyle) }
    val displayCaption = translation.translated(fieldKeyNovelCaption(detail.id), cleanCaption, translateStyle)

    val sendComment: (Long) -> Unit = { targetId ->
        if (commentDraft.isNotBlank() && !postingComment) {
            val draftText = commentDraft
            postingComment = true
            scope.launch {
                val res = pixivUseCases.postNovelComment(targetId, draftText)
                if (res.ok) {
                    commentDraft = ""
                    commentsRefresh++
                    onMessage("评论已发表")
                } else {
                    onMessage(res.error?.message ?: "发表评论失败")
                }
                postingComment = false
            }
        }
    }

    val translateAction: @Composable () -> Unit = {
        PtiloTranslateToggleButton(
            state = translation.state,
            onToggle = { onTranslateClick() },
            onRetry = { scope.launch { runTranslation() } }
        )
    }

    val isFloatingSidePanel = presentationStyle == DetailPresentationStyle.SIDE_PANEL && !sidebarPinned
    val containerShape = when (presentationStyle) {
        DetailPresentationStyle.DOME_SHEET -> RoundedCornerShape(
            topStart = 36.dp,
            topEnd = 36.dp,
            bottomStart = 0.dp,
            bottomEnd = 0.dp
        )
        DetailPresentationStyle.FLOATING_CENTER -> if (isPhone) RoundedCornerShape(0.dp) else shapes.extraLargeIncreased
        DetailPresentationStyle.SIDE_PANEL -> shapes.extraLargeIncreased
    }
    var liveSidebarWidthDp by remember(novel.id, sidebarWidthDp) {
        mutableFloatStateOf(
            sidebarWidthDp.coerceIn(DETAIL_SIDEBAR_MIN_WIDTH_DP, DETAIL_SIDEBAR_MAX_WIDTH_DP).toFloat()
        )
    }

    CompositionLocalProvider(LocalPtiloTranslateAction provides translateAction) {
        Box(modifier = Modifier.ptiloDetailPaneSize(presentationStyle, liveSidebarWidthDp.dp)) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = containerShape,
                color = colorScheme.surfaceContainerLow,
                tonalElevation = if (presentationStyle == DetailPresentationStyle.FLOATING_CENTER || isFloatingSidePanel) 6.dp else 3.dp,
                shadowElevation = if (presentationStyle == DetailPresentationStyle.FLOATING_CENTER || isFloatingSidePanel) 16.dp else 0.dp,
                border = if (presentationStyle == DetailPresentationStyle.DOME_SHEET) null else BorderStroke(
                    width = 1.dp,
                    color = if (isFloatingSidePanel) colorScheme.primary.copy(alpha = 0.26f)
                    else colorScheme.outlineVariant.copy(alpha = 0.30f)
                )
            ) {}

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(containerShape)
                    .then(if (showFullComments) Modifier.inspectorCommentsEscape(closeComments) else Modifier)
            ) {
                if (showFullComments) {
                    PtiloPlatformBackHandler(
                        enabled = true,
                        predictiveEnabled = settings.predictiveBackEnabled,
                        onBack = closeComments
                    )
                    InspectorCommentsHeader(count = displayComments.size)
                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
                } else if (!isPhone && presentationStyle != DetailPresentationStyle.FLOATING_CENTER) {
                    PtiloDisableSelection {
                        IllustInspectorHeader(
                            presentationStyle = presentationStyle,
                            sidebarSide = sidebarSide,
                            sidebarPinned = sidebarPinned,
                            isPhone = isPhone,
                            onChangeStyle = onChangeStyle,
                            onToggleSidebarPinned = onToggleSidebarPinned,
                            onClose = onClose,
                            showCloseButton = !settings.detailHideTopCloseButton,
                            title = "小说详情"
                        )
                    }
                }

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    InspectorDetailBody(
                        showComments = showFullComments,
                        comments = {
                            PtiloSelectionContainer {
                                InspectorFullComments(
                                    comments = displayComments,
                                    status = commentsStatus,
                                    initialCommentId = initialCommentId,
                                    onRetry = { commentsRefresh++ },
                                    commentDraft = commentDraft,
                                    postingComment = postingComment,
                                    settings = settings,
                                    onDraftChange = { commentDraft = it },
                                    onSendComment = { sendComment(detail.id) },
                                    onBack = closeComments
                                )
                            }
                        }
                    ) {
                        AnimatedContent(
                            targetState = displayNovel,
                            contentKey = { it.id },
                            transitionSpec = {
                                (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.985f))
                                    .togetherWith(fadeOut(motion.fastEffectsSpec()))
                            },
                            label = "detail_novel_content_switch",
                            modifier = Modifier.fillMaxSize()
                        ) { activeNovel ->
                            SpatialNovelInspector(
                                novel = activeNovel,
                                rawNovel = detail,
                                displayCaption = displayCaption,
                                displayTags = displayTags,
                                comments = displayComments,
                                commentsStatus = commentsStatus,
                                settings = settings,
                                pixivUseCases = pixivUseCases,
                                isPhone = isPhone,
                                presentationStyle = presentationStyle,
                                sidebarSide = sidebarSide,
                                spotlightContext = spotlightContext,
                                showTopControls = !isPhone && presentationStyle == DetailPresentationStyle.FLOATING_CENTER,
                                onChangeStyle = onChangeStyle,
                                onClose = onClose,
                                onStartReading = onStartReading,
                                onPinBubble = onPinBubble,
                                onOpenArtist = onOpenArtist,
                                onOpenSeries = { sid, stitle ->
                                    val nav = novelNav
                                    if (nav != null) nav.openNovelSeries(sid, stitle)
                                    else seriesDialogTarget = sid to stitle
                                },
                                onSelectRelatedNovel = onSelectRelatedNovel,
                                onTagClick = onTagClick,
                                onBookmark = onBookmark,
                                onOpenComments = openComments,
                                onUpdateSettings = onUpdateSettings,
                                onOpenFileWithProgram = { programPath ->
                                    val readRes = pixivUseCases.readNovel(detail.id, recordVisit = false)
                                    val novelData = readRes.data
                                        ?: return@SpatialNovelInspector Result.failure(
                                            IllegalStateException(readRes.error?.message ?: "未能获取小说正文")
                                        )
                                    val fullText = buildString {
                                        appendLine(novelData.title.ifBlank { detail.title })
                                        if (novelData.authorName.isNotBlank()) appendLine("作者：${novelData.authorName}")
                                        detail.seriesTitle?.takeIf { it.isNotBlank() }?.let { appendLine("系列：$it") }
                                        appendLine()
                                        append(novelData.text)
                                    }
                                    val safeTitle = sanitizeExternalFileName(
                                        "${detail.id}_${novelData.title.ifBlank { detail.title }}",
                                        "novel_${detail.id}"
                                    )
                                    externalOpener.openFile(
                                        "$safeTitle.txt",
                                        fullText.encodeToByteArray(),
                                        "text/plain",
                                        programPath
                                    )
                                },
                                onMessage = onMessage
                            )
                        }
                    }
                }
            }

            if (!showFullComments && presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                IllustSidebarResizeHandle(
                    side = sidebarSide,
                    onResize = { delta ->
                        liveSidebarWidthDp = (liveSidebarWidthDp + delta).coerceIn(
                            DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat(),
                            DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat()
                        )
                    },
                    onResizeFinished = { onChangeSidebarWidth(liveSidebarWidthDp.roundToInt()) },
                    onCollapse = onClose,
                    modifier = Modifier.align(
                        if (sidebarSide == DetailSidebarSide.RIGHT) Alignment.CenterStart else Alignment.CenterEnd
                    )
                )
            }
        }
    }

    seriesDialogTarget?.let { (sid, stitle) ->
        PtiloNovelSeriesDialog(
            seriesId = sid,
            initialTitle = stitle,
            pixivUseCases = pixivUseCases,
            onOpenNovel = { targetNovelId ->
                seriesDialogTarget = null
                if (onSelectRelatedNovel != null) {
                    scope.launch {
                        val loaded = pixivUseCases.getNovelDetail(targetNovelId).data
                        if (loaded != null) {
                            onSelectRelatedNovel(loaded)
                        } else {
                            onStartReading(detail.copy(id = targetNovelId, title = "小说 #$targetNovelId"))
                        }
                    }
                } else {
                    onStartReading(detail.copy(id = targetNovelId, title = "小说 #$targetNovelId"))
                }
            },
            onDismiss = { seriesDialogTarget = null }
        )
    }
}

private fun fieldKeyNovelTitle(novelId: Long): String = "novel:$novelId:title"
private fun fieldKeyNovelCaption(novelId: Long): String = "novel:$novelId:caption"

private fun buildNovelInspectorFields(
    novel: NovelSummaryDto,
    comments: List<IllustCommentDto>,
    caption: String
): List<TranslatableField> = buildList {
    add(TranslatableField(fieldKeyNovelTitle(novel.id), novel.title))
    add(TranslatableField(fieldKeyAuthor(novel.authorId), novel.authorName))
    add(TranslatableField(fieldKeyNovelCaption(novel.id), caption))
    novel.tagDetails.filter { it.translatedName.isNullOrBlank() }.forEach { tag ->
        add(TranslatableField(fieldKeyTag(tag.name), tag.name))
    }
    comments.forEach { comment ->
        add(TranslatableField(fieldKeyCommentBody(comment.id), comment.comment))
        add(TranslatableField(fieldKeyCommentUser(comment.id), comment.userName))
    }
}

private fun stripNovelHtmlCaption(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .trim()
}
