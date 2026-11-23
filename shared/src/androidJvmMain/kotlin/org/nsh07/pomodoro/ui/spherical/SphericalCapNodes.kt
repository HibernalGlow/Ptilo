package org.nsh07.pomodoro.ui.spherical

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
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
 * 分散式独立液态操作水滴（收藏花饼 / 稍后再看 / 全屏 / 下载）：
 * 不再连成一整根空白长条，而是作为 4 颗独立的液态水滴自然流进左右边缘余隙中。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SphericalDispersedActionDroplet(
    kind: DispersedActionKind,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    palette: SphericalExpressivePalette,
    onBookmark: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onDownload: () -> Unit,
    onOpenViewer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cookieShape = remember { ScallopedCookieShape(lobes = 10, amplitude = 0.06f) }
    val squircleShape = remember { SuperellipseSquircleShape(3.8f) }
    val bmScale by animateFloatAsState(
        targetValue = if (bookmarked) 1.08f else 1f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "droplet_bm_scale"
    )
    val bmRot by animateFloatAsState(
        targetValue = if (bookmarked) 18f else 0f,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "droplet_bm_rot"
    )
    val bmBg by animateColorAsState(
        targetValue = if (bookmarked) palette.roseBright else palette.roseContainer,
        label = "droplet_bm_bg"
    )

    when (kind) {
        DispersedActionKind.BOOKMARK -> {
            Box(
                modifier = modifier
                    .graphicsLayer { scaleX = bmScale; scaleY = bmScale; rotationZ = bmRot }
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
        }
        DispersedActionKind.WATCH_LATER -> {
            Box(
                modifier = modifier
                    .clip(if (isWatchLater) RoundedCornerShape(10.dp, 20.dp, 10.dp, 20.dp) else CircleShape)
                    .background(if (isWatchLater) palette.tealBright else palette.tealContainer)
                    .clickable(onClick = onToggleWatchLater),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                    contentDescription = if (isWatchLater) "已稍后再看" else "稍后再看",
                    tint = if (isWatchLater) palette.tealOn else palette.tealText,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        DispersedActionKind.FULLSCREEN -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(18.dp, 10.dp, 18.dp, 10.dp))
                    .background(palette.skyContainer)
                    .clickable(onClick = onOpenViewer),
                contentAlignment = Alignment.Center
            ) {
                Text("⤢", fontSize = 15.sp, fontWeight = FontWeight.Black, color = palette.skyBright)
            }
        }
        DispersedActionKind.DOWNLOAD -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp, 18.dp, 10.dp, 18.dp))
                    .background(palette.violetContainer)
                    .clickable(onClick = onDownload),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(Res.drawable.download), contentDescription = "下载原图", tint = palette.violetBright, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * 绘制垂直多颗液态水滴之间「藕断丝连」的内凹流体细丝连接桥。
 */
