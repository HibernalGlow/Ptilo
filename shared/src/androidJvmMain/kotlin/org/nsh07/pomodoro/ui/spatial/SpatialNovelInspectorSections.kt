package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.BookmarkArtistCuePlacement
import org.nsh07.pomodoro.ui.DetailExternalOpenMenuButton
import org.nsh07.pomodoro.ui.DetailMetricPill
import org.nsh07.pomodoro.ui.DetailSectionHeader
import org.nsh07.pomodoro.ui.DetailStyleSwitcher
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.InspectorLoadStatus
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloBookmarkArtistAnchor
import org.nsh07.pomodoro.ui.PtiloExpressiveDialog
import org.nsh07.pomodoro.ui.PtiloTranslateActionSlot
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.open_in_browser
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun SpatialNovelGestureHintBar(
    hasAuthor: Boolean,
    hasCover: Boolean,
    onOpenAuthorDrawer: () -> Unit,
    onOpenCover: () -> Unit,
    onStartReading: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (hasAuthor) "右滑作者 ›" else "",
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = if (hasAuthor) Modifier.clickable(onClick = onOpenAuthorDrawer) else Modifier
        )
        if (hasCover) {
            Text(
                text = "封面上滑看大图 ⌃",
                style = typography.labelSmall,
                color = colorScheme.primary.copy(alpha = 0.85f),
                modifier = Modifier.clickable(onClick = onOpenCover)
            )
        }
        Text(
            text = "‹ 左滑阅读",
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            modifier = Modifier.clickable(onClick = onStartReading)
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialNovelCoverPreviewDialog(
    novel: NovelSummaryDto,
    settings: PtiloSettings,
    isPhone: Boolean,
    onStartReading: () -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    var dragY by remember(novel.id) { mutableFloatStateOf(0f) }
    val dismissThresholdPx = with(density) { 100.dp.toPx() }
    val dragFraction = (abs(dragY) / (dismissThresholdPx * 1.6f)).coerceIn(0f, 1f)

    PtiloExpressiveDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { entrance ->
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier
                .padding(if (isPhone) 14.dp else 24.dp)
                .fillMaxWidth(if (isPhone) 0.95f else 0.58f)
                .fillMaxHeight(if (isPhone) 0.82f else 0.80f)
                .offset { IntOffset(0, dragY.roundToInt()) }
                .graphicsLayer {
                    val scale = 1f - dragFraction * 0.10f
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - dragFraction * 0.45f
                }
                .pointerInput(novel.id) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (abs(dragY) >= dismissThresholdPx) onDismiss()
                            else dragY = 0f
                        },
                        onDragCancel = { dragY = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragY += dragAmount
                        }
                    )
                }
                .then(entrance)
        ) {
            Box(Modifier.fillMaxSize()) {
                PtiloAsyncImage(
                    url = novel.coverUrl,
                    settings = settings,
                    contentDescription = novel.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 72.dp)
                )
                FilledTonalIconButton(
                    onClick = onDismiss,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.48f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(36.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭封面预览", modifier = Modifier.size(16.dp))
                }
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = novel.title.ifBlank { "小说 #${novel.id}" },
                                style = typography.labelLarge,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "上下滑动可关闭预览",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onStartReading,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("开始阅读", style = typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialNovelTopBar(
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = CircleShape, color = colorScheme.surfaceContainer, tonalElevation = 1.dp) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(painterResource(Res.drawable.mobile_text), contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(14.dp))
                Text(text = "小说详情", style = typography.labelLarge, color = colorScheme.onSurface)
            }
        }
        PtiloDisableSelection {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailStyleSwitcher(presentationStyle, sidebarSide, onChangeStyle)
                FilledTonalIconButton(onClick = onClose, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(32.dp)) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialNovelHeroContent(
    novel: NovelSummaryDto,
    rawNovel: NovelSummaryDto,
    settings: PtiloSettings,
    spotlightContext: DetailSpotlightContext,
    isWide: Boolean,
    authorFollowed: Boolean?,
    followBusy: Boolean,
    onToggleFollow: () -> Unit,
    onPreviewCover: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: ((Long, String) -> Unit)?,
    onStartReading: () -> Unit,
    onPinBubble: (() -> Unit)?,
    onBookmark: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit
) {
    val authorInteraction = remember { MutableInteractionSource() }
    val authorHovered by authorInteraction.collectIsHoveredAsState()
    val authorAvatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = authorInteraction,
        groupKey = "spatial_novel_author_avatar",
        index = 0
    )
    val authorArrowShift by animateDpAsState(
        targetValue = if (authorHovered) 3.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "spatial_novel_author_arrow"
    )
    val bookmarkAnchorAdapter = remember(rawNovel) {
        IllustSummaryDto(
            id = rawNovel.id, title = rawNovel.title, authorId = rawNovel.authorId, authorName = rawNovel.authorName,
            width = 0, height = 0, pageCount = 1, totalBookmarks = rawNovel.totalBookmarks, totalViews = 0,
            isBookmarked = rawNovel.isBookmarked, isAi = false, isR18 = false, tags = rawNovel.tags,
            previewUrl = rawNovel.coverUrl, authorAvatarUrl = rawNovel.authorAvatarUrl
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            PtiloSelectionContainer(modifier = Modifier.weight(1f)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = novel.title.ifBlank { "小说 #${novel.id}" },
                        style = if (isWide) typography.titleLargeEmphasized else typography.titleMediumEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (rawNovel.authorId > 0L) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = onOpenArtist,
                                interactionSource = authorInteraction,
                                shape = CircleShape,
                                color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh
                            ) {
                                val isArtistWorkspace = spotlightContext == DetailSpotlightContext.ARTIST_WORKSPACE
                                val showAuthorAvatar = !isArtistWorkspace && settings.cardShowAuthorAvatar
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.padding(start = if (showAuthorAvatar) 4.dp else 10.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    if (showAuthorAvatar) {
                                        PtiloDisableSelection {
                                            PtiloAuthorAvatar(
                                                avatarUrl = rawNovel.authorAvatarUrl,
                                                authorName = novel.authorName,
                                                settings = settings,
                                                size = 24.dp,
                                                shape = authorAvatarShape
                                            )
                                        }
                                    }
                                    Text(
                                        text = novel.authorName.ifBlank { "作者 #${rawNovel.authorId}" },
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
                                            modifier = Modifier.size(14.dp).offset(x = authorArrowShift)
                                        )
                                    }
                                }
                            }

                            if (authorFollowed != null) {
                                PtiloDisableSelection {
                                    ToggleButton(
                                        checked = authorFollowed,
                                        onCheckedChange = { onToggleFollow() },
                                        enabled = !followBusy,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        colors = ToggleButtonDefaults.colors(
                                            containerColor = colorScheme.primaryContainer,
                                            contentColor = colorScheme.onPrimaryContainer,
                                            checkedContainerColor = colorScheme.tertiaryContainer,
                                            checkedContentColor = colorScheme.onTertiaryContainer
                                        ),
                                        shapes = ToggleButtonShapes(shape = shapes.medium, pressedShape = shapes.small, checkedShape = CircleShape),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(text = if (authorFollowed) "已关注 ✓" else "+ 关注", style = typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    novel.seriesTitle?.takeIf { it.isNotBlank() }?.let { stitle ->
                        val seriesId = rawNovel.seriesId
                        val clickableSeries = seriesId != null && onOpenSeries != null
                        Surface(
                            onClick = { if (seriesId != null) onOpenSeries?.invoke(seriesId, stitle) },
                            enabled = clickableSeries,
                            shape = CircleShape,
                            color = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text(text = "系列 · 《$stitle》", style = typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (clickableSeries) {
                                    Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (novel.textLength > 0) {
                            DetailMetricPill("${novel.textLength} 字", colorScheme.secondaryContainer, colorScheme.onSecondaryContainer)
                        }
                        DetailMetricPill("收藏 ${novel.totalBookmarks}", colorScheme.primaryContainer.copy(alpha = 0.72f), colorScheme.onPrimaryContainer)
                        DetailMetricPill("#${novel.id}", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (novel.coverUrl.isNotBlank()) {
                val coverWidth = if (isWide) 96.dp else 78.dp
                val coverHeight = if (isWide) 132.dp else 108.dp
                PtiloDisableSelection {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainerHighest,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.28f)),
                        tonalElevation = 2.dp,
                        modifier = Modifier.size(width = coverWidth, height = coverHeight).clip(RoundedCornerShape(16.dp)).clickable(onClick = onPreviewCover)
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            PtiloAsyncImage(url = novel.coverUrl, settings = settings, contentDescription = novel.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.45f),
                                contentColor = Color.White,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                            ) {
                                Text(text = "⌃ 封面", style = typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                            }
                        }
                    }
                }
            }
        }

        PtiloDisableSelection {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onStartReading, shape = CircleShape, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), modifier = Modifier.weight(1f).height(40.dp)) {
                    Icon(painterResource(Res.drawable.mobile_text), contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("开始阅读", style = typography.labelLarge, maxLines = 1)
                }

                PtiloBookmarkArtistAnchor(
                    illust = bookmarkAnchorAdapter,
                    settings = settings,
                    bookmarked = rawNovel.isBookmarked,
                    sourceKey = "spatial_novel_detail:${rawNovel.id}",
                    onOpenArtist = if (rawNovel.authorId > 0L) onOpenArtist else null,
                    placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                    compact = true
                ) { notifyBookmarkTap, heartModifier ->
                    FilledTonalIconToggleButton(
                        checked = rawNovel.isBookmarked,
                        onCheckedChange = { notifyBookmarkTap(); onBookmark() },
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
                            painterResource(if (rawNovel.isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                            contentDescription = if (rawNovel.isBookmarked) "取消收藏" else "收藏",
                            modifier = heartModifier.size(18.dp)
                        )
                    }
                }

                if (onPinBubble != null) {
                    FilledTonalIconButton(
                        onClick = onPinBubble,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(painterResource(Res.drawable.open_in_browser), contentDescription = "挂入阅读气泡栏", modifier = Modifier.size(18.dp))
                    }
                }

                PtiloTranslateActionSlot()

                DetailExternalOpenMenuButton(
                    contentLabel = "小说",
                    pixivUrl = "https://www.pixiv.net/novel/show.php?id=${rawNovel.id}",
                    savedProgramPath = settings.ptiloExtensions.externalNovelProgram,
                    onSaveProgramPath = { nextPath ->
                        onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(externalNovelProgram = nextPath)))
                    },
                    onOpenFileWithProgram = onOpenFileWithProgram,
                    onMessage = onMessage
                )
            }
        }
    }
}

@Composable
internal fun SpatialAuthorNovelsStrip(
    authorName: String,
    novels: List<NovelSummaryDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    onSelectNovel: (NovelSummaryDto) -> Unit,
    onOpenArtist: () -> Unit,
    onRetry: () -> Unit
) {
    if (status == InspectorLoadStatus.Ready && novels.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailSectionHeader(
            title = if (authorName.isNotBlank()) "$authorName 的更多小说" else "作者更多小说",
            badgeText = if (novels.isNotEmpty()) "${novels.size}" else "…",
            accentColor = colorScheme.primary,
            trailingAction = {
                TextButton(onClick = onOpenArtist, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp), modifier = Modifier.height(26.dp)) {
                    Text("主页 ›", style = typography.labelSmall)
                }
            }
        )
        when {
            novels.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                novels.take(6).forEach { item ->
                    Surface(
                        onClick = { onSelectNovel(item) },
                        shape = shapes.large,
                        color = colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.16f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (item.coverUrl.isNotBlank()) {
                                Box(modifier = Modifier.size(width = 38.dp, height = 50.dp).clip(RoundedCornerShape(10.dp)).background(colorScheme.surfaceContainerHighest)) {
                                    PtiloAsyncImage(url = item.coverUrl, settings = settings, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(text = item.title.ifBlank { "小说 #${item.id}" }, style = typography.labelLarge, color = colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = buildString {
                                        if (item.textLength > 0) append("${item.textLength} 字 · ")
                                        append("收藏 ${item.totalBookmarks}")
                                        item.seriesTitle?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                    },
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            status == InspectorLoadStatus.Loading -> Text(text = "正在加载作者更多小说…", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            else -> TextButton(onClick = onRetry) { Text("作者小说加载失败 · 重试", style = typography.labelSmall) }
        }
    }
}

internal class SpatialNovelAuthorState(
    val followed: Boolean?,
    val followBusy: Boolean,
    val novels: List<NovelSummaryDto>,
    val status: InspectorLoadStatus,
    val onToggleFollow: () -> Unit,
    val onRetryNovels: () -> Unit
)

@Composable
internal fun rememberSpatialNovelAuthorState(
    novel: NovelSummaryDto,
    pixivUseCases: PixivUseCases,
    onMessage: (String?) -> Unit
): SpatialNovelAuthorState {
    val scope = rememberCoroutineScope()
    var followed by remember(novel.authorId) { mutableStateOf<Boolean?>(null) }
    var followBusy by remember(novel.authorId) { mutableStateOf(false) }
    var novels by remember(novel.authorId) { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var status by remember(novel.authorId) { mutableStateOf(InspectorLoadStatus.Loading) }
    var refresh by remember(novel.authorId) { mutableIntStateOf(0) }

    LaunchedEffect(novel.authorId, novel.id, refresh, pixivUseCases) {
        if (novel.authorId <= 0L) {
            status = InspectorLoadStatus.Ready
            return@LaunchedEffect
        }
        status = InspectorLoadStatus.Loading
        val profile = pixivUseCases.getUserProfile(novel.authorId).data
        if (profile != null) followed = profile.isFollowed
        val res = pixivUseCases.getUserNovels(novel.authorId, limit = 12)
        if (res.ok) novels = res.data?.items.orEmpty().filter { it.id != novel.id }
        status = if (res.ok) InspectorLoadStatus.Ready else InspectorLoadStatus.Failed
    }

    return SpatialNovelAuthorState(
        followed = followed,
        followBusy = followBusy,
        novels = novels,
        status = status,
        onToggleFollow = {
            val current = followed ?: return@SpatialNovelAuthorState
            if (followBusy) return@SpatialNovelAuthorState
            followBusy = true
            scope.launch {
                val res = if (current) pixivUseCases.unfollowUser(novel.authorId) else pixivUseCases.followUser(novel.authorId)
                if (res.ok) {
                    followed = !current
                    onMessage(if (!current) "已关注 ${novel.authorName.ifBlank { "作者" }}" else "已取消关注")
                } else {
                    onMessage(res.error?.message ?: "关注操作失败")
                }
                followBusy = false
            }
        },
        onRetryNovels = { refresh++ }
    )
}
