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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * 纯净满幅主图节点：严格贴合画作纵横比，初始焦点在主图时最大化呈现，拖离焦点时收缩让位。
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
 * 球冠空间内的液态操作按钮节点（收藏花饼 / 稍后再看 / 下载 / 全屏）：
 * 参与空间挤压、边缘形变与自定义换位，小组件式自适应图标/文案密度。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SphericalActionsNode(
    bookmarked: Boolean,
    isWatchLater: Boolean,
    palette: SphericalExpressivePalette,
    onBookmark: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onDownload: () -> Unit,
    onOpenViewer: () -> Unit
) {
    val cookieShape = remember { ScallopedCookieShape(lobes = 10, amplitude = 0.055f) }
    val squircleShape = remember { SuperellipseSquircleShape(4.2f) }
    val bmScale by animateFloatAsState(
        targetValue = if (bookmarked) 1.07f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "inspace_bm_scale"
    )
    val bmRot by animateFloatAsState(
        targetValue = if (bookmarked) 18f else 0f,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "inspace_bm_rot"
    )
    val bmBg by animateColorAsState(
        targetValue = if (bookmarked) palette.roseBright else palette.roseContainer,
        label = "inspace_bm_bg"
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(Color(0xFF131521)).padding(horizontal = 8.dp, vertical = 5.dp)
    ) constraints@{
        val isVertical = this@constraints.maxHeight > this@constraints.maxWidth * 1.2f
        val compactIcons = this@constraints.maxWidth < 210.dp || this@constraints.maxHeight < 42.dp
        val btnSize = if (isVertical) (this@constraints.maxWidth - 8.dp).coerceIn(22.dp, 38.dp) else (this@constraints.maxHeight - 6.dp).coerceIn(26.dp, 38.dp)

        if (isVertical) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                Box(
                    modifier = Modifier.size(btnSize).graphicsLayer { scaleX = bmScale; scaleY = bmScale; rotationZ = bmRot }
                        .clip(if (bookmarked) cookieShape else squircleShape).background(bmBg).clickable(onClick = onBookmark),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border), contentDescription = "收藏", tint = if (bookmarked) palette.roseOn else palette.roseText, modifier = Modifier.size((btnSize * 0.48f).coerceAtLeast(12.dp)).graphicsLayer { rotationZ = -bmRot })
                }
                Surface(onClick = onToggleWatchLater, shape = CircleShape, color = if (isWatchLater) palette.tealBright else palette.tealSurface, contentColor = if (isWatchLater) palette.tealOn else palette.tealText, modifier = Modifier.size(btnSize)) {
                    Box(contentAlignment = Alignment.Center) { Icon(painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border), contentDescription = "稍后再看", modifier = Modifier.size((btnSize * 0.46f).coerceAtLeast(12.dp))) }
                }
                Surface(onClick = onDownload, shape = CircleShape, color = palette.violetContainer, contentColor = palette.violetText, modifier = Modifier.size(btnSize)) {
                    Box(contentAlignment = Alignment.Center) { Icon(painterResource(Res.drawable.download), contentDescription = "下载", modifier = Modifier.size((btnSize * 0.46f).coerceAtLeast(12.dp))) }
                }
                Surface(onClick = onOpenViewer, shape = CircleShape, color = palette.skyContainer, contentColor = palette.skyText, modifier = Modifier.size(btnSize)) {
                    Box(contentAlignment = Alignment.Center) { Text("⤢", fontSize = 12.sp, fontWeight = FontWeight.Black) }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(btnSize).graphicsLayer { scaleX = bmScale; scaleY = bmScale; rotationZ = bmRot }
                            .clip(if (bookmarked) cookieShape else squircleShape).background(bmBg).clickable(onClick = onBookmark),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border), contentDescription = if (bookmarked) "取消收藏" else "收藏", tint = if (bookmarked) palette.roseOn else palette.roseText, modifier = Modifier.size((btnSize * 0.48f).coerceAtLeast(13.dp)).graphicsLayer { rotationZ = -bmRot })
                    }
                    Surface(
                        onClick = onToggleWatchLater,
                        shape = if (isWatchLater) RoundedCornerShape(10.dp, 18.dp, 10.dp, 18.dp) else CircleShape,
                        color = if (isWatchLater) palette.tealBright else palette.tealSurface,
                        contentColor = if (isWatchLater) palette.tealOn else palette.tealText,
                        modifier = Modifier.height(btnSize)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = if (compactIcons) 8.dp else 11.dp)) {
                            Icon(painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border), contentDescription = null, modifier = Modifier.size(14.dp))
                            if (!compactIcons) {
                                Text(if (isWatchLater) "已稍看" else "稍后再看", style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp))
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Surface(onClick = onDownload, shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp, topEnd = 6.dp, bottomEnd = 6.dp), color = palette.violetContainer, contentColor = palette.violetText, modifier = Modifier.size(btnSize)) {
                        Box(contentAlignment = Alignment.Center) { Icon(painterResource(Res.drawable.download), contentDescription = "下载原图", modifier = Modifier.size(15.dp)) }
                    }
                    Surface(onClick = onOpenViewer, shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp), color = palette.skyContainer, contentColor = palette.skyText, modifier = Modifier.size(btnSize)) {
                        Box(contentAlignment = Alignment.Center) { Text("⤢", fontSize = 14.sp, fontWeight = FontWeight.Black) }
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
    onFocusSelf: () -> Unit,
    onSelectPage: (Int) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.skySurface).clickable(onClick = onFocusSelf).padding(6.dp)
    ) constraints@{
        val isVertical = this@constraints.maxHeight > this@constraints.maxWidth * 1.15f
        val ultraSlim = minOf(this@constraints.maxWidth, this@constraints.maxHeight) < 42.dp
        if (ultraSlim) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("${activePageIndex + 1}/${pageUrls.size.coerceAtLeast(1)}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), color = palette.skyBright)
            }
        } else if (isVertical) {
            Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
                pageUrls.take(5).forEachIndexed { idx, url ->
                    val selected = idx == activePageIndex
                    val corner by animateDpAsState(targetValue = if (selected) 8.dp else 18.dp, label = "v_thumb_r_$idx")
                    Box(modifier = Modifier.size((this@constraints.maxWidth - 8.dp).coerceIn(22.dp, 46.dp)).clip(RoundedCornerShape(corner)).background(if (selected) palette.skyBright else palette.skyContainer).padding(if (selected) 2.dp else 0.dp).clip(RoundedCornerShape((corner - 2.dp).coerceAtLeast(5.dp))).clickable { onSelectPage(idx) }) {
                        PtiloAsyncImage(url = url, settings = settings, contentDescription = "第 ${idx + 1} 页", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("${activePageIndex + 1}/${pageUrls.size.coerceAtLeast(1)}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), color = palette.skyBright, modifier = Modifier.padding(horizontal = 4.dp))
                pageUrls.take(4).forEachIndexed { idx, url ->
                    val selected = idx == activePageIndex
                    val corner by animateDpAsState(targetValue = if (selected) 8.dp else 16.dp, label = "h_thumb_r_$idx")
                    Box(modifier = Modifier.size((this@constraints.maxHeight - 8.dp).coerceIn(24.dp, 38.dp)).clip(RoundedCornerShape(corner)).background(if (selected) palette.skyBright else palette.skyContainer).padding(if (selected) 2.dp else 0.dp).clip(RoundedCornerShape((corner - 2.dp).coerceAtLeast(5.dp))).clickable { onSelectPage(idx) }) {
                        PtiloAsyncImage(url = url, settings = settings, contentDescription = "第 ${idx + 1} 页", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

/**
 * 小组件阶梯式画师节点：
 * - Micro（贴边极小）：仅四叶草头像按钮；
 * - Compact（常规条状）：头像 + 画师名 + 主页胶囊；
 * - Expanded（拖向中心获得大面积）：顶部画师信息 + 下方直接展示该画师作品（或关联作品）画廊，点击直达作品！
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SphericalArtistNode(
    illust: IllustSummaryDto,
    relatedItems: List<IllustSummaryDto>,
    settings: PtiloSettings,
    palette: SphericalExpressivePalette,
    onFocusSelf: () -> Unit,
    onOpenArtist: () -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit
) {
    val cloverShape = remember { Clover4LeafShape(0.088f) }
    val carouselWorks = remember(illust.authorId, illust.id, relatedItems) {
        val own = relatedItems.filter { it.authorId == illust.authorId && it.id != illust.id }
        val others = relatedItems.filter { it.authorId != illust.authorId && it.id != illust.id }
        (own + others).distinctBy { it.id }.take(8)
    }
    val ownCount = remember(illust.authorId, illust.id, relatedItems) {
        relatedItems.count { it.authorId == illust.authorId && it.id != illust.id }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(palette.tealSurface)) constraints@{
        val micro = this@constraints.maxWidth < 68.dp || this@constraints.maxHeight < 40.dp
        val expanded = this@constraints.maxHeight >= 112.dp && this@constraints.maxWidth >= 180.dp
        if (micro) {
            Box(modifier = Modifier.fillMaxSize().clickable(onClick = onFocusSelf), contentAlignment = Alignment.Center) {
                val sz = (minOf(this@constraints.maxWidth, this@constraints.maxHeight) - 8.dp).coerceIn(20.dp, 34.dp)
                Box(modifier = Modifier.size(sz).clip(cloverShape).background(palette.tealBright).padding(1.5.dp)) {
                    PtiloAuthorAvatar(avatarUrl = illust.authorAvatarUrl, authorName = illust.authorName, settings = settings, size = sz - 3.dp, shape = cloverShape)
                }
            }
        } else if (expanded) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenArtist),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(42.dp).clip(cloverShape).background(palette.tealBright).padding(2.dp)) {
                        PtiloAuthorAvatar(avatarUrl = illust.authorAvatarUrl, authorName = illust.authorName, settings = settings, size = 38.dp, shape = cloverShape)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(illust.authorName.ifBlank { "画师 #${illust.authorId}" }, style = typography.titleSmall.copy(fontWeight = FontWeight.Black), color = palette.tealText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (ownCount > 0) "UID #${illust.authorId} · $ownCount 同画师 / ${carouselWorks.size} 作品" else "UID #${illust.authorId} · ${carouselWorks.size} 精选作品",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                            color = palette.tealBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(onClick = onOpenArtist, shape = CircleShape, color = palette.tealBright, contentColor = palette.tealOn) {
                        Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("主页", style = typography.labelSmall.copy(fontWeight = FontWeight.Black))
                            Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, modifier = Modifier.size(13.dp))
                        }
                    }
                }
                if (carouselWorks.isNotEmpty()) {
                    val carouselState = rememberCarouselState { carouselWorks.size }
                    val preferredW = (this@constraints.maxWidth * 0.46f).coerceIn(112.dp, 188.dp)
                    HorizontalMultiBrowseCarousel(
                        state = carouselState,
                        preferredItemWidth = preferredW,
                        itemSpacing = 8.dp,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { idx ->
                        val work = carouselWorks[idx]
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .maskClip(RoundedCornerShape(20.dp))
                                .background(palette.tealContainer)
                                .clickable { onSelectRelated(work) }
                        ) {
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
        } else if (this@constraints.maxWidth < 135.dp) {
            Column(modifier = Modifier.fillMaxSize().clickable(onClick = onOpenArtist).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                val sz = (this@constraints.maxWidth - 16.dp).coerceIn(32.dp, 48.dp)
                Box(modifier = Modifier.size(sz).clip(cloverShape).background(palette.tealBright).padding(2.dp)) {
                    PtiloAuthorAvatar(avatarUrl = illust.authorAvatarUrl, authorName = illust.authorName, settings = settings, size = sz - 4.dp, shape = cloverShape)
                }
                Text(illust.authorName.ifBlank { "画师" }, style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), color = palette.tealText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            val slimH = this@constraints.maxHeight < 58.dp
            Row(
                modifier = Modifier.fillMaxSize().clickable(onClick = if (slimH) onFocusSelf else onOpenArtist).padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sz = (this@constraints.maxHeight - 10.dp).coerceIn(26.dp, 44.dp)
                Box(modifier = Modifier.size(sz).clip(cloverShape).background(palette.tealBright).padding(1.5.dp)) {
                    PtiloAuthorAvatar(avatarUrl = illust.authorAvatarUrl, authorName = illust.authorName, settings = settings, size = sz - 3.dp, shape = cloverShape)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(illust.authorName.ifBlank { "画师 #${illust.authorId}" }, style = if (slimH) typography.labelMedium.copy(fontWeight = FontWeight.Black) else typography.titleSmall.copy(fontWeight = FontWeight.Black), color = palette.tealText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!slimH) {
                        Text("UID #${illust.authorId}", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp), color = palette.tealBright, maxLines = 1)
                    }
                }
                Surface(onClick = onOpenArtist, shape = CircleShape, color = palette.tealBright, contentColor = palette.tealOn) {
                    Row(modifier = Modifier.padding(horizontal = if (slimH) 8.dp else 10.dp, vertical = if (slimH) 3.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("主页", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp))
                        Icon(painterResource(Res.drawable.keyboard_arrow_right), contentDescription = null, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

/**
 * 小组件阶梯式作品信息节点：
 * - Micro（贴边极小）：仅 `♥ 6256` 按钮微标；
 * - Compact（中等）：收藏徽标 + 标题；
 * - Expanded（获得大面积）：完整标题、可滚动作品简介、分辨率/页数胶囊与柱状热力图。
 */
@Composable
internal fun SphericalInfoNode(
    illust: IllustSummaryDto,
    caption: String,
    palette: SphericalExpressivePalette,
    onFocusSelf: () -> Unit
) {
    val bars = remember(illust.id, illust.totalBookmarks) { listOf(0.38f, 0.56f, 0.74f, 0.96f, 0.80f, 0.58f) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.cocoaSurface).clickable(onClick = onFocusSelf).padding(horizontal = 10.dp, vertical = 9.dp)
    ) constraints@{
        val micro = this@constraints.maxWidth < 74.dp || this@constraints.maxHeight < 58.dp
        val compact = this@constraints.maxHeight < 120.dp
        if (micro) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Surface(shape = CircleShape, color = palette.cocoaBright, contentColor = palette.cocoaOn) {
                    Text("♥ ${illust.totalBookmarks}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
        } else if (compact) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Surface(shape = CircleShape, color = palette.cocoaBright, contentColor = palette.cocoaOn) {
                        Text("♥ ${illust.totalBookmarks}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                    Text(illust.createDate.take(10), style = typography.labelSmall.copy(fontSize = 9.sp), color = palette.cocoaText.copy(alpha = 0.72f), maxLines = 1)
                }
                Text(illust.title.ifBlank { "#${illust.id}" }, style = typography.labelMedium.copy(fontWeight = FontWeight.Black), color = palette.cocoaText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = palette.cocoaBright, contentColor = palette.cocoaOn) {
                        Text("#${illust.id}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                    Text(
                        text = buildString {
                            if (illust.width > 0 && illust.height > 0) append("${illust.width}×${illust.height} · ")
                            append(illust.createDate.take(10).ifBlank { "${illust.pageCount}P" })
                        },
                        style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        color = palette.cocoaText.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall.copy(fontWeight = FontWeight.Black), color = palette.cocoaText, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (caption.isNotBlank()) {
                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        Text(caption, style = typography.labelSmall, color = palette.cocoaText.copy(alpha = 0.85f))
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.cocoaContainer).padding(horizontal = 9.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(illust.totalBookmarks.toString(), fontSize = 16.sp, fontWeight = FontWeight.Black, color = palette.cocoaBright, lineHeight = 16.sp)
                        Text("收藏 · ${illust.totalViews}", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp), color = palette.cocoaText.copy(alpha = 0.84f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.height(22.dp)) {
                        bars.forEachIndexed { idx, frac ->
                            Box(modifier = Modifier.width(4.dp).fillMaxHeight(frac).clip(CircleShape).background(if (idx >= 3) palette.cocoaBright else palette.cocoaBright.copy(alpha = 0.30f)))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 小组件阶梯式标签节点：
 * - Micro（贴边极小）：仅 `# N` 竖向小组件按钮；
 * - Compact：单列紧凑标签；
 * - Expanded（获得大面积）：完整 Expressive FlowRow，自动展示标签译名（如有）与邻居挤压动效。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SphericalTagsNode(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    palette: SphericalExpressivePalette,
    onFocusSelf: () -> Unit,
    onTagClick: (String) -> Unit
) {
    val tagPairs = remember(illust.id, detailTags) {
        if (detailTags.isNotEmpty()) detailTags.distinctBy { it.name }.take(12).map { it.name to it.translatedName.orEmpty() }
        else illust.tags.distinct().take(12).map { it to "" }
    }
    var selectedIdx by remember(illust.id) { mutableIntStateOf(0) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.roseSurface).padding(horizontal = 8.dp, vertical = 9.dp)
    ) constraints@{
        val micro = this@constraints.maxWidth < 68.dp || this@constraints.maxHeight < 58.dp
        val expanded = this@constraints.maxWidth >= 165.dp && this@constraints.maxHeight >= 135.dp
        if (micro) {
            Column(
                modifier = Modifier.fillMaxSize().clickable(onClick = onFocusSelf),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
            ) {
                Surface(shape = CircleShape, color = palette.roseContainer, contentColor = palette.roseBright) {
                    Text("#${tagPairs.size}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                }
                if (this@constraints.maxHeight > 110.dp) {
                    tagPairs.take(3).forEachIndexed { idx, _ ->
                        Box(modifier = Modifier.width(10.dp).height(if (idx == 0) 18.dp else 10.dp).clip(CircleShape).background(if (idx == 0) palette.roseBright else palette.roseContainer))
                    }
                }
            }
        } else if (this@constraints.maxWidth < 140.dp) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
            ) {
                Text("TAGS · ${tagPairs.size}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 9.sp), color = palette.roseBright)
                tagPairs.forEachIndexed { idx, (tag, _) ->
                    val selected = idx == selectedIdx
                    Surface(
                        onClick = { if (selected) onTagClick(tag) else selectedIdx = idx },
                        shape = RoundedCornerShape(if (selected) 10.dp else 18.dp),
                        color = if (selected) palette.roseBright else palette.roseContainer,
                        contentColor = if (selected) palette.roseOn else palette.roseText,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("#$tag", style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp))
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TAGS", style = typography.labelSmall.copy(fontWeight = FontWeight.Black), color = palette.roseBright)
                    Text("${tagPairs.size} 项", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.roseText.copy(alpha = 0.78f))
                }
                FlowRow(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tagPairs.forEachIndexed { idx, (tag, translated) ->
                        val selected = idx == selectedIdx
                        val nudgeX by animateDpAsState(targetValue = when { idx == selectedIdx - 1 -> (-2).dp; idx == selectedIdx + 1 -> 2.dp; else -> 0.dp }, label = "tag_nudge_$idx")
                        val corner by animateDpAsState(targetValue = if (selected) 10.dp else 18.dp, label = "tag_r_$idx")
                        val labelText = if (expanded && translated.isNotBlank() && translated != tag) "#$tag · $translated" else "#$tag"
                        Surface(
                            onClick = { if (selected) onTagClick(tag) else selectedIdx = idx },
                            shape = RoundedCornerShape(corner),
                            color = if (selected) palette.roseBright else palette.roseContainer,
                            contentColor = if (selected) palette.roseOn else palette.roseText,
                            modifier = Modifier.offset(x = nudgeX)
                        ) {
                            Text(labelText, style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = if (selected) 11.dp else 8.dp, vertical = 5.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 小组件阶梯式相关推荐节点：
 * - Micro（贴边极小）：3-4 个微缩多形状圆点按钮；
 * - Compact：单列或单行多形状缩略图；
 * - Expanded（拖向中心获得大面积）：2 列丰富网格画廊，展示作品多形状封面、标题与收藏数！
 */
@Composable
internal fun SphericalRelatedNode(
    relatedItems: List<IllustSummaryDto>,
    status: InspectorLoadStatus,
    settings: PtiloSettings,
    palette: SphericalExpressivePalette,
    onFocusSelf: () -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit
) {
    val cloverShape = remember { Clover4LeafShape(0.088f) }
    val cookieShape = remember { ScallopedCookieShape(lobes = 10, amplitude = 0.055f) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.violetSurface).padding(7.dp)
    ) constraints@{
        val micro = this@constraints.maxWidth < 68.dp || this@constraints.maxHeight < 58.dp
        val expanded = this@constraints.maxWidth >= 165.dp && this@constraints.maxHeight >= 155.dp
        val isVertical = this@constraints.maxHeight > this@constraints.maxWidth * 1.15f

        if (relatedItems.isEmpty()) {
            Box(Modifier.fillMaxSize().clickable(onClick = onFocusSelf), contentAlignment = Alignment.Center) {
                Text(if (status == InspectorLoadStatus.Loading) "…" else "✦ 推荐", style = typography.labelSmall, color = palette.violetBright)
            }
        } else if (micro) {
            Column(
                modifier = Modifier.fillMaxSize().clickable(onClick = onFocusSelf),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                val dotSize = (minOf(this@constraints.maxWidth, this@constraints.maxHeight) - 10.dp).coerceIn(18.dp, 32.dp)
                relatedItems.take(if (this@constraints.maxHeight > 120.dp) 4 else 1).forEachIndexed { idx, item ->
                    val shape = when (idx % 3) { 0 -> CircleShape; 1 -> cloverShape; else -> cookieShape }
                    Box(modifier = Modifier.size(dotSize).clip(shape).background(palette.violetContainer)) {
                        PtiloAsyncImage(url = item.previewUrl, settings = settings, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        } else if (expanded) {
            Column(modifier = Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("相关推荐", style = typography.titleSmall.copy(fontWeight = FontWeight.Black), color = palette.violetText)
                    Text("${relatedItems.size} 作品", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.violetBright)
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    relatedItems.take(6).chunked(2).forEachIndexed { rowIdx, pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEachIndexed { colIdx, item ->
                                val idx = rowIdx * 2 + colIdx
                                val shape = when (idx % 3) { 0 -> RoundedCornerShape(22.dp); 1 -> cloverShape; else -> cookieShape }
                                Column(
                                    modifier = Modifier.weight(1f).clickable { onSelectRelated(item) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(palette.violetContainer)) {
                                        PtiloAsyncImage(url = item.previewUrl, settings = settings, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    Text(item.title.ifBlank { item.authorName }, style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp), color = palette.violetText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else if (isVertical) {
            Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
                val itemSize = (this@constraints.maxWidth - 12.dp).coerceIn(40.dp, 76.dp)
                val maxItems = ((this@constraints.maxHeight.value - 20f) / (itemSize.value + 10f)).toInt().coerceIn(2, 4)
                relatedItems.take(maxItems).forEachIndexed { idx, item ->
                    val shape = when (idx % 3) { 0 -> CircleShape; 1 -> cloverShape; else -> cookieShape }
                    Box(modifier = Modifier.size(itemSize).clip(shape).background(palette.violetContainer).clickable { onSelectRelated(item) }) {
                        PtiloAsyncImage(url = item.previewUrl, settings = settings, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                relatedItems.take(3).forEachIndexed { idx, item ->
                    val shape = when (idx) { 0 -> CircleShape; 1 -> cloverShape; else -> cookieShape }
                    Box(modifier = Modifier.weight(1f).aspectRatio(1f).clip(shape).background(palette.violetContainer).clickable { onSelectRelated(item) }) {
                        PtiloAsyncImage(url = item.previewUrl, settings = settings, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

/**
 * 小组件阶梯式评论节点：
 * - Micro（被挤到边缘极小）：退化为一个简洁的 `💬 16` 小组件按钮（点击即拉向中心展开）；
 * - Compact：计数徽标 + 首条评论预览；
 * - Expanded（拖向中心获得大面积）：完整可滚动评论列表（最多 4 行正文）+ 顶部快捷入口。
 */
@Composable
internal fun SphericalCommentsNode(
    comments: List<IllustCommentDto>,
    status: InspectorLoadStatus,
    palette: SphericalExpressivePalette,
    onFocusSelf: () -> Unit,
    onOpenFullComments: (Long?) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(Color(0xFF1B1829)).padding(horizontal = 10.dp, vertical = 9.dp)
    ) constraints@{
        val micro = this@constraints.maxWidth < 74.dp || this@constraints.maxHeight < 58.dp
        val compact = this@constraints.maxHeight < 118.dp
        if (micro) {
            Box(Modifier.fillMaxSize().clickable(onClick = onFocusSelf), contentAlignment = Alignment.Center) {
                Surface(shape = CircleShape, color = palette.violetContainer, contentColor = palette.violetBright) {
                    Text("💬 ${comments.size}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
        } else if (compact) {
            Column(modifier = Modifier.fillMaxSize().clickable(onClick = onFocusSelf), verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = palette.violetContainer, contentColor = palette.violetBright) {
                        Text("评 ${comments.size}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                    Text("展开 →", style = typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = palette.violetText.copy(alpha = 0.72f))
                }
                Text(
                    text = comments.firstOrNull()?.comment ?: if (status == InspectorLoadStatus.Loading) "加载中..." else "暂无评论",
                    style = typography.labelSmall,
                    color = palette.violetText.copy(alpha = 0.86f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth().clickable { onOpenFullComments(null) }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("评论 · ${comments.size}", style = typography.labelMedium.copy(fontWeight = FontWeight.Black), color = palette.violetBright)
                    Surface(shape = CircleShape, color = palette.violetContainer, contentColor = palette.violetText) {
                        Text("全部 / 发言 →", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                if (comments.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth().clickable { onOpenFullComments(null) }, contentAlignment = Alignment.Center) {
                        Text(if (status == InspectorLoadStatus.Loading) "加载评论中..." else "暂无评论，点击发表", style = typography.labelSmall, color = palette.violetText.copy(alpha = 0.72f))
                    }
                } else {
                    Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        comments.take(10).forEachIndexed { idx, c ->
                            val bg = if (idx % 2 == 0) palette.violetSurface else palette.skySurface
                            val fg = if (idx % 2 == 0) palette.violetText else palette.skyText
                            Surface(onClick = { onOpenFullComments(c.id) }, shape = RoundedCornerShape(16.dp), color = bg, contentColor = fg, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(c.userName.ifBlank { "用户" }, style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), color = if (idx % 2 == 0) palette.violetBright else palette.skyBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(c.comment, style = typography.labelSmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
