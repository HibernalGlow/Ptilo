package org.nsh07.pomodoro.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ReaderBlockKind
import org.ptilo.core.domain.reader.ReaderPreferences
import kotlin.math.roundToInt

internal data class ReaderThemePreset(
    val id: String,
    val label: String,
    val paper: Color,
    val ink: Color,
    val secondaryInk: Color,
    val accent: Color,
    val isDark: Boolean
)

internal val shaftReaderThemes: List<ReaderThemePreset> = listOf(
    ReaderThemePreset("paper", "羊皮纸", Color(0xFFF5E8CF), Color(0xFF5A4A38), Color(0xFF8A7558), Color(0xFF8B6B3D), false),
    ReaderThemePreset("kraft", "牛皮纸", Color(0xFFD9C49B), Color(0xFF3F3322), Color(0xFF7A6A4B), Color(0xFF8B5A2B), false),
    ReaderThemePreset("butter", "牛油纸", Color(0xFFFDF6E3), Color(0xFF5C5343), Color(0xFF9C8E72), Color(0xFFB58900), false),
    ReaderThemePreset("light", "纯白", Color(0xFFFFFFFF), Color(0xFF333333), Color(0xFF888888), Color(0xFF5B6EFF), false),
    ReaderThemePreset("green", "护眼", Color(0xFFC7EDCC), Color(0xFF2E3A2F), Color(0xFF587159), Color(0xFF2F7A49), false),
    ReaderThemePreset("night", "夜间", Color(0xFF1B1B1B), Color(0xFFBDBDBD), Color(0xFF7E7E7E), Color(0xFF64B5F6), true),
    ReaderThemePreset("charcoal", "炭黑", Color(0xFF000000), Color(0xFF9E9E9E), Color(0xFF616161), Color(0xFFFF7043), true)
)

internal fun ReaderPreferences.themePreset(): ReaderThemePreset =
    shaftReaderThemes.firstOrNull { it.id == theme } ?: shaftReaderThemes.first()

internal fun ReaderPreferences.isDarkTheme(): Boolean =
    if (theme == "custom") false else themePreset().isDark

internal fun ReaderPreferences.ink(): Color =
    if (theme == "custom") Color(foreground) else themePreset().ink

internal fun ReaderPreferences.paper(): Color =
    if (theme == "custom") Color(background) else themePreset().paper

internal fun ReaderPreferences.chromeSurface(): Color =
    if (isDarkTheme()) Color(0xFF242426).copy(alpha = 0.94f)
    else paper().copy(alpha = 0.95f)

