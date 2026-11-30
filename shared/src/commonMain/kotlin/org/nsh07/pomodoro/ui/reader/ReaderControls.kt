package org.nsh07.pomodoro.ui.reader

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme.motionScheme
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
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.ptiloNeedsMacTrafficLightInset
import org.nsh07.pomodoro.ui.rememberRoleMorphShape
import org.nsh07.pomodoro.ui.workspace.LocalToggleWorkspaceFloating
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceWindowMode
import org.nsh07.pomodoro.ui.workspace.WorkspaceWindowMode
import tomato.shared.generated.resources.detail_dock_bottom
import tomato.shared.generated.resources.detail_dock_center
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
 * Material 3 Expressive 紧凑左上角返回与标题浮岛（非通栏顶栏，按内容自适应收缩，不遮挡正文）：
 * 仅承载返回按钮 + 标题/作者胶囊，全程使用动态取色角色。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderFloatingHeaderPill(
    title: String,
    author: String,
    onClose: () -> Unit,
    onPinToBubble: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val startInset = if (ptiloNeedsMacTrafficLightInset) 74.dp else 16.dp
    val topInset = if (ptiloNeedsMacTrafficLightInset) 10.dp else 12.dp
    val backBadgeShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "reader_back_badge",
        index = 0
    )

    Row(
        modifier = modifier
            .safeDrawingPadding()
            .padding(start = startInset, end = 16.dp, top = topInset)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onClose,
            shape = backBadgeShape,
            color = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            shadowElevation = 10.dp,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回", modifier = Modifier.size(20.dp))
            }
        }

        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.32f)),
            modifier = Modifier.weight(1f, fill = false).widthIn(max = 320.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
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
        }

        if (onPinToBubble != null) {
            Surface(
                onClick = onPinToBubble,
                shape = backBadgeShape,
                color = colorScheme.tertiaryContainer,
                contentColor = colorScheme.onTertiaryContainer,
                shadowElevation = 10.dp,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(Res.drawable.detail_dock_bottom),
                        contentDescription = "收起到气泡栏",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        val onToggleFloating = LocalToggleWorkspaceFloating.current
        if (onToggleFloating != null) {
            val isFloating = LocalWorkspaceWindowMode.current == WorkspaceWindowMode.FLOATING
            Surface(
                onClick = onToggleFloating,
                shape = backBadgeShape,
                color = if (isFloating) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                contentColor = if (isFloating) colorScheme.onSecondaryContainer else colorScheme.onSurface,
                shadowElevation = 10.dp,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(
                            if (isFloating) Res.drawable.detail_dock_center else Res.drawable.detail_dock_bottom
                        ),
                        contentDescription = if (isFloating) "切换为独占全屏" else "切换为悬浮台",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (onDismiss != null) {
            Surface(
                onClick = onDismiss,
                shape = backBadgeShape,
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                contentColor = colorScheme.onSurface,
                shadowElevation = 10.dp,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(Res.drawable.clear),
                        contentDescription = "关闭小说",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * 宽屏（桌面 / 平板）右侧悬浮 Expressive 纵向工具岛 + 独立变形主 FAB：
 * 打破传统“上顶栏 + 下底栏”三明治结构，悬停于右侧留白区，零遮挡正文阅读区。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderFloatingSideRail(
    preferences: ReaderPreferences,
    isLocal: Boolean,
    isBookmarked: Boolean,
    hasCloudMarker: Boolean,
    marksCount: Int,
    bookmarkBusy: Boolean,
    cloudBusy: Boolean,
    speech: ReaderSpeechState,
    speechAvailable: Boolean,
    hasSeries: Boolean,
    onToggleBookmark: () -> Unit,
    onToggleCloudMarker: () -> Unit,
    onOpenOutline: () -> Unit,
    onOpenSeries: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMarks: () -> Unit,
    onToggleSpeech: () -> Unit,
    onToggleDayNight: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = preferences.isDarkTheme()
    val isSpeaking = speech.status in listOf("playing", "preparing")
    val fabShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "reader_palette_fab",
        index = 1
    )

    Column(
        modifier = modifier
            .safeDrawingPadding()
            .padding(end = 16.dp, top = 16.dp, bottom = 16.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isLocal) {
                    ReaderRailToggleIcon(
                        tooltip = if (isBookmarked) "取消收藏" else "收藏小说",
                        checked = isBookmarked,
                        enabled = !bookmarkBusy,
                        icon = if (isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border,
                        checkedContainer = colorScheme.tertiaryContainer,
                        checkedContent = colorScheme.onTertiaryContainer,
                        onToggle = onToggleBookmark
                    )
                    ReaderRailToggleIcon(
                        tooltip = if (hasCloudMarker) "移除云端书签" else "同步云端书签",
                        checked = hasCloudMarker,
                        enabled = !cloudBusy,
                        icon = if (hasCloudMarker) Res.drawable.bookmark else Res.drawable.bookmark_border,
                        checkedContainer = colorScheme.primaryContainer,
                        checkedContent = colorScheme.onPrimaryContainer,
                        onToggle = onToggleCloudMarker
                    )
                    HorizontalDivider(
                        modifier = Modifier.width(24.dp).padding(vertical = 2.dp),
                        color = colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                }

                ReaderRailIcon("目录", Res.drawable.list_view, onOpenOutline)
                if (hasSeries) ReaderRailIcon("系列目录", Res.drawable.mobile_text, onOpenSeries)
                ReaderRailIcon("搜索正文", Res.drawable.search, onOpenSearch)
                ReaderRailIcon(
                    tooltip = if (marksCount > 0) "书签与批注 ($marksCount)" else "书签与批注",
                    icon = Res.drawable.label,
                    highlighted = marksCount > 0,
                    onClick = onOpenMarks
                )
                if (speechAvailable) {
                    ReaderRailToggleIcon(
                        tooltip = if (isSpeaking) "暂停朗读" else "听书朗读",
                        checked = isSpeaking,
                        enabled = true,
                        icon = Res.drawable.airwave,
                        checkedContainer = colorScheme.tertiaryContainer,
                        checkedContent = colorScheme.onTertiaryContainer,
                        onToggle = onToggleSpeech
                    )
                }
                ReaderRailIcon(
                    tooltip = if (isDark) "切换日间主题" else "切换夜间主题",
                    icon = if (isDark) Res.drawable.light_mode else Res.drawable.dark_mode,
                    onClick = onToggleDayNight
                )
                ReaderRailIcon("更多操作", Res.drawable.info, onOpenMore)
            }
        }

        // 独立 M3E 变形主 FAB：一键打开排版与主题浮层
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
            tooltip = { PlainTooltip { Text("排版与主题") } },
            state = rememberTooltipState()
        ) {
            Surface(
                onClick = onOpenSettings,
                shape = fabShape,
                color = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                shadowElevation = 12.dp,
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.palette), contentDescription = "排版与主题", modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReaderRailIcon(
    tooltip: String,
    icon: DrawableResource,
    onClick: () -> Unit,
    highlighted: Boolean = false
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (highlighted) colorScheme.secondaryContainer else Color.Transparent,
                contentColor = if (highlighted) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant
            ),
            modifier = Modifier.size(40.dp)
        ) {
            Icon(painterResource(icon), contentDescription = tooltip, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReaderRailToggleIcon(
    tooltip: String,
    checked: Boolean,
    enabled: Boolean,
    icon: DrawableResource,
    checkedContainer: Color,
    checkedContent: Color,
    onToggle: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (checked) checkedContainer else Color.Transparent,
        animationSpec = motionScheme.fastEffectsSpec()
    )
    val fg by animateColorAsState(
        targetValue = if (checked) checkedContent else colorScheme.onSurfaceVariant,
        animationSpec = motionScheme.fastEffectsSpec()
    )
    val corner by animateDpAsState(
        targetValue = if (checked) 12.dp else 20.dp,
        animationSpec = motionScheme.fastSpatialSpec()
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        Surface(
            onClick = { if (enabled) onToggle() },
            shape = RoundedCornerShape(corner),
            color = bg,
            contentColor = fg,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), contentDescription = tooltip, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * 底部精简悬浮进度胶囊（仅承载进度滑块 + 插图预览节点 + 百分比，告别厚重底栏）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderFloatingScrubberCapsule(
    session: ReaderSession,
    preferences: ReaderPreferences,
    settings: PtiloSettings,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrevNovel: () -> Unit,
    onNextNovel: () -> Unit,
    onMessage: (String) -> Unit
) {
    val document = session.document ?: return
    if (document.source.isEmpty()) return

    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
        contentColor = colorScheme.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f)),
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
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
    }
}

/**
 * 窄屏（手机）底部 M3E Floating Toolbar + 独立主 FAB 组合：
 * 符合 Material 3 Expressive 标志性的“悬浮工具胶囊 + 右侧分离主按钮”范式。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderCompactFloatingToolbar(
    preferences: ReaderPreferences,
    isLocal: Boolean,
    isBookmarked: Boolean,
    speech: ReaderSpeechState,
    speechAvailable: Boolean,
    onToggleBookmark: () -> Unit,
    onOpenOutline: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleSpeech: () -> Unit,
    onToggleDayNight: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isDark = preferences.isDarkTheme()
    val isSpeaking = speech.status in listOf("playing", "preparing")
    val fabShape = rememberRoleMorphShape(
        role = ExpressiveShapeRole.FEATURE_BADGE,
        groupKey = "reader_compact_fab",
        index = 2
    )

    Row(
        modifier = Modifier
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = colorScheme.secondaryContainer.copy(alpha = 0.96f),
            contentColor = colorScheme.onSecondaryContainer,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onOpenOutline, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(Res.drawable.list_view), contentDescription = "目录", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onOpenSearch, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(Res.drawable.search), contentDescription = "搜索", modifier = Modifier.size(20.dp))
                }
                if (speechAvailable) {
                    FilledTonalIconToggleButton(
                        checked = isSpeaking,
                        onCheckedChange = { onToggleSpeech() },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = colorScheme.onSecondaryContainer,
                            checkedContainerColor = colorScheme.tertiaryContainer,
                            checkedContentColor = colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(painterResource(Res.drawable.airwave), contentDescription = "听书", modifier = Modifier.size(20.dp))
                    }
                }
                if (!isLocal) {
                    IconButton(onClick = onToggleBookmark, modifier = Modifier.size(40.dp)) {
                        Icon(
                            painterResource(if (isBookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                            contentDescription = "收藏",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onToggleDayNight, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painterResource(if (isDark) Res.drawable.light_mode else Res.drawable.dark_mode),
                        contentDescription = "日夜切换",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onOpenMore, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(Res.drawable.info), contentDescription = "更多", modifier = Modifier.size(20.dp))
                }
            }
        }

        Surface(
            onClick = onOpenSettings,
            shape = fabShape,
            color = colorScheme.primary,
            contentColor = colorScheme.onPrimary,
            shadowElevation = 12.dp,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.palette), contentDescription = "排版与主题", modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * 原生 TTS 浮动迷你播放器（M3E 独立动态取色浮岛）：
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
                color = colorScheme.surface.copy(alpha = 0.72f),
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
 * 自适应 Expressive 面板容器：
 * - 宽屏（桌面/平板）：右侧悬浮大圆角侧卡（实时预览排版与配色变化，不遮挡正文）；
 * - 窄屏（手机）：底部圆顶抽屉。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderExpressiveSheet(
    title: String,
    isWide: Boolean,
    close: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isWide) 0.22f else 0.45f))
            .clickable(onClick = close),
        contentAlignment = if (isWide) Alignment.CenterEnd else Alignment.BottomCenter
    ) {
        val cardShape = if (isWide) shapes.extraLargeIncreased else RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        val cardModifier = if (isWide) {
            Modifier
                .safeDrawingPadding()
                .padding(end = 18.dp, top = 18.dp, bottom = 18.dp)
                .width(380.dp)
                .fillMaxHeight(0.88f)
        } else {
            Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
        }
        Surface(
            shape = cardShape,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 8.dp,
            shadowElevation = 20.dp,
            border = if (isWide) BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.30f)) else null,
            modifier = cardModifier.clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isWide) Modifier.safeDrawingPadding() else Modifier)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isWide) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                            modifier = Modifier.width(40.dp).height(4.dp)
                        ) {}
                    }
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
        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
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
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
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
                    listOf("暖黄" to 0x66F1C453L, "嫩绿" to 0x6681C784L, "樱粉" to 0x66FF9FAFL).forEach { (label, value) ->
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
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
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
