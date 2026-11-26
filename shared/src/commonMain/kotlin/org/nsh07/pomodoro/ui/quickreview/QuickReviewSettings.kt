package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ExpressiveSwitchItem
import org.nsh07.pomodoro.ui.FeedLayoutDestination
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.view_day

internal class QuickReviewSettingsController(
    val saved: QuickReviewPreferences?,
    val error: String?,
    val busy: Boolean,
    val hasBatch: Boolean,
    val hasAccount: Boolean,
    val retry: () -> Unit,
    val save: (QuickReviewPreferences) -> Unit,
    val reset: (QuickReviewResetScope) -> Unit
)

@Composable
internal fun rememberQuickReviewSettingsController(): QuickReviewSettingsController {
    val accountId = LocalNovelNavigation.current?.accountId
    var saved by remember(accountId) { mutableStateOf<QuickReviewPreferences?>(null) }
    var error by remember(accountId) { mutableStateOf<String?>(null) }
    var busy by remember(accountId) { mutableStateOf(false) }
    var hasBatch by remember(accountId) { mutableStateOf(false) }
    var retryTick by remember(accountId) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val imported = importedReviewRevision.collectAsState().value

    LaunchedEffect(accountId, retryTick, imported) {
        try {
            val loaded = quickReviewTransaction { it.preferences(accountId) to (it.currentBatch(accountId) != null) }
            saved = loaded.first
            hasBatch = loaded.second
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "回顾设置读取失败"
        }
    }

    return QuickReviewSettingsController(
        saved = saved,
        error = error,
        busy = busy,
        hasBatch = hasBatch,
        hasAccount = accountId != null,
        retry = { retryTick++ },
        save = { next ->
            if (!busy) {
                busy = true
                scope.launch {
                    try {
                        hasBatch = quickReviewTransaction {
                            it.savePreferences(accountId, next)
                            it.currentBatch(accountId) != null
                        }
                        invalidateReviewMarks()
                        saved = next
                        error = null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = "回顾设置未保存，请重试"
                    } finally {
                        busy = false
                    }
                }
            }
        },
        reset = { resetScope ->
            if (!busy) {
                busy = true
                scope.launch {
                    try {
                        quickReviewTransaction { it.resetReadState(accountId, resetScope) }
                        invalidateReviewMarks()
                        hasBatch = false
                        error = null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = "已读记录未重置，请重试"
                    } finally {
                        busy = false
                    }
                }
            }
        }
    )
}

@Composable
internal fun QuickReviewSettingsItem(
    settings: PtiloSettings = PtiloSettings(),
    onUpdateSettings: (PtiloSettings) -> Unit = {}
) {
    val controller = rememberQuickReviewSettingsController()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        controller.saved?.let { preferences ->
            QuickReviewSettingsContent(
                saved = preferences,
                hasAccount = controller.hasAccount,
                onSave = controller.save,
                busy = controller.busy,
                feedLayout = FeedLayoutDestination.QUICK_REVIEW.mode(settings),
                onFeedLayoutChange = { mode ->
                    val updated = FeedLayoutDestination.QUICK_REVIEW.update(settings, mode)
                    onUpdateSettings(
                        updated.copy(
                            ptiloExtensions = updated.ptiloExtensions.copy(quickReviewUseStackMode = false)
                        )
                    )
                },
                useStackMode = settings.ptiloExtensions.quickReviewUseStackMode,
                onUseStackModeChange = { enabled ->
                    onUpdateSettings(
                        settings.copy(
                            ptiloExtensions = settings.ptiloExtensions.copy(quickReviewUseStackMode = enabled)
                        )
                    )
                },
                autoAdvance = settings.ptiloExtensions.completeBatchAdvances,
                onAutoAdvanceChange = { enabled ->
                    onUpdateSettings(
                        settings.copy(
                            ptiloExtensions = settings.ptiloExtensions.copy(completeBatchAdvances = enabled)
                        )
                    )
                }
            )
            QuickReviewResetSection(controller.hasBatch, controller.hasAccount, controller.busy, controller.reset)
        }
        controller.error?.let { Text(it, color = colorScheme.error, style = typography.bodyMedium) }
        if (controller.saved == null && controller.error != null) {
            TextButton(onClick = controller.retry) { Text("重试") }
        }
    }
}