@Composable
private fun VerticalMetaballFilaments(
    podCount: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (podCount < 2) return@Canvas
        val cx = size.width * 0.5f
        val step = size.height / podCount
        val neckHalfW = (size.width * 0.14f).coerceIn(2.5f, 6f)
        val flareHalfW = (size.width * 0.34f).coerceIn(7f, 14f)
        for (i in 0 until podCount - 1) {
            val y1 = step * (i + 0.64f)
            val y2 = step * (i + 1.36f)
            val midY = (y1 + y2) * 0.5f
            val path = Path().apply {
                moveTo(cx - flareHalfW, y1)
                cubicTo(cx - neckHalfW, midY, cx - neckHalfW, midY, cx - flareHalfW, y2)
                lineTo(cx + flareHalfW, y2)
                cubicTo(cx + neckHalfW, midY, cx + neckHalfW, midY, cx + flareHalfW, y1)
                close()
            }
            drawPath(path, color = color)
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
 * 小组件阶梯式画师节点：展开态采用 Material 3 Expressive HorizontalMultiBrowseCarousel 展示多作品。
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
 * 藕断丝连液态标签节点：窄边态拆分为多颗由流体细丝连接的液态胶囊水滴，展开后自动融合为完整 FlowRow 标签云。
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) constraints@{
        val micro = this@constraints.maxWidth < 74.dp || this@constraints.maxHeight < 58.dp
        val expanded = this@constraints.maxWidth >= 165.dp && this@constraints.maxHeight >= 135.dp
        if (micro) {
            val pods = tagPairs.take(3).map { it.first.take(2) }.ifEmpty { listOf("#") }
            Box(modifier = Modifier.fillMaxSize().clickable(onClick = onFocusSelf).padding(vertical = 4.dp)) {
                VerticalMetaballFilaments(
                    podCount = pods.size + 1,
                    color = palette.roseSurface.copy(alpha = 0.90f),
                    modifier = Modifier.fillMaxSize()
                )
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    val podW = (this@constraints.maxWidth - 2.dp).coerceAtLeast(26.dp)
                    Surface(shape = CircleShape, color = palette.roseSurface, contentColor = palette.roseBright, modifier = Modifier.size(width = podW, height = 34.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("#${tagPairs.size}", style = typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp), maxLines = 1)
                        }
                    }
                    pods.forEachIndexed { idx, shortTag ->
                        Surface(
                            shape = if (idx % 2 == 0) CircleShape else RoundedCornerShape(14.dp, 8.dp, 14.dp, 8.dp),
                            color = if (idx == 0) palette.roseContainer else palette.roseSurface,
                            contentColor = if (idx == 0) palette.roseBright else palette.roseText,
                            modifier = Modifier.size(width = podW, height = 40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 3.dp)) {
                                Text(shortTag, style = typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 9.sp), maxLines = 1, overflow = TextOverflow.Clip)
                            }
                        }
                    }
                }
            }
        } else if (this@constraints.maxWidth < 140.dp) {
            Column(
                modifier = Modifier.fillMaxSize().background(palette.roseSurface).padding(horizontal = 8.dp, vertical = 9.dp).verticalScroll(rememberScrollState()),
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
            Column(modifier = Modifier.fillMaxSize().background(palette.roseSurface).padding(horizontal = 8.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
 * 藕断丝连液态相关推荐节点：窄边态拆分为 4 颗由流体细丝连接的多形状液态水滴，展开后融合成 2 列画廊。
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) constraints@{
        val micro = this@constraints.maxWidth < 74.dp || this@constraints.maxHeight < 58.dp
        val expanded = this@constraints.maxWidth >= 165.dp && this@constraints.maxHeight >= 155.dp
        val isVertical = this@constraints.maxHeight > this@constraints.maxWidth * 1.15f

        if (relatedItems.isEmpty()) {
            Box(Modifier.fillMaxSize().background(palette.violetSurface).clickable(onClick = onFocusSelf), contentAlignment = Alignment.Center) {
                Text(if (status == InspectorLoadStatus.Loading) "…" else "✦ 推荐", style = typography.labelSmall, color = palette.violetBright)
            }
        } else if (micro) {
            val pods = relatedItems.take(4)
            Box(modifier = Modifier.fillMaxSize().clickable(onClick = onFocusSelf).padding(vertical = 4.dp)) {
                VerticalMetaballFilaments(
                    podCount = pods.size,
                    color = palette.violetSurface.copy(alpha = 0.90f),
                    modifier = Modifier.fillMaxSize()
                )
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    val podSize = (this@constraints.maxWidth - 2.dp).coerceIn(24.dp, 40.dp)
                    pods.forEachIndexed { idx, item ->
                        val shape = when (idx % 3) { 0 -> CircleShape; 1 -> cloverShape; else -> cookieShape }
                        Box(
                            modifier = Modifier
                                .size(podSize)
                                .clip(shape)
                                .background(palette.violetSurface)
                                .padding(2.dp)
                                .clip(shape)
                        ) {
                            PtiloAsyncImage(url = item.previewUrl, settings = settings, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
        } else if (expanded) {
            Column(modifier = Modifier.fillMaxSize().background(palette.violetSurface).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("相关推荐", style = typography.titleSmall.copy(fontWeight = FontWeight.Black), color = palette.violetText)
                    Text("${relatedItems.size} 作品", style = typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = palette.violetBright)
                }
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Column(modifier = Modifier.fillMaxSize().background(palette.violetSurface).padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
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
            Row(modifier = Modifier.fillMaxSize().background(palette.violetSurface).padding(7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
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
