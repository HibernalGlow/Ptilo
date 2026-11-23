package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import org.nsh07.pomodoro.ui.quickreview.ObserveReadVisit
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getNovelComments
import org.ptilo.core.application.postNovelComment
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.pfp
import kotlin.math.roundToInt

/**
 * 与 [IllustInspectorPane] 共用同一套详情侧栏 / 悬浮居中 / 圆顶抽屉框架的小说详情面板：
 * 展示封面、标题、作者、系列、字数/收藏指标、简介、标签与评论，并提供「开始阅读」按钮进入正文阅读器。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    onOpenArtist: (Long, String) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: (NovelSummaryDto) -> Unit,
    onMessage: (String?) -> Unit
) {
    ObserveReadVisit(novel.id, media = QuickReviewMedia.NOVELS, onFailure = onMessage)
    val scope = rememberCoroutineScope()
    val externalOpener = rememberPtiloExternalOpener()
    val motion = motionScheme
    var detail by remember(novel.id) { mutableStateOf(novel) }
    var comments by remember(novel.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var commentDraft by remember(novel.id) { mutableStateOf("") }
    var postingComment by remember(novel.id) { mutableStateOf(false) }

    LaunchedEffect(novel.id) {
        detail = novel
        pixivUseCases.getNovelDetail(novel.id).data?.let { fresh ->
            detail = fresh.copy(
                coverUrl = fresh.coverUrl.ifBlank { novel.coverUrl },
                caption = fresh.caption.ifBlank { novel.caption },
                tagDetails = fresh.tagDetails.ifEmpty { novel.tagDetails }
            )
        }
        comments = pixivUseCases.getNovelComments(novel.id).data?.items.orEmpty()
    }

    LaunchedEffect(novel.isBookmarked) {
        if (detail.id == novel.id && detail.isBookmarked != novel.isBookmarked) {
            detail = detail.copy(isBookmarked = novel.isBookmarked)
        }
    }

    val isFloatingSidePanel = presentationStyle == DetailPresentationStyle.SIDE_PANEL && !sidebarPinned
    val containerShape = when (presentationStyle) {
        DetailPresentationStyle.DOME_SHEET -> RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
        DetailPresentationStyle.FLOATING_CENTER -> shapes.extraLargeIncreased
        DetailPresentationStyle.SIDE_PANEL -> shapes.extraLargeIncreased
    }
    var liveSidebarWidthDp by remember(sidebarWidthDp) {
        mutableFloatStateOf(
            sidebarWidthDp.toFloat().coerceIn(
                DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat(),
                DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat()
            )
        )
    }
    val containerModifier = when (presentationStyle) {
        DetailPresentationStyle.SIDE_PANEL -> Modifier
            .ptiloDetailPaneSize(presentationStyle, liveSidebarWidthDp.dp)
            .padding(
                start = if (sidebarSide == DetailSidebarSide.LEFT) 14.dp else 0.dp,
                end = if (sidebarSide == DetailSidebarSide.RIGHT) 14.dp else 0.dp,
                top = if (isFloatingSidePanel) 6.dp else 0.dp,
                bottom = bottomPadding
            )
        DetailPresentationStyle.FLOATING_CENTER -> Modifier.fillMaxSize()
        DetailPresentationStyle.DOME_SHEET -> Modifier.fillMaxSize()
    }

    val headerBadgeShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "novel_detail_header_badge",
        index = 0
    )

    Box(modifier = containerModifier) {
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
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (presentationStyle == DetailPresentationStyle.DOME_SHEET) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                            modifier = Modifier.width(42.dp).height(4.dp)
                        ) {}
                    }
                }

                // 顶部共享样式控制栏（与插画详情侧栏保持一致，紧凑省空间）
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Surface(
                            shape = headerBadgeShape,
                            color = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(Res.drawable.mobile_text),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Text(
                            text = "小说详情",
                            style = typography.titleMediumEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!isPhone && presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                            FilledTonalButton(
                                onClick = { onToggleSidebarPinned(!sidebarPinned) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(if (sidebarPinned) "已固定" else "悬浮", style = typography.labelMedium)
                            }
                        }
                        if (!isPhone) {
                            DetailStyleSwitcher(
                                presentationStyle = presentationStyle,
                                sidebarSide = sidebarSide,
                                onChangeStyle = onChangeStyle
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onClose,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))

                AnimatedContent(
                    targetState = detail,
                    contentKey = { it.id },
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.985f))
                            .togetherWith(fadeOut(motion.fastEffectsSpec()))
                    },
                    label = "detail_novel_content_switch",
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { active ->
                    val coverBox: @Composable (Modifier) -> Unit = { mod ->
                        Surface(
                            shape = shapes.extraLarge,
                            color = colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
                            modifier = mod
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize().background(colorScheme.surfaceContainerHighest),
                                contentAlignment = Alignment.Center
                            ) {
                                if (active.coverUrl.isNotBlank()) {
                                    PtiloAsyncImage(
                                        url = active.coverUrl,
                                        settings = settings,
                                        contentDescription = active.title,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize().padding(8.dp)
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(Res.drawable.mobile_text),
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }
                        }
                    }

                    val metadataBody: @Composable (Modifier) -> Unit = { mod ->
                        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            // 1. 标题、作者、系列与指标卡片
                            Surface(
                                shape = shapes.extraLarge,
                                color = colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = active.title.ifBlank { "小说 #${active.id}" },
                                        style = typography.titleLargeEmphasized,
                                        color = colorScheme.onSurface,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (active.authorId > 0L) {
                                        Surface(
                                            onClick = { onOpenArtist(active.authorId, active.authorName) },
                                            shape = shapes.large,
                                            color = colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                                            ) {
                                                PtiloAuthorAvatar(
                                                    avatarUrl = active.authorAvatarUrl,
                                                    authorName = active.authorName,
                                                    settings = settings,
                                                    size = 32.dp
                                                )
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        text = active.authorName.ifBlank { "作者 #${active.authorId}" },
                                                        style = typography.titleSmallEmphasized,
                                                        color = colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "查看作者主页与全部作品",
                                                        style = typography.labelSmall,
                                                        color = colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Icon(
                                                    painterResource(Res.drawable.keyboard_arrow_right),
                                                    contentDescription = null,
                                                    tint = colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                    active.seriesTitle?.takeIf { it.isNotBlank() }?.let { stitle ->
                                        Surface(
                                            shape = CircleShape,
                                            color = colorScheme.tertiaryContainer,
                                            contentColor = colorScheme.onTertiaryContainer
                                        ) {
                                            Text(
                                                text = "系列 · 《$stitle》",
                                                style = typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (active.textLength > 0) {
                                            NovelMetricPill("${active.textLength} 字", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
                                        }
                                        NovelMetricPill("收藏 ${active.totalBookmarks}", colorScheme.primaryContainer.copy(alpha = 0.78f), colorScheme.onPrimaryContainer)
                                        NovelMetricPill("#${active.id}", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            // 2. 核心操作行：开始阅读 + 收藏切换
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onStartReading(active) },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.mobile_text), contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("开始阅读", style = typography.labelLarge, maxLines = 1)
                                }
                                ToggleButton(
                                    checked = active.isBookmarked,
                                    onCheckedChange = { onBookmark(active) },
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
                                        painterResource(if (active.isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (active.isBookmarked) "已收藏" else "收藏", style = typography.labelLarge)
                                }
                                DetailExternalOpenMenuButton(
                                    contentLabel = "小说",
                                    pixivUrl = "https://www.pixiv.net/novel/show.php?id=${active.id}",
                                    savedProgramPath = settings.ptiloExtensions.externalNovelProgram,
                                    onSaveProgramPath = { nextPath ->
                                        onUpdateSettings(
                                            settings.copy(
                                                ptiloExtensions = settings.ptiloExtensions.copy(
                                                    externalNovelProgram = nextPath
                                                )
                                            )
                                        )
                                    },
                                    onOpenFileWithProgram = { programPath ->
                                        val readRes = pixivUseCases.readNovel(active.id, recordVisit = false)
                                        val novelData = readRes.data
                                            ?: return@DetailExternalOpenMenuButton Result.failure(
                                                IllegalStateException(readRes.error?.message ?: "未能获取小说正文")
                                            )
                                        val fullText = buildString {
                                            appendLine(novelData.title.ifBlank { active.title })
                                            if (novelData.authorName.isNotBlank()) appendLine("作者：${novelData.authorName}")
                                            active.seriesTitle?.takeIf { it.isNotBlank() }?.let { appendLine("系列：$it") }
                                            appendLine()
                                            append(novelData.text)
                                        }
                                        val safeTitle = sanitizeExternalFileName(
                                            "${active.id}_${novelData.title.ifBlank { active.title }}",
                                            "novel_${active.id}"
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

                            // 3. 简介
                            val cleanCaption = remember(active.caption) { stripNovelHtmlCaption(active.caption) }
                            if (cleanCaption.isNotBlank()) {
                                Surface(
                                    shape = shapes.large,
                                    color = colorScheme.surfaceContainer,
                                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.18f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("简介", style = typography.labelLarge, color = colorScheme.primary)
                                        Text(cleanCaption, style = typography.bodySmall, color = colorScheme.onSurface)
                                    }
                                }
                            }

                            // 4. 标签
                            val searchableTags = active.tagDetails.distinctBy { it.name }
                            val legacyLabels = if (searchableTags.isEmpty()) active.tags.distinct() else emptyList()
                            if (searchableTags.isNotEmpty()) {
                                androidx.compose.runtime.CompositionLocalProvider(
                                    LocalTagFavoriteSource provides TagFavoriteSource(
                                        org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation.current?.accountId,
                                        active.tagRepresentative(TagRepresentative.Origin.SAVED_FROM)
                                    )
                                ) {
                                    PtiloTagCollection(
                                        tags = searchableTags,
                                        onTagClick = onTagClick,
                                        resetKey = active.id,
                                        initialExpanded = true,
                                        sectionTitle = "标签"
                                    )
                                }
                            } else if (legacyLabels.isNotEmpty()) {
                                Text("标签 (${legacyLabels.size})", style = typography.titleSmallEmphasized, color = colorScheme.onSurface)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    legacyLabels.forEach { label ->
                                        Text("#$label", style = typography.labelSmall, color = colorScheme.primary)
                                    }
                                }
                            }

                            // 5. 评论区
                            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
                            Text("评论 (${comments.size})", style = typography.titleSmallEmphasized, color = colorScheme.onSurface)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = commentDraft,
                                    onValueChange = { commentDraft = it },
                                    placeholder = { Text("发表评论...", style = typography.bodyMedium) },
                                    singleLine = true,
                                    shape = CircleShape,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (commentDraft.isBlank() || postingComment) return@FilledTonalButton
                                        postingComment = true
                                        scope.launch {
                                            val res = pixivUseCases.postNovelComment(active.id, commentDraft)
                                            if (res.ok) {
                                                commentDraft = ""
                                                comments = pixivUseCases.getNovelComments(active.id).data?.items.orEmpty()
                                                onMessage("评论已发表")
                                            } else {
                                                onMessage(res.error?.message ?: "发表评论失败")
                                            }
                                            postingComment = false
                                        }
                                    },
                                    enabled = !postingComment && commentDraft.isNotBlank(),
                                    shape = CircleShape
                                ) { Text("发送") }
                            }
                            if (comments.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    comments.take(8).forEach { c ->
                                        Surface(
                                            shape = shapes.large,
                                            color = colorScheme.surfaceContainer,
                                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.18f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                PtiloAuthorAvatar(
                                                    avatarUrl = c.userAvatarUrl,
                                                    authorName = c.userName,
                                                    settings = settings,
                                                    size = 26.dp
                                                )
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Text(c.userName, style = typography.labelLarge, color = colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(c.comment, style = typography.bodySmall, color = colorScheme.onSurface)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useSplit = !isPhone && maxWidth >= 640.dp
                        if (useSplit) {
                            val metaWidth = (maxWidth.value * 0.42f).coerceIn(320f, 460f)
                            Row(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                coverBox(Modifier.weight(1f).fillMaxHeight())
                                metadataBody(
                                    Modifier
                                        .width(metaWidth.dp)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                        } else {
                            val coverHeight = (maxHeight.value * 0.46f).coerceIn(220f, 420f)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                coverBox(Modifier.fillMaxWidth().height(coverHeight.dp))
                                metadataBody(Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }

        if (presentationStyle == DetailPresentationStyle.SIDE_PANEL) {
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

@Composable
private fun NovelMetricPill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor) {
        Text(
            text = text,
            style = typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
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
