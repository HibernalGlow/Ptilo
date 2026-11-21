package org.nsh07.pomodoro.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ptiloNeedsMacTrafficLightInset
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ReaderMark
import org.ptilo.core.domain.reader.ReaderPreferences
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.airwave
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.dark_mode
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.light_mode
import tomato.shared.generated.resources.list_view
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.play_large
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.skip_next
import tomato.shared.generated.resources.stop

/**
 * Material 3 Expressive 悬浮顶栏（参考 DropSauce / FrogReader，使用 M3E 动态色彩角色与形变图标按钮）：
 * 返回、标题/作者、书签批注、Pixiv 收藏、Pixiv 云端书签（しおり）与更多操作。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderExpressiveTopBar(
    title: String,
    author: String,
    preferences: ReaderPreferences,
    isLocal: Boolean,
    isBookmarked: Boolean,
    hasCloudMarker: Boolean,
    marksCount: Int,
    bookmarkBusy: Boolean,
    cloudBusy: Boolean,
    onClose: () -> Unit,
    onOpenMarks: () -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleCloudMarker: () -> Unit,
    onToggleImmersive: () -> Unit,
    onOpenMore: () -> Unit
) {
    val startInset = if (ptiloNeedsMacTrafficLightInset) 74.dp else 14.dp
    val topInset = if (ptiloNeedsMacTrafficLightInset) 10.dp else 8.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(start = startInset, end = 14.dp, top = topInset, bottom = 4.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colorScheme.secondaryContainer,
                        contentColor = colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回", modifier = Modifier.size(19.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "小说阅读" },
                        style = typography.titleSmallEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (author.isNotBlank()) {
                        Text(
                            text = author,
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onOpenMarks,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colorScheme.surfaceContainerHighest,
                        contentColor = colorScheme.onSurface
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(painterResource(Res.drawable.label), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (marksCount > 0) "批注 $marksCount" else "批注", style = typography.labelMedium, maxLines = 1)
                }

                if (!isLocal) {
                    FilledTonalIconToggleButton(
                        checked = isBookmarked,
                        onCheckedChange = { if (!bookmarkBusy) onToggleBookmark() },
                        enabled = !bookmarkBusy,
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                            containerColor = colorScheme.surfaceContainerHighest,
                            contentColor = colorScheme.onSurfaceVariant,
                            checkedContainerColor = colorScheme.tertiaryContainer,
                            checkedContentColor = colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painterResource(if (isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                            contentDescription = "收藏",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    FilledTonalIconToggleButton(
                        checked = hasCloudMarker,
                        onCheckedChange = { if (!cloudBusy) onToggleCloudMarker() },
                        enabled = !cloudBusy,
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                            containerColor = colorScheme.surfaceContainerHighest,
                            contentColor = colorScheme.onSurfaceVariant,
                            checkedContainerColor = colorScheme.primaryContainer,
                            checkedContentColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painterResource(if (hasCloudMarker) Res.drawable.bookmark else Res.drawable.bookmark_border),
                            contentDescription = "云端书签",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = onOpenMore,
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colorScheme.surfaceContainerHighest,
                        contentColor = colorScheme.onSurface
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(painterResource(Res.drawable.info), contentDescription = "更多", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Material 3 Expressive 悬浮控制底栏（参考 DropSauce Floating Toolbar + FrogReader 进度控制）：
 * - 上行：带插图节点悬停缩略图预览的进度条 + 上下篇切换；
 * - 下行：带 Material 图标与形变容器的 Expressive 操作栏（目录 / 系列 / 搜索 / 听书 / 日夜 / 排版）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderExpressiveBottomDock(
    session: ReaderSession,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    speech: ReaderSpeechState,
    speechAvailable: Boolean,
    hasSeries: Boolean,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrevNovel: () -> Unit,
    onNextNovel: () -> Unit,
    onOpenOutline: () -> Unit,
    onOpenSeries: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleSpeech: () -> Unit,
    onToggleDayNight: () -> Unit,
    onOpenSettings: () -> Unit,
    onMessage: (String) -> Unit
) {
    val document = session.document
    val isDark = preferences.isDarkTheme()
    val isSpeaking = speech.status in listOf("playing", "preparing")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (document != null && document.source.isNotEmpty()) {
                    ReaderProgressRow(
                        session = session,
                        document = document,
                        preferences = preferences,
                        settings = settings,
                        hasPrev = hasPrev,
                        hasNext = hasNext,
                        onPrevNovel = onPrevNovel,
                        onNextNovel = onNextNovel,
                        onMessage = onMessage
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReaderExpressiveDockButton(
                        icon = Res.drawable.list_view,
                        label = "目录",
                        onClick = onOpenOutline
                    )
                    if (hasSeries) {
                        ReaderExpressiveDockButton(
                            icon = Res.drawable.mobile_text,
                            label = "系列",
                            onClick = onOpenSeries
                        )
                    }
                    ReaderExpressiveDockButton(
                        icon = Res.drawable.search,
                        label = "搜索",
                        onClick = onOpenSearch
                    )
                    if (speechAvailable) {
                        ToggleButton(
                            checked = isSpeaking,
                            onCheckedChange = { onToggleSpeech() },
                            colors = ToggleButtonDefaults.colors(
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurface,
                                checkedContainerColor = colorScheme.tertiaryContainer,
                                checkedContentColor = colorScheme.onTertiaryContainer
                            ),
                            shapes = ToggleButtonShapes(
                                shape = shapes.large,
                                pressedShape = shapes.small,
                                checkedShape = CircleShape
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.height(40.dp)
                        ) {
                            Icon(painterResource(Res.drawable.airwave), contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isSpeaking) "朗读中" else if (speech.status == "paused") "继续" else "听书",
                                style = typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                    ReaderExpressiveDockButton(
                        icon = if (isDark) Res.drawable.light_mode else Res.drawable.dark_mode,
                        label = if (isDark) "日间" else "夜间",
                        onClick = onToggleDayNight
                    )
                    Button(
                        onClick = onOpenSettings,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(painterResource(Res.drawable.palette), contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("排版", style = typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderExpressiveDockButton(
    icon: DrawableResource,
    label: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = colorScheme.surfaceContainerHighest,
            contentColor = colorScheme.onSurface
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        modifier = Modifier.height(40.dp)
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = typography.labelLarge, maxLines = 1)
    }
}

/**
 * 原生 TTS 浮动迷你播放器（参考 Grimoire / DropSauce M3 Expressive）：
 * 支持播放/暂停、上一段、下一段、独立语速切换与快捷打开音色/语言设置。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderTtsFloatingPill(
    speech: ReaderSpeechState,
    preferences: ReaderPreferences,
    onPrevSegment: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onNextSegment: () -> Unit,
    onCycleRate: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onStop: () -> Unit
) {
    val rateLabel = "${((preferences.speechRate * 100).toInt() / 100f)}x"
    val isPaused = speech.status == "paused"

    Surface(
        shape = CircleShape,
        color = colorScheme.tertiaryContainer.copy(alpha = 0.96f),
        contentColor = colorScheme.onTertiaryContainer,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = Modifier
            .padding(horizontal = 14.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painterResource(Res.drawable.airwave),
                contentDescription = null,
                tint = colorScheme.onTertiaryContainer,
                modifier = Modifier.size(18.dp).padding(start = 2.dp)
            )
            FilledTonalIconButton(
                onClick = onPrevSegment,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(34.dp)
            ) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "上一段", modifier = Modifier.size(16.dp))
            }
            Button(
                onClick = onTogglePauseResume,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp)
            ) {
                if (isPaused) {
                    Icon(painterResource(Res.drawable.play_large), contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("继续", style = typography.labelMedium)
                } else {
                    Text("暂停", style = typography.labelMedium)
                }
            }
            FilledTonalIconButton(
                onClick = onNextSegment,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(34.dp)
            ) {
                Icon(painterResource(Res.drawable.skip_next), contentDescription = "下一段", modifier = Modifier.size(16.dp))
            }
            Surface(
                onClick = onCycleRate,
                shape = CircleShape,
                color = colorScheme.surface.copy(alpha = 0.65f),
                contentColor = colorScheme.onSurface
            ) {
                Text(
                    text = rateLabel,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            FilledTonalIconButton(
                onClick = onOpenVoiceSettings,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(34.dp)
            ) {
                Icon(painterResource(Res.drawable.settings), contentDescription = "音色与语速", modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onStop, modifier = Modifier.size(34.dp)) {
                Icon(painterResource(Res.drawable.stop), contentDescription = "停止朗读", modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * 文本选中悬浮工具胶囊（高亮 / 写批注 / 取消）。
 */
