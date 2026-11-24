package org.nsh07.pomodoro.ui.comic

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ceui.pixiv.ui.comic.reader.ComicReaderSettings
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.BookmarkArtistCuePlacement
import org.nsh07.pomodoro.ui.PtiloBookmarkArtistAnchor
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.settings

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ComicReaderV3TopBar(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    readingMode: ComicReaderSettings.ReadingMode,
    pageDirection: ComicReaderSettings.PageDirection,
    currentPage: Int,
    pageCount: Int,
    bookmarkCount: Int,
    isBookmarked: Boolean,
    isWatchLater: Boolean,
    isPhone: Boolean,
    onInteract: () -> Unit,
    onClose: () -> Unit,
    onSwitchToNativeViewer: (() -> Unit)?,
    onToggleBookmark: () -> Unit,
    onOpenArtist: (() -> Unit)?,
    onOpenBookmarks: () -> Unit,
    onDownload: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onOpenAiEnhance: () -> Unit,
    onOpenReverseSearch: () -> Unit,
    onOpenInfo: () -> Unit,
    onOpenMute: () -> Unit
) {
    var showOverflowMenu by remember { mutableStateOf(false) }

    Surface(
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        contentColor = colorScheme.onSurface,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalIconButton(
                onClick = { onInteract(); onClose() },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回", modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = illust.title.ifBlank { "无题" },
                    style = typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val modeLabel = when {
                    readingMode == ComicReaderSettings.ReadingMode.Webtoon -> "条漫"
                    pageDirection == ComicReaderSettings.PageDirection.RTL -> "右开分页"
                    else -> "左开分页"
                }
                Text(
                    text = "$modeLabel · ${currentPage + 1}/$pageCount",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onSwitchToNativeViewer != null) {
                Surface(
                    onClick = { onInteract(); onSwitchToNativeViewer() },
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer
                ) {
                    Text(
                        text = if (isPhone) "原生" else "切回原生查看器",
                        style = typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            PtiloBookmarkArtistAnchor(
                illust = illust,
                settings = settings,
                bookmarked = isBookmarked,
                sourceKey = "comicv3:${illust.id}",
                onOpenArtist = onOpenArtist,
                placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                overlayStyle = true
            ) { notifyTap, heartModifier ->
                FilledTonalIconButton(
                    onClick = { onInteract(); notifyTap(); onToggleBookmark() },
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isBookmarked) colorScheme.tertiaryContainer else colorScheme.surfaceContainerHighest,
                        contentColor = if (isBookmarked) colorScheme.onTertiaryContainer else colorScheme.onSurface
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.favorite),
                        contentDescription = if (isBookmarked) "取消收藏" else "收藏作品",
                        modifier = heartModifier.size(18.dp)
                    )
                }
            }

            Box {
                FilledTonalIconButton(
                    onClick = { onInteract(); showOverflowMenu = true },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(painterResource(Res.drawable.menu), contentDescription = "更多", modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    shape = shapes.largeIncreased
                ) {
                    DropdownMenuItem(
                        text = { Text("页内书签 ($bookmarkCount)") },
                        leadingIcon = { Icon(painterResource(Res.drawable.bookmark), null, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenBookmarks() }
                    )
                    DropdownMenuItem(
                        text = { Text("下载原图") },
                        leadingIcon = { Icon(painterResource(Res.drawable.download), null, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onDownload() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看") },
                        leadingIcon = { Icon(painterResource(Res.drawable.folder), null, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onToggleWatchLater() }
                    )
                    DropdownMenuItem(
                        text = { Text("AI 画质增强 / 翻译") },
                        leadingIcon = { Icon(painterResource(Res.drawable.bolt), null, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenAiEnhance() }
                    )
                    DropdownMenuItem(
                        text = { Text("以图搜图") },
                        leadingIcon = { Icon(painterResource(Res.drawable.globe), null, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenReverseSearch() }
                    )
                    DropdownMenuItem(
                        text = { Text("作品信息与链接") },
                        leadingIcon = { Icon(painterResource(Res.drawable.info), null, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenInfo() }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("屏蔽作品 / 标签 / 画师", color = colorScheme.error) },
                        leadingIcon = { Icon(painterResource(Res.drawable.gavel), null, tint = colorScheme.error, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenMute() }
                    )
                }
            }
        }
    }
}

@Composable
internal fun ComicReaderV3BottomBar(
    currentPage: Int,
    pageCount: Int,
    bookmarkCount: Int,
    currentPageBookmarked: Boolean,
    hasSeries: Boolean,
    backgroundDark: Boolean,
    onInteract: () -> Unit,
    onJumpPage: (Int) -> Unit,
    onOpenThumbs: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSeries: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        contentColor = colorScheme.onSurface,
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (pageCount > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("${currentPage + 1}", style = typography.labelMedium)
                    Slider(
                        value = currentPage.toFloat(),
                        onValueChange = { value ->
                            onInteract()
                            onJumpPage(value.roundToInt())
                        },
                        valueRange = 0f..(pageCount - 1).toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                    Text("$pageCount", style = typography.labelMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ComicBottomActionButton(
                    label = "页览",
                    onClick = { onInteract(); onOpenThumbs() }
                ) {
                    Icon(painterResource(Res.drawable.grid_view), contentDescription = "页览", modifier = Modifier.size(18.dp))
                }
                ComicBottomActionButton(
                    label = if (bookmarkCount == 0) "书签" else "书签($bookmarkCount)",
                    active = currentPageBookmarked,
                    onClick = { onInteract(); onOpenBookmarks() }
                ) {
                    Icon(painterResource(Res.drawable.bookmark), contentDescription = "书签", modifier = Modifier.size(18.dp))
                }
                if (hasSeries) {
                    ComicBottomActionButton(
                        label = "系列",
                        onClick = { onInteract(); onOpenSeries() }
                    ) {
                        Icon(painterResource(Res.drawable.folder), contentDescription = "系列", modifier = Modifier.size(18.dp))
                    }
                }
                ComicBottomActionButton(
                    label = if (backgroundDark) "浅底" else "深底",
                    onClick = { onInteract(); onToggleTheme() }
                ) {
                    Text(if (backgroundDark) "☀" else "☾", style = typography.titleSmall)
                }
                ComicBottomActionButton(
                    label = "设置",
                    onClick = { onInteract(); onOpenSettings() }
                ) {
                    Icon(painterResource(Res.drawable.settings), contentDescription = "设置", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ComicBottomActionButton(
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) colorScheme.primaryContainer else Color.Transparent,
        contentColor = if (active) colorScheme.onPrimaryContainer else colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            icon()
            Text(label, style = typography.labelMedium)
        }
    }
}

/** 忠实复刻上游 Shaft `ComicPageTransformers` 的 4 种翻页视觉变换。 */
internal fun GraphicsLayerScope.applyComicFlipAnimation(
    anim: ComicReaderSettings.FlipAnim,
    position: Float,
    pageWidth: Float
) {
    when (anim) {
        ComicReaderSettings.FlipAnim.Slide -> Unit
        ComicReaderSettings.FlipAnim.Cover -> {
            if (position > 0f) {
                translationX = -position * pageWidth
            }
        }
        ComicReaderSettings.FlipAnim.Depth -> {
            when {
                position < -1f || position > 1f -> alpha = 0f
                position <= 0f -> {
                    alpha = 1f
                    translationX = 0f
                    scaleX = 1f
                    scaleY = 1f
                }
                else -> {
                    alpha = 1f - position
                    translationX = -pageWidth * position
                    val scale = 0.75f + 0.25f * (1f - abs(position))
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
        ComicReaderSettings.FlipAnim.FlipBook -> {
            cameraDistance = 12f * density
            when {
                position < -1f || position > 1f -> alpha = 0f
                position <= 0f -> {
                    alpha = 1f
                    rotationY = 0f
                    translationX = 0f
                }
                else -> {
                    alpha = max(0f, 1f - position)
                    rotationY = -90f * position
                    transformOrigin = TransformOrigin(1f, 0.5f)
                    translationX = -pageWidth * position
                }
            }
        }
    }
}

internal suspend fun PointerInputScope.detectComicTransformGestures(
    canPan: () -> Boolean,
    onTransform: (pan: Offset, zoom: Float) -> Unit
) {
    awaitEachGesture {
        var zoom = 1f
        var pan = Offset.Zero
        var pastTouchSlop = false
        val touchSlop = viewConfiguration.touchSlop

        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val canceled = event.changes.any { it.isConsumed }
            if (!canceled) {
                val activePointers = event.changes.filter { it.pressed }
                val isMultiTouch = activePointers.size >= 2
                if (isMultiTouch || canPan()) {
                    val zoomChange = if (isMultiTouch) event.calculateZoom() else 1f
                    val panChange = event.calculatePan()
                    if (!pastTouchSlop) {
                        zoom *= zoomChange
                        pan += panChange
                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                        if (abs(1f - zoom) * centroidSize > touchSlop || pan.getDistance() > touchSlop) {
                            pastTouchSlop = true
                        }
                    }
                    if (pastTouchSlop) {
                        if (zoomChange != 1f || panChange != Offset.Zero) {
                            onTransform(panChange, zoomChange)
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            }
        } while (!canceled && event.changes.any { it.pressed })
    }
}
