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
import org.nsh07.pomodoro.ui.danmaku.LocalPtiloDanmakuController
import org.nsh07.pomodoro.ui.danmaku.rememberDetailDanmakuController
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
import androidx.compose.ui.platform.LocalUriHandler
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.source.DetailExtensionSlotsSection
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedMultiSourceSearchAdapter
import org.nsh07.pomodoro.ui.source.resolveDetailExtensionSlots
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.domain.source.ArtworkPool
import org.ptilo.core.domain.source.ArtworkTranslationNote
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun IllustInspectorPane(
    artworkItem: PtiloArtworkItem,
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
    onSelectRelatedArtwork: ((PtiloArtworkItem) -> Unit)? = null,
    onOpenViewer: (List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onMessage: (String?) -> Unit = {},
    artworkTabs: (@Composable () -> Unit)? = null,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER
) {
    val illust = remember(artworkItem) { artworkItem.toIllustSummaryDto() }
    val uriHandler = LocalUriHandler.current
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
    val isDetailActive = org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive.current
    var activePageIndex by remember(illust.id) {
        mutableIntStateOf(PtiloIllustPageMemory.consume(illust.id) ?: 0)
    }
    LaunchedEffect(illust.id, activePageIndex, settings, isDetailActive) {
        if (isDetailActive) {
            PtiloArtworkImageManager.attachDetail(illust.id, activePageIndex, settings)
        }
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
    var relatedNextCursor by remember(illust.id) { mutableStateOf<String?>(null) }
    var loadingMoreRelated by remember(illust.id) { mutableStateOf(false) }
    var comments by remember(illust.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var relatedStatus by remember(illust.id) { mutableStateOf(InspectorLoadStatus.Loading) }
    var commentsStatus by remember(illust.id) { mutableStateOf(InspectorLoadStatus.Loading) }
    var relatedRefresh by remember(illust.id) { mutableIntStateOf(0) }
    var commentsRefresh by remember(illust.id) { mutableIntStateOf(0) }
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val bookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val isWatchLater = remember(watchLaterItems, illust.id) {
        watchLaterItems.any { it.id == illust.id }
    }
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
    val closeComments = { showFullComments = false }
    /* 最早的完整显示模式与大图弹开（Spotlight）模式已注释停用，统一保留空间自适应滑动模式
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
    */
    var pendingDanmakuComment by remember(illust.id) { mutableStateOf<IllustCommentDto?>(null) }
    val sendComment: (Long) -> Unit = { targetId ->
        if (commentDraft.isNotBlank() && !postingComment) {
            val draftText = commentDraft
            postingComment = true
            scope.launch {
                val res = pixivUseCases.postIllustComment(targetId, draftText)
                if (res.ok) {
                    pendingDanmakuComment = IllustCommentDto(
                        id = -System.currentTimeMillis(),
                        userId = 0L,
                        userName = "我",
                        userAvatarUrl = "",
                        comment = draftText,
                        date = "刚刚",
                    )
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

    val booruMeta = artworkItem.booruMeta
    val capabilities = artworkItem.capabilities
    var resolvedType by remember(artworkItem.key) { mutableStateOf(illust.type) }
    var resolvedTagStrings by remember(artworkItem.key) { mutableStateOf(illust.tags) }
    var booruNotes by remember(artworkItem.key) { mutableStateOf<List<ArtworkTranslationNote>>(emptyList()) }
    var booruPools by remember(artworkItem.key) { mutableStateOf<List<ArtworkPool>>(emptyList()) }
    var relatedArtworks by remember(artworkItem.key) { mutableStateOf<List<PtiloArtworkItem>>(emptyList()) }
    val dispatchSelectRelated: (IllustSummaryDto) -> Unit = { summary ->
        val matched = relatedArtworks.firstOrNull { it.toIllustSummaryDto().id == summary.id }
        if (onSelectRelatedArtwork != null) {
            onSelectRelatedArtwork(matched ?: summary.toPtiloArtworkItem())
        } else {
            onSelectRelated(summary)
        }
    }

    LaunchedEffect(artworkItem.key) {
        if (booruMeta != null) {
            detailTags = artworkItem.tags.map { WorkTagDto(name = it.name, translatedName = it.translatedName) }
            resolvedTagStrings = artworkItem.tags.map { it.name }
            detailCaption = ""
            val site = booruMeta.siteConfig ?: settings.ptiloExtensions.booru.findSite(artworkItem.sourceId)
            if (capabilities.detail.supportsTranslationNotes && site != null) {
                booruNotes = SharedMultiSourceSearchAdapter.booruRegistry
                    .getTranslationNotesSafely(site, artworkItem.key.nativeId)
            }
            if (capabilities.detail.supportsPools && site != null) {
                booruPools = SharedMultiSourceSearchAdapter.booruRegistry
                    .listPoolsSafely(site, query = artworkItem.key.nativeId, page = 1)
            }
            if (illust.pageUrls.isNotEmpty()) {
                pageUrls = illust.pageUrls
                activePageIndex = activePageIndex.coerceIn(0, (illust.pageUrls.size - 1).coerceAtLeast(0))
            }
            return@LaunchedEffect
        }
        pixivUseCases.getIllustrationDetail(illust.id).data?.let { detail ->
            PtiloBookmarkStore.seedServerState(detail.summary.id, detail.summary.isBookmarked)
            if (detail.summary.type.isNotBlank()) {
                resolvedType = detail.summary.type
            }
            if (detail.summary.tags.isNotEmpty()) {
                resolvedTagStrings = detail.summary.tags
            }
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

    LaunchedEffect(artworkItem.key, relatedRefresh) {
        if (booruMeta != null) {
            val site = booruMeta.siteConfig ?: settings.ptiloExtensions.booru.findSite(artworkItem.sourceId)
            if (capabilities.detail.supportsRelatedPosts && site != null) {
                relatedStatus = InspectorLoadStatus.Loading
                val rawRelated = SharedMultiSourceSearchAdapter.booruRegistry.getRelatedSafely(site, artworkItem.key.nativeId)
                val mapped = rawRelated.map { rel ->
                    val relUrl = rel.previewUrl().ifBlank { rel.sampleUrl().ifBlank { rel.originalUrl() } }
                    rel.toPtiloArtworkItem(
                        sourceDisplayName = site.displayName,
                        siteConfig = site,
                        capabilities = capabilities,
                        mediaHeaders = SharedMultiSourceSearchAdapter.booruRegistry.resolveMediaHeaders(site, relUrl)
                    )
                }
                relatedArtworks = mapped
                relatedItems = mapped.map { it.toIllustSummaryDto() }
                relatedStatus = InspectorLoadStatus.Ready
            } else {
                relatedArtworks = emptyList()
                relatedItems = emptyList()
                relatedStatus = InspectorLoadStatus.Ready
            }
            return@LaunchedEffect
        }
        relatedStatus = InspectorLoadStatus.Loading
        relatedNextCursor = null
        val result = pixivUseCases.getRelatedIllustrations(illust.id, limit = 18)
        if (result.ok) {
            val list = result.data?.items.orEmpty()
            relatedItems = list
            relatedArtworks = list.map { it.toPtiloArtworkItem() }
            relatedNextCursor = result.data?.nextCursor
        }
        relatedStatus = if (result.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    LaunchedEffect(artworkItem.key, commentsRefresh) {
        if (!capabilities.detail.supportsComments) {
            comments = emptyList()
            commentsStatus = InspectorLoadStatus.Ready
            return@LaunchedEffect
        }
        commentsStatus = InspectorLoadStatus.Loading
        val result = pixivUseCases.getIllustComments(illust.id)
        if (result.ok) comments = result.data.orEmpty().distinctBy { it.id }
        commentsStatus = if (result.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    val extensionSlots = remember(artworkItem, resolvedSeries, booruNotes, booruPools, settings.artworkDetail.danmaku.enabled) {
        resolveDetailExtensionSlots(
            item = artworkItem,
            resolvedSeries = resolvedSeries,
            notes = booruNotes,
            pools = booruPools,
            danmakuEnabled = settings.artworkDetail.danmaku.enabled
        )
    }

    // Comments and tags load asynchronously; translate them too if translation is already on.
    LaunchedEffect(detailTags, comments, detailCaption) {
        if (translation.state == TranslationDisplayState.Translated) runTranslation()
    }
    val effectiveIllust = remember(illust, resolvedType, resolvedTagStrings) {
        if (resolvedType == illust.type && resolvedTagStrings == illust.tags) illust
        else illust.copy(type = resolvedType, tags = resolvedTagStrings)
    }
    val filteredRelatedItems = rememberFilteredIllusts(
        items = relatedItems,
        settings = settings,
        context = org.ptilo.core.domain.MuteFilterContext.RELATED
    )
    val translateStyle = settings.translateDisplayStyle
    val displayIllust = effectiveIllust.withTranslatedText(translation, translateStyle)
    val displayTags = detailTags.map { it.withTranslatedText(translation, translateStyle) }
    val displayComments = comments.map { it.withTranslatedText(translation, translateStyle) }
    val displayCaption = translation.translated(fieldKeyCaption(illust.id), detailCaption, translateStyle)
    val danmakuController = rememberDetailDanmakuController(
        illust = displayIllust,
        displayTags = displayTags,
        displayTagStrings = displayIllust.tags,
        displayComments = displayComments,
        relatedItems = filteredRelatedItems,
        danmakuSettings = settings.artworkDetail.danmaku,
        pixivUseCases = pixivUseCases,
        ptiloSettings = settings,
        onOpenComments = openComments,
        onTagClick = onTagClick,
        onSelectRelated = onSelectRelated,
    )
    LaunchedEffect(pendingDanmakuComment) {
        pendingDanmakuComment?.let { pending ->
            danmakuController.emitNewComment(pending)
            pendingDanmakuComment = null
        }
    }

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
    CompositionLocalProvider(
        LocalPtiloTranslateAction provides translateAction,
        LocalPtiloDanmakuController provides danmakuController,
    ) {
        // 大图弹开（Spotlight）进度已注释停用
        // val spotlightProgress = animateSpotlightProgress(spotlightState)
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(containerShape)
                    .then(if (showFullComments) Modifier.inspectorCommentsEscape(closeComments) else Modifier)
            ) {
                if (showFullComments) {
                    PtiloPlatformBackHandler(
                        enabled = isDetailActive,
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
                            /* 大图弹开（Spotlight）开关已注释停用
                            defaultSpotlightExpanded = defaultSpotlightForContext,
                            spotlightContextLabel = spotlightContext.displayName,
                            onToggleDefaultSpotlight = onToggleDefaultSpotlight,
                            */
                            contentLayout = settings.artworkDetail.detailContentLayout,
                            onChangeContentLayout = { nextLayout ->
                                onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailContentLayout = nextLayout)))
                            }
                        )
                    }
                }

                /* 最早的完整显示模式（DomeSheet 元数据块）已注释停用
                @Composable
                fun MetadataAndActionsContent(
                    targetIllust: IllustSummaryDto,
                    twoColumnBento: Boolean,
                    modifier: Modifier = Modifier
                ) {
                    InspectorDomeMetadataSection(
                        targetIllust = targetIllust,
                        rawIllust = illust,
                        displayTags = displayTags,
                        relatedItems = relatedItems,
                        relatedStatus = relatedStatus,
                        displayComments = displayComments,
                        commentsStatus = commentsStatus,
                        resolvedSeries = resolvedSeries,
                        pageUrls = pageUrls,
                        activePageIndex = activePageIndex,
                        bookmarked = bookmarked,
                        isWatchLater = isWatchLater,
                        settings = settings,
                        spotlightContext = spotlightContext,
                        twoColumnBento = twoColumnBento,
                        onOpenArtist = onOpenArtist,
                        onOpenSeries = onOpenSeries,
                        onSelectRelated = onSelectRelated,
                        onRetryRelated = { relatedRefresh++ },
                        onTagClick = onTagClick,
                        onBookmark = onBookmark,
                        onDownload = onDownload,
                        onOpenComments = openComments,
                        onUpdateSettings = onUpdateSettings,
                        onMessage = onMessage,
                        modifier = modifier,
                    )
                }
                */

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
                                    onSendComment = { sendComment(illust.id) },
                                    onBack = closeComments
                                )
                            }
                        }
                    ) {
                        /* 弹出模式（大图弹开 Spotlight 快捷工具条）已注释停用，避免与空间自适应模式冲突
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
                            onUpdateSettings = onUpdateSettings,
                            onMessage = onMessage
                        ) {
                        */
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
                            Box(modifier = Modifier.fillMaxSize()) {
                                /* 最早的完整显示模式布局参数已注释停用
                                val imageRatio = if (activeIllust.width > 0 && activeIllust.height > 0) {
                                    activeIllust.width.toFloat() / activeIllust.height.toFloat()
                                } else {
                                    0.85f
                                }
                                val sidebar = presentationStyle == DetailPresentationStyle.SIDE_PANEL
                                */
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
                                // 仅保留最新的空间自适应滑动模式（支持上滑与左/右滑展示信息）
                                org.nsh07.pomodoro.ui.spatial.SpatialAdaptiveInspector(
                                        illust = displayIllust,
                                        detailTags = displayTags,
                                        detailCaption = displayCaption,
                                        pageUrls = pageUrls,
                                        activePageIndex = activePageIndex,
                                        resolvedSeries = resolvedSeries,
                                        relatedItems = filteredRelatedItems,
                                        relatedStatus = relatedStatus,
                                        comments = displayComments,
                                        commentsStatus = commentsStatus,
                                        bookmarked = bookmarked,
                                        isWatchLater = isWatchLater,
                                        settings = settings,
                                        isPhone = isPhone,
                                        bottomPadding = bottomPadding,
                                        presentationStyle = presentationStyle,
                                        sidebarSide = sidebarSide,
                                        artworkTabs = artworkTabs,
                                        onChangeStyle = onChangeStyle,
                                        onSelectPage = { if (activeIllust.id == illust.id) activePageIndex = it },
                                        onOpenViewer = onOpenViewer,
                                        onOpenArtist = onOpenArtist,
                                        onOpenSeries = onOpenSeries,
                                        onSelectRelated = dispatchSelectRelated,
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
                                                ?: return@SpatialAdaptiveInspector Result.failure(
                                                    IllegalStateException("未能获取图片数据")
                                                )
                                            val (ext, mime) = detectImageExtensionAndMime(bytes, url)
                                            val pageSuffix = if (pageUrls.size > 1) "_p${activePageIndex + 1}" else ""
                                            val safeTitle = sanitizeExternalFileName(
                                                "${artworkItem.key.nativeId}_${illust.title}$pageSuffix",
                                                "illust_${artworkItem.key.nativeId}"
                                            )
                                            externalOpener.openFile("$safeTitle.$ext", bytes, mime, programPath)
                                        },
                                        onMessage = onMessage,
                                        onClose = onClose,
                                        pixivUseCases = if (artworkItem.isPixiv) pixivUseCases else null,
                                        spotlightContext = spotlightContext,
                                        showTopControls = !isPhone && presentationStyle == DetailPresentationStyle.FLOATING_CENTER,
                                        showComments = capabilities.detail.supportsComments,
                                        hasMoreRelated = booruMeta == null && !relatedNextCursor.isNullOrBlank(),
                                        loadingMoreRelated = loadingMoreRelated,
                                        onLoadMoreRelated = if (booruMeta == null) {
                                            {
                                                val cursor = relatedNextCursor
                                                if (!cursor.isNullOrBlank() && !loadingMoreRelated) {
                                                    loadingMoreRelated = true
                                                    val targetId = illust.id
                                                    scope.launch {
                                                        val res = pixivUseCases.getRelatedIllustrations(targetId, limit = 24, cursor = cursor)
                                                        if (illust.id == targetId && res.ok) {
                                                            val incoming = res.data?.items.orEmpty()
                                                            val merged = (relatedItems + incoming).distinctBy { it.id }
                                                            relatedItems = merged
                                                            relatedArtworks = merged.map { it.toPtiloArtworkItem() }
                                                            relatedNextCursor = res.data?.nextCursor
                                                        }
                                                        loadingMoreRelated = false
                                                    }
                                                }
                                            }
                                        } else null,
                                        extensionSlotsBlock = if (booruMeta != null) {
                                            {
                                                DetailExtensionSlotsSection(
                                                    slots = extensionSlots,
                                                    onOpenSeries = onOpenSeries,
                                                    onOpenPixivOrigin = { pixivId ->
                                                        scope.launch {
                                                            val detail = pixivUseCases.getIllustrationDetail(pixivId).data
                                                            if (detail != null) {
                                                                val originItem = detail.summary.toPtiloArtworkItem()
                                                                if (onSelectRelatedArtwork != null) onSelectRelatedArtwork(originItem)
                                                                else onSelectRelated(detail.summary)
                                                            } else {
                                                                onMessage("未能加载 Pixiv 原作 #$pixivId")
                                                            }
                                                        }
                                                    },
                                                    onOpenSourceUrl = { rawUrl -> runCatching { uriHandler.openUri(rawUrl) } },
                                                    onSearchPoolTag = onTagClick
                                                )
                                            }
                                        } else null
                                    )
                                /* 最早的完整显示模式与弹出模式（CompactIllustInspector / ScrollableSidebarInspectorContent / DomeSheetResponsiveInspectorBody）已注释停用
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
                                                settings = settings,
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
                                */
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
