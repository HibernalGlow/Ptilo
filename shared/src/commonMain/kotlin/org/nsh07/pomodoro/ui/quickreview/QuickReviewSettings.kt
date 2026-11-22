package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.FeedLayoutDestination
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.ReaderBindingPreset
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun QuickReviewSettingsItem(
    settings: PtiloSettings = PtiloSettings(),
    onUpdateSettings: (PtiloSettings) -> Unit = {}
) {
    val accountId = LocalNovelNavigation.current?.accountId
    key(accountId) {
        var saved by remember { mutableStateOf<QuickReviewPreferences?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var hasBatch by remember { mutableStateOf(false) }
        var retry by remember { mutableIntStateOf(0) }
        var showBindingEditor by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val imported = importedReviewRevision.collectAsState().value
        LaunchedEffect(retry, imported) {
            try {
                val loaded = quickReviewTransaction { it.preferences(accountId) to (it.currentBatch(accountId) != null) }
                saved = loaded.first; hasBatch = loaded.second; error = null
            }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "回顾设置读取失败" }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            saved?.let { preferences ->
                QuickReviewSettingsContent(
                    preferences, accountId != null,
                    feedLayout = FeedLayoutDestination.QUICK_REVIEW.mode(settings),
                    onFeedLayoutChange = { mode -> onUpdateSettings(FeedLayoutDestination.QUICK_REVIEW.update(settings, mode)) },
                    imageReaderMode = settings.ptiloExtensions.imageReaderMode,
                    onImageReaderModeChange = { mode ->
                        onUpdateSettings(
                            settings.copy(
                                ptiloExtensions = settings.ptiloExtensions.copy(imageReaderMode = mode)
                            )
                        )
                    },
                    bindingPreset = settings.ptiloExtensions.readerBindingPreset,
                    onBindingPresetChange = { preset ->
                        onUpdateSettings(
                            settings.copy(
                                ptiloExtensions = settings.ptiloExtensions.copy(readerBindingPreset = preset)
                            )
                        )
                    },
                    readingDirection = settings.ptiloExtensions.readerReadingDirection,
                    onReadingDirectionChange = { mode ->
                        onUpdateSettings(
                            settings.copy(
                                ptiloExtensions = settings.ptiloExtensions.copy(readerReadingDirection = mode)
                            )
                        )
                    },
                    onOpenBindingEditor = { showBindingEditor = true },
                    autoAdvance = settings.ptiloExtensions.completeBatchAdvances,
                    onAutoAdvanceChange = { enabled ->
                        onUpdateSettings(
                            settings.copy(
                                ptiloExtensions = settings.ptiloExtensions.copy(completeBatchAdvances = enabled)
                            )
                        )
                    },
                    onSave = { next ->
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                hasBatch = quickReviewTransaction {
                                    it.savePreferences(accountId, next)
                                    it.currentBatch(accountId) != null
                                }
                                invalidateReviewMarks(); saved = next; error = null
                            }
                            catch (e: CancellationException) { throw e }
                            catch (_: Exception) { error = "回顾设置未保存，请重试" }
                            finally { busy = false }
                        }
                    }
                }, busy = busy)
                QuickReviewResetSection(hasBatch, accountId != null, busy) { resetScope ->
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                quickReviewTransaction { it.resetReadState(accountId, resetScope) }
                                invalidateReviewMarks(); hasBatch = false; error = null
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { error = "已读记录未重置，请重试" }
                            finally { busy = false }
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (saved == null && error != null) TextButton(onClick = { retry++ }) { Text("重试") }
        }
        if (showBindingEditor) {
            org.nsh07.pomodoro.ui.settingsScreen.readerBindings.ReaderBindingsEditorHost(
                settings = settings,
                onUpdateSettings = onUpdateSettings,
                onDismiss = { showBindingEditor = false },
            )
        }
    }
}

internal fun parseReviewSize(text: String): Int? = if (text.isBlank()) 0 else text.toIntOrNull()?.takeIf { it > 0 }

