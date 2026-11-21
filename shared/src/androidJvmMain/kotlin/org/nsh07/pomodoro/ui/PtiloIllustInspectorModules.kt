package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right

/**
 * 模块 1：零黑边自适应画作展示模块
 */
@Composable
internal fun InspectorMediaModule(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    solver: SidebarSolverResult,
    settings: PtiloSettings,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val urls = remember(illust.id, pageUrls) { pageUrls.ifEmpty { listOf(illust.previewUrl) } }
    val slotW = solver.mediaSlotWidthDp.dp
    val slotH = solver.mediaSlotHeightDp.dp

    if (solver.pagesVisible == 2 && urls.size >= 2) {
        val p1 = activePageIndex.coerceIn(0, urls.lastIndex)
        val p2 = (p1 + 1) % urls.size
        Box(modifier = modifier.width(slotW).height(slotH)) {
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(p1, p2).forEach { pageIdx ->
                    Surface(
                        shape = shapes.largeIncreased,
                        color = colorScheme.surfaceContainerLowest.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(shapes.largeIncreased)
                            .clickable { onOpenViewer(urls, pageIdx) }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            PtiloAsyncImage(
                                url = urls[pageIdx],
                                settings = settings,
                                contentDescription = "${illust.title} (${pageIdx + 1}/${urls.size})",
                                contentScale = ContentScale.Fit,
                                placeholderUrl = if (pageIdx == 0) illust.previewUrl else null,
                                backgroundColor = colorScheme.surfaceContainerLowest.copy(alpha = 0.25f),
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                            ) {
                                Text(
                                    text = "P${pageIdx + 1}",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (urls.size > 2) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primaryContainer.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .clickable { onSelectPage((p1 + 1) % urls.size) }
                ) {
                    Text(
                        text = "${p1 + 1}-${p2 + 1} / ${urls.size} · 切页",
                        style = typography.labelSmall,
                        color = colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .clickable { onOpenViewer(urls, p1) }
            ) {
                Text(
                    text = "查看大图",
                    style = typography.labelSmall,
                    color = colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    } else {
        val dispW = solver.renderedImageWidthDp.dp
        val dispH = solver.renderedImageHeightDp.dp
        val safeIdx = activePageIndex.coerceIn(0, urls.lastIndex)
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainerLowest.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
            modifier = modifier
                .width(slotW)
                .height(slotH)
                .clip(shapes.extraLarge)
                .clickable { onOpenViewer(urls, safeIdx) }
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                PtiloAsyncImage(
                    url = urls[safeIdx],
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Fit,
                    placeholderUrl = if (safeIdx == 0) illust.previewUrl else null,
                    backgroundColor = colorScheme.surfaceContainerLowest.copy(alpha = 0.20f),
                    modifier = Modifier.width(dispW).height(dispH)
                )
                if (urls.size > 1) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primaryContainer.copy(alpha = 0.90f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .clip(CircleShape)
                            .clickable { onSelectPage((safeIdx + 1) % urls.size) }
                    ) {
                        Text(
                            text = "${safeIdx + 1} / ${urls.size} · 切页",
                            style = typography.labelSmall,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(9.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        urls.take(6).forEachIndexed { idx, _ ->
                            val selected = idx == safeIdx
                            Surface(
                                shape = CircleShape,
                                color = if (selected) colorScheme.primary else colorScheme.onSurface.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .width(if (selected) 16.dp else 7.dp)
                                    .height(7.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectPage(idx) }
                            ) {}
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                ) {
                    Text(
                        text = "查看大图",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * 模块 2：元信息与快捷操作模块（支持竖排右侧栏态 & 全宽紧凑融合条态）
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorMetaActionModule(
    illust: IllustSummaryDto,
    resolvedSeries: Pair<Long, String>?,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    pageUrls: List<String>,
    activePageIndex: Int,
    compactHorizontalBar: Boolean,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onDownload: () -> Unit,
    onBookmark: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val externalOpener = rememberPtiloExternalOpener()
    val motion = motionScheme
    val authorInteraction = remember { MutableInteractionSource() }
    val authorHovered by authorInteraction.collectIsHoveredAsState()
    val authorAvatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = authorInteraction,
        groupKey = "detail_author_avatar_mod",
        index = 0
    )
    val authorArrowShift by animateDpAsState(
        targetValue = if (authorHovered) 3.dp else 0.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "detail_author_arrow_mod"
    )

    @Composable
    fun ExternalOpenButton() {
        DetailExternalOpenMenuButton(
            contentLabel = "图片",
            pixivUrl = "https://www.pixiv.net/artworks/${illust.id}",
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
                val url = pageUrls.getOrElse(activePageIndex) { illust.previewUrl }
                    .ifBlank { illust.previewUrl }
                val bytes = fetchPtiloImageBytes(url, settings)
                    ?: return@DetailExternalOpenMenuButton Result.failure(IllegalStateException("未能获取图片数据"))
                val (ext, mime) = detectImageExtensionAndMime(bytes, url)
                val pageSuffix = if (pageUrls.size > 1) "_p${activePageIndex + 1}" else ""
                val safeTitle = sanitizeExternalFileName(
                    "${illust.id}_${illust.title}$pageSuffix",
                    "illust_${illust.id}"
                )
                externalOpener.openFile("$safeTitle.$ext", bytes, mime, programPath)
            },
            onMessage = onMessage
        )
    }

    if (compactHorizontalBar) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onOpenArtist,
                        interactionSource = authorInteraction,
                        shape = shapes.medium,
                        color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            PtiloAuthorAvatar(
                                avatarUrl = illust.authorAvatarUrl,
                                authorName = illust.authorName,
                                settings = settings,
                                size = 24.dp,
                                shape = authorAvatarShape
                            )
                            Text(
                                text = illust.authorName.ifBlank { "#${illust.authorId}" },
                                style = typography.labelMedium,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = illust.title.ifBlank { "无题" },
                        style = typography.titleSmallEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    DetailMetricPill(
                        text = "收藏 ${illust.totalBookmarks}",
                        containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                        contentColor = colorScheme.onPrimaryContainer
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onDownload,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).height(36.dp)
                    ) {
                        Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "下载原图 (${illust.pageCount}P)",
                            style = typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ToggleButton(
                        checked = bookmarked,
                        onCheckedChange = { onBookmark() },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                            checkedContainerColor = colorScheme.tertiaryContainer,
                            checkedContentColor = colorScheme.onTertiaryContainer
                        ),
                        shapes = ToggleButtonShapes(
                            shape = shapes.medium,
                            pressedShape = shapes.small,
                            checkedShape = CircleShape
                        ),
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(
                            painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (bookmarked) "已收藏" else "收藏", style = typography.labelMedium)
                    }
                    FilledTonalIconToggleButton(
                        checked = isWatchLater,
                        onCheckedChange = { PtiloWatchLaterStore.toggle(illust) },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant,
                            checkedContainerColor = colorScheme.primaryContainer,
                            checkedContentColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                            contentDescription = "稍后再看",
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    ExternalOpenButton()
                }
            }
        }
    } else {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
            modifier = modifier
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(
                        text = illust.title.ifBlank { "无题" },
                        style = typography.titleMediumEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        onClick = onOpenArtist,
                        interactionSource = authorInteraction,
                        shape = shapes.medium,
                        color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            PtiloAuthorAvatar(
                                avatarUrl = illust.authorAvatarUrl,
                                authorName = illust.authorName,
                                settings = settings,
                                size = 26.dp,
                                shape = authorAvatarShape
                            )
                            Text(
                                text = illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                                style = typography.labelLarge,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                painterResource(Res.drawable.keyboard_arrow_right),
                                contentDescription = null,
                                tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp).offset(x = authorArrowShift)
                            )
                        }
                    }

                    resolvedSeries?.let { (sid, stitle) ->
                        Surface(
                            onClick = { onOpenSeries(sid, stitle) },
                            shape = CircleShape,
                            color = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        ) {
                            Text(
                                text = "系列 · 《$stitle》",
                                style = typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DetailMetricPill(
                            text = "收藏 ${illust.totalBookmarks}",
                            containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                            contentColor = colorScheme.onPrimaryContainer
                        )
                        DetailMetricPill(
                            text = "${illust.pageCount}P",
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer
                        )
                        if (illust.width > 0 && illust.height > 0) {
                            DetailMetricPill(
                                text = "${illust.width}×${illust.height}",
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onDownload,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.fillMaxWidth().height(36.dp)
                    ) {
                        Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "下载原图 (${illust.pageCount}P)",
                            style = typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ToggleButton(
                            checked = bookmarked,
                            onCheckedChange = { onBookmark() },
                            colors = ToggleButtonDefaults.colors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                checkedContainerColor = colorScheme.tertiaryContainer,
                                checkedContentColor = colorScheme.onTertiaryContainer
                            ),
                            shapes = ToggleButtonShapes(
                                shape = shapes.medium,
                                pressedShape = shapes.small,
                                checkedShape = CircleShape
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) {
                            Icon(
                                painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (bookmarked) "已收藏" else "收藏", style = typography.labelSmall)
                        }
                        FilledTonalIconToggleButton(
                            checked = isWatchLater,
                            onCheckedChange = { PtiloWatchLaterStore.toggle(illust) },
                            shapes = IconButtonDefaults.toggleableShapes(),
                            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurfaceVariant,
                                checkedContainerColor = colorScheme.primaryContainer,
                                checkedContentColor = colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                                contentDescription = "稍后再看",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        ExternalOpenButton()
                    }
                }
            }
        }
    }
}

/**
 * 模块 3：作品标签模块（首屏常驻不被挤掉）
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InspectorTagsModule(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    onTagClick: (String) -> Unit,
    inCard: Boolean = false,
    modifier: Modifier = Modifier
) {
    val searchableTags = remember(illust.id, detailTags, illust.tagDetails) {
        detailTags.ifEmpty { illust.tagDetails }.distinctBy { it.name }
    }
    val legacyLabels = remember(illust.id, searchableTags, illust.tags) {
        if (searchableTags.isEmpty()) illust.tags.distinct() else emptyList()
    }
    if (searchableTags.isEmpty() && legacyLabels.isEmpty()) return

    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DetailSectionHeader(
                title = "作品标签",
                badgeText = "${searchableTags.size + legacyLabels.size}",
                accentColor = colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                searchableTags.forEach { tag ->
                    DetailExpressiveTagChip(
                        tag = tag.displayName,
                        onClick = { onTagClick(tag.name) }
                    )
                }
                legacyLabels.forEach { label ->
                    DetailExpressiveTagChip(
                        tag = label,
                        onClick = { onTagClick(label) }
                    )
                }
            }
        }
    }

    if (inCard) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.padding(9.dp)) { content() }
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) { content() }
    }
}

/**
 * 模块 4：相关作品推荐模块（首屏常驻不被挤掉）
 */
@Composable
internal fun InspectorRelatedModule(
    relatedItems: List<IllustSummaryDto>,
    settings: PtiloSettings,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier
) {
    if (relatedItems.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DetailSectionHeader(
            title = "相关作品推荐",
            badgeText = "${relatedItems.size}",
            accentColor = colorScheme.secondary
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            relatedItems.forEach { rel ->
                DetailRelatedThumbCard(
                    illust = rel,
                    settings = settings,
                    onClick = { onSelectRelated(rel) }
                )
            }
        }
    }
}

