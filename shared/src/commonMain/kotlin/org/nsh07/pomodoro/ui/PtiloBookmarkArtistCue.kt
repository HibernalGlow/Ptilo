package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.keyboard_arrow_right
import kotlin.math.roundToInt

internal const val BOOKMARK_ARTIST_CUE_DURATION_MS: Long = 3_200L
internal const val BOOKMARK_ARTIST_CUE_HOVER_GRACE_MS: Long = 800L
private const val BOOKMARK_ARTIST_CUE_EXIT_MS: Long = 220L

internal enum class BookmarkArtistCuePlacement {
    /** 贴合收藏按钮左侧就地展开（瀑布流/信息流/横排详情栏），左侧空间不足时自动翻到上方。 */
    START_ATTACHED,
    /** 在收藏按钮正上方弹性浮现（大图查看器底部栏/竖排留白操作区），顶部空间不足时自动翻到下方。 */
    ABOVE_CENTER
}

internal data class ActiveBookmarkArtistCue(
    val sourceKey: String,
    val illustId: Long,
    val token: Long
)

/**
 * 全局单一活跃「收藏后画师快跳胶囊」协调器：
 * 保证同一时刻屏幕上最多仅有一枚展开胶囊，连续收藏多张作品时自动收回前一枚。
 */
internal object PtiloBookmarkArtistCueStore {
    private var nextToken: Long = 1L
    private val _activeCue = MutableStateFlow<ActiveBookmarkArtistCue?>(null)
    val activeCue: StateFlow<ActiveBookmarkArtistCue?> = _activeCue.asStateFlow()

    fun show(sourceKey: String, illustId: Long) {
        val token = nextToken++
        _activeCue.value = ActiveBookmarkArtistCue(
            sourceKey = sourceKey,
            illustId = illustId,
            token = token
        )
    }

    fun dismiss(sourceKey: String? = null) {
        val current = _activeCue.value ?: return
        if (sourceKey == null || current.sourceKey == sourceKey) {
            _activeCue.value = null
        }
    }

    fun isActive(sourceKey: String, illustId: Long): Boolean {
        val current = _activeCue.value ?: return false
        return current.sourceKey == sourceKey && current.illustId == illustId
    }
}

internal fun shouldTriggerBookmarkArtistCue(
    wasBookmarked: Boolean,
    nowBookmarked: Boolean,
    hasArtistTarget: Boolean
): Boolean = !wasBookmarked && nowBookmarked && hasArtistTarget

internal fun resolveBookmarkArtistPlacement(
    anchorBounds: IntRect,
    popupSize: IntSize,
    windowSize: IntSize,
    preferredPlacement: BookmarkArtistCuePlacement,
    gapPx: Int,
    marginPx: Int
): IntOffset {
    val maxX = (windowSize.width - popupSize.width - marginPx).coerceAtLeast(marginPx)
    val maxY = (windowSize.height - popupSize.height - marginPx).coerceAtLeast(marginPx)

    val rawOffset = when (preferredPlacement) {
        BookmarkArtistCuePlacement.START_ATTACHED -> {
            val leftX = anchorBounds.left - popupSize.width - gapPx
            if (leftX >= marginPx) {
                val centeredY = anchorBounds.top + (anchorBounds.height - popupSize.height) / 2
                IntOffset(leftX, centeredY)
            } else {
                // 左侧空间不足（如最左列极窄卡片）自动翻到收藏按钮正上方
                val centeredX = anchorBounds.left + (anchorBounds.width - popupSize.width) / 2
                val aboveY = anchorBounds.top - popupSize.height - gapPx
                val fallbackY = if (aboveY >= marginPx) aboveY else anchorBounds.bottom + gapPx
                IntOffset(centeredX, fallbackY)
            }
        }
        BookmarkArtistCuePlacement.ABOVE_CENTER -> {
            val centeredX = anchorBounds.left + (anchorBounds.width - popupSize.width) / 2
            val aboveY = anchorBounds.top - popupSize.height - gapPx
            val y = if (aboveY >= marginPx) aboveY else anchorBounds.bottom + gapPx
            IntOffset(centeredX, y)
        }
    }

    return IntOffset(
        x = rawOffset.x.coerceIn(marginPx, maxX),
        y = rawOffset.y.coerceIn(marginPx, maxY)
    )
}

