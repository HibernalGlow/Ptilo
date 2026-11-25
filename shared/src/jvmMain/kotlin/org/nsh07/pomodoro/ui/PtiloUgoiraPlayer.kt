package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import org.nsh07.pomodoro.ui.ugoira.UgoiraControlsOverlay
import org.nsh07.pomodoro.ui.ugoira.UgoiraPlayerController
import org.nsh07.pomodoro.ui.ugoira.UgoiraPlayerSurface
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

/**
 * Ugoira 动图桌面端交互式播放器：
 * - 采用 Shaft 绝对时间轴与二分帧查找算法，物理时间严格同步，绝无相对延时累积漂移。
 * - 采用有界预解码（Bounded LRU），内存仅常驻 3~4 帧位图，杜绝数百帧动图导致的 OOM。
 * - 桌面级交互支持：滚轮缩放、双击缩放复位、拖拽平移、空格键暂停/播放、方向键逐帧微调。
 * - Material 3 Expressive 悬浮播控胶囊：3 秒无操作自动隐藏，悬浮或点击唤醒。
 */
@Composable
actual fun PtiloUgoiraPlayer(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier,
    onOpenAiEnhance: (() -> Unit)?,
    onOpenExporter: ((List<PtiloUgoiraDecodedFrame>) -> Unit)?
) {
    val scope = rememberCoroutineScope()
    val pixivGateway = remember {
        runCatching { org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<org.ptilo.core.domain.PixivGateway>() }.getOrNull()
    }
    val rifeEngine = remember { org.nsh07.pomodoro.ui.ugoira.JvmUgoiraRifeEngine() }
    val controller = remember(illust.id) {
        UgoiraPlayerController(
            illustId = illust.id,
            settings = settings,
            scope = scope,
            pixivGateway = pixivGateway,
            rifeEngine = rifeEngine
        )
    }

    LaunchedEffect(controller) {
        controller.start()
    }
    DisposableEffect(illust.id) {
        onDispose { controller.release() }
    }

    // 交互式缩放平移状态
    var targetScale by remember(illust.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(illust.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(illust.id) { mutableFloatStateOf(0f) }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "ugoiraScale"
    )

    // 控制浮层自动隐藏状态
    var showControls by remember { mutableStateOf(true) }
    var lastInteractTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(showControls, lastInteractTime, controller.isPlaying) {
        if (showControls && controller.isPlaying) {
            delay(3000L)
            showControls = false
        }
    }

    LaunchedEffect(illust.id) {
        runCatching { focusRequester.requestFocus() }
    }

    fun markUserInteraction() {
        showControls = true
        lastInteractTime = System.currentTimeMillis()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF20B0D0A))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                markUserInteraction()
                when (event.key) {
                    Key.Escape -> {
                        onClose()
                        true
                    }
                    Key.Spacebar -> {
                        controller.togglePlay()
                        true
                    }
                    Key.DirectionLeft -> {
                        controller.stepBackward()
                        true
                    }
                    Key.DirectionRight -> {
                        controller.stepForward()
                        true
                    }
                    Key.Equals, Key.NumPadAdd -> {
                        targetScale = (targetScale + 0.25f).coerceAtMost(6f)
                        true
                    }
                    Key.Minus, Key.NumPadSubtract -> {
                        targetScale = (targetScale - 0.25f).coerceAtLeast(0.5f)
                        if (targetScale <= 1.01f) {
                            offsetX = 0f
                            offsetY = 0f
                        }
                        true
                    }
                    Key.Zero, Key.NumPad0 -> {
                        targetScale = 1f
                        offsetX = 0f
                        offsetY = 0f
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(illust.id) {
                detectTapGestures(
                    onTap = {
                        showControls = !showControls
                        lastInteractTime = System.currentTimeMillis()
                    },
                    onDoubleTap = {
                        if (targetScale > 1.05f) {
                            targetScale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            targetScale = 2.0f
                        }
                    }
                )
            }
            .pointerInput(illust.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    markUserInteraction()
                    val newScale = (targetScale * zoom).coerceIn(0.5f, 6.0f)
                    targetScale = newScale
                    if (newScale > 1.01f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
            .pointerInput(illust.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            markUserInteraction()
                            val delta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
                            if (delta.y != 0f) {
                                val zoomFactor = (1f - delta.y * 0.12f).coerceIn(0.7f, 1.35f)
                                val nextScale = (targetScale * zoomFactor).coerceIn(0.5f, 6f)
                                targetScale = nextScale
                                if (nextScale <= 1.01f) {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
    ) {
        // 画布层：承载缩放和平移变换
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                    translationX = offsetX
                    translationY = offsetY
                },
            contentAlignment = Alignment.Center
        ) {
            UgoiraPlayerSurface(
                controller = controller,
                previewUrl = illust.previewUrl,
                settings = settings,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 播控浮层（置于变换层之上，保持绝对屏幕位置与尺寸）
        UgoiraControlsOverlay(
            controller = controller,
            title = illust.title,
            visible = showControls,
            onUserInteract = { markUserInteraction() },
            onClose = onClose,
            onDownload = onDownload,
            onOpenExporter = if (onOpenExporter != null) {
                { onOpenExporter(emptyList()) }
            } else null
        )
    }
}

@Composable
actual fun rememberPtiloUgoiraPlaybackHandle(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    enabled: Boolean
): PtiloUgoiraPlaybackHandle? {
    if (!enabled) return null
    val scope = rememberCoroutineScope()
    val pixivGateway = remember {
        runCatching { org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<org.ptilo.core.domain.PixivGateway>() }.getOrNull()
    }
    val rifeEngine = remember { org.nsh07.pomodoro.ui.ugoira.JvmUgoiraRifeEngine() }
    val controller = remember(illust.id) {
        UgoiraPlayerController(
            illustId = illust.id,
            settings = settings,
            scope = scope,
            pixivGateway = pixivGateway,
            rifeEngine = rifeEngine
        )
    }
    LaunchedEffect(controller) {
        controller.start()
    }
    DisposableEffect(illust.id) {
        onDispose { controller.release() }
    }
    return remember(controller) { org.nsh07.pomodoro.ui.ugoira.ControllerBackedUgoiraHandle(controller) }
}

@Composable
actual fun PtiloUgoiraCanvas(
    handle: PtiloUgoiraPlaybackHandle,
    previewUrl: String,
    settings: PtiloSettings,
    modifier: Modifier
) {
    val backed = handle as? org.nsh07.pomodoro.ui.ugoira.ControllerBackedUgoiraHandle ?: return
    UgoiraPlayerSurface(
        controller = backed.controller,
        previewUrl = previewUrl,
        settings = settings,
        modifier = modifier
    )
}

@Composable
actual fun PtiloUgoiraPlaybackBar(
    handle: PtiloUgoiraPlaybackHandle,
    onUserInteract: () -> Unit,
    onOpenExporter: (() -> Unit)?,
    modifier: Modifier
) {
    val backed = handle as? org.nsh07.pomodoro.ui.ugoira.ControllerBackedUgoiraHandle ?: return
    org.nsh07.pomodoro.ui.ugoira.UgoiraPlaybackControlBar(
        controller = backed.controller,
        onUserInteract = onUserInteract,
        onOpenExporter = onOpenExporter,
        modifier = modifier
    )
}
