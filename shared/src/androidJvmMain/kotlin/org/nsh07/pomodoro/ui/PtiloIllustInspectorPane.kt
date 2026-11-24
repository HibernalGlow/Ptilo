package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import org.nsh07.pomodoro.ui.quickreview.ObserveReadVisit
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun IllustInspectorPane(
    illust: IllustSummaryDto,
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
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onMessage: (String?) -> Unit = {},
    artworkTabs: (@Composable () -> Unit)? = null,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER
) {
    val scope = rememberCoroutineScope()
    val externalOpener = rememberPtiloExternalOpener()
    val motion = motionScheme
    val initialTotalCount = maxOf(illust.pageCount, illust.pageUrls.size, 1)
    var pageUrls by remember(illust.id) {
        mutableStateOf(
            if (illust.pageUrls.size >= initialTotalCount) illust.pageUrls
            else List(initialTotalCount) { if (it == 0) illust.previewUrl else illust.pageUrls.getOrNull(it) ?: illust.previewUrl }
        )
    }
    LaunchedEffect(illust.id) {
        PtiloArtworkImageManager.getOrCreateSequenceFlow(illust, pageUrls)
    }
    var activePageIndex by remember(illust.id) {
        mutableIntStateOf(PtiloIllustPageMemory.consume(illust.id) ?: 0)
    }
    LaunchedEffect(illust.id, activePageIndex, settings) {
        PtiloArtworkImageManager.attachDetail(illust.id, activePageIndex, settings)
    }
    DisposableEffect(illust.id) {
        onDispose { PtiloArtworkImageManager.detachDetail(illust.id) }
    }
    LaunchedEffect(illust.id, PtiloIllustPageMemory.tapSequence) {
        val tappedPage = PtiloIllustPageMemory.consumeTap(illust.id)
        if (tappedPage != null) {
            activePageIndex = tappedPage.coerceIn(0, (pageUrls.size - 1).coerceAtLeast(0))
        }
    }
    ObserveReadVisit(illust.id, onFailure = onMessage)
    if (activePageIndex > 0 && activePageIndex in pageUrls.indices) {
        ObserveReadVisit(illust.id, page = activePageIndex, onFailure = onMessage)
    }
    var resolvedSeries by remember(illust.id) {
        mutableStateOf(illust.seriesId?.let { it to (illust.seriesTitle ?: "插画系列 #$it") })
    }
    var detailTags by remember(illust.id) { mutableStateOf(emptyList<WorkTagDto>()) }
    var detailCaption by remember(illust.id) { mutableStateOf("") }
    var relatedItems by remember(illust.id) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var comments by remember(illust.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var relatedStatus by remember(illust.id) { mutableStateOf(InspectorLoadStatus.Loading) }
    var commentsStatus by remember(illust.id) { mutableStateOf(InspectorLoadStatus.Loading) }
    var relatedRefresh by remember(illust.id) { mutableIntStateOf(0) }
    var commentsRefresh by remember(illust.id) { mutableIntStateOf(0) }
    var bookmarked by remember(illust.id) { mutableStateOf(illust.isBookmarked) }
    var isWatchLater by remember(illust.id) { mutableStateOf(PtiloWatchLaterStore.isSaved(illust.id)) }
    var showFullComments by remember(illust.id) { mutableStateOf(false) }
    var commentDraft by remember(illust.id) { mutableStateOf("") }
    var postingComment by remember(illust.id) { mutableStateOf(false) }
    var initialCommentId by remember(illust.id) { mutableStateOf<Long?>(null) }
    var liveSidebarWidthDp by remember(illust.id, sidebarWidthDp) {
        mutableFloatStateOf(sidebarWidthDp.coerceIn(DETAIL_SIDEBAR_MIN_WIDTH_DP, DETAIL_SIDEBAR_MAX_WIDTH_DP).toFloat())
    }
    val openComments: (Long?) -> Unit = { commentId ->
        initialCommentId = commentId
        showFullComments = true
    }
    var userTopHeightRatio by remember(illust.id) { mutableStateOf<Float?>(null) }
    val spotlightProfile = settings.artworkDetail.currentSpotlightProfile
    val defaultSpotlightForContext = spotlightProfile.isDefaultFor(spotlightContext)
    val spotlightState = rememberDetailMediaSpotlightState(
        artworkKey = illust.id to spotlightContext,
        defaultExpanded = defaultSpotlightForContext,
        hoverToRestore = spotlightProfile.hoverToRestore,
        hoverRestoreDelayMs = spotlightProfile.hoverRestoreDelayMs,
        isPhone = isPhone,
        seamlessExit = spotlightProfile.seamlessExit
    )
    val onToggleDefaultSpotlight: (Boolean) -> Unit = { enabled ->
        spotlightState.syncDefaultExpanded(enabled)
        onUpdateSettings(settings.copy(
            artworkDetail = settings.artworkDetail.withMediaSpotlightForContext(spotlightContext, enabled, ptiloDockPlatform)
        ))
    }
    val sendComment: (Long) -> Unit = { targetId ->
        if (commentDraft.isNotBlank() && !postingComment) {
            postingComment = true
            scope.launch {
                val res = pixivUseCases.postIllustComment(targetId, commentDraft)
                if (res.ok) {
                    commentDraft = ""
                    commentsRefresh++
                } else {
                    onMessage(res.error?.message ?: "评论发送失败，请重试")
                }
                postingComment = false
            }
        }
    }
    // Flare-style one-tap translation for the whole artwork (title / author / tags / comments / caption).
    val translation = rememberPtiloTextTranslationState()
    LaunchedEffect(illust.id) { translation.restore() }
    suspend fun runTranslation() {
        val targetId = illust.id
        val fields = buildInspectorFields(illust, detailTags, comments, detailCaption)
        val finalState = translation.translate(fields, settings.translateTargetLang) { texts ->
            translateInspectorTexts(texts, settings)
        }
        if (illust.id != targetId) {
            translation.restore() // the artwork changed while the request was in flight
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

    LaunchedEffect(illust.id) {
        pixivUseCases.getIllustrationDetail(illust.id).data?.let { detail ->
            PtiloBookmarkStore.seedServerState(detail.summary.id, detail.summary.isBookmarked)
            bookmarked = detail.summary.isBookmarked
            detailTags = detail.summary.tagDetails
            detailCaption = detail.caption
            PtiloArtworkImageManager.updateDetail(illust.id, detail.pageUrls, detail.summary.pageUrls)
            if (detail.pageUrls.isNotEmpty()) {
                pageUrls = detail.pageUrls
                activePageIndex = activePageIndex.coerceIn(0, (detail.pageUrls.size - 1).coerceAtLeast(0))
            }
            detail.summary.seriesId?.let { sid ->
                resolvedSeries = sid to (detail.summary.seriesTitle ?: "插画系列 #$sid")
            }
        }
    }

    LaunchedEffect(illust.id, relatedRefresh) {
        relatedStatus = InspectorLoadStatus.Loading
        val result = pixivUseCases.getRelatedIllustrations(illust.id, limit = 12)
        if (result.ok) relatedItems = result.data?.items.orEmpty()
        relatedStatus = if (result.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    LaunchedEffect(illust.id, commentsRefresh) {
        commentsStatus = InspectorLoadStatus.Loading
        val result = pixivUseCases.getIllustComments(illust.id)
        if (result.ok) comments = result.data.orEmpty().distinctBy { it.id }
        commentsStatus = if (result.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    // Comments and tags load asynchronously; translate them too if translation is already on.
    LaunchedEffect(detailTags, comments, detailCaption) {
        if (translation.state == TranslationDisplayState.Translated) runTranslation()
    }
    val displayIllust = illust.withTranslatedText(translation)
    val displayTags = detailTags.map { it.withTranslatedText(translation) }
    val displayComments = comments.map { it.withTranslatedText(translation) }
    val displayCaption = translation.translated(fieldKeyCaption(illust.id), detailCaption)

    val translateAction: @Composable () -> Unit = {
        PtiloTranslateToggleButton(
            state = translation.state,
            onToggle = { onTranslateClick() },
            onRetry = { scope.launch { runTranslation() } },
        )
    }
    // 详情面板必须有自身的不透明容器：悬浮居中 / 悬浮侧栏 / 圆顶抽屉在系统里都是覆盖层，
    // 若不画容器，信息区会直接透出背后的信息流内容，看起来像“莫名其妙的透明背景”。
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
    CompositionLocalProvider(LocalPtiloTranslateAction provides translateAction) {
        val spotlightProgress = animateSpotlightProgress(spotlightState)
        Box(modifier = Modifier.ptiloDetailPaneSize(presentationStyle, liveSidebarWidthDp.dp)) {
            // 面板容器层：详情内容本身不再铺底色，容器负责不透明底板、圆角、描边与浮层阴影。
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
            Column(modifier = Modifier.fillMaxSize().clip(containerShape)) {
                if (artworkTabs != null) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                        artworkTabs()
                    }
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
                            defaultSpotlightExpanded = defaultSpotlightForContext,
                            spotlightContextLabel = spotlightContext.displayName,
                            onToggleDefaultSpotlight = onToggleDefaultSpotlight,
                            contentLayout = settings.artworkDetail.detailContentLayout,
                            onChangeContentLayout = { nextLayout ->
                                onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailContentLayout = nextLayout)))
                            }
                        )
                    }
                }

                @Composable
                fun MetadataAndActionsContent(
                    targetIllust: IllustSummaryDto,
                    twoColumnBento: Boolean,
                    modifier: Modifier = Modifier
                ) {
                    val authorInteraction = remember { MutableInteractionSource() }
                    val authorHovered by authorInteraction.collectIsHoveredAsState()
                    val authorAvatarShape = rememberInteractiveRoleMorphShape(
                        role = ExpressiveShapeRole.AVATAR,
                        interactionSource = authorInteraction,
                        groupKey = "detail_author_avatar",
                        index = 0
                    )
                    val authorArrowShift by animateDpAsState(
                        targetValue = if (authorHovered) 3.dp else 0.dp,
                        animationSpec = motion.fastSpatialSpec(),
                        label = "detail_author_arrow"
                    )

                    @Composable
                    fun HeroCard(cardModifier: Modifier = Modifier) {
                        Surface(
                            shape = shapes.extraLarge,
                            color = colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                            modifier = cardModifier
                        ) {
                            PtiloSelectionContainer {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = targetIllust.title.ifBlank { "无题" },
                                        style = typography.titleLargeEmphasized,
                                        color = colorScheme.onSurface,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Surface(
                                        onClick = onOpenArtist,
                                        interactionSource = authorInteraction,
                                        shape = shapes.large,
                                        color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val isArtistWorkspace = spotlightContext == DetailSpotlightContext.ARTIST_WORKSPACE
                                        val showAuthorAvatar = !isArtistWorkspace && settings.cardShowAuthorAvatar
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(if (showAuthorAvatar) 10.dp else 6.dp),
                                            modifier = Modifier.fillMaxWidth().padding(
                                                horizontal = 10.dp,
                                                vertical = if (showAuthorAvatar) 7.dp else 5.dp
                                            )
                                        ) {
                                            if (showAuthorAvatar) {
                                                PtiloDisableSelection {
                                                    PtiloAuthorAvatar(
                                                        avatarUrl = targetIllust.authorAvatarUrl,
                                                        authorName = targetIllust.authorName,
                                                        settings = settings,
                                                        size = 32.dp,
                                                        shape = authorAvatarShape
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = targetIllust.authorName.ifBlank { "画师 #${targetIllust.authorId}" },
                                                    style = typography.titleSmallEmphasized,
                                                    color = colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (isArtistWorkspace) "当前画师全部作品" else "查看画师全部作品与简介",
                                                    style = typography.labelSmall,
                                                    color = colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            PtiloDisableSelection {
                                                Icon(
                                                    painterResource(Res.drawable.keyboard_arrow_right),
                                                    contentDescription = null,
                                                    tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp).offset(x = authorArrowShift)
                                                )
                                            }
                                        }
                                    }

                                    resolvedSeries?.let { (sid, stitle) ->
                                        Surface(
                                            onClick = { onOpenSeries(sid, stitle) },
                                            shape = CircleShape,
                                            color = colorScheme.tertiaryContainer,
                                            contentColor = colorScheme.onTertiaryContainer
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = "系列 · 《$stitle》",
                                                    style = typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                PtiloDisableSelection {
                                                    Icon(
                                                        painterResource(Res.drawable.keyboard_arrow_right),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        DetailMetricPill(
                                            text = "收藏 ${targetIllust.totalBookmarks}",
                                            containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                            contentColor = colorScheme.onPrimaryContainer
                                        )
                                        DetailMetricPill(
                                            text = "${targetIllust.pageCount}P",
                                            containerColor = colorScheme.secondaryContainer,
                                            contentColor = colorScheme.onSecondaryContainer
                                        )
                                        if (targetIllust.width > 0 && targetIllust.height > 0) {
                                            DetailMetricPill(
                                                text = "${targetIllust.width}×${targetIllust.height}",
                                                containerColor = colorScheme.surfaceContainerHigh,
                                                contentColor = colorScheme.onSurfaceVariant
                                            )
                                        }
                                        DetailMetricPill(
                                            text = "#${targetIllust.id}",
                                            containerColor = colorScheme.surfaceContainerHigh,
                                            contentColor = colorScheme.onSurfaceVariant
                                        )
                                        if (targetIllust.isAi) {
                                            DetailMetricPill(
                                                text = "AI",
                                                containerColor = colorScheme.tertiaryContainer,
                                                contentColor = colorScheme.onTertiaryContainer
                                            )
                                        }
                                        if (targetIllust.isR18) {
                                            DetailMetricPill(
                                                text = "R-18",
                                                containerColor = colorScheme.errorContainer,
                                                contentColor = colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    @Composable
                    fun ActionRow(rowModifier: Modifier = Modifier) {
                        PtiloDisableSelection {
                            Row(
                                modifier = rowModifier,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onDownload,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.download),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "下载原图 (${targetIllust.pageCount}P)",
                                        style = typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                PtiloBookmarkArtistAnchor(
                                    illust = targetIllust,
                                    settings = settings,
                                    bookmarked = bookmarked,
                                    sourceKey = "detail_main:${targetIllust.id}",
                                    onOpenArtist = onOpenArtist,
                                    placement = BookmarkArtistCuePlacement.ABOVE_CENTER
                                ) { notifyBookmarkTap, heartModifier ->
                                    ToggleButton(
                                        checked = bookmarked,
                                        onCheckedChange = {
                                            notifyBookmarkTap()
                                            onBookmark()
                                        },
                                        colors = ToggleButtonDefaults.colors(
                                            containerColor = colorScheme.secondaryContainer,
                                            contentColor = colorScheme.onSecondaryContainer,
                                            checkedContainerColor = colorScheme.tertiaryContainer,
                                            checkedContentColor = colorScheme.onTertiaryContainer
                                        ),
                                        shapes = ToggleButtonShapes(
                                            shape = shapes.large,
                                            pressedShape = shapes.small,
                                            checkedShape = CircleShape
                                        ),
                                        modifier = Modifier.height(44.dp)
                                    ) {
                                        Icon(
                                            painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                            contentDescription = null,
                                            modifier = heartModifier.size(17.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(if (bookmarked) "已收藏" else "收藏", style = typography.labelLarge)
                                    }
                                }
                                TooltipBox(
                                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                                    tooltip = { PlainTooltip { Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看") } },
                                    state = rememberTooltipState()
                                ) {
                                    FilledTonalIconToggleButton(
                                        checked = isWatchLater,
                                        onCheckedChange = { PtiloWatchLaterStore.toggle(targetIllust) },
                                        shapes = IconButtonDefaults.toggleableShapes(),
                                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                            containerColor = colorScheme.surfaceContainerHigh,
                                            contentColor = colorScheme.onSurfaceVariant,
                                            checkedContainerColor = colorScheme.primaryContainer,
                                            checkedContentColor = colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                                            contentDescription = "稍后再看",
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                PtiloTranslateActionSlot()
                                DetailExternalOpenMenuButton(
                                    contentLabel = "图片",
                                    pixivUrl = "https://www.pixiv.net/artworks/${targetIllust.id}",
                                    savedProgramPath = settings.ptiloExtensions.externalImageProgram,
                                    onSaveProgramPath = { nextPath ->
                                        onUpdateSettings(
                                            settings.copy(
                                                ptiloExtensions = settings.ptiloExtensions.copy(
                                                    externalImageProgram = nextPath
                                                )
                                            )
                                        )
                                    },
                                    onOpenFileWithProgram = { programPath ->
                                        val url = pageUrls.getOrElse(activePageIndex) { targetIllust.previewUrl }
                                            .ifBlank { targetIllust.previewUrl }
                                        val bytes = fetchPtiloImageBytes(url, settings)
                                            ?: return@DetailExternalOpenMenuButton Result.failure(
                                                IllegalStateException("未能获取图片数据")
                                            )
                                        val (ext, mime) = detectImageExtensionAndMime(bytes, url)
                                        val pageSuffix = if (pageUrls.size > 1) "_p${activePageIndex + 1}" else ""
                                        val safeTitle = sanitizeExternalFileName(
                                            "${illust.id}_${illust.title}$pageSuffix",
                                            "illust_${targetIllust.id}"
                                        )
                                        externalOpener.openFile("$safeTitle.$ext", bytes, mime, programPath)
                                    },
                                    onMessage = onMessage
                                )
                            }
                        }
                    }

                    @Composable
                    fun TagsAndRelatedSection(sectionModifier: Modifier = Modifier) {
                        Column(modifier = sectionModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PtiloSelectionContainer {
                                InspectorTagsModule(displayIllust, displayTags, onTagClick)
                            }
                            PtiloDisableSelection {
                                InspectorRelatedPreview(
                                    relatedItems, relatedStatus, settings, 112.dp, onSelectRelated, { relatedRefresh++ }
                                )
                            }
                        }
                    }

                    @Composable
                    fun CommentsSection(sectionModifier: Modifier = Modifier) {
                        Box(sectionModifier) {
                            PtiloSelectionContainer {
                                InspectorCommentStrip(displayComments, commentsStatus, settings, openComments)
                            }
                        }
                    }

                    if (twoColumnBento) {
                        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                HeroCard(Modifier.weight(1.25f))
                                Surface(
                                    shape = shapes.extraLarge,
                                    color = colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "快捷操作",
                                            style = typography.labelLarge,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                        ActionRow(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                TagsAndRelatedSection(Modifier.weight(1.1f))
                                CommentsSection(Modifier.weight(1f))
                            }
                        }
                    } else {
                        Column(
                            modifier = modifier,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HeroCard(Modifier.fillMaxWidth())
                            ActionRow(Modifier.fillMaxWidth())
                            TagsAndRelatedSection(Modifier.fillMaxWidth())
                            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
                            CommentsSection(Modifier.fillMaxWidth())
                        }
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
                                    onSendComment = { sendComment(illust.id) }
                                )
                            }
                        }
                    ) {
                        val isFusedDetail = (isPhone || spotlightProfile.seamlessExit) &&
                            presentationStyle == DetailPresentationStyle.FLOATING_CENTER
                        ProvideDetailSpotlightToolbar(
                            visible = !showFullComments &&
                                spotlightProfile.showToolbar &&
                                (isFusedDetail || spotlightProgress > 0.35f),
                            illust = displayIllust,
                            pageUrls = pageUrls,
                            activePageIndex = activePageIndex,
                            bookmarked = bookmarked,
                            isWatchLater = isWatchLater,
                            settings = settings,
                            spotlightState = spotlightState,
                            onChangeDock = { nextDock ->
                                onUpdateSettings(settings.copy(
                                    artworkDetail = settings.artworkDetail.withSpotlightProfile(
                                        ptiloDockPlatform,
                                        spotlightProfile.copy(toolbarDock = nextDock)
                                    )
                                ))
                            },
                            onSelectPage = { activePageIndex = it },
                            onBookmark = onBookmark,
                            onDownload = onDownload,
                            onOpenArtist = onOpenArtist,
                            onOpenViewer = { onOpenViewer(pageUrls, activePageIndex) },
                            onMessage = onMessage
                        ) {
                        AnimatedContent(
                            targetState = illust,
                            contentKey = { it.id },
                            transitionSpec = {
                                (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.985f))
                                    .togetherWith(fadeOut(motion.fastEffectsSpec()))
                            },
                            label = "detail_illust_content_switch",
                            modifier = Modifier.fillMaxSize()
                        ) { activeIllust ->
                            CompositionLocalProvider(LocalPtiloSharedVisibilityScope provides this@AnimatedContent) {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val imageRatio = if (activeIllust.width > 0 && activeIllust.height > 0) {
                                    activeIllust.width.toFloat() / activeIllust.height.toFloat()
                                } else {
                                    0.85f
                                }
                                val sidebar = presentationStyle == DetailPresentationStyle.SIDE_PANEL
                                /* 球冠模式暂已注释停用，专注优化当前无感滑动与轮播详情页体验
                                if (settings.artworkDetail.detailContentLayout == org.ptilo.core.domain.DetailContentLayout.SPHERICAL_CAP) {
                                    org.nsh07.pomodoro.ui.spherical.SphericalCapIllustInspector(
                                        illust = displayIllust, detailTags = displayTags, detailCaption = displayCaption,
                                        pageUrls = pageUrls, activePageIndex = activePageIndex,
                                        relatedItems = relatedItems, relatedStatus = relatedStatus,
                                        comments = displayComments, commentsStatus = commentsStatus,
                                        bookmarked = bookmarked, isWatchLater = isWatchLater,
                                        settings = settings, isPhone = isPhone,
                                        showContainerControls = isPhone || presentationStyle == DetailPresentationStyle.FLOATING_CENTER,
                                        presentationStyle = presentationStyle, sidebarSide = sidebarSide,
                                        onChangeStyle = onChangeStyle,
                                        onSwitchToClassic = {
                                            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailContentLayout = org.ptilo.core.domain.DetailContentLayout.CLASSIC)))
                                        },
                                        onSelectPage = { if (activeIllust.id == illust.id) activePageIndex = it },
                                        onOpenViewer = onOpenViewer, onOpenArtist = onOpenArtist,
                                        onSelectRelated = onSelectRelated, onTagClick = onTagClick,
                                        onBookmark = onBookmark, onDownload = onDownload,
                                        onOpenComments = openComments, onClose = onClose
                                    )
                                } else
                                */
                                if (presentationStyle == DetailPresentationStyle.FLOATING_CENTER) {
                                    FloatingCenterIllustInspector(
                                        illust = displayIllust,
                                        detailTags = displayTags,
                                        detailCaption = displayCaption,
                                        pageUrls = pageUrls,
                                        activePageIndex = activePageIndex,
                                        resolvedSeries = resolvedSeries,
                                        relatedItems = relatedItems,
                                        relatedStatus = relatedStatus,
                                        comments = displayComments,
                                        commentsStatus = commentsStatus,
                                        bookmarked = bookmarked,
                                        isWatchLater = isWatchLater,
                                        settings = settings,
                                        isPhone = isPhone,
                                        presentationStyle = presentationStyle,
                                        sidebarSide = sidebarSide,
                                        artworkTabs = artworkTabs,
                                        onChangeStyle = onChangeStyle,
                                        onSelectPage = { if (activeIllust.id == illust.id) activePageIndex = it },
                                        onOpenViewer = onOpenViewer,
                                        onOpenArtist = onOpenArtist,
                                        onOpenSeries = onOpenSeries,
                                        onSelectRelated = onSelectRelated,
                                        onRetryRelated = { relatedRefresh++ },
                                        onTagClick = onTagClick,
                                        onBookmark = onBookmark,
                                        onDownload = onDownload,
                                        onOpenComments = openComments,
                                        onUpdateSettings = onUpdateSettings,
                                        onOpenFileWithProgram = { programPath ->
                                            val url = pageUrls.getOrElse(activePageIndex) { activeIllust.previewUrl }
                                                .ifBlank { activeIllust.previewUrl }
                                            val bytes = fetchPtiloImageBytes(url, settings)
                                                ?: return@FloatingCenterIllustInspector Result.failure(
                                                    IllegalStateException("未能获取图片数据")
                                                )
                                            val (ext, mime) = detectImageExtensionAndMime(bytes, url)
                                            val pageSuffix = if (pageUrls.size > 1) "_p${activePageIndex + 1}" else ""
                                            val safeTitle = sanitizeExternalFileName(
                                                "${activeIllust.id}_${illust.title}$pageSuffix",
                                                "illust_${activeIllust.id}"
                                            )
                                            externalOpener.openFile("$safeTitle.$ext", bytes, mime, programPath)
                                        },
                                        onMessage = onMessage,
                                        onClose = onClose,
                                        spotlightContext = spotlightContext,
                                        spotlightState = spotlightState,
                                        onToggleDefaultSpotlight = onToggleDefaultSpotlight
                                    )
                                } else {
                                val compactPlacement = if (sidebar && maxHeight >= 480.dp && maxWidth >= 300.dp) null
                                else compactInspectorPlacement(maxWidth.value, maxHeight.value, isPhone)
                                if (compactPlacement != null) {
                                    val showSectionTitles = maxHeight >= 290.dp
                                    val mediaNaturalHeight = (maxWidth - 20.dp).coerceAtLeast(0.dp) / imageRatio
                                    val relatedPreviewHeight = when (compactPlacement) {
                                        CompactInspectorPlacement.Stacked -> maxHeight - mediaNaturalHeight - 180.dp
                                        CompactInspectorPlacement.Beside -> maxHeight - 172.dp
                                    }
                                    CompactIllustInspector(
                                        placement = compactPlacement,
                                        naturalMediaHeight = mediaNaturalHeight,
                                        imageAspectRatio = imageRatio,
                                        spotlightState = spotlightState,
                                        isPhone = isPhone,
                                        hoverToRestore = spotlightProfile.hoverToRestore,
                                        hoverRestoreDelayMs = spotlightProfile.hoverRestoreDelayMs,
                                        seamlessExit = spotlightProfile.seamlessExit,
                                        media = { overlay ->
                                            CompactInspectorMedia(
                                                illust = displayIllust,
                                                pageUrls = pageUrls,
                                                activePageIndex = activePageIndex,
                                                onSelectPage = { if (activeIllust.id == illust.id) activePageIndex = it },
                                                onOpenViewer = onOpenViewer,
                                                overlay = overlay,
                                                spotlightExpanded = spotlightProgress > 0.25f,
                                                imageReaderMode = settings.ptiloExtensions.imageReaderMode,
                                                bindingPreset = settings.ptiloExtensions.readerBindingPreset,
                                                readingDirection = settings.ptiloExtensions.readerReadingDirection,
                                                floatingTitle = {
                                                    CompactFloatingTitle(
                                                        illust = displayIllust,
                                                        singleLineRow = overlay == MediaLetterboxOverlay.TopBottomTitleAndActions,
                                                        onOpenArtist = onOpenArtist
                                                    )
                                                },
                                                floatingActions = { vertical ->
                                                    CompactFloatingActions(
                                                        illust = displayIllust,
                                                        bookmarked = bookmarked,
                                                        vertical = vertical,
                                                        onDownload = onDownload,
                                                        onBookmark = onBookmark,
                                                        settings = settings,
                                                        onOpenArtist = onOpenArtist
                                                    ) {
                                                        PtiloTranslateActionSlot()
                                                        InspectorCompactExtraActions(
                                                            illust = displayIllust,
                                                            pageUrls = pageUrls,
                                                            activePageIndex = activePageIndex,
                                                            resolvedSeries = resolvedSeries,
                                                            isWatchLater = isWatchLater,
                                                            settings = settings,
                                                            onOpenSeries = onOpenSeries,
                                                            onUpdateSettings = onUpdateSettings,
                                                            onMessage = onMessage
                                                        )
                                                    }
                                                }
                                            ) { url, modifier, pageIndex ->
                                                FitInspectorArtwork(
                                                    url = url,
                                                    illust = displayIllust,
                                                    settings = settings,
                                                    modifier = modifier,
                                                    placeholderUrl = if (pageIndex == 0) activeIllust.previewUrl else null,
                                                    pageIndex = pageIndex
                                                )
                                            }
                                        },
                                        information = { overlay ->
                                            if (overlay == MediaLetterboxOverlay.None || overlay == MediaLetterboxOverlay.SideActionsOnly) {
                                                CompactInspectorHeading(
                                                    illust = displayIllust,
                                                    bookmarked = bookmarked,
                                                    onOpenArtist = onOpenArtist,
                                                    onDownload = onDownload,
                                                    onBookmark = onBookmark,
                                                    settings = settings,
                                                    showActions = overlay == MediaLetterboxOverlay.None
                                                ) {
                                                    PtiloTranslateActionSlot()
                                                    InspectorCompactExtraActions(
                                                        illust = displayIllust,
                                                        pageUrls = pageUrls,
                                                        activePageIndex = activePageIndex,
                                                        resolvedSeries = resolvedSeries,
                                                        isWatchLater = isWatchLater,
                                                        settings = settings,
                                                        onOpenSeries = onOpenSeries,
                                                        onUpdateSettings = onUpdateSettings,
                                                        onMessage = onMessage
                                                    )
                                                }
                                            }
                                            PtiloSelectionContainer {
                                                InspectorTagsModule(
                                                    displayIllust, displayTags, onTagClick, showTitle = showSectionTitles
                                                )
                                            }
                                            PtiloDisableSelection {
                                                InspectorRelatedPreview(
                                                    relatedItems, relatedStatus, settings, relatedPreviewHeight,
                                                    onSelectRelated, { relatedRefresh++ }, showTitle = showSectionTitles
                                                )
                                            }
                                            PtiloSelectionContainer {
                                                InspectorCommentStrip(displayComments, commentsStatus, settings, openComments)
                                            }
                                        }
                                    )
                                } else if (presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                                    ScrollableSidebarInspectorContent(
                                        activeIllust = displayIllust,
                                        availableWidthDp = maxWidth.value,
                                        availableHeightDp = maxHeight.value,
                                        pageUrls = pageUrls,
                                        activePageIndex = activePageIndex,
                                        resolvedSeries = resolvedSeries,
                                        detailTags = displayTags,
                                        relatedItems = relatedItems,
                                        comments = displayComments,
                                        bookmarked = bookmarked,
                                        isWatchLater = isWatchLater,
                                        settings = settings,
                                        userTopHeightRatio = userTopHeightRatio,
                                        onChangeTopHeightRatio = { userTopHeightRatio = it },
                                        onSelectPage = { activePageIndex = it },
                                        onOpenViewer = onOpenViewer,
                                        onOpenArtist = onOpenArtist,
                                        onOpenSeries = onOpenSeries,
                                        onSelectRelated = onSelectRelated,
                                        onTagClick = onTagClick,
                                        onDownload = onDownload,
                                        onBookmark = onBookmark,
                                        onOpenComments = openComments,
                                        commentsStatus = commentsStatus,
                                        relatedStatus = relatedStatus,
                                        onRetryRelated = { relatedRefresh++ },
                                        onUpdateSettings = onUpdateSettings,
                                        onMessage = onMessage,
                                        spotlightState = spotlightState
                                    )
                                } else {
                                    DomeSheetResponsiveInspectorBody(
                                        displayIllust = displayIllust,
                                        pageUrls = pageUrls,
                                        activePageIndex = activePageIndex,
                                        settings = settings,
                                        isPhone = isPhone,
                                        maxWidthDp = maxWidth.value,
                                        maxHeightDp = maxHeight.value,
                                        imageRatio = imageRatio,
                                        spotlightState = spotlightState,
                                        onOpenViewer = onOpenViewer,
                                        onSelectPage = { activePageIndex = it },
                                        metadataContent = { twoColumnBento, mod ->
                                            MetadataAndActionsContent(
                                                targetIllust = displayIllust,
                                                twoColumnBento = twoColumnBento,
                                                modifier = mod
                                            )
                                        }
                                    )
                                }
                                }
                            }
                            }
                        }
                        }
                    }
                }
        }
        // 侧栏模式（无论固定还是悬浮）均支持内侧边缘拖拽实时调宽，轻点握把收起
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
}