/**
 * 收藏按钮连体画师快跳锚点：
 * - 不改变收藏按钮自身尺寸与占位，杜绝瀑布流重排与旁侧按钮偏移误触；
 * - 仅在用户主动「未收藏 → 已收藏」时触发心形弹性缩放、触觉反馈与画师快跳胶囊；
 * - 3.2 秒自动弹性收回，桌面端悬停暂停倒计时，移出后 800ms 收回。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloBookmarkArtistAnchor(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    bookmarked: Boolean,
    sourceKey: String,
    onOpenArtist: (() -> Unit)? = null,
    placement: BookmarkArtistCuePlacement = BookmarkArtistCuePlacement.START_ATTACHED,
    compact: Boolean = false,
    overlayStyle: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable (notifyBookmarkTap: () -> Unit, heartModifier: Modifier) -> Unit
) {
    val openArtistFromLocal = LocalPtiloOpenArtist.current
    val resolvedOpenArtist: (() -> Unit)? = onOpenArtist ?: if (illust.authorId > 0L && openArtistFromLocal != null) {
        { openArtistFromLocal(illust.authorId, illust.authorName) }
    } else null
    val latestOpenArtist by rememberUpdatedState(resolvedOpenArtist)

    val haptic = LocalHapticFeedback.current
    val motion = motionScheme
    val activeCue by PtiloBookmarkArtistCueStore.activeCue.collectAsState()
    val isActive = activeCue?.sourceKey == sourceKey && activeCue?.illustId == illust.id && bookmarked
    val cueToken = activeCue?.token ?: 0L

    val heartScale = remember(sourceKey) { Animatable(1f) }
    var bouncePulse by remember(sourceKey) { mutableStateOf(0) }

    LaunchedEffect(bouncePulse) {
        if (bouncePulse == 0) return@LaunchedEffect
        heartScale.snapTo(0.80f)
        heartScale.animateTo(1.24f, animationSpec = tween(durationMillis = 110))
        heartScale.animateTo(1f, animationSpec = motion.fastSpatialSpec())
    }

    // 若发生网络失败乐观回滚或外部取消收藏，立即收回胶囊
    LaunchedEffect(bookmarked, sourceKey) {
        if (!bookmarked) {
            PtiloBookmarkArtistCueStore.dismiss(sourceKey)
        }
    }

    DisposableEffect(sourceKey) {
        onDispose { PtiloBookmarkArtistCueStore.dismiss(sourceKey) }
    }

    var mountPopup by remember(sourceKey) { mutableStateOf(false) }
    var pillVisible by remember(sourceKey) { mutableStateOf(false) }
    var pendingOpenArtist by remember(sourceKey) { mutableStateOf(false) }

    LaunchedEffect(pendingOpenArtist) {
        if (!pendingOpenArtist) return@LaunchedEffect
        // 先让 Popup 脱离组合并完成一帧提交，再触发页面跳转，
        // 规避 Compose Desktop (CMP-10884) 在指针事件派发期间销毁 Popup 宿主引发 RootNodeOwner is already disposed
        withFrameNanos { }
        pendingOpenArtist = false
        latestOpenArtist?.invoke()
    }

    LaunchedEffect(isActive, cueToken) {
        if (isActive) {
            mountPopup = true
            pillVisible = false
            delay(16L)
            pillVisible = true
        } else if (mountPopup) {
            pillVisible = false
            delay(BOOKMARK_ARTIST_CUE_EXIT_MS)
            mountPopup = false
        }
    }

    val notifyBookmarkTap = {
        val nextBookmarked = !bookmarked
        haptic.performToggle(nextBookmarked)
        if (shouldTriggerBookmarkArtistCue(bookmarked, nextBookmarked, resolvedOpenArtist != null)) {
            bouncePulse++
            PtiloBookmarkArtistCueStore.show(sourceKey, illust.id)
        } else {
            PtiloBookmarkArtistCueStore.dismiss(sourceKey)
        }
    }

    val heartModifier = Modifier.graphicsLayer {
        val s = heartScale.value
        scaleX = s
        scaleY = s
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        content(notifyBookmarkTap, heartModifier)

        if (mountPopup && resolvedOpenArtist != null) {
            val density = LocalDensity.current
            val gapPx = with(density) { (if (placement == BookmarkArtistCuePlacement.ABOVE_CENTER) 8.dp else 6.dp).roundToPx() }
            val marginPx = with(density) { 8.dp.roundToPx() }
            val positionProvider = remember(placement, gapPx, marginPx) {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize
                    ): IntOffset = resolveBookmarkArtistPlacement(
                        anchorBounds = anchorBounds,
                        popupSize = popupContentSize,
                        windowSize = windowSize,
                        preferredPlacement = placement,
                        gapPx = gapPx,
                        marginPx = marginPx
                    )
                }
            }

            Popup(
                popupPositionProvider = positionProvider,
                properties = PopupProperties(focusable = false)
            ) {
                ExpressiveBookmarkArtistPill(
                    illust = illust,
                    settings = settings,
                    visible = pillVisible,
                    cueToken = cueToken,
                    placement = placement,
                    compact = compact,
                    overlayStyle = overlayStyle,
                    onClick = {
                        if (!pendingOpenArtist) {
                            haptic.performConfirm()
                            pillVisible = false
                            mountPopup = false
                            PtiloBookmarkArtistCueStore.dismiss(sourceKey)
                            pendingOpenArtist = true
                        }
                    },
                    onTimeout = { PtiloBookmarkArtistCueStore.dismiss(sourceKey) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveBookmarkArtistPill(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    visible: Boolean,
    cueToken: Long,
    placement: BookmarkArtistCuePlacement,
    compact: Boolean,
    overlayStyle: Boolean,
    onClick: () -> Unit,
    onTimeout: () -> Unit
) {
    val motion = motionScheme
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val progress = remember(cueToken) { Animatable(1f) }
    var wasHovered by remember(cueToken) { mutableStateOf(false) }

    LaunchedEffect(visible, cueToken, hovered) {
        if (!visible) return@LaunchedEffect
        if (hovered) {
            wasHovered = true
            progress.stop()
            return@LaunchedEffect
        }
        val remainingMs = if (wasHovered) {
            BOOKMARK_ARTIST_CUE_HOVER_GRACE_MS
        } else {
            (BOOKMARK_ARTIST_CUE_DURATION_MS * progress.value).roundToInt().toLong().coerceAtLeast(200L)
        }
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = remainingMs.toInt(), easing = LinearEasing)
        )
        onTimeout()
    }

    val origin = if (placement == BookmarkArtistCuePlacement.START_ATTACHED) {
        TransformOrigin(1f, 0.5f)
    } else {
        TransformOrigin(0.5f, 1f)
    }

    val enter = if (placement == BookmarkArtistCuePlacement.START_ATTACHED) {
        fadeIn(motion.fastEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = 0.84f, transformOrigin = origin) +
            slideInHorizontally(motion.defaultSpatialSpec()) { (it * 0.24f).roundToInt() }
    } else {
        fadeIn(motion.fastEffectsSpec()) +
            scaleIn(motion.defaultSpatialSpec(), initialScale = 0.84f, transformOrigin = origin) +
            slideInVertically(motion.defaultSpatialSpec()) { (it * 0.28f).roundToInt() }
    }

    val exit = if (placement == BookmarkArtistCuePlacement.START_ATTACHED) {
        fadeOut(motion.fastEffectsSpec()) +
            scaleOut(motion.fastSpatialSpec(), targetScale = 0.88f, transformOrigin = origin) +
            slideOutHorizontally(motion.fastSpatialSpec()) { (it * 0.18f).roundToInt() }
    } else {
        fadeOut(motion.fastEffectsSpec()) +
            scaleOut(motion.fastSpatialSpec(), targetScale = 0.88f, transformOrigin = origin) +
            slideOutVertically(motion.fastSpatialSpec()) { (it * 0.22f).roundToInt() }
    }

    val containerColor = when {
        overlayStyle -> Color(0xEA171A1E)
        hovered -> colorScheme.secondaryContainer
        else -> colorScheme.surfaceContainerHighest
    }
    val contentColor = if (overlayStyle) Color.White else colorScheme.onSurface
    val accentColor = if (overlayStyle) colorScheme.tertiaryContainer else colorScheme.tertiary
    val borderColor = if (overlayStyle) {
        Color.White.copy(alpha = 0.20f)
    } else {
        colorScheme.tertiary.copy(alpha = 0.34f)
    }
    val authorLabel = illust.authorName.ifBlank { "画师 #${illust.authorId}" }

    AnimatedVisibility(
        visible = visible,
        enter = enter,
        exit = exit
    ) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = if (overlayStyle) 0.dp else 4.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.clip(CircleShape)
        ) {
            Column(modifier = Modifier.widthIn(max = if (compact) 144.dp else 196.dp)) {
                Row(
                    modifier = Modifier.padding(
                        start = if (compact) 5.dp else 6.dp,
                        end = if (compact) 7.dp else 9.dp,
                        top = if (compact) 4.dp else 5.dp,
                        bottom = if (compact) 4.dp else 5.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)
                ) {
                    PtiloAuthorAvatar(
                        avatarUrl = illust.authorAvatarUrl,
                        authorName = illust.authorName,
                        settings = settings,
                        size = if (compact) 20.dp else 22.dp,
                        borderColor = borderColor
                    )
                    Text(
                        text = authorLabel,
                        style = if (compact) typography.labelSmall else typography.labelMedium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        painter = painterResource(Res.drawable.keyboard_arrow_right),
                        contentDescription = "打开画师页",
                        tint = accentColor,
                        modifier = Modifier.size(if (compact) 14.dp else 16.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(accentColor.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                            .height(2.dp)
                            .background(accentColor.copy(alpha = 0.72f))
                    )
                }
            }
        }
    }
}
