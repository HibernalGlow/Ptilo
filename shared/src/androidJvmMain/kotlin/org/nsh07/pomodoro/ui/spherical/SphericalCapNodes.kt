package org.nsh07.pomodoro.ui.spherical

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.InspectorLoadStatus
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right

/**
 * Wear OS Material 3 Expressive 多色调色板（在暗色画布上与 Tomato 动态配色和谐共存）。
 */
internal data class SphericalExpressivePalette(
    val heroBg: Color,
    val violetSurface: Color,
    val violetContainer: Color,
    val violetBright: Color,
    val violetOn: Color,
    val violetText: Color,
    val tealSurface: Color,
    val tealContainer: Color,
    val tealBright: Color,
    val tealOn: Color,
    val tealText: Color,
    val cocoaSurface: Color,
    val cocoaContainer: Color,
    val cocoaBright: Color,
    val cocoaOn: Color,
    val cocoaText: Color,
    val skySurface: Color,
    val skyContainer: Color,
    val skyBright: Color,
    val skyOn: Color,
    val skyText: Color,
    val roseSurface: Color,
    val roseContainer: Color,
    val roseBright: Color,
    val roseOn: Color,
    val roseText: Color,
    val limeBright: Color,
    val limeOn: Color
)

@Composable
internal fun rememberSphericalExpressivePalette(): SphericalExpressivePalette = remember(colorScheme.primary) {
    SphericalExpressivePalette(
        heroBg = Color(0xFF0A0B12),
        violetSurface = Color(0xFF2B1E3D),
        violetContainer = Color(0xFF493168),
        violetBright = Color(0xFFD9C2FF),
        violetOn = Color(0xFF1F0F38),
        violetText = Color(0xFFF2E8FF),
        tealSurface = Color(0xFF0E3431),
        tealContainer = Color(0xFF17544F),
        tealBright = Color(0xFF8CEAD8),
        tealOn = Color(0xFF042825),
        tealText = Color(0xFFDDFBF4),
        cocoaSurface = Color(0xFF3B281B),
        cocoaContainer = Color(0xFF583B27),
        cocoaBright = Color(0xFFFFB899),
        cocoaOn = Color(0xFF361708),
        cocoaText = Color(0xFFFFE9DF),
        skySurface = Color(0xFF1A2B3D),
        skyContainer = Color(0xFF28425E),
        skyBright = Color(0xFFA8DBFF),
        skyOn = Color(0xFF09243B),
        skyText = Color(0xFFE2F2FF),
        roseSurface = Color(0xFF3C1D33),
        roseContainer = Color(0xFF5E2B4F),
        roseBright = Color(0xFFFBB4E3),
        roseOn = Color(0xFF3E0B2E),
        roseText = Color(0xFFFFE4F5),
        limeBright = Color(0xFFDCE686),
        limeOn = Color(0xFF232806)
    )
}

/**
 * 纯净满幅主图节点：严格匹配画作纵横比，无底部按钮占高、无两侧黑边。
 */
