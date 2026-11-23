package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.switchColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import androidx.compose.ui.tooling.preview.Preview
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.theme.TomatoTheme

/**
 * 设置页内部快速跳转分区锚点（参考图 `1/3 · 导出 ⌄` 下拉胶囊）。
 */
data class SettingJumpSection(
    val title: String,
    val itemIndex: Int,
    val icon: DrawableResource? = null
)

/**
 * 跨平台设置详情页脚手架与开关行组件（支持顶部分区快速跳转胶囊下拉菜单）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailPaneScaffold(
    title: String,
    subtitle: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    sections: List<SettingJumpSection> = emptyList(),
    initialJumpItemIndex: Int? = null,
    footer: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val listState: LazyListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialJumpItemIndex) {
        if (initialJumpItemIndex != null && initialJumpItemIndex >= 0) {
            listState.animateScrollToItem(initialJumpItemIndex)
        }
    }

    val activeSectionIndex by remember(sections) {
        derivedStateOf {
            if (sections.isEmpty()) 0
            else {
                val firstVisible = listState.firstVisibleItemIndex
                sections.indexOfLast { it.itemIndex <= firstVisible }.coerceAtLeast(0)
            }
        }
    }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                LargeFlexibleTopAppBar(
                    title = { Text(title, fontFamily = LocalAppFonts.current.topBarTitle) },
                    subtitle = { Text(subtitle) },
                    navigationIcon = {
                        if (onBack != null) {
                            PtiloDisableSelection {
                                FilledTonalIconButton(
                                    onClick = onBack,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.padding(start = 8.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                                }
                            }
                        }
                    },
                    colors = detailPaneTopBarColors,
                    scrollBehavior = scrollBehavior
                )
            },
            containerColor = detailPaneTopBarColors.containerColor,
            modifier = Modifier
                .widthIn(max = PANE_MAX_WIDTH)
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                if (sections.size >= 2) {
                    SettingSectionJumpPill(
                        sections = sections,
                        activeIndex = activeSectionIndex,
                        onSelectSection = { target ->
                            scope.launch { listState.animateScrollToItem(target.itemIndex) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = if (footer == null) bottomPadding else 8.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    content = content
                )
                if (footer != null) {
                    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = bottomPadding)) { footer() }
                }
            }
        }
    }
}

/**
 * 参考图风格设置项快速跳转胶囊：
 * - 折叠态：`1/3` 计数徽章 + 图标 + 当前分区名 + 下拉箭头
 * - 展开态：圆角浮层菜单，带编号圆标与当前项圆点指示，点击平滑滚动到目标分区
 */
@Composable
fun SettingSectionJumpPill(
    sections: List<SettingJumpSection>,
    activeIndex: Int,
    onSelectSection: (SettingJumpSection) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val current = sections.getOrNull(activeIndex) ?: sections.first()

    PtiloDisableSelection {
        Box(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${activeIndex + 1}/${sections.size}",
                            style = typography.labelMedium,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    if (current.icon != null) {
                        Icon(
                            painter = painterResource(current.icon),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "· ${current.title}",
                        style = typography.labelLarge,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    painter = painterResource(Res.drawable.arrow_down),
                    contentDescription = "展开分区跳转",
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = colorScheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(min = 240.dp, max = 380.dp)
        ) {
            sections.forEachIndexed { idx, sec ->
                val isSelected = idx == activeIndex
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) colorScheme.primaryContainer
                                        else colorScheme.surfaceContainerHighest
                                    )
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = typography.labelSmall,
                                    color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                                )
                            }
                            if (sec.icon != null) {
                                Icon(
                                    painter = painterResource(sec.icon),
                                    contentDescription = null,
                                    tint = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = sec.title,
                                style = typography.bodyMedium,
                                color = if (isSelected) colorScheme.primary else colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primary)
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectSection(sec)
                    }
                )
            }
        }
    }
    }
}

@Composable
fun ExpressiveSwitchItem(
    checked: Boolean,
    icon: DrawableResource,
    title: String,
    description: String,
    index: Int,
    count: Int,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    SegmentedListItem(
        onClick = {
            haptic.performToggle(!checked)
            onCheckedChange(!checked)
        },
        enabled = enabled,
        modifier = modifier,
        leadingContent = {
            PtiloDisableSelection {
                Icon(painterResource(icon), contentDescription = null)
            }
        },
        content = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = {
            PtiloDisableSelection {
                Switch(
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = {
                        haptic.performToggle(it)
                        onCheckedChange(it)
                    },
                    thumbContent = {
                        Icon(
                            painter = painterResource(if (checked) Res.drawable.check else Res.drawable.clear),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    },
                    colors = switchColors
                )
            }
        },
        colors = listItemColors,
        shapes = segmentedListItemShapes(index, count)
    )
}

@Preview
@Composable
private fun PtiloSettingsComponentsPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingSectionJumpPill(
                    sections = listOf(
                        SettingJumpSection("连接方式", 0, Res.drawable.check),
                        SettingJumpSection("安全 DNS", 1, Res.drawable.clear)
                    ),
                    activeIndex = 0,
                    onSelectSection = {}
                )
                ExpressiveSwitchItem(
                    checked = true,
                    icon = Res.drawable.check,
                    title = "启用功能",
                    description = "测试开关组件及其手势安全性",
                    index = 0,
                    count = 1,
                    onCheckedChange = {}
                )
            }
        }
    }
}
