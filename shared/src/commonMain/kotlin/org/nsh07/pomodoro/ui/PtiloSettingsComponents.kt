package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear

/**
 * 跨平台设置详情页脚手架与开关行组件（从 desktopApp 抽离至 shared/commonMain，供所有设置子页复用）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailPaneScaffold(
    title: String,
    subtitle: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                LargeFlexibleTopAppBar(
                    title = { Text(title, fontFamily = LocalAppFonts.current.topBarTitle) },
                    subtitle = { Text(subtitle) },
                    navigationIcon = {
                        if (onBack != null) {
                            FilledTonalIconButton(
                                onClick = onBack,
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.padding(start = 8.dp)
                            ) {
                                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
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
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = bottomPadding,
                    start = 16.dp,
                    end = 16.dp
                ),
                modifier = Modifier.fillMaxSize(),
                content = content
            )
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
    onCheckedChange: (Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    SegmentedListItem(
        onClick = {
            haptic.performToggle(!checked)
            onCheckedChange(!checked)
        },
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        content = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = {
            Switch(
                checked = checked,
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
        },
        colors = listItemColors,
        shapes = segmentedListItemShapes(index, count)
    )
}
