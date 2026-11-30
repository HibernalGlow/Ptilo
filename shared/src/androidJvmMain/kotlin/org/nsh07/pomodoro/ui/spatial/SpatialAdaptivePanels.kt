package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.BookmarkArtistCuePlacement
import org.nsh07.pomodoro.ui.DetailExternalOpenMenuButton
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.DetailMetricPill
import org.nsh07.pomodoro.ui.DetailPreviewTileSizeChip
import org.nsh07.pomodoro.ui.DetailPreviewTileSizeControlBar
import org.nsh07.pomodoro.ui.DetailSectionHeader
import org.nsh07.pomodoro.ui.artistWorksTilePlan
import org.nsh07.pomodoro.ui.resolveManualPreviewTileSizeDp
import org.nsh07.pomodoro.ui.ExpressiveDetailThumbnailStrip
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.InspectorLoadStatus
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloBookmarkArtistAnchor
import org.nsh07.pomodoro.ui.PtiloTranslateActionSlot
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right

/**
 * 独立便当卡片（Bento Module）：打破传统一体式实心大底板，
 * 用 22.dp 大圆角与柔和 tonal surfaceContainer 为每个信息区块提供独立呼吸边界。
 */
@Composable
internal fun SpatialBentoCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialActionAndHeroBlock(
    illust: IllustSummaryDto,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    resolvedSeries: Pair<Long, String>?,
    settings: PtiloSettings,
    spotlightContext: DetailSpotlightContext,
    showCompactHeader: Boolean,
    artistFollowed: Boolean? = null,
    followBusy: Boolean = false,
    onToggleFollowArtist: (() -> Unit)? = null,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit
) {
    val authorInteraction = remember { MutableInteractionSource() }
    val authorHovered by authorInteraction.collectIsHoveredAsState()
    val authorAvatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = authorInteraction,
        groupKey = "spatial_author_avatar",
        index = 0
    )
    val authorArrowShift by animateDpAsState(
        targetValue = if (authorHovered) 3.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "spatial_author_arrow"
    )

    PtiloSelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showCompactHeader) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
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
                        shape = CircleShape,
                        color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainer
                    ) {
                        val isArtistWorkspace = spotlightContext == DetailSpotlightContext.ARTIST_WORKSPACE
                        val showAuthorAvatar = !isArtistWorkspace && settings.cardShowAuthorAvatar
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(
                                start = if (showAuthorAvatar) 5.dp else 12.dp,
                                end = 10.dp,
                                top = 4.dp,
                                bottom = 4.dp
                            )
                        ) {
                            if (showAuthorAvatar) {
                                PtiloDisableSelection {
                                    PtiloAuthorAvatar(
                                        avatarUrl = illust.authorAvatarUrl,
                                        authorName = illust.authorName,
                                        settings = settings,
                                        size = 26.dp,
                                        shape = authorAvatarShape
                                    )
                                }
                            }
                            Text(
                                text = illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                                style = typography.labelLarge,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            PtiloDisableSelection {
                                Icon(
                                    painterResource(Res.drawable.keyboard_arrow_right),
                                    contentDescription = null,
                                    tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp).offset(x = authorArrowShift)
                                )
                            }
                        }
                    }

                    // 一键关注画师胶囊（Material 3 Expressive 形状形变切换按钮）
                    if (artistFollowed != null && onToggleFollowArtist != null) {
                        PtiloDisableSelection {
                            ToggleButton(
                                checked = artistFollowed,
                                onCheckedChange = { onToggleFollowArtist() },
                                enabled = !followBusy,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                colors = ToggleButtonDefaults.colors(
                                    containerColor = colorScheme.primaryContainer,
                                    contentColor = colorScheme.onPrimaryContainer,
                                    checkedContainerColor = colorScheme.tertiaryContainer,
                                    checkedContentColor = colorScheme.onTertiaryContainer
                                ),
                                shapes = ToggleButtonShapes(
                                    shape = shapes.medium,
                                    pressedShape = shapes.small,
                                    checkedShape = CircleShape
                                ),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text(
                                    text = if (artistFollowed) "已关注 ✓" else "+ 关注",
                                    style = typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            PtiloDisableSelection {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onDownload,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.download),
                            contentDescription = if (illust.isUgoira) "下载动图" else "下载原图",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    PtiloBookmarkArtistAnchor(
                        illust = illust,
                        settings = settings,
                        bookmarked = bookmarked,
                        sourceKey = "spatial_detail:${illust.id}",
                        onOpenArtist = onOpenArtist,
                        placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                        compact = true
                    ) { notifyBookmarkTap, heartModifier ->
                        FilledTonalIconToggleButton(
                            checked = bookmarked,
                            onCheckedChange = {
                                notifyBookmarkTap()
                                onBookmark()
                            },
                            shapes = IconButtonDefaults.toggleableShapes(),
                            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                checkedContainerColor = colorScheme.tertiaryContainer,
                                checkedContentColor = colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                contentDescription = if (bookmarked) "取消收藏" else "收藏",
                                modifier = heartModifier.size(18.dp)
                            )
                        }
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
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                            contentDescription = "稍后再看",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    PtiloTranslateActionSlot()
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
                        onOpenFileWithProgram = onOpenFileWithProgram,
                        onMessage = onMessage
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
                        Icon(
                            painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 画师近期作品预览列：支持默认按剩余空间自适应与手动自定义每张预览图尺寸。
 */
@Composable
internal fun SpatialArtistWorksStrip(
    authorName: String,
    works: List<IllustSummaryDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    onSelectWork: (IllustSummaryDto) -> Unit,
    onOpenArtist: () -> Unit,
    onRetry: () -> Unit,
    gridMode: Boolean = false,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null
) {
    if (status == InspectorLoadStatus.Ready && works.isEmpty()) return
    var showSizeControls by remember { mutableStateOf(false) }
    val manualTileSizeDp = resolveManualPreviewTileSizeDp(settings)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val tilePlan = artistWorksTilePlan(
            widthDp = maxWidth.value,
            gridMode = gridMode,
            manualTileSizeDp = manualTileSizeDp
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DetailSectionHeader(
                title = if (authorName.isNotBlank()) "$authorName 的更多作品" else "画师更多作品",
                badgeText = if (works.isNotEmpty()) "${works.size}" else "…",
                accentColor = colorScheme.primary,
                trailingAction = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onUpdateSettings != null) {
                            DetailPreviewTileSizeChip(
                                settings = settings,
                                expanded = showSizeControls,
                                onToggle = { showSizeControls = !showSizeControls }
                            )
                        }
                        TextButton(
                            onClick = onOpenArtist,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(26.dp)
                        ) {
                            Text("主页 ›", style = typography.labelSmall)
                        }
                    }
                }
            )
            if (onUpdateSettings != null) {
                DetailPreviewTileSizeControlBar(
                    visible = showSizeControls,
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
            }
            when {
                works.isNotEmpty() && gridMode -> {
                    val columns = tilePlan.columns
                    val displayWorks = works.take((columns * 3).coerceAtLeast(9))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        displayWorks.chunked(columns).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { work ->
                                    Surface(
                                        onClick = { onSelectWork(work) },
                                        shape = shapes.medium,
                                        color = colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.weight(1f).height(tilePlan.sizeDp.dp)
                                    ) {
                                        Box(Modifier.fillMaxSize().padding(3.dp).clip(shapes.small)) {
                                            PtiloAsyncImage(
                                                url = work.previewUrl,
                                                settings = settings,
                                                contentDescription = work.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                                repeat(columns - rowItems.size) {
                                    Box(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                works.isNotEmpty() -> {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(works, key = { "artist_work_${it.id}" }) { work ->
                            Surface(
                                onClick = { onSelectWork(work) },
                                shape = shapes.medium,
                                color = colorScheme.surfaceContainerHighest,
                                modifier = Modifier.size(tilePlan.sizeDp.dp)
                            ) {
                                Box(Modifier.fillMaxSize().padding(3.dp).clip(shapes.small)) {
                                    PtiloAsyncImage(
                                        url = work.previewUrl,
                                        settings = settings,
                                        contentDescription = work.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }
                status == InspectorLoadStatus.Loading -> {
                    Text(
                        text = "正在加载画师作品预览…",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    TextButton(onClick = onRetry) {
                        Text("画师作品加载失败 · 重试", style = typography.labelSmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpatialMetadataCard(
    illust: IllustSummaryDto,
    detailCaption: String
) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        PtiloSelectionContainer {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailMetricPill(
                        text = "收藏 ${illust.totalBookmarks}",
                        containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                        contentColor = colorScheme.onPrimaryContainer
                    )
                    DetailMetricPill(
                        text = "浏览 ${illust.totalViews}",
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant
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
                    if (illust.createDate.isNotBlank()) {
                        DetailMetricPill(
                            text = illust.createDate.take(10),
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        )
                    }
                    DetailMetricPill(
                        text = "#${illust.id}",
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant
                    )
                    if (illust.isAi) {
                        DetailMetricPill(
                            text = "AI",
                            containerColor = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        )
                    }
                    if (illust.isR18) {
                        DetailMetricPill(
                            text = "R-18",
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer
                        )
                    }
                }
                if (detailCaption.isNotBlank()) {
                    Text(
                        text = detailCaption,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

internal class SpatialArtistState(
    val followed: Boolean?,
    val followBusy: Boolean,
    val works: List<IllustSummaryDto>,
    val status: InspectorLoadStatus,
    val onToggleFollow: () -> Unit,
    val onRetryWorks: () -> Unit
)

@Composable
internal fun rememberSpatialArtistState(
    illust: IllustSummaryDto,
    pixivUseCases: PixivUseCases?,
    onMessage: (String?) -> Unit
): SpatialArtistState {
    val scope = rememberCoroutineScope()
    var followed by remember(illust.authorId) { mutableStateOf<Boolean?>(null) }
    var followBusy by remember(illust.authorId) { mutableStateOf(false) }
    var works by remember(illust.authorId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var status by remember(illust.authorId) { mutableStateOf(InspectorLoadStatus.Loading) }
    var refresh by remember(illust.authorId) { mutableIntStateOf(0) }

    LaunchedEffect(illust.authorId, refresh, pixivUseCases) {
        if (pixivUseCases == null || illust.authorId <= 0L) {
            status = InspectorLoadStatus.Ready
            return@LaunchedEffect
        }
        status = InspectorLoadStatus.Loading
        val profile = pixivUseCases.getUserProfile(illust.authorId).data
        if (profile != null) followed = profile.isFollowed
        val worksRes = pixivUseCases.getUserIllustrations(illust.authorId, limit = 12)
        if (worksRes.ok) works = worksRes.data?.items.orEmpty().filter { it.id != illust.id }
        status = if (worksRes.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    return SpatialArtistState(
        followed = followed,
        followBusy = followBusy,
        works = works,
        status = status,
        onToggleFollow = {
            val uc = pixivUseCases ?: return@SpatialArtistState
            val current = followed ?: return@SpatialArtistState
            if (followBusy) return@SpatialArtistState
            followBusy = true
            scope.launch {
                val res = if (current) uc.unfollowUser(illust.authorId) else uc.followUser(illust.authorId)
                if (res.ok) {
                    followed = !current
                    onMessage(if (!current) "已关注 ${illust.authorName.ifBlank { "画师" }}" else "已取消关注")
                } else {
                    onMessage(res.error?.message ?: "关注操作失败")
                }
                followBusy = false
            }
        },
        onRetryWorks = { refresh++ }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialThumbnailDockBar(
    illust: IllustSummaryDto,
    urls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    onSelectPage: (Int) -> Unit,
    onRestoreToFull: () -> Unit,
    onOpenAllPages: (() -> Unit)? = null,
    onOpenCustomization: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (urls.size > 1) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpressiveDetailThumbnailStrip(
                pageUrls = urls,
                activePageIndex = activePageIndex,
                settings = settings,
                onSelectPage = onSelectPage,
                onOpenAllPages = onOpenAllPages,
                onOpenCustomization = onOpenCustomization,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onRestoreToFull,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.height(40.dp)
            ) {
                Text("展图", style = typography.labelMedium)
            }
        }
    } else {
        Surface(
            onClick = onRestoreToFull,
            shape = CircleShape,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))) {
                    PtiloAsyncImage(
                        url = urls.first(),
                        settings = settings,
                        contentDescription = illust.title,
                        contentScale = ContentScale.Crop,
                        placeholderUrl = illust.previewUrl,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = illust.title.ifBlank { "无题" },
                        style = typography.titleSmallEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${illust.authorName.ifBlank { "画师 #${illust.authorId}" }} · 点击恢复原图",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = "恢复",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/** 底部可操作区域左滑进入阅读器时的右侧边缘跟随提示胶囊（横竖图通用）。 */
@Composable
internal fun SpatialLeftSwipeViewerCue(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped <= 0.02f) return
    val ready = clamped >= 0.42f
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
        color = if (ready) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
        contentColor = if (ready) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, if (ready) colorScheme.primary.copy(alpha = 0.35f) else colorScheme.outlineVariant.copy(alpha = 0.28f)),
        modifier = modifier.offset(x = (24f * (1f - clamped)).dp)
    ) {
        Text(
            text = if (ready) "‹ 松手进入阅读器" else "‹ 左滑进入阅读器",
            style = typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
        )
    }
}