@Composable
internal fun ReaderSelectionPill(
    preferences: ReaderPreferences,
    onHighlight: () -> Unit,
    onNote: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.secondaryContainer.copy(alpha = 0.96f),
        contentColor = colorScheme.onSecondaryContainer,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onHighlight) { Text("高亮", color = colorScheme.onSecondaryContainer) }
            TextButton(onClick = onNote) { Text("写批注", color = colorScheme.onSecondaryContainer) }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(painterResource(Res.drawable.clear), contentDescription = "取消", modifier = Modifier.size(16.dp))
            }
        }
    }
}

/**
 * Expressive 底部圆顶抽屉面板（用于目录、系列、搜索、批注、排版设置、更多操作）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderExpressiveSheet(
    title: String,
    close: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = close),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                        modifier = Modifier.width(40.dp).height(4.dp)
                    ) {}
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = typography.titleLargeEmphasized, color = colorScheme.onSurface)
                    FilledTonalIconButton(
                        onClick = close,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }
                content()
            }
        }
    }
}

@Composable
internal fun <T> ReaderChoices(entries: List<T>, label: (T) -> String, choose: (T) -> Unit) {
    if (entries.isEmpty()) {
        Text("暂无条目", style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(entries) { entry ->
            Surface(
                onClick = { choose(entry) },
                shape = shapes.large,
                color = colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label(entry),
                    style = typography.bodyMedium,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
internal fun ReaderSearchPanel(session: ReaderSession, close: () -> Unit) {
    var query by remember(session) { mutableStateOf(session.searchQuery) }
    var regex by remember(session) { mutableStateOf(session.searchRegex) }
    var matchCase by remember(session) { mutableStateOf(session.searchMatchCase) }
    LaunchedEffect(session, query, regex, matchCase) {
        kotlinx.coroutines.delay(220)
        session.search(query, regex, matchCase)
    }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("搜索正文关键词") },
        leadingIcon = { Icon(painterResource(Res.drawable.search), contentDescription = null, modifier = Modifier.size(18.dp)) },
        singleLine = true,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth()
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(regex, { regex = !regex }, { Text("正则") }, shape = CircleShape)
        FilterChip(matchCase, { matchCase = !matchCase }, { Text("区分大小写") }, shape = CircleShape)
    }
    val result = session.search
    result.error?.let { Text(it, color = colorScheme.error, style = typography.bodySmall) }
    if (result.hits.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                Text(
                    text = "${session.searchIndex + 1} / ${result.hits.size}${if (result.truncated) "+" else ""}",
                    style = typography.labelMedium,
                    color = colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            FilledTonalButton(onClick = { session.nextHit(-1) }, shape = CircleShape) { Text("上一处") }
            FilledTonalButton(onClick = { session.nextHit(1) }, shape = CircleShape) { Text("下一处") }
        }
        ReaderChoices(result.hits.withIndex().toList(), { it.value.preview }) {
            session.jumpToHit(it.index)
            close()
        }
    } else if (query.isNotEmpty() && result.error == null) {
        Text("没有匹配正文", style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ReaderMarksPanel(session: ReaderSession, close: () -> Unit, edit: (ReaderMark) -> Unit) {
    Button(onClick = { session.addMark(bookmark = true) }, shape = CircleShape) {
        Text("添加当前位置书签")
    }
    if (session.marks.isEmpty()) {
        Text("还没有本地书签或批注", style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(session.marks, key = { it.id }) { mark ->
            Surface(shape = shapes.large, color = colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = mark.note.ifBlank { mark.quote }.ifBlank { "位置 ${mark.anchor.offset}" },
                        style = typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = { session.seek(mark.anchor.resolve(session.document?.source.orEmpty())); close() },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) { Text("跳转", style = typography.labelMedium) }
                        if (!mark.bookmark) {
                            OutlinedButton(
                                onClick = { edit(mark) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text("编辑", style = typography.labelMedium) }
                        }
                        TextButton(
                            onClick = { session.deleteMark(mark.id) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) { Text("删除", color = colorScheme.error, style = typography.labelMedium) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReaderNoteDialog(mark: ReaderMark?, close: () -> Unit, save: (String, Long) -> Unit) {
    var note by remember(mark) { mutableStateOf(mark?.note.orEmpty()) }
    var color by remember(mark) { mutableStateOf(mark?.color ?: 0x66F1C453L) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("编辑批注") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(note, { note = it }, label = { Text("笔记内容") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("暖黄" to 0x66F1C453L, "天蓝" to 0x6680BFFFL, "樱粉" to 0x66FF9FAFL).forEach { (label, value) ->
                        FilterChip(
                            selected = color == value,
                            onClick = { color = value },
                            label = { Text(label) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(value))
                        )
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { save(note, color) }, shape = CircleShape) { Text("保存") } },
        dismissButton = { TextButton(onClick = close) { Text("取消") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReaderMorePanel(
    session: ReaderSession,
    platform: ReaderPlatform,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    autoScroll: Boolean,
    onAutoScroll: () -> Unit,
    onOpenNovel: (Long) -> Unit,
    onSeries: () -> Unit
) {
    val book = session.content ?: return
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (book.authorName.isNotBlank()) {
            Text("作者：${book.authorName}", style = typography.labelLarge, color = colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (preferences.mode == "scroll") {
                FilledTonalButton(onClick = onAutoScroll, shape = CircleShape) {
                    Text(if (autoScroll) "停止自动滚动" else "自动滚动")
                }
            }
            if (platform.speechAvailable) {
                FilledTonalButton(onClick = platform::stop, shape = CircleShape) { Text("停止朗读") }
            }
            if (book.seriesId != null) {
                FilledTonalButton(onClick = onSeries, shape = CircleShape) { Text(book.seriesTitle ?: "系列目录") }
            }
            book.prevNovelId?.let { FilledTonalButton(onClick = { onOpenNovel(it) }, shape = CircleShape) { Text("上一篇") } }
            book.nextNovelId?.let { FilledTonalButton(onClick = { onOpenNovel(it) }, shape = CircleShape) { Text("下一篇") } }
        }
        if (!session.isLocal) {
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
            Text("Pixiv 同步与缓存", style = typography.labelLarge, color = colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = session::toggleBookmark,
                    enabled = !session.bookmarkBusy && session.source.accountId != null,
                    shape = CircleShape
                ) { Text(if (book.isBookmarked) "取消 Pixiv 收藏" else "收藏到 Pixiv") }
                FilledTonalButton(
                    onClick = { session.saveCloudMarker() },
                    enabled = !session.cloudBusy && session.source.accountId != null,
                    shape = CircleShape
                ) { Text("同步当前页到云端书签") }
                OutlinedButton(
                    onClick = session::loadMarkers,
                    enabled = !session.cloudBusy && session.source.accountId != null,
                    shape = CircleShape
                ) { Text("拉取云端书签") }
                session.cloudMarker?.let { page ->
                    FilledTonalButton(
                        onClick = { session.document?.jump(page)?.let(session::seek) },
                        enabled = session.document?.jump(page) != null,
                        shape = CircleShape
                    ) { Text("跳到原文第 $page 页") }
                    OutlinedButton(
                        onClick = { session.saveCloudMarker(remove = true) },
                        enabled = !session.cloudBusy,
                        shape = CircleShape
                    ) { Text("删除云端书签") }
                }
                OutlinedButton(onClick = { session.load(refresh = true) }, enabled = !session.loading, shape = CircleShape) {
                    Text("强制刷新正文")
                }
                OutlinedButton(onClick = session::removeOffline, shape = CircleShape) { Text("清除离线缓存") }
            }
        }
        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
        Text("导出小说文件", style = typography.labelLarge, color = colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("txt", "html", "epub").forEach { format ->
                FilledTonalButton(onClick = { session.export(format, settings.novelPath) }, shape = CircleShape) {
                    Text("导出 ${format.uppercase()}")
                }
            }
        }
    }
}
