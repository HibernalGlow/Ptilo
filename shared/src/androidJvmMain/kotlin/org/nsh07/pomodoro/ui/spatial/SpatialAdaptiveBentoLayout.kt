package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailStyleSwitcher
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear

/**
 * 桌面端无外框便当（Frameless Bento）顶部轻控制条：
 * 不再包进一整块实心矩形大侧栏，而是以轻透明顶条 + 独立圆角按钮直接浮在画布上方。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialFramelessBentoHeader(
    title: String,
    showTopControls: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleCollapse: () -> Unit,
    onClose: () -> Unit,
    showCloseButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = if (showTopControls) Arrangement.SpaceBetween else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showTopControls) {
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainer,
                tonalElevation = 1.dp
            ) {
                Text(
                    text = title,
                    style = typography.labelLarge,
                    color = colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showTopControls) {
                PtiloDisableSelection {
                    DetailStyleSwitcher(presentationStyle, sidebarSide, onChangeStyle)
                }
            }
            FilledTonalIconButton(
                onClick = onToggleCollapse,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    painterResource(Res.drawable.arrow_back),
                    contentDescription = "收起便当栏",
                    modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = 180f }
                )
            }
            if (showTopControls && showCloseButton) {
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.clear),
                        contentDescription = "关闭",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * 方案 A（左右翼三栏便当）左翼：无外层大矩形，将「作者操作 + 标签 + 元数据 + 画师更多作品」
 * 错开承接高内容量模块，自然填满左翼下方剩余空间。
 */
@Composable
internal fun SpatialFlankingLeftWing(
    scrollState: ScrollState,
    heroBlock: @Composable () -> Unit,
    tagsBlock: @Composable () -> Unit,
    metadataBlock: @Composable () -> Unit,
    artistWorksBlock: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        heroBlock()
        tagsBlock()
        metadataBlock()
        artistWorksBlock()
    }
}

/**
 * 方案 A（左右翼三栏便当）右翼：无外层大矩形，放置轻控制条 + 「多条可滚动评论列表 + 大尺寸相关作品推荐」，
 * 与左翼的「画师更多作品」错开分列，两边都有充裕的展示与呼吸空间。
 */
@Composable
internal fun SpatialFlankingRightWing(
    scrollState: ScrollState,
    showTopControls: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleCollapse: () -> Unit,
    onClose: () -> Unit,
    showCloseButton: Boolean = true,
    commentsBlock: @Composable () -> Unit,
    relatedBlock: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 6.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SpatialFramelessBentoHeader(
            title = "作品详情",
            showTopControls = showTopControls,
            presentationStyle = presentationStyle,
            sidebarSide = sidebarSide,
            onChangeStyle = onChangeStyle,
            onToggleCollapse = onToggleCollapse,
            onClose = onClose,
            showCloseButton = showCloseButton
        )
        commentsBlock()
        relatedBlock()
    }
}

/**
 * 方案 B（画作贴左 + 右侧无外框双栏便当）：
 * 释放右侧全部剩余宽度，左列承载「操作/标签/元数据」，右列承载「评论/画师更多/相关推荐」，
 * 各列独立排版与按需滚动，常规桌面高度下首屏零滚动全览。
 */
@Composable
internal fun SpatialDualColumnRightBento(
    leftColScrollState: ScrollState,
    rightColScrollState: ScrollState,
    showTopControls: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleCollapse: () -> Unit,
    onClose: () -> Unit,
    showCloseButton: Boolean = true,
    multiPageStripBlock: (@Composable () -> Unit)?,
    heroBlock: @Composable () -> Unit,
    tagsBlock: @Composable () -> Unit,
    metadataBlock: @Composable () -> Unit,
    commentsBlock: @Composable () -> Unit,
    artistWorksBlock: @Composable () -> Unit,
    relatedBlock: @Composable () -> Unit,
    relatedFocusBoost: Float = 0f,
    modifier: Modifier = Modifier
) {
    val boost = relatedFocusBoost.coerceIn(0f, 1f)
    val leftWeight = 0.48f - 0.14f * boost
    val rightWeight = 0.52f + 0.14f * boost
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 6.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SpatialFramelessBentoHeader(
            title = "作品详情",
            showTopControls = showTopControls,
            presentationStyle = presentationStyle,
            sidebarSide = sidebarSide,
            onChangeStyle = onChangeStyle,
            onToggleCollapse = onToggleCollapse,
            onClose = onClose,
            showCloseButton = showCloseButton
        )
        if (multiPageStripBlock != null) {
            multiPageStripBlock()
        }
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(leftWeight)
                    .fillMaxHeight()
                    .verticalScroll(leftColScrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                heroBlock()
                tagsBlock()
                metadataBlock()
                artistWorksBlock()
            }
            Column(
                modifier = Modifier
                    .weight(rightWeight)
                    .fillMaxHeight()
                    .verticalScroll(rightColScrollState),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                commentsBlock()
                relatedBlock()
            }
        }
    }
}

/**
 * 方案 B 单栏（常规横图 4:3 / 3:2 或较窄桌面窗口）：
 * 同样去掉外层整块大矩形 Surface，以独立浮卡列直接呈现。
 */