internal fun parseReviewSize(text: String): Int? = if (text.isBlank()) 0 else text.toIntOrNull()?.takeIf { it > 0 }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun QuickReviewSettingsContent(
    saved: QuickReviewPreferences,
    hasAccount: Boolean,
    onSave: (QuickReviewPreferences) -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    saveLabel: String = "保存回顾偏好",
    feedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    onFeedLayoutChange: (FeedLayoutMode) -> Unit = {},
    useStackMode: Boolean = false,
    onUseStackModeChange: (Boolean) -> Unit = {},
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: (Boolean) -> Unit = {},
    fixedSourceLabel: String? = null
) {
    var layout by rememberSaveable(saved) { mutableStateOf(saved.layout) }
    var source by rememberSaveable(saved) { mutableStateOf(saved.source) }
    var size by rememberSaveable(saved) { mutableStateOf(saved.batchSize.takeIf { it > 0 }?.toString().orEmpty()) }
    var filterRead by rememberSaveable(saved) { mutableStateOf(saved.filterRead) }
    var includePartial by rememberSaveable(saved) { mutableStateOf(saved.includePartialImages) }
    var media by rememberSaveable(saved) { mutableStateOf(saved.media) }
    var openDetailOnTap by rememberSaveable(saved) { mutableStateOf(saved.openDetailOnImageTap) }
    val parsed = parseReviewSize(size)
    val next = parsed?.let {
        QuickReviewPreferences(layout, source, it, filterRead, includePartial, media, openDetailOnTap)
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        QuickReviewLayoutAndBehaviorSection(
            feedLayout = feedLayout,
            onFeedLayoutChange = onFeedLayoutChange,
            useStackMode = useStackMode,
            onUseStackModeChange = onUseStackModeChange,
            openDetailOnTap = openDetailOnTap,
            onOpenDetailOnTapChange = { openDetailOnTap = it },
            autoAdvance = autoAdvance,
            onAutoAdvanceChange = onAutoAdvanceChange,
            busy = busy
        )

        Spacer(Modifier.height(12.dp))

        QuickReviewSourceAndFilterSection(
            hasAccount = hasAccount,
            media = media,
            onMediaChange = { media = it },
            source = source,
            onSourceChange = { source = it },
            fixedSourceLabel = fixedSourceLabel,
            filterRead = filterRead,
            onFilterReadChange = { filterRead = it },
            includePartial = includePartial,
            onIncludePartialChange = { includePartial = it },
            busy = busy
        )

        Spacer(Modifier.height(12.dp))

        QuickReviewBatchSizeSection(
            size = size,
            parsed = parsed,
            onSizeChange = { size = it },
            canSave = !busy && next != null && next != saved,
            saveLabel = saveLabel,
            onSave = { next?.let(onSave) },
            busy = busy
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickReviewLayoutAndBehaviorSection(
    feedLayout: FeedLayoutMode,
    onFeedLayoutChange: (FeedLayoutMode) -> Unit,
    useStackMode: Boolean = false,
    onUseStackModeChange: (Boolean) -> Unit = {},
    openDetailOnTap: Boolean,
    onOpenDetailOnTapChange: (Boolean) -> Unit,
    autoAdvance: Boolean,
    onAutoAdvanceChange: (Boolean) -> Unit,
    busy: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "浏览与交互",
            style = typography.titleMediumEmphasized,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        SegmentedListItem(
            onClick = {},
            leadingContent = { Icon(painterResource(Res.drawable.grid_view), contentDescription = null) },
            content = { Text("浏览布局") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !useStackMode && feedLayout == FeedLayoutMode.MASONRY,
                            onClick = {
                                onUseStackModeChange(false)
                                onFeedLayoutChange(FeedLayoutMode.MASONRY)
                            },
                            enabled = !busy,
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            modifier = Modifier.testTag("quick_review_layout_masonry"),
                            label = { Text("瀑布流", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                        SegmentedButton(
                            selected = !useStackMode && feedLayout == FeedLayoutMode.SOCIAL,
                            onClick = {
                                onUseStackModeChange(false)
                                onFeedLayoutChange(FeedLayoutMode.SOCIAL)
                            },
                            enabled = !busy,
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            modifier = Modifier.testTag("quick_review_layout_social"),
                            label = { Text("信息流", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                        SegmentedButton(
                            selected = useStackMode,
                            onClick = { onUseStackModeChange(true) },
                            enabled = !busy,
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            modifier = Modifier.testTag("quick_review_layout_stack"),
                            label = { Text("卡片栈", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            },
            colors = listItemColors,
            shapes = segmentedListItemShapes(0, 3)
        )
        ExpressiveSwitchItem(
            checked = openDetailOnTap,
            icon = Res.drawable.view_day,
            title = "点击图片进入详情页",
            description = "关闭后点击图片只标记为已看，留在当前回顾批次",
            index = 1,
            count = 3,
            enabled = !busy,
            modifier = Modifier.testTag("quick_review_open_detail_tap"),
            onCheckedChange = onOpenDetailOnTapChange
        )
        ExpressiveSwitchItem(
            checked = autoAdvance,
            icon = Res.drawable.refresh,
            title = "完成后进入下一批",
            description = "开启后点「完成」把整批标为已读，并直接开始下一批",
            index = 2,
            count = 3,
            enabled = !busy,
            modifier = Modifier.testTag("quick_review_auto_advance"),
            onCheckedChange = onAutoAdvanceChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickReviewSourceAndFilterSection(
    hasAccount: Boolean,
    media: QuickReviewMedia,
    onMediaChange: (QuickReviewMedia) -> Unit,
    source: QuickReviewSource,
    onSourceChange: (QuickReviewSource) -> Unit,
    fixedSourceLabel: String? = null,
    filterRead: Boolean,
    onFilterReadChange: (Boolean) -> Unit,
    includePartial: Boolean,
    onIncludePartialChange: (Boolean) -> Unit,
    busy: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "作品来源与已读过滤",
            style = typography.titleMediumEmphasized,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        val filterGroupCount = if (media != QuickReviewMedia.NOVELS) 4 else 3
        SegmentedListItem(
            onClick = {},
            leadingContent = { Icon(painterResource(Res.drawable.bookmark), contentDescription = null) },
            content = { Text("作品类型") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    if (fixedSourceLabel != null) Text(media.label) else SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        QuickReviewMedia.entries.forEachIndexed { idx, option ->
                            SegmentedButton(
                                selected = media == option,
                                onClick = { onMediaChange(option) },
                                enabled = !busy,
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = QuickReviewMedia.entries.size),
                                label = { Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            },
            colors = listItemColors,
            shapes = segmentedListItemShapes(0, filterGroupCount)
        )
        SegmentedListItem(
            onClick = {},
            leadingContent = { Icon(painterResource(Res.drawable.bolt), contentDescription = null) },
            content = { Text("作品来源") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    if (fixedSourceLabel != null) {
                        Text(fixedSourceLabel)
                    } else if (hasAccount) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            QuickReviewSource.entries.forEachIndexed { idx, option ->
                                SegmentedButton(
                                    selected = source == option,
                                    onClick = { onSourceChange(option) },
                                    enabled = !busy,
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = QuickReviewSource.entries.size),
                                    label = { Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    } else {
                        Text("未登录时使用本机浏览历史；登录后可选关注动态与收藏。")
                    }
                }
            },
            colors = listItemColors,
            shapes = segmentedListItemShapes(1, filterGroupCount)
        )
        ExpressiveSwitchItem(
            checked = filterRead,
            icon = Res.drawable.check,
            title = "过滤已读内容",
            description = if (hasAccount && source == QuickReviewSource.BOOKMARKS && filterRead && (media == QuickReviewMedia.NOVELS || !includePartial)) {
                "收藏默认计为已读；已重置的作品可重新回顾"
            } else {
                "跳过已看过的作品，仅展示未读内容"
            },
            index = 2,
            count = filterGroupCount,
            enabled = !busy,
            onCheckedChange = onFilterReadChange
        )
        if (media != QuickReviewMedia.NOVELS) {
            ExpressiveSwitchItem(
                checked = includePartial,
                icon = Res.drawable.restore,
                title = "保留首张已读、尚未看完的图组",
                description = "即使首张已读，也从第一张未读图片开始回顾",
                index = 3,
                count = filterGroupCount,
                enabled = filterRead && !busy,
                onCheckedChange = onIncludePartialChange
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickReviewBatchSizeSection(
    size: String,
    parsed: Int?,
    onSizeChange: (String) -> Unit,
    canSave: Boolean,
    saveLabel: String,
    onSave: () -> Unit,
    busy: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "批次数量",
            style = typography.titleMediumEmphasized,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        SegmentedListItem(
            onClick = {},
            colors = listItemColors,
            shapes = segmentedListItemShapes(0, 1),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    Text("每批作品数", style = typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(20, 40, 80, 120, 0).forEach { preset ->
                            FilterChip(
                                selected = parsed == preset,
                                onClick = { onSizeChange(if (preset == 0) "" else preset.toString()) },
                                label = { Text(if (preset == 0) "不限" else "$preset 件") },
                                enabled = !busy,
                                shape = CircleShape
                            )
                        }
                    }
                    OutlinedTextField(
                        value = size,
                        onValueChange = onSizeChange,
                        singleLine = true,
                        enabled = !busy,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("自定义每批作品数") },
                        placeholder = { Text("不限") },
                        isError = parsed == null,
                        supportingText = {
                            Text(
                                if (parsed == null) "请输入正整数，或留空表示不限。"
                                else "按作品计数，图组算 1 件；留空不限。保存后立即按新批次数生成。"
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Button(
                        onClick = onSave,
                        enabled = canSave,
                        shape = CircleShape
                    ) { Text(saveLabel) }
                }
            }
        )
    }
}

internal val QuickReviewLayout.label get() = if (this == QuickReviewLayout.GRID) "网格总览" else "逐件回顾"
internal val QuickReviewSource.label get() = when (this) {
    QuickReviewSource.FOLLOWING -> "关注动态"
    QuickReviewSource.BOOKMARKS -> "收藏"
    QuickReviewSource.HISTORY -> "浏览历史"
    QuickReviewSource.BOTH -> "收藏与历史"
}

internal val QuickReviewMedia.label
    get() = when (this) {
        QuickReviewMedia.ILLUSTRATIONS -> "仅图片"
        QuickReviewMedia.NOVELS -> "仅小说"
        QuickReviewMedia.BOTH -> "图片与小说"
    }