@Composable
internal fun ReaderViewport(
    session: ReaderSession,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    autoScroll: Boolean,
    speech: ReaderSpeechState = ReaderSpeechState(),
    onToggleChrome: () -> Unit = {},
    onMessage: (String) -> Unit
) {
    val document = session.document ?: return
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val style = remember(preferences) {
        TextStyle(color = preferences.ink(), fontSize = preferences.fontSize.sp,
            lineHeight = (preferences.fontSize * preferences.lineHeight).sp,
            letterSpacing = preferences.letterSpacing.sp, fontWeight = FontWeight(preferences.weight),
            textIndent = TextIndent(firstLine = (preferences.fontSize * preferences.indent).sp),
            fontFamily = when (preferences.font) { "serif" -> FontFamily.Serif; "sans" -> FontFamily.SansSerif; "mono" -> FontFamily.Monospace; else -> FontFamily.Default })
    }
    val outerScope = rememberCoroutineScope()
    var pagedTapHandler by remember { mutableStateOf<((Offset, Int) -> Unit)?>(null) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(preferences.paper())
            .safeDrawingPadding()
            .readerSingleTap(session, preferences.mode, preferences.rightToLeft, preferences.engineLayout) { tap, widthPx ->
                if (session.selection != null) {
                    session.selection = null
                    return@readerSingleTap
                }
                // Kototoro engine mode commented out for now.
                // if (preferences.engineLayout) return@readerSingleTap
                val handler = pagedTapHandler
                if (preferences.mode == "paged" && handler != null) handler(tap, widthPx)
                else onToggleChrome()
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val width = minOf(maxWidth, preferences.maxWidth.dp)
        val innerWidth = with(density) { (width - preferences.horizontalMargin.dp * 2).roundToPx().coerceAtLeast(40) }
        val innerHeight = with(density) { (maxHeight - preferences.verticalMargin.dp * 2 - 24.dp).roundToPx().coerceAtLeast(80) }
        val paragraphGapDp = with(density) { (preferences.fontSize * preferences.lineHeight * preferences.paragraphSpacing).sp.toDp() }
        var layout by remember(document) { mutableStateOf<ReaderLayout?>(null) }
        var layoutRevision by remember { mutableIntStateOf(0) }
        var layoutAnchor by remember { mutableIntStateOf(session.offset) }
        var reflowing by remember { mutableStateOf(true) }
        LaunchedEffect(document, style, innerWidth, innerHeight, preferences.paragraphSpacing, density.density) {
            layoutAnchor = session.offset
            reflowing = true
            val gap = with(density) { (preferences.fontSize * preferences.lineHeight * preferences.paragraphSpacing).sp.toPx() }
            layout = withContext(Dispatchers.Default) { measureReaderLayout(document, measurer, style, innerWidth, innerHeight, gap, density.density) }
            layoutRevision++
            reflowing = false
        }
        val current = layout
        if (current == null) { CircularProgressIndicator(Modifier.align(Alignment.Center)); return@BoxWithConstraints }
        val scope = rememberCoroutineScope()
        val chapterTitle = remember(document, session.offset) {
            document.outline.lastOrNull { it.offset <= session.offset }?.title
                ?: session.content?.title.orEmpty()
        }
        val viewport = Modifier.width(width).fillMaxHeight().padding(horizontal = preferences.horizontalMargin.dp, vertical = preferences.verticalMargin.dp)
        // Kototoro engine layout commented out for now:
        /*
        if (preferences.engineLayout) {
            NovelEngineViewport(
                layout = current,
                session = session,
                preferences = preferences,
                settings = settings,
                style = style,
                speech = speech,
                innerWidthPx = innerWidth,
                innerHeightPx = innerHeight,
                viewportWidthPx = innerWidth.toFloat(),
                viewportHeightPx = innerHeight.toFloat(),
                autoScroll = autoScroll,
                onToggleChrome = onToggleChrome,
                onMessage = onMessage,
                modifier = viewport,
            )
        } else
        */
        if (preferences.mode == "paged") {
            val pager = rememberPagerState(initialPage = current.pageAt(session.offset), pageCount = { current.pages.size })
            var restoring by remember { mutableStateOf(true) }
            LaunchedEffect(layoutRevision, session.seekRevision) {
                restoring = true
                pager.scrollToPage(current.pageAt(if (session.seekRevision == 0) layoutAnchor else session.seekOffset.takeIf { it == session.offset } ?: layoutAnchor))
                restoring = false
            }
            LaunchedEffect(pager, current, reflowing) {
                snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { page ->
                    if (!restoring && !reflowing) current.pages.getOrNull(page)?.firstOrNull()?.let { session.visible(it.start) }
                }
            }
            SideEffect {
                pagedTapHandler = { tap, widthPx ->
                    val ratio = tap.x / widthPx.coerceAtLeast(1)
                    when {
                        ratio < 0.25f -> {
                            val target = if (preferences.rightToLeft) pager.currentPage + 1 else pager.currentPage - 1
                            if (target in 0 until pager.pageCount) outerScope.launch { pager.animateScrollToPage(target) }
                        }
                        ratio > 0.75f -> {
                            val target = if (preferences.rightToLeft) pager.currentPage - 1 else pager.currentPage + 1
                            if (target in 0 until pager.pageCount) outerScope.launch { pager.animateScrollToPage(target) }
                        }
                        else -> onToggleChrome()
                    }
                }
            }
            Column(viewport) {
                HorizontalPager(pager, reverseLayout = preferences.rightToLeft, modifier = Modifier.weight(1f)) { page ->
                    Column(Modifier.fillMaxSize()) {
                        current.pages[page].forEachIndexed { pieceIdx, piece ->
                            if (pieceIdx > 0 && paragraphGapDp > 0.dp) Spacer(Modifier.height(paragraphGapDp))
                            ReaderPieceView(piece, session, style, settings, preferences, speech, onMessage)
                        }
                    }
                }
                ReaderCompactFooter(
                    chapterTitle = chapterTitle,
                    progressText = "${pager.currentPage + 1} / ${current.pages.size}",
                    ink = preferences.ink()
                )
            }
        } else {
            val list = rememberLazyListState()
            val textLayouts = remember(current) { mutableMapOf<Int, TextLayoutResult>() }
            var restoring by remember { mutableStateOf(true) }
            LaunchedEffect(layoutRevision, session.seekRevision) {
                restoring = true
                val target = if (session.seekOffset == session.offset) session.seekOffset else layoutAnchor
                val index = current.pieceAt(target).coerceAtMost((current.pieces.size - 1).coerceAtLeast(0))
                if (current.pieces.isNotEmpty()) {
                    list.scrollToItem(index)
                    // Await the actual visible text layout before restoring an intra-paragraph character.
                    repeat(8) {
                        if (textLayouts[index] == null) withFrameNanos { }
                    }
                    val piece = current.pieces[index]
                    textLayouts[index]?.let { result ->
                        val char = (piece.block.displayOffset(target) - piece.from).coerceIn(0, piece.text.length)
                        val y = result.getLineTop(result.getLineForOffset(char)).roundToInt()
                        list.scrollToItem(index, y)
                    }
                }
                restoring = false
            }
            LaunchedEffect(list, current, reflowing) {
                snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.distinctUntilChanged().collect { (index, y) ->
                    if (!restoring && !reflowing) current.pieces.getOrNull(index)?.let { piece ->
                        val textLayout = textLayouts[index]
                        val display = textLayout?.getLineStart(textLayout.getLineForVerticalPosition(y.toFloat())) ?: 0
                        session.visible(if (display == 0 && piece.from == 0) piece.start else piece.block.sourceOffset(piece.from + display))
                    }
                }
            }
            LaunchedEffect(autoScroll, preferences.autoScrollSpeed, reflowing) {
                if (autoScroll && !reflowing) while (true) {
                    delay(50)
                    if (!list.isScrollInProgress) {
                        val delta = list.scrollBy(preferences.autoScrollSpeed * density.density * .05f)
                        if (delta == 0f && !list.canScrollForward) break
                    }
                }
            }
            SideEffect { pagedTapHandler = null }
            Column(viewport) {
                LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth()) {
                    itemsIndexed(current.pieces, key = { index, _ -> index }) { index, piece ->
                        if (index > 0 && piece.from == 0 && paragraphGapDp > 0.dp) Spacer(Modifier.height(paragraphGapDp))
                        ReaderPieceView(piece, session, style, settings, preferences, speech, onMessage) { textLayouts[index] = it }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
                ReaderCompactFooter(
                    chapterTitle = chapterTitle,
                    progressText = "${(session.progress * 100).roundToInt().coerceIn(0, 100)}%",
                    ink = preferences.ink()
                )
            }
        }
    }
}

@Composable
private fun ReaderCompactFooter(chapterTitle: String, progressText: String, ink: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = chapterTitle,
            color = ink.copy(alpha = 0.52f),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = progressText,
            color = ink.copy(alpha = 0.58f),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
internal fun ReaderPieceView(
    piece: ReaderPiece,
    session: ReaderSession,
    style: TextStyle,
    settings: PtiloSettings,
    preferences: ReaderPreferences,
    speech: ReaderSpeechState,
    onMessage: (String) -> Unit,
    onLayout: (TextLayoutResult) -> Unit = {}
) {
    val density = LocalDensity.current
    val uriHandler = LocalUriHandler.current
    val searchHighlightColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
    val speechHighlightColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
    when (piece.block.kind) {
        ReaderBlockKind.TEXT, ReaderBlockKind.CHAPTER -> {
            val annotated = remember(piece, session.marks, session.search, speech, searchHighlightColor, speechHighlightColor) {
                buildAnnotatedString {
                    append(piece.text)
                    fun range(start: Int, end: Int, span: SpanStyle) {
                        val from = (piece.block.displayOffset(start) - piece.from).coerceIn(0, length)
                        val to = (piece.block.displayOffset(end) - piece.from).coerceIn(from, length)
                        if (to > from) addStyle(span, from, to)
                    }
                    session.marks.filterNot { it.bookmark }.forEach {
                        val start = it.anchor.resolve(session.document?.source.orEmpty())
                        range(start, it.end + (start - it.anchor.offset), SpanStyle(background = Color(it.color)))
                    }
                    session.search.hits.forEach { range(it.start, it.end, SpanStyle(background = searchHighlightColor)) }
                    if (speech.status in listOf("playing", "paused") && speech.offset != null && speech.endOffset != null) {
                        range(
                            speech.offset,
                            speech.endOffset,
                            SpanStyle(background = speechHighlightColor)
                        )
                    }
                    piece.block.spans.filter { it.kind == "jumpuri" }.forEach {
                        val from = (it.start - piece.from).coerceIn(0, length)
                        val to = (it.end - piece.from).coerceIn(from, length)
                        if (to > from) addStyle(SpanStyle(textDecoration = TextDecoration.Underline), from, to)
                    }
                }
            }
            var value by remember(piece, session.seekRevision) { mutableStateOf(TextFieldValue(annotated)) }
            val fieldValue = value.copy(annotatedString = annotated)
            Column(Modifier.fillMaxWidth()) {
                if (piece.ruby.isNotEmpty()) Text(piece.ruby.joinToString("　") {
                    "${piece.block.text.substring(it.start, it.end)}【${it.value}】"
                }, fontSize = 11.sp, lineHeight = 18.sp, color = style.color.copy(alpha = .65f), maxLines = 1)
                BasicTextField(value = fieldValue, onValueChange = { next ->
                    value = next
                    val start = next.selection.min
                    val end = next.selection.max
                    if (end > start) session.selection = ReaderSelection(piece.block.sourceOffset(piece.from + start),
                        piece.block.sourceOffset(piece.from + end), piece.text.substring(start, end))
                }, readOnly = true, textStyle = readerPieceStyle(style, piece.block.kind, piece.from),
                    cursorBrush = SolidColor(Color.Transparent), modifier = Modifier.fillMaxWidth(), onTextLayout = onLayout)
                val links = piece.block.spans.filter { it.kind == "jumpuri" && it.start >= piece.from && it.start < piece.to }
                // Links remain separate accessible actions while text stays natively selectable.
                if (links.isNotEmpty()) Row(Modifier.fillMaxWidth()) {
                    links.forEach { link -> TextButton(onClick = {
                        try {
                            require(link.value.startsWith("https://", true) || link.value.startsWith("http://", true)) { "仅允许 http/https 链接" }
                            uriHandler.openUri(link.value)
                        } catch (error: Exception) { onMessage(error.message ?: "无法打开链接") }
                    }) { Text("↗ ${piece.block.text.substring(link.start, link.end).take(24)}", maxLines = 1) } }
                }
            }
        }
        ReaderBlockKind.JUMP -> TextButton(onClick = {
            val target = piece.block.target.toIntOrNull()?.let { session.document?.jump(it) }
            if (target == null) onMessage("无效跳转目标：${piece.block.target}") else session.seek(target)
        }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("跳转到原文第 ${piece.block.target} 页 →") }
        ReaderBlockKind.IMAGE -> {
            var url by remember(piece.block.target) { mutableStateOf<String?>(null) }
            var failed by remember(piece.block.target) { mutableStateOf(false) }
            var retry by remember { mutableIntStateOf(0) }
            LaunchedEffect(session, piece.block.target, retry) {
                failed = false
                try { url = session.resolveImage(piece.block.target); failed = url == null }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { failed = true }
            }
            Box(Modifier.fillMaxWidth().height(with(density) { piece.height.toDp() }), contentAlignment = Alignment.Center) {
                if (url != null) PtiloAsyncImage(url!!, settings, "小说插图 ${piece.block.target}", Modifier.fillMaxSize(), ContentScale.Fit)
                else if (failed) TextButton(onClick = { retry++ }) { Text("插图暂不可用 · 重试 (${piece.block.target})") }
                else CircularProgressIndicator()
            }
        }
        else -> Spacer(Modifier.height(with(density) { piece.height.toDp() }))
    }
}

/**
 * 在 [PointerEventPass.Initial] 通道轻量监听“短按单击”（不消费事件），
 * 既避免被正文里的只读 `BasicTextField` 吞掉单击，又完整保留长按选词批注、链接点击与上下滚动/翻页。
 */
internal fun Modifier.readerSingleTap(
    vararg keys: Any?,
    onTap: (position: Offset, widthPx: Int) -> Unit
): Modifier = pointerInput(keys = keys) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val downPos = down.position
        val downTime = down.uptimeMillis
        var moved = false
        var releasedPos: Offset? = null
        var releaseTime = downTime
        while (true) {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if ((change.position - downPos).getDistance() > touchSlop) {
                moved = true
            }
            if (!change.pressed) {
                releasedPos = change.position
                releaseTime = change.uptimeMillis
                break
            }
        }
        val upPos = releasedPos
        if (!moved && upPos != null && (releaseTime - downTime) < 280L) {
            onTap(upPos, size.width)
        }
    }
}
