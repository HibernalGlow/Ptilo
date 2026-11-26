package org.nsh07.pomodoro.ui.quickreview.stack

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.DetailPaneScaffold
import org.nsh07.pomodoro.ui.SettingJumpSection
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.palette
import kotlin.math.roundToInt

@Immutable
private data class PlaygroundArtCard(
    val id: String,
    val title: String,
    val author: String,
    val pageCount: Int,
    val bookmarks: Int,
    val tags: List<String>,
    val gradient: List<Color>,
)

private val SAMPLE_PLAYGROUND_CARDS = listOf(
    PlaygroundArtCard(
        id = "demo-1",
        title = "云海天台与白羽",
        author = "画师 · 雾屿",
        pageCount = 4,
        bookmarks = 6840,
        tags = listOf("原创", "光影", "云海"),
        gradient = listOf(Color(0xFF284B63), Color(0xFF3C6E71), Color(0xFF84A98C))
    ),
    PlaygroundArtCard(
        id = "demo-2",
        title = "雨夜电车终点站",
        author = "画师 · 澄川",
        pageCount = 1,
        bookmarks = 4210,
        tags = listOf("夜景", "赛博", "雨景"),
        gradient = listOf(Color(0xFF2B2D42), Color(0xFF5C4D7D), Color(0xFFB56576))
    ),
    PlaygroundArtCard(
        id = "demo-3",
        title = "盛夏汽水与海堤",
        author = "画师 · 汐月",
        pageCount = 3,
        bookmarks = 9150,
        tags = listOf("夏日", "风景", "透明感"),
        gradient = listOf(Color(0xFF005F73), Color(0xFF0A9396), Color(0xFF94D2BD))
    ),
    PlaygroundArtCard(
        id = "demo-4",
        title = "红叶古寺回廊",
        author = "画师 · 枫桥",
        pageCount = 2,
        bookmarks = 3390,
        tags = listOf("秋色", "和风", "建筑"),
        gradient = listOf(Color(0xFF6A040F), Color(0xFF9D0208), Color(0xFFE85D04))
    ),
    PlaygroundArtCard(
        id = "demo-5",
        title = "星轨天文台穹顶",
        author = "画师 · 曜辰",
        pageCount = 6,
        bookmarks = 11200,
        tags = listOf("星空", "幻想", "多图"),
        gradient = listOf(Color(0xFF10002B), Color(0xFF3C096C), Color(0xFF7B2CBF))
    ),
    PlaygroundArtCard(
        id = "demo-6",
        title = "午后温室植物志",
        author = "画师 · 青苔",
        pageCount = 1,
        bookmarks = 2780,
        tags = listOf("治愈", "植物", "厚涂"),
        gradient = listOf(Color(0xFF1B4332), Color(0xFF40916C), Color(0xFF95D5B2))
    ),
    PlaygroundArtCard(
        id = "demo-7",
        title = "雪原灯塔守望者",
        author = "画师 · 霜落",
        pageCount = 5,
        bookmarks = 5430,
        tags = listOf("雪景", "氛围", "插画"),
        gradient = listOf(Color(0xFF1D3557), Color(0xFF457B9D), Color(0xFFA8DADC))
    ),
    PlaygroundArtCard(
        id = "demo-8",
        title = "落日钟楼与飞鸟",
        author = "画师 · 暮光",
        pageCount = 1,
        bookmarks = 4690,
        tags = listOf("黄昏", "剪影", "故事感"),
        gradient = listOf(Color(0xFF7F4F24), Color(0xFFC8553D), Color(0xFFF28F3B))
    ),
)

private enum class StackFeelPreset(val label: String, val config: StackReviewConfig) {
    BALANCED("默认平衡", StackReviewConfig()),
    SNAPPY(
        "灵敏轻甩",
        StackReviewConfig(
            switchThresholdFraction = 0.14f,
            expandThresholdFraction = 0.58f,
            switchVelocityPxPerSec = 950f,
            springDampingRatio = 0.80f,
            springStiffness = 500f,
        )
    ),
    DELIBERATE(
        "沉稳阻尼",
        StackReviewConfig(
            switchThresholdFraction = 0.24f,
            expandThresholdFraction = 0.74f,
            switchVelocityPxPerSec = 1650f,
            peekDistanceDp = 15f,
            springDampingRatio = 0.94f,
            springStiffness = 300f,
        )
    ),
}