@Composable
internal fun SpatialSingleColumnRightBento(
    scrollState: ScrollState,
    showTopControls: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onToggleCollapse: () -> Unit,
    onClose: () -> Unit,
    showCloseButton: Boolean = true,
    multiPageStripBlock: (@Composable () -> Unit)?,
    heroBlock: @Composable () -> Unit,
    tagsBlock: @Composable () -> Unit,
    commentsBlock: @Composable () -> Unit,
    artistWorksBlock: @Composable () -> Unit,
    relatedBlock: @Composable () -> Unit,
    metadataBlock: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(start = 6.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SpatialFramelessBentoHeader(
            title = "作品详情",
            showTopControls = showTopControls,
            presentationStyle = presentationStyle,
            sidebarSide = sidebarSide,
            onChangeStyle = onChangeStyle,
            onToggleCollapse = onToggleCollapse,
            onClose = onClose,
            showCloseButton = showCloseButton
        )
        if (multiPageStripBlock != null) {
            multiPageStripBlock()
        }
        heroBlock()
        tagsBlock()
        commentsBlock()
        artistWorksBlock()
        relatedBlock()
        metadataBlock()
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * 移动端 / 紧凑画布下通过手势右滑拉出的 X 轴作者与属性抽屉。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialCompactSideDrawer(
    scrollState: ScrollState,
    isFullWidth: Boolean,
    onCollapse: () -> Unit,
    thumbnailHeaderBlock: (@Composable () -> Unit)?,
    heroBlock: @Composable () -> Unit,
    artistWorksBlock: @Composable () -> Unit,
    relatedBlock: @Composable () -> Unit,
    metadataBlock: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val sideShape = if (isFullWidth) {
        androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
    } else {
        androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp)
    }
    Surface(
        shape = sideShape,
        color = colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
        tonalElevation = 5.dp,
        border = if (isFullWidth) null else androidx.compose.foundation.BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "作者与属性",
                    style = typography.titleSmallEmphasized,
                    color = colorScheme.onSurface
                )
                FilledTonalIconButton(
                    onClick = onCollapse,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.arrow_back),
                        contentDescription = "收起侧栏",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            thumbnailHeaderBlock?.invoke()
            heroBlock()
            artistWorksBlock()
            relatedBlock()
            metadataBlock()
            Spacer(Modifier.height(48.dp))
        }
    }
}

/**
 * 底部居中唯一一颗 Material 3 Expressive 浮动收起胶囊。
 */
@Composable
internal fun SpatialUnifiedCollapsePill(
    alpha: Float,
    scale: Float,
    onRestoreToFull: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onRestoreToFull,
        shape = CircleShape,
        color = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.24f)),
        modifier = modifier
            .padding(bottom = 16.dp)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painterResource(Res.drawable.arrow_down),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Text("回到原图", style = typography.labelLarge)
        }
    }
}

/**
 * 空间自适应详情页浮动层控制项：底部居中收起胶囊、宽屏折叠后右侧展开胶囊，以及右上角样式切换/关闭按钮。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BoxScope.SpatialInspectorOverlayControls(
    showUnifiedCollapsePill: Boolean,
    isSideFirstLayout: Boolean,
    isSidePanelCollapsed: Boolean,
    showTopControls: Boolean,
    isPhone: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    viewerSwipeProgress: Float,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onRestoreToFull: () -> Unit,
    onExpandSidePanel: () -> Unit,
    onClose: () -> Unit,
    showCloseButton: Boolean = true
) {
    val collapsePillAlpha by animateFloatAsState(
        targetValue = if (showUnifiedCollapsePill) 1f else 0f,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "collapsePillAlpha"
    )
    val collapsePillScale by animateFloatAsState(
        targetValue = if (showUnifiedCollapsePill) 1f else 0.88f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "collapsePillScale"
    )
    if (collapsePillAlpha > 0.01f) {
        SpatialUnifiedCollapsePill(
            alpha = collapsePillAlpha,
            scale = collapsePillScale,
            onRestoreToFull = onRestoreToFull,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    SpatialLeftSwipeViewerCue(viewerSwipeProgress, Modifier.align(Alignment.CenterEnd))

    if (isSideFirstLayout && isSidePanelCollapsed) {
        Surface(
            onClick = onExpandSidePanel,
            shape = CircleShape,
            color = colorScheme.primaryContainer.copy(alpha = 0.94f),
            contentColor = colorScheme.onPrimaryContainer,
            tonalElevation = 6.dp,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 13.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SpatialDirectionArrowIcon(
                    direction = SpatialChevronDirection.LEFT,
                    size = 15.dp,
                    tint = colorScheme.onPrimaryContainer
                )
                Text(
                    text = "展开详情",
                    style = typography.labelMedium
                )
            }
        }
    }

    if (showTopControls && (!isSideFirstLayout || isSidePanelCollapsed)) {
        PtiloDisableSelection {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DetailStyleSwitcher(
                    presentationStyle = presentationStyle,
                    sidebarSide = sidebarSide,
                    onChangeStyle = onChangeStyle
                )
                if (showCloseButton) {
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.44f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.clear),
                            contentDescription = "关闭",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    } else if (isPhone && showCloseButton && (!isSideFirstLayout || isSidePanelCollapsed)) {
        PtiloDisableSelection {
            FilledTonalIconButton(
                onClick = onClose,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.44f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .size(36.dp)
            ) {
                Icon(
                    painterResource(Res.drawable.clear),
                    contentDescription = "关闭",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