@OptIn(ExperimentalLayoutApi::class)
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
    imageReaderMode: ImageReaderMode = ImageReaderMode.PAGED,
    onImageReaderModeChange: (ImageReaderMode) -> Unit = {},
    bindingPreset: ReaderBindingPreset = ReaderBindingPreset.DEFAULT,
    onBindingPresetChange: (ReaderBindingPreset) -> Unit = {},
    readingDirection: Int = 1,
    onReadingDirectionChange: (Int) -> Unit = {},
    onOpenBindingEditor: () -> Unit = {},
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: (Boolean) -> Unit = {}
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
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("快速回顾", style = MaterialTheme.typography.titleLarge)
            Text("浏览布局", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(FeedLayoutMode.MASONRY, FeedLayoutMode.SOCIAL).forEach { option ->
                    FilterChip(
                        selected = feedLayout == option,
                        onClick = { onFeedLayoutChange(option) },
                        label = { Text(if (option == FeedLayoutMode.MASONRY) "瀑布流" else "信息流") },
                        enabled = !busy,
                        modifier = Modifier.testTag(
                            if (option == FeedLayoutMode.MASONRY) "quick_review_layout_masonry" else "quick_review_layout_social"
                        )
                    )
                }
            }
            Text("多图查看方式", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ImageReaderMode.entries.forEach { option ->
                    FilterChip(
                        selected = imageReaderMode == option,
                        onClick = { onImageReaderModeChange(option) },
                        label = {
                            Text(
                                when (option) {
                                    ImageReaderMode.PAGED -> "分页浏览"
                                    ImageReaderMode.ADAPTIVE -> "自适应多图"
                                    ImageReaderMode.ENGINE -> "引擎布局"
                                }
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("quick_review_reader_${option.name.lowercase()}")
                    )
                }
            }
            Text("操作绑定预设", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderBindingPreset.entries.forEach { option ->
                    FilterChip(
                        selected = bindingPreset == option,
                        onClick = { onBindingPresetChange(option) },
                        label = {
                            Text(
                                when (option) {
                                    ReaderBindingPreset.DEFAULT -> "默认"
                                    ReaderBindingPreset.RIGHT_HANDED -> "右手"
                                    ReaderBindingPreset.LEFT_HANDED -> "左手"
                                }
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("quick_review_binding_${option.name.lowercase()}")
                    )
                }
            }
            Text("阅读方向", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "左开（LTR）", 2 to "右开（RTL）").forEach { (value, label) ->
                    FilterChip(
                        selected = readingDirection == value,
                        onClick = { onReadingDirectionChange(value) },
                        label = { Text(label) },
                        enabled = !busy,
                        modifier = Modifier.testTag("quick_review_direction_$value")
                    )
                }
            }
            Button(
                onClick = onOpenBindingEditor,
                enabled = !busy,
                modifier = Modifier.testTag("quick_review_open_binding_editor"),
            ) { Text("编辑操作绑定与轮盘") }
            ReviewFilterSwitch(
                "点击图片进入详情页", openDetailOnTap, !busy,
                modifier = Modifier.testTag("quick_review_open_detail_tap"),
                description = "关闭后点击图片只标记为已看，留在当前回顾批次。",
                onChange = { openDetailOnTap = it }
            )
            ReviewFilterSwitch(
                "完成后进入下一批", autoAdvance, !busy,
                modifier = Modifier.testTag("quick_review_auto_advance"),
                description = "开启后点「完成」把整批标为已读，并直接开始下一批。",
                onChange = onAutoAdvanceChange
            )
            Text("作品类型", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickReviewMedia.entries.forEach { option ->
                    FilterChip(media == option, { media = option }, { Text(option.label) }, enabled = !busy)
                }
            }
            Text("作品来源", style = MaterialTheme.typography.titleSmall)
            if (hasAccount) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickReviewSource.entries.forEach { option ->
                        FilterChip(source == option, { source = option }, { Text(option.label) }, enabled = !busy)
                    }
                }
            } else Text("未登录时使用本机浏览历史；登录后可选关注动态与收藏。")
            ReviewFilterSwitch("过滤已读内容", filterRead, !busy, onChange = { filterRead = it })
            if (hasAccount && source == QuickReviewSource.BOOKMARKS && filterRead && (media == QuickReviewMedia.NOVELS || !includePartial)) {
                Text("收藏默认计为已读；已重置的作品可重新回顾。", style = MaterialTheme.typography.bodySmall)
            }
            if (media != QuickReviewMedia.NOVELS) {
                ReviewFilterSwitch(
                    "保留首张已读、尚未看完的图组", includePartial, filterRead && !busy,
                    modifier = Modifier.padding(start = 16.dp),
                    description = "即使首张已读，也从第一张未读图片开始回顾。",
                    onChange = { includePartial = it }
                )
            }
            Text("每批作品数", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(20, 40, 80, 120, 0).forEach { preset ->
                    val selected = parsed == preset
                    FilterChip(
                        selected = selected,
                        onClick = { size = if (preset == 0) "" else preset.toString() },
                        label = { Text(if (preset == 0) "不限" else "$preset 件") },
                        enabled = !busy
                    )
                }
            }
            OutlinedTextField(size, { size = it }, singleLine = true, enabled = !busy,
                label = { Text("自定义每批作品数") }, placeholder = { Text("不限") }, isError = parsed == null,
                supportingText = { Text(if (parsed == null) "请输入正整数，或留空表示不限。" else "按作品计数，图组算 1 件；留空不限。保存后立即按新批次数生成。") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button(onClick = { next?.let(onSave) }, enabled = !busy && next != null && next != saved) { Text(saveLabel) }
        }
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

@Composable
private fun ReviewFilterSwitch(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
    onChange: (Boolean) -> Unit
) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = color) }
        }
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}
