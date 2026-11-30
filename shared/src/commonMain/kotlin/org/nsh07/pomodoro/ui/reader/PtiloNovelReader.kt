package org.nsh07.pomodoro.ui.reader

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import org.nsh07.pomodoro.ui.quickreview.ObserveReadVisit
import org.nsh07.pomodoro.ui.quickreview.QuickReviewMedia
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloPredictiveBackContainer
import org.nsh07.pomodoro.ui.ptiloNeedsMacTrafficLightInset
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.workspace.estimateNovelWorkspaceBytes
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ReaderPreferences
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back

@Composable
internal fun PtiloNovelReader(
    pixivUseCases: PixivUseCases,
    novelId: Long?,
    accountId: Long?,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onShowMessage: (String) -> Unit,
    initialMarkerPage: Int? = null,
    onProgressChanged: ((Float) -> Unit)? = null,
    onLoadedMeta: ((String) -> Unit)? = null,
    onUsageChanged: ((estimatedBytes: Long, isLoading: Boolean) -> Unit)? = null,
    onPinToBubble: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val isWorkspaceActive = LocalWorkspaceActive.current
    if (novelId != null) ObserveReadVisit(novelId, media = QuickReviewMedia.NOVELS, accountId = accountId, onFailure = onShowMessage)
    val platform = rememberReaderPlatform()
    val store = remember { ReaderStore() }
    val message by rememberUpdatedState(onShowMessage)
    var source by remember(novelId, accountId) {
        mutableStateOf(novelId?.let { ReaderSource.pixiv(accountId, it) })
    }
    val defaults = remember { ReaderPreferences(fontSize = settings.novelFontSize.toFloat(), lineHeight = settings.novelLineSpacing).normalized() }
    var preferences by remember { mutableStateOf(defaults) }
    LaunchedEffect(store) {
        try {
            preferences = withContext(Dispatchers.IO) { store.preferences(defaults) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            message("读取阅读设置失败：${failure.message}")
        }
    }

    PtiloPredictiveBackContainer(
        enabled = isWorkspaceActive,
        predictiveEnabled = settings.predictiveBackEnabled,
        onBack = onClose,
        cardBackgroundColor = preferences.paper(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(Modifier.fillMaxSize().background(preferences.paper())) {
        val current = source
        if (current == null) {
            ReaderLocalLibrary(store, platform, accountId, onClose, { source = it }, { message(it) })
        } else key(current) {
            val scope = rememberCoroutineScope()
            val session = remember(pixivUseCases, current) { ReaderSession(current, pixivUseCases, store, scope) { message(it) } }
            val imported by importedReaderRevision.collectAsState()
            LaunchedEffect(imported) {
                if (imported == 0L) return@LaunchedEffect
                try { preferences = withContext(Dispatchers.IO) { store.preferences(defaults) } }
                catch (_: Exception) { /* Keep the current preferences on transient storage failure. */ }
                session.refreshFromDisk()
            }
            DisposableEffect(session) {
                session.load()
                onDispose {
                    platform.stop()
                    session.dispose()
                }
            }
            LaunchedEffect(session.progress) {
                onProgressChanged?.invoke(session.progress)
            }
            LaunchedEffect(session.content?.title) {
                session.content?.title?.takeIf { it.isNotBlank() }?.let { onLoadedMeta?.invoke(it) }
            }
            LaunchedEffect(session.loading, session.document?.source?.length, session.images.size) {
                onUsageChanged?.invoke(
                    estimateNovelWorkspaceBytes(
                        textChars = session.document?.source?.length ?: 0,
                        imageCount = session.images.size
                    ),
                    session.loading
                )
            }
            var appliedMarker by remember { mutableStateOf(false) }
            LaunchedEffect(session.document, initialMarkerPage) {
                if (!appliedMarker && session.document != null && session.novelId == novelId && initialMarkerPage != null) {
                    appliedMarker = true
                    val offset = session.document?.jump(initialMarkerPage)
                    if (offset == null) message("此版本正文没有原文第 $initialMarkerPage 页")
                    else session.seek(offset)
                }
            }
            ReaderBook(
                session = session,
                platform = platform,
                preferences = preferences,
                settings = settings,
                onClose = onClose,
                onPinToBubble = onPinToBubble,
                onDismiss = onDismiss,
                onOpenNovel = { source = ReaderSource.pixiv(accountId, it) },
                onPreferences = { next ->
                    val normalized = next.normalized()
                    preferences = normalized
                    try {
                        store.savePreferences(normalized, notifyAccount = accountId)
                    } catch (failure: Exception) {
                        message("保存阅读设置失败：${failure.message}")
                    }
                },
                onMessage = { message(it) }
            )
        }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReaderLocalLibrary(
    store: ReaderStore,
    platform: ReaderPlatform,
    accountId: Long?,
    onClose: () -> Unit,
    onOpen: (ReaderSource) -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<ReaderLocalEntry>>(emptyList()) }
    var importing by remember { mutableStateOf(false) }
    LaunchedEffect(store, accountId) {
        try {
            entries = withContext(Dispatchers.IO) { store.localEntries(accountId) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            onMessage("读取本地书库失败：${failure.message}")
        }
    }
    val topPad = if (ptiloNeedsMacTrafficLightInset) 38.dp else 18.dp
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.surface)
            .safeDrawingPadding()
            .padding(start = 20.dp, end = 20.dp, top = topPad, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalIconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
            }
            Text("本地 TXT 小说书库", style = typography.headlineSmall, modifier = Modifier.weight(1f))
            Button(
                enabled = !importing,
                shape = CircleShape,
                onClick = {
                    importing = true
                    scope.launch {
                        try {
                            val picked = platform.importTxt() ?: return@launch
                            require(picked.text.isNotBlank()) { "TXT 没有可读正文" }
                            val source = ReaderSource.local(accountId, picked.identity)
                            withContext(Dispatchers.IO) {
                                store.cache(source, NovelReadDto(0, picked.title, "", picked.text))
                                store.rememberLocal(source, picked.title)
                            }
                            onOpen(source)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            onMessage("导入失败：${failure.message}")
                        } finally {
                            importing = false
                        }
                    }
                }
            ) {
                Text(if (importing) "正在导入…" else "导入 TXT")
            }
        }
        ReaderChoices(entries, { it.title }) { onOpen(it.source) }
    }
}

private enum class ReaderPanel(val title: String) {
    OUTLINE("目录"), SERIES("系列目录"), SEARCH("正文搜索"), MARKS("书签与批注"),
    SETTINGS("排版与主题"), MORE("更多操作"), NOTE("批注")
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReaderBook(
    session: ReaderSession,
    platform: ReaderPlatform,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onPinToBubble: (() -> Unit)?,
    onDismiss: (() -> Unit)?,
    onOpenNovel: (Long) -> Unit,
    onPreferences: (ReaderPreferences) -> Unit,
    onMessage: (String) -> Unit
) {
    val motion = motionScheme
    var panel by remember { mutableStateOf<ReaderPanel?>(null) }
    var settingsInitialTab by remember { mutableIntStateOf(0) }
    var chrome by remember { mutableStateOf(false) }
    var autoScroll by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<org.ptilo.core.domain.reader.ReaderMark?>(null) }
    var lastLightTheme by remember { mutableStateOf(preferences.theme.takeUnless { it == "night" || it == "charcoal" } ?: "paper") }
    val speech by platform.speech.collectAsState()
    val document = session.document
    val content = session.content

    val isWorkspaceActive = LocalWorkspaceActive.current
    if (isWorkspaceActive) {
        ReaderWindowEffect(platform, preferences, chrome)
    }
    LaunchedEffect(preferences.theme) {
        if (!preferences.isDarkTheme() && preferences.theme != "custom") {
            lastLightTheme = preferences.theme
        }
    }
    LaunchedEffect(isWorkspaceActive, speech.offset, speech.status) {
        if (speech.status == "playing" || speech.status == "preparing") {
            if (!isWorkspaceActive) platform.pause()
            else if (speech.status == "playing") speech.offset?.let(session::seek)
        }
    }
    LaunchedEffect(speech.error) { if (isWorkspaceActive) speech.error?.let(onMessage) }
    if (isWorkspaceActive && preferences.eyeBreakMinutes > 0) {
        LaunchedEffect(preferences.eyeBreakMinutes) {
            while (true) {
                kotlinx.coroutines.delay(preferences.eyeBreakMinutes * 60_000L)
                onMessage("已阅读 ${preferences.eyeBreakMinutes} 分钟，休息一下眼睛吧")
            }
        }
    }

    fun toggleSpeech() {
        val doc = document ?: return
        when (speech.status) {
            "playing", "preparing" -> platform.pause()
            "paused" -> platform.resume()
            else -> platform.speak(doc.speech(session.offset), preferences)
        }
    }

    fun toggleDayNight() {
        val nextTheme = if (preferences.isDarkTheme()) lastLightTheme else "night"
        onPreferences(preferences.copy(theme = nextTheme))
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(preferences.paper())) {
        val isWide = maxWidth >= 720.dp

        if (document != null && content != null) {
            // 正文全屏铺底（默认沉浸），点击正文或两侧留白任意位置呼出非对称 M3E 悬浮岛
            Box(Modifier.fillMaxSize()) {
                ReaderViewport(
                    session = session,
                    preferences = preferences,
                    settings = settings,
                    autoScroll = isWorkspaceActive && autoScroll && preferences.mode == "scroll",
                    speech = speech,
                    onToggleChrome = { chrome = !chrome },
                    onMessage = onMessage
                )
            }

            // 左上角紧凑返回与标题浮岛（非通栏）
            AnimatedVisibility(
                visible = chrome,
                enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { -it / 2 } + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f),
                exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } + scaleOut(motion.fastEffectsSpec(), targetScale = 0.94f),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                ReaderFloatingHeaderPill(
                    title = content.title,
                    author = content.authorName,
                    onClose = onClose,
                    onPinToBubble = onPinToBubble,
                    onDismiss = onDismiss
                )
            }

            // 宽屏：右侧留白区悬浮 M3E 纵向工具岛 + 独立主 FAB（零遮挡正文）
            if (isWide) {
                AnimatedVisibility(
                    visible = chrome && panel == null,
                    enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it },
                    exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { it },
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    ReaderFloatingSideRail(
                        preferences = preferences,
                        isLocal = session.isLocal,
                        isBookmarked = content.isBookmarked,
                        hasCloudMarker = session.cloudMarker != null,
                        marksCount = session.marks.size,
                        bookmarkBusy = session.bookmarkBusy,
                        cloudBusy = session.cloudBusy,
                        speech = speech,
                        speechAvailable = platform.speechAvailable,
                        hasSeries = content.seriesId != null,
                        onToggleBookmark = session::toggleBookmark,
                        onToggleCloudMarker = {
                            if (session.cloudMarker != null) session.saveCloudMarker(remove = true)
                            else session.saveCloudMarker()
                        },
                        onOpenOutline = { panel = ReaderPanel.OUTLINE },
                        onOpenSeries = { session.loadSeries(); panel = ReaderPanel.SERIES },
                        onOpenSearch = { panel = ReaderPanel.SEARCH },
                        onOpenMarks = { panel = ReaderPanel.MARKS },
                        onToggleSpeech = ::toggleSpeech,
                        onToggleDayNight = ::toggleDayNight,
                        onOpenSettings = { settingsInitialTab = 0; panel = ReaderPanel.SETTINGS },
                        onOpenMore = { panel = ReaderPanel.MORE }
                    )
                }
            }

            // 底部精简悬浮区：选中胶囊 + TTS 迷你播放器 + 精简进度胶囊（窄屏附带 M3E FloatingToolbar + FAB）
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(bottom = if (isWide) 14.dp else 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                session.selection?.let {
                    ReaderSelectionPill(
                        preferences = preferences,
                        onHighlight = { session.addMark(bookmark = false) },
                        onNote = { editing = null; panel = ReaderPanel.NOTE },
                        onDismiss = { session.selection = null }
                    )
                }
                if (speech.status in listOf("playing", "preparing", "paused")) {
                    ReaderTtsFloatingPill(
                        speech = speech,
                        preferences = preferences,
                        onPrevSegment = platform::skipPrevious,
                        onTogglePauseResume = ::toggleSpeech,
                        onNextSegment = platform::skipNext,
                        onCycleRate = {
                            val steps = listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f)
                            val nextRate = steps.firstOrNull { it > preferences.speechRate + 0.05f } ?: steps.first()
                            val updated = preferences.copy(speechRate = nextRate)
                            onPreferences(updated)
                            platform.updateSpeechPreferences(updated)
                        },
                        onOpenVoiceSettings = { settingsInitialTab = 2; panel = ReaderPanel.SETTINGS },
                        onStop = platform::stop
                    )
                }
                AnimatedVisibility(
                    visible = chrome,
                    enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
                    exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReaderFloatingScrubberCapsule(
                            session = session,
                            preferences = preferences,
                            settings = settings,
                            hasPrev = content.prevNovelId != null,
                            hasNext = content.nextNovelId != null,
                            onPrevNovel = { content.prevNovelId?.let(onOpenNovel) },
                            onNextNovel = { content.nextNovelId?.let(onOpenNovel) },
                            onMessage = onMessage
                        )
                        if (!isWide) {
                            ReaderCompactFloatingToolbar(
                                preferences = preferences,
                                isLocal = session.isLocal,
                                isBookmarked = content.isBookmarked,
                                speech = speech,
                                speechAvailable = platform.speechAvailable,
                                onToggleBookmark = session::toggleBookmark,
                                onOpenOutline = { panel = ReaderPanel.OUTLINE },
                                onOpenSearch = { panel = ReaderPanel.SEARCH },
                                onToggleSpeech = ::toggleSpeech,
                                onToggleDayNight = ::toggleDayNight,
                                onOpenMore = { panel = ReaderPanel.MORE },
                                onOpenSettings = { settingsInitialTab = 0; panel = ReaderPanel.SETTINGS }
                            )
                        }
                    }
                }
            }
        } else {
            val startInset = if (ptiloNeedsMacTrafficLightInset) 74.dp else 14.dp
            val topInset = if (ptiloNeedsMacTrafficLightInset) 12.dp else 10.dp
            FilledTonalIconButton(
                onClick = onClose,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .safeDrawingPadding()
                    .padding(start = startInset, top = topInset)
            ) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
            }
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val error = session.error
                if (error == null || session.loading) {
                    ContainedLoadingIndicator()
                    Text("正在加载小说正文…", style = typography.bodyMedium, color = preferences.ink().copy(alpha = 0.72f))
                } else {
                    Surface(
                        shape = shapes.extraLargeIncreased,
                        color = colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
                        modifier = Modifier.widthIn(max = 460.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("小说正文加载失败", style = typography.titleMedium, color = colorScheme.onSurface)
                            Text(error, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                            if (!session.isLocal) {
                                Button(onClick = { session.load(refresh = true) }, shape = CircleShape) {
                                    Text("重试")
                                }
                            }
                        }
                    }
                }
            }
        }

        val activePanel = panel
        if (isWorkspaceActive && activePanel != null && document != null && content != null) {
            val close = { panel = null }
            if (activePanel == ReaderPanel.NOTE) {
                ReaderNoteDialog(editing, close) { note, color ->
                    val mark = editing
                    if (mark == null) session.addMark(bookmark = false, note, color)
                    else session.editMark(mark, note, color)
                    close()
                }
            } else {
                ReaderExpressiveSheet(activePanel.title, isWide = isWide, close = close) {
                    when (activePanel) {
                        ReaderPanel.OUTLINE -> ReaderChoices(document.outline, { it.title }) { session.seek(it.offset); close() }
                        ReaderPanel.SERIES -> {
                            if (session.seriesLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                            ReaderChoices(session.series, { it.title }) { close(); onOpenNovel(it.id) }
                            if (!session.seriesLoading && session.series.isEmpty()) {
                                FilledTonalButton(onClick = session::loadSeries, shape = CircleShape) { Text("重试系列目录") }
                            }
                        }
                        ReaderPanel.SEARCH -> ReaderSearchPanel(session, close)
                        ReaderPanel.MARKS -> ReaderMarksPanel(session, close) { editing = it; panel = ReaderPanel.NOTE }
                        ReaderPanel.SETTINGS -> ReaderSettingsPanel(
                            platform = platform,
                            settings = preferences,
                            initialSection = settingsInitialTab,
                            update = { next ->
                                onPreferences(next)
                                if (next.speechRate != preferences.speechRate || next.speechPitch != preferences.speechPitch || next.speechLocale != preferences.speechLocale) {
                                    platform.updateSpeechPreferences(next)
                                }
                            }
                        )
                        ReaderPanel.MORE -> ReaderMorePanel(
                            session = session,
                            platform = platform,
                            preferences = preferences,
                            settings = settings,
                            autoScroll = autoScroll,
                            onAutoScroll = { autoScroll = !autoScroll; close() },
                            onOpenNovel = { close(); onOpenNovel(it) },
                            onSeries = { session.loadSeries(); panel = ReaderPanel.SERIES }
                        )
                        ReaderPanel.NOTE -> Unit
                    }
                }
            }
        }
    }
}