@Composable
internal fun SphericalArtworkNode(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    palette: SphericalExpressivePalette,
    isCentered: Boolean,
    onCenterSelf: () -> Unit,
    onOpenViewer: () -> Unit
) {
    val activeUrl = pageUrls.getOrElse(activePageIndex) { illust.previewUrl }.ifBlank { illust.previewUrl }
    val totalPages = maxOf(pageUrls.size, illust.pageCount, 1)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.heroBg)
            .clickable { if (isCentered) onOpenViewer() else onCenterSelf() },
        contentAlignment = Alignment.Center
    ) {
        PtiloAsyncImage(
            url = activeUrl,
            settings = settings,
            contentDescription = illust.title,
            contentScale = ContentScale.Fit,
            placeholderUrl = if (activePageIndex == 0) illust.previewUrl else null,
            backgroundColor = Color.Transparent,
            modifier = Modifier.fillMaxSize()
        )
        if (totalPages > 1) {
            Surface(
                shape = CircleShape,
                color = Color(0xB80C0A12),
                contentColor = Color(0xFFF4EEFF),
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            ) {
                Text(
                    text = "P${activePageIndex + 1}/$totalPages",
                    style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/**
 * 独立浮动 Wear OS M3E 操作岛：收藏（10 瓣花饼形变）、稍后再看、下载、全屏，
 * 悬浮于球冠画布之上且支持自由拖拽停靠，不占据主图内部布局。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SphericalFloatingActionDock(
    bookmarked: Boolean,
    isWatchLater: Boolean,
    palette: SphericalExpressivePalette,
    onBookmark: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onDownload: () -> Unit,
    onOpenViewer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cookieShape = remember { ScallopedCookieShape(lobes = 10, amplitude = 0.055f) }
    val squircleShape = remember { SuperellipseSquircleShape(4.2f) }
    val bmScale by animateFloatAsState(
        targetValue = if (bookmarked) 1.07f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "floating_bm_scale"
    )
    val bmRot by animateFloatAsState(
        targetValue = if (bookmarked) 18f else 0f,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "floating_bm_rot"
    )
    val bmBg by animateColorAsState(
        targetValue = if (bookmarked) palette.roseBright else palette.roseContainer,
        label = "floating_bm_bg"
    )

    Surface(
        shape = CircleShape,
        color = Color(0xDF10121C),
        shadowElevation = 10.dp,
        modifier = modifier.shadow(10.dp, CircleShape, clip = false)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer {
                        scaleX = bmScale
                        scaleY = bmScale
                        rotationZ = bmRot
                    }
                    .clip(if (bookmarked) cookieShape else squircleShape)
                    .background(bmBg)
                    .clickable(onClick = onBookmark),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                    contentDescription = if (bookmarked) "取消收藏" else "收藏",
                    tint = if (bookmarked) palette.roseOn else palette.roseText,
                    modifier = Modifier.size(17.dp).graphicsLayer { rotationZ = -bmRot }
                )
            }

            Surface(
                onClick = onToggleWatchLater,
                shape = if (isWatchLater) RoundedCornerShape(10.dp, 20.dp, 10.dp, 20.dp) else CircleShape,
                color = if (isWatchLater) palette.tealBright else palette.tealSurface,
                contentColor = if (isWatchLater) palette.tealOn else palette.tealText,
                modifier = Modifier.height(34.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Icon(
                        painter = painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isWatchLater) "已稍看" else "稍后再看",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Surface(
                    onClick = onDownload,
                    shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                    color = palette.violetContainer,
                    contentColor = palette.violetText,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(Res.drawable.download), contentDescription = "下载原图", modifier = Modifier.size(15.dp))
                    }
                }
                Surface(
                    onClick = onOpenViewer,
                    shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp),
                    color = palette.skyContainer,
                    contentColor = palette.skyText,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("⤢", fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SphericalThumbnailsNode(
    pageUrls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    palette: SphericalExpressivePalette,
    onSelectPage: (Int) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.skySurface).padding(6.dp)
    ) constraints@{
        val isVertical = maxHeight > maxWidth * 1.15f
        if (isVertical) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                Text(
                    text = "${activePageIndex + 1}/${pageUrls.size.coerceAtLeast(1)}",
                    style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                    color = palette.skyBright
                )
                pageUrls.take(5).forEachIndexed { idx, url ->
                    val selected = idx == activePageIndex
                    val corner by animateDpAsState(targetValue = if (selected) 10.dp else 20.dp, label = "v_thumb_r_$idx")
                    Box(
                        modifier = Modifier
                            .size(minOf(this@constraints.maxWidth - 10.dp, 46.dp).coerceAtLeast(28.dp))
                            .clip(RoundedCornerShape(corner))
                            .background(if (selected) palette.skyBright else palette.skyContainer)
                            .padding(if (selected) 2.dp else 0.dp)
                            .clip(RoundedCornerShape((corner - 2.dp).coerceAtLeast(6.dp)))
                            .clickable { onSelectPage(idx) }
                    ) {
                        PtiloAsyncImage(
                            url = url,
                            settings = settings,
                            contentDescription = "第 ${idx + 1} 页",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier.size(34.dp).clip(CircleShape).background(palette.skyContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${activePageIndex + 1}/${pageUrls.size.coerceAtLeast(1)}",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                        color = palette.skyBright
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pageUrls.take(4).forEachIndexed { idx, url ->
                        val selected = idx == activePageIndex
                        val corner by animateDpAsState(targetValue = if (selected) 10.dp else 20.dp, label = "h_thumb_r_$idx")
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(corner))
                                .background(if (selected) palette.skyBright else palette.skyContainer)
                                .padding(if (selected) 2.dp else 0.dp)
                                .clip(RoundedCornerShape((corner - 2.dp).coerceAtLeast(6.dp)))
                                .clickable { onSelectPage(idx) }
                        ) {
                            PtiloAsyncImage(
                                url = url,
                                settings = settings,
                                contentDescription = "第 ${idx + 1} 页",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 响应式画师节点：宽槽位呈现 Wear OS Split-Capsule，窄竖槽位呈现四叶草头像竖向胶囊。
 */
@Composable
internal fun SphericalArtistNode(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    palette: SphericalExpressivePalette,
    onOpenArtist: () -> Unit
) {
    val cloverShape = remember { Clover4LeafShape(0.088f) }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) constraints@{
        if (maxWidth < 135.dp) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.tealSurface)
                    .clickable(onClick = onOpenArtist)
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                val avatarSize = (this@constraints.maxWidth - 16.dp).coerceIn(34.dp, 54.dp)
                Box(
                    modifier = Modifier.size(avatarSize).clip(cloverShape).background(palette.tealBright).padding(2.dp)
                ) {
                    PtiloAuthorAvatar(
                        avatarUrl = illust.authorAvatarUrl,
                        authorName = illust.authorName,
                        settings = settings,
                        size = avatarSize - 4.dp,
                        shape = cloverShape
                    )
                }
                Text(
                    text = illust.authorName.ifBlank { "画师" },
                    style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                    color = palette.tealText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = CircleShape,
                    color = palette.tealBright,
                    contentColor = palette.tealOn
                ) {
                    Text(
                        text = "主页",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize().background(palette.tealSurface).clickable(onClick = onOpenArtist).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val avatarSize = (this@constraints.maxHeight - 14.dp).coerceIn(34.dp, 46.dp)
                Box(
                    modifier = Modifier.size(avatarSize).clip(cloverShape).background(palette.tealBright).padding(2.dp)
                ) {
                    PtiloAuthorAvatar(
                        avatarUrl = illust.authorAvatarUrl,
                        authorName = illust.authorName,
                        settings = settings,
                        size = avatarSize - 4.dp,
                        shape = cloverShape
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                        style = typography.titleSmall.copy(fontWeight = FontWeight.Black),
                        color = palette.tealText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "UID #${illust.authorId}",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = palette.tealBright,
                        maxLines = 1
                    )
                }
                Surface(
                    onClick = onOpenArtist,
                    shape = CircleShape,
                    color = palette.tealBright,
                    contentColor = palette.tealOn
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("主页", style = typography.labelSmall.copy(fontWeight = FontWeight.Black))
                        Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SphericalInfoNode(
    illust: IllustSummaryDto,
    caption: String,
    palette: SphericalExpressivePalette,
    onCenterOrExpand: () -> Unit
) {
    var expanded by remember(illust.id) { mutableStateOf(false) }
    val bars = remember(illust.id, illust.totalBookmarks) {
        listOf(0.38f, 0.56f, 0.74f, 0.96f, 0.80f, 0.58f)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.cocoaSurface)
            .clickable {
                expanded = !expanded
                onCenterOrExpand()
            }
            .padding(10.dp)
    ) constraints@{
        if (maxWidth < 125.dp) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                Surface(shape = CircleShape, color = palette.cocoaBright, contentColor = palette.cocoaOn) {
                    Text(
                        text = "${illust.totalBookmarks}",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = illust.title.ifBlank { "无题" },
                    style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 11.sp),
                    color = palette.cocoaText,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.height(26.dp)
                ) {
                    bars.take(5).forEachIndexed { idx, frac ->
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .fillMaxHeight(frac)
                                .clip(CircleShape)
                                .background(if (idx >= 2) palette.cocoaBright else palette.cocoaBright.copy(alpha = 0.30f))
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = palette.cocoaBright, contentColor = palette.cocoaOn) {
                        Text(
                            text = "#${illust.id}",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = illust.createDate.take(10).ifBlank { "${illust.pageCount}P" },
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = palette.cocoaText.copy(alpha = 0.75f)
                    )
                }

                Text(
                    text = illust.title.ifBlank { "无题" },
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Black),
                    color = palette.cocoaText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (caption.isNotBlank() && this@constraints.maxHeight > 125.dp) {
                    Text(
                        text = caption,
                        style = typography.labelSmall,
                        color = palette.cocoaText.copy(alpha = 0.82f),
                        maxLines = if (expanded) 4 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.cocoaContainer)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = illust.totalBookmarks.toString(),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = palette.cocoaBright,
                            lineHeight = 16.sp
                        )
                        Text(
                            text = "收藏 · ${illust.totalViews}",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                            color = palette.cocoaText.copy(alpha = 0.84f)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.height(22.dp)
                    ) {
                        bars.forEachIndexed { idx, frac ->
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight(frac)
                                    .clip(CircleShape)
                                    .background(if (idx >= 3) palette.cocoaBright else palette.cocoaBright.copy(alpha = 0.30f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SphericalTagsNode(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    palette: SphericalExpressivePalette,
    onTagClick: (String) -> Unit
) {
    val tags = remember(illust.id, detailTags) {
        if (detailTags.isNotEmpty()) detailTags.map { it.name }.distinct().take(8)
        else illust.tags.distinct().take(8)
    }
    var selectedIdx by remember(illust.id) { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.roseSurface).padding(8.dp)
    ) {
        val isNarrow = maxWidth < 130.dp
        if (isNarrow) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                Text("TAGS", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 9.sp), color = palette.roseBright)
                tags.forEachIndexed { idx, tag ->
                    val selected = idx == selectedIdx
                    val corner by animateDpAsState(targetValue = if (selected) 10.dp else 18.dp, label = "v_tag_r_$idx")
                    Surface(
                        onClick = { if (selected) onTagClick(tag) else selectedIdx = idx },
                        shape = RoundedCornerShape(corner),
                        color = if (selected) palette.roseBright else palette.roseContainer,
                        contentColor = if (selected) palette.roseOn else palette.roseText,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "#$tag",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("TAGS", style = typography.labelSmall.copy(fontWeight = FontWeight.Black), color = palette.roseBright)
                    Text("${tags.size} 项", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.roseText.copy(alpha = 0.78f))
                }
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    tags.forEachIndexed { idx, tag ->
                        val selected = idx == selectedIdx
                        val nudgeX by animateDpAsState(
                            targetValue = when {
                                idx == selectedIdx - 1 -> (-2).dp
                                idx == selectedIdx + 1 -> 2.dp
                                else -> 0.dp
                            },
                            label = "tag_nudge_$idx"
                        )
                        val corner by animateDpAsState(targetValue = if (selected) 10.dp else 18.dp, label = "tag_r_$idx")
                        Surface(
                            onClick = { if (selected) onTagClick(tag) else selectedIdx = idx },
                            shape = RoundedCornerShape(corner),
                            color = if (selected) palette.roseBright else palette.roseContainer,
                            contentColor = if (selected) palette.roseOn else palette.roseText,
                            modifier = Modifier.offset(x = nudgeX)
                        ) {
                            Text(
                                text = "#$tag",
                                style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = if (selected) 10.dp else 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SphericalRelatedNode(
    relatedItems: List<IllustSummaryDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    palette: SphericalExpressivePalette,
    onSelectRelated: (IllustSummaryDto) -> Unit
) {
    val cloverShape = remember { Clover4LeafShape(0.088f) }
    val cookieShape = remember { ScallopedCookieShape(lobes = 10, amplitude = 0.055f) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.violetSurface).padding(8.dp)
    ) constraints@{
        val isVertical = maxHeight > maxWidth * 1.15f
        if (relatedItems.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (status == InspectorLoadStatus.Loading) "加载中" else "推荐",
                    style = typography.labelSmall,
                    color = palette.violetText.copy(alpha = 0.72f)
                )
            }
        } else if (isVertical) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                val itemSize = (this@constraints.maxWidth - 10.dp).coerceIn(38.dp, 68.dp)
                val maxItems = ((this@constraints.maxHeight.value - 24f) / (itemSize.value + 10f)).toInt().coerceIn(2, 4)
                relatedItems.take(maxItems).forEachIndexed { idx, item ->
                    val shape = when (idx % 3) {
                        0 -> CircleShape
                        1 -> cloverShape
                        else -> cookieShape
                    }
                    Box(
                        modifier = Modifier
                            .size(itemSize)
                            .clip(shape)
                            .background(palette.violetContainer)
                            .clickable { onSelectRelated(item) }
                    ) {
                        PtiloAsyncImage(
                            url = item.previewUrl,
                            settings = settings,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("相关推荐", style = typography.labelMedium.copy(fontWeight = FontWeight.Black), color = palette.violetText)
                    Text("${relatedItems.size}", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.violetBright)
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    relatedItems.take(3).forEachIndexed { idx, item ->
                        val shape = when (idx) {
                            0 -> CircleShape
                            1 -> cloverShape
                            else -> cookieShape
                        }
                        Column(
                            modifier = Modifier.weight(1f).clickable { onSelectRelated(item) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(shape)
                                    .background(palette.violetContainer)
                            ) {
                                PtiloAsyncImage(
                                    url = item.previewUrl,
                                    settings = settings,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = item.authorName.ifBlank { item.title.ifBlank { "#${item.id}" } },
                                style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
                                color = palette.violetText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SphericalCommentsNode(
    comments: List<IllustCommentDto>,
    status: InspectorLoadStatus,
    palette: SphericalExpressivePalette,
    onOpenFullComments: (Long?) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(Color(0xFF1B1829)).padding(9.dp)
    ) {
        val isNarrow = maxWidth < 125.dp
        if (isNarrow) {
            Column(
                modifier = Modifier.fillMaxSize().clickable { onOpenFullComments(null) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                Surface(shape = CircleShape, color = palette.violetContainer, contentColor = palette.violetBright) {
                    Text(
                        text = "评 ${comments.size}",
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                comments.take(3).forEachIndexed { idx, c ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (idx % 2 == 0) palette.violetSurface else palette.skySurface,
                        contentColor = if (idx % 2 == 0) palette.violetText else palette.skyText,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = c.comment,
                            style = typography.labelSmall.copy(fontSize = 10.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenFullComments(null) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("评论 · ${comments.size}", style = typography.labelMedium.copy(fontWeight = FontWeight.Black), color = palette.violetBright)
                    Text("全部 →", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.violetText.copy(alpha = 0.8f))
                }

                if (comments.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth().clickable { onOpenFullComments(null) }, contentAlignment = Alignment.Center) {
                        Text(
                            text = if (status == InspectorLoadStatus.Loading) "加载评论中..." else "暂无评论，点击发表",
                            style = typography.labelSmall,
                            color = palette.violetText.copy(alpha = 0.72f)
                        )
                    }
                } else {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        comments.take(6).forEachIndexed { idx, c ->
                            val bg = if (idx % 2 == 0) palette.violetSurface else palette.skySurface
                            val fg = if (idx % 2 == 0) palette.violetText else palette.skyText
                            Surface(
                                onClick = { onOpenFullComments(c.id) },
                                shape = RoundedCornerShape(15.dp),
                                color = bg,
                                contentColor = fg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = c.userName.ifBlank { "用户" },
                                        style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                                        color = if (idx % 2 == 0) palette.violetBright else palette.skyBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = c.comment,
                                        style = typography.labelSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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