/**
 * 设置页内的 StackReviewEngine 交互原型测试区：
 * - 完全离线可交互，内置 8 张示例卡片，直接验证堆叠、短拖切卡、长拖多卡展开与历史撤销；
 * - 实时展示状态机阶段与拖拽进度，并开放全部核心物理/几何参数供自由调优。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun StackReviewPlaygroundPane(
    settings: PtiloSettings = PtiloSettings(),
    onUpdateSettings: (PtiloSettings) -> Unit = {},
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
) {
    val jumpSections = remember {
        listOf(
            SettingJumpSection("交互原型舞台", 0, Res.drawable.grid_view),
            SettingJumpSection("手感预设与阈值", 2, Res.drawable.bolt),
            SettingJumpSection("几何与弹簧参数", 4, Res.drawable.palette),
        )
    }

    val persistedConfig = settings.ptiloExtensions.stackReview.normalized()
    var config by remember(persistedConfig) { mutableStateOf(persistedConfig) }
    val updateConfig: (StackReviewConfig) -> Unit = { next ->
        val normalized = next.normalized()
        config = normalized
        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(stackReview = normalized)
            )
        )
    }
    var bookmarkedIds by remember { mutableStateOf(setOf("demo-3", "demo-5")) }
    val deckItems = remember {
        SAMPLE_PLAYGROUND_CARDS.map { StackReviewItem(id = it.id, content = it) }
    }
    val stackState = rememberStackReviewState(items = deckItems, config = config)

    DetailPaneScaffold(
        title = "卡片栈回顾原型",
        subtitle = "StackReviewEngine 交互实验室 · 下拉短拖切卡 / 长拖展开多卡",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0: 交互测试舞台
        item(key = "stack-stage") {
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "交互测试区",
                                style = typography.titleMediumEmphasized,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "向下轻拖切下一张，深拉超过 ${(config.expandThresholdFraction * 100).roundToInt()}% 展开多卡",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ) {
                            Text(
                                text = stackState.phase.name,
                                style = typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                maxLines = 1
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(410.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(colorScheme.surfaceContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        StackReviewEngine(state = stackState) { item, isExpanded, isFocused ->
                            PlaygroundSampleCardBody(
                                card = item.content,
                                isExpanded = isExpanded,
                                isFocused = isFocused,
                                bookmarked = item.id in bookmarkedIds,
                                onToggleBookmark = {
                                    bookmarkedIds = if (item.id in bookmarkedIds) {
                                        bookmarkedIds - item.id
                                    } else {
                                        bookmarkedIds + item.id
                                    }
                                }
                            )
                        }
                    }

                    // 实时遥测与快捷控制栏
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TelemetryChip("当前 ${stackState.currentIndex + 1}/${stackState.items.size}")
                        TelemetryChip("历史 ${stackState.historyIds.size}")
                        TelemetryChip("进度 ${(stackState.dragProgress * 100).roundToInt()}%")
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { stackState.undo() },
                            enabled = stackState.canUndo && !stackState.isSettling,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("撤销上一张", maxLines = 1, softWrap = false)
                        }
                        FilledTonalButton(
                            onClick = { stackState.triggerSwitchNext() },
                            enabled = stackState.phase == ReviewPhase.Collapsed && stackState.hasNext,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("切换下一张", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                if (stackState.phase == ReviewPhase.Expanded) stackState.collapse()
                                else stackState.triggerExpand()
                            },
                            enabled = stackState.phase == ReviewPhase.Expanded || (stackState.phase == ReviewPhase.Collapsed && stackState.hasNext),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                if (stackState.phase == ReviewPhase.Expanded) "收起堆叠" else "展开多卡",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        TextButton(onClick = { stackState.resetDeck() }) {
                            Text("重置队列", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // 1: 启用开关、预设与重置
        item(key = "stack-presets") {
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlaygroundSwitchRow(
                        title = "在快速回顾中启用卡片栈模式",
                        subtitle = "开启后快速回顾默认使用卡片栈空间视图，下方调优参数实时同步并持久化",
                        checked = settings.ptiloExtensions.quickReviewUseStackMode,
                        onCheckedChange = { enabled ->
                            onUpdateSettings(
                                settings.copy(
                                    ptiloExtensions = settings.ptiloExtensions.copy(
                                        quickReviewUseStackMode = enabled
                                    )
                                )
                            )
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "手感预设",
                            style = typography.titleSmallEmphasized,
                            color = colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { updateConfig(StackReviewConfig()) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("恢复默认", style = typography.labelMedium)
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StackFeelPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = config == preset.config.normalized(),
                                onClick = { updateConfig(preset.config) },
                                shape = CircleShape,
                                label = { Text(preset.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        }

        // 2: 手势与双阈值参数
        item(key = "stack-thresholds") {
            PlaygroundParamSection(title = "手势与双阈值") {
                PlaygroundSliderRow(
                    label = "短拖切换阈值",
                    valueText = "${(config.switchThresholdFraction * 100).roundToInt()}%",
                    value = config.switchThresholdFraction,
                    valueRange = 0.10f..0.45f,
                    onValueChange = { updateConfig(config.copy(switchThresholdFraction = it)) }
                )
                PlaygroundSliderRow(
                    label = "长拖展开阈值",
                    valueText = "${(config.expandThresholdFraction * 100).roundToInt()}%",
                    value = config.expandThresholdFraction,
                    valueRange = 0.45f..0.90f,
                    onValueChange = { updateConfig(config.copy(expandThresholdFraction = it)) }
                )
                PlaygroundSliderRow(
                    label = "快速甩卡速度阈值",
                    valueText = "${config.switchVelocityPxPerSec.roundToInt()} px/s",
                    value = config.switchVelocityPxPerSec,
                    valueRange = 600f..2600f,
                    onValueChange = { updateConfig(config.copy(switchVelocityPxPerSec = it)) }
                )
            }
        }

        // 3: 堆叠与展开几何参数
        item(key = "stack-geometry") {
            PlaygroundParamSection(title = "堆叠与展开几何") {
                PlaygroundSliderRow(
                    label = "基础露边距离 (P)",
                    valueText = "${config.peekDistanceDp.roundToInt()} dp",
                    value = config.peekDistanceDp,
                    valueRange = 6f..24f,
                    onValueChange = { updateConfig(config.copy(peekDistanceDp = it)) }
                )
                PlaygroundSliderRow(
                    label = "几何级数衰减系数 (r)",
                    valueText = "${(config.peekDecayRatio * 100).roundToInt()}%",
                    value = config.peekDecayRatio,
                    valueRange = 0.30f..0.70f,
                    onValueChange = { updateConfig(config.copy(peekDecayRatio = it)) }
                )
                PlaygroundSliderRow(
                    label = "背景卡片渲染层数",
                    valueText = "${config.visibleBackgroundCards} 层",
                    value = config.visibleBackgroundCards.toFloat(),
                    valueRange = 2f..4f,
                    steps = 1,
                    onValueChange = { updateConfig(config.copy(visibleBackgroundCards = it.roundToInt())) }
                )
                PlaygroundSliderRow(
                    label = "展开单卡高度占比",
                    valueText = "${(config.expandedCardHeightFraction * 100).roundToInt()}%",
                    value = config.expandedCardHeightFraction,
                    valueRange = 0.34f..0.56f,
                    onValueChange = { updateConfig(config.copy(expandedCardHeightFraction = it)) }
                )
                PlaygroundSliderRow(
                    label = "展开过渡起点 (smoothstep)",
                    valueText = "${(config.expandSmoothstepStart * 100).roundToInt()}%",
                    value = config.expandSmoothstepStart,
                    valueRange = 0.15f..0.55f,
                    onValueChange = { updateConfig(config.copy(expandSmoothstepStart = it)) }
                )
            }
        }

        // 4: 弹簧物理与附加手感开关
        item(key = "stack-physics") {
            PlaygroundParamSection(title = "物理动效与手感") {
                PlaygroundSliderRow(
                    label = "弹簧阻尼比",
                    valueText = "${(config.springDampingRatio * 100).roundToInt()}%",
                    value = config.springDampingRatio,
                    valueRange = 0.65f..1.0f,
                    onValueChange = { updateConfig(config.copy(springDampingRatio = it)) }
                )
                PlaygroundSliderRow(
                    label = "弹簧刚度",
                    valueText = "${config.springStiffness.roundToInt()}",
                    value = config.springStiffness,
                    valueRange = 180f..700f,
                    onValueChange = { updateConfig(config.copy(springStiffness = it)) }
                )
                PlaygroundSwitchRow(
                    title = "卡片微倾斜旋转",
                    subtitle = "拖拽与背景层叠时附加轻微 Z 轴倾角",
                    checked = config.enableRotation,
                    onCheckedChange = { updateConfig(config.copy(enableRotation = it)) }
                )
                PlaygroundSwitchRow(
                    title = "橡皮筋过度拖拽阻尼",
                    subtitle = "超出最大拖拽距离或向上反向拉动时渐近阻尼回弹",
                    checked = config.enableRubberBand,
                    onCheckedChange = { updateConfig(config.copy(enableRubberBand = it)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaygroundSampleCardBody(
    card: PlaygroundArtCard,
    isExpanded: Boolean,
    isFocused: Boolean,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(card.gradient))
    ) {
        // 顶部角标行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (card.pageCount > 1) {
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.48f)) {
                        Text(
                            text = "${card.pageCount}P",
                            style = typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (isExpanded && isFocused) {
                    Surface(shape = CircleShape, color = colorScheme.primaryContainer.copy(alpha = 0.92f)) {
                        Text(
                            text = "下一张",
                            style = typography.labelSmall,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = onToggleBookmark,
                shape = CircleShape,
                color = if (bookmarked) colorScheme.tertiaryContainer else Color.Black.copy(alpha = 0.42f),
                contentColor = if (bookmarked) colorScheme.onTertiaryContainer else Color.White
            ) {
                Text(
                    text = if (bookmarked) "♥ 已收藏" else "♡ 收藏",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // 底部作品信息浮层
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
                .padding(horizontal = 16.dp, vertical = if (isExpanded) 12.dp else 16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = card.title,
                    style = if (isExpanded) typography.titleMedium else typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = card.author,
                        style = typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "· 收藏 ${card.bookmarks}",
                        style = typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1
                    )
                }
                if (!isExpanded) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        card.tags.forEach { tag ->
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(text: String) {
    Surface(
        shape = CircleShape,
        color = colorScheme.secondaryContainer.copy(alpha = 0.65f),
        contentColor = colorScheme.onSecondaryContainer
    ) {
        Text(
            text = text,
            style = typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun PlaygroundParamSection(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun PlaygroundSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = typography.bodySmall,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(
                text = valueText,
                style = typography.labelMedium,
                color = colorScheme.primary,
                maxLines = 1
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PlaygroundSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = typography.bodyMedium, color = colorScheme.onSurface)
            Text(
                subtitle,
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Preview(name = "StackReviewPlayground · Light 360dp", widthDp = 360, heightDp = 780)
@Composable
private fun StackReviewPlaygroundLightPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        StackReviewPlaygroundPane(bottomPadding = 24.dp, onBack = {})
    }
}

@Preview(name = "StackReviewPlayground · Dark 360dp", widthDp = 360, heightDp = 780)
@Composable
private fun StackReviewPlaygroundDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        StackReviewPlaygroundPane(bottomPadding = 24.dp, onBack = {})
    }
}
