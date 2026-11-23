package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchSortType
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.query_stats

/**
 * 确定性离线 Compose Preview：
 * 验证「搜索」与「设置」在悬浮气泡态（收起+关闭按钮）与主界面普通态（转为悬浮气泡按钮）下的顶栏操作行为，
 * 严格覆盖 360dp 窄屏紧凑基线与宽屏平板基线，保证按钮与 Tab 标签永不争抢空间。
 */

// =========================================================================
// 1. 搜索页顶栏操作栏预览
// =========================================================================

@Preview(name = "Search Bubble · 360dp Compact · Light", widthDp = 360, heightDp = 640)
@Composable
private fun SearchBubbleHeaderCompactLightPreview() {
    SearchHeaderPreviewHarness(inBubble = true, dark = false, widthDp = 360)
}

@Preview(name = "Search Bubble · 360dp Compact · Dark", widthDp = 360, heightDp = 640)
@Composable
private fun SearchBubbleHeaderCompactDarkPreview() {
    SearchHeaderPreviewHarness(inBubble = true, dark = true, widthDp = 360)
}

@Preview(name = "Search PopOut · 360dp Compact · Light", widthDp = 360, heightDp = 640)
@Composable
private fun SearchPopOutHeaderCompactLightPreview() {
    SearchHeaderPreviewHarness(inBubble = false, dark = false, widthDp = 360)
}

@Preview(name = "Search Bubble · Wide Tablet (840dp) · Light", widthDp = 840, heightDp = 600)
@Composable
private fun SearchBubbleHeaderWidePreview() {
    SearchHeaderPreviewHarness(inBubble = true, dark = false, widthDp = 840)
}

@Preview(name = "Search PopOut · Wide Tablet (840dp) · Light", widthDp = 840, heightDp = 600)
@Composable
private fun SearchPopOutHeaderWidePreview() {
    SearchHeaderPreviewHarness(inBubble = false, dark = false, widthDp = 840)
}

// =========================================================================
// 2. 设置页顶栏操作栏预览
// =========================================================================

@Preview(name = "Settings Bubble · 360dp Compact · Light", widthDp = 360, heightDp = 640)
@Composable
private fun SettingsBubbleHeaderCompactLightPreview() {
    SettingsHeaderPreviewHarness(inBubble = true, dark = false, widthDp = 360)
}

@Preview(name = "Settings Bubble · 360dp Compact · Dark", widthDp = 360, heightDp = 640)
@Composable
private fun SettingsBubbleHeaderCompactDarkPreview() {
    SettingsHeaderPreviewHarness(inBubble = true, dark = true, widthDp = 360)
}

@Preview(name = "Settings PopOut · 360dp Compact · Light", widthDp = 360, heightDp = 640)
@Composable
private fun SettingsPopOutHeaderCompactLightPreview() {
    SettingsHeaderPreviewHarness(inBubble = false, dark = false, widthDp = 360)
}

@Preview(name = "Settings Bubble · Wide Tablet (840dp) · Light", widthDp = 840, heightDp = 600)
@Composable
private fun SettingsBubbleHeaderWidePreview() {
    SettingsHeaderPreviewHarness(inBubble = true, dark = false, widthDp = 840)
}

@Preview(name = "Settings PopOut · Wide Tablet (840dp) · Light", widthDp = 840, heightDp = 600)
@Composable
private fun SettingsPopOutHeaderWidePreview() {
    SettingsHeaderPreviewHarness(inBubble = false, dark = false, widthDp = 840)
}

// =========================================================================
// 3. 搜索与设置完整组合预览
// =========================================================================

@Preview(name = "Search & Settings Bubble Headers · Combined 360dp", widthDp = 360, heightDp = 800)
@Composable
private fun CombinedBubbleHeadersPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Text(
                    text = "气泡操作栏视觉验收 (360dp)",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.primary
                )

                Text(
                    text = "1. 搜索页顶栏（气泡展开态：收起 + 关闭）",
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
                SearchHeaderMockCard(inBubble = true)

                Text(
                    text = "2. 搜索页顶栏（非气泡态：转为悬浮气泡）",
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
                SearchHeaderMockCard(inBubble = false)

                Text(
                    text = "3. 设置页顶栏（气泡展开态：收起 + 关闭）",
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
                SettingsHeaderMockCard(inBubble = true)

                Text(
                    text = "4. 设置页顶栏（非气泡态：转为悬浮气泡）",
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
                SettingsHeaderMockCard(inBubble = false)
            }
        }
    }
}

// =========================================================================
// 4. 预览辅助 Harness 与组件
// =========================================================================

@Composable
private fun SearchHeaderPreviewHarness(
    inBubble: Boolean,
    dark: Boolean,
    widthDp: Int
) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            Surface(
                color = colorScheme.background,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (widthDp <= 400) 12.dp else 24.dp, vertical = 16.dp)
                ) {
                    SearchHeaderActionMock(
                        inBubble = inBubble,
                        onPopOut = {},
                        onMinimize = {},
                        onClose = {}
                    )
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.query_stats),
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "搜索标签、作品名或角色…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHeaderPreviewHarness(
    inBubble: Boolean,
    dark: Boolean,
    widthDp: Int
) {
    CompositionLocalProvider(LocalInspectionMode provides true) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            Surface(
                color = colorScheme.background,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsHeaderActionMock(
                        inBubble = inBubble,
                        onBack = {},
                        onPopOut = {},
                        onMinimize = {},
                        onClose = {}
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SearchHeaderActionMock(
    inBubble: Boolean,
    onPopOut: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit
) {
    var localRanking by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        PtiloConnectedTabGroup(
            items = listOf(false, true),
            selectedItem = localRanking,
            label = { if (it) "本地热度榜" else "在线搜索" },
            onSelect = { localRanking = it },
            fillWidth = true,
            modifier = Modifier.weight(1f)
        )
        if (inBubble) {
            FilledTonalIconButton(
                onClick = onMinimize,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(painterResource(Res.drawable.arrow_down), contentDescription = "收起为气泡")
            }
            FilledTonalIconButton(
                onClick = onClose,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
            }
        } else {
            FilledTonalIconButton(
                onClick = onPopOut,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(painterResource(Res.drawable.open_in_browser), contentDescription = "转为悬浮气泡")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsHeaderActionMock(
    inBubble: Boolean,
    onBack: (() -> Unit)?,
    onPopOut: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit
) {
    TopAppBar(
        navigationIcon = {
            if (onBack != null) {
                FilledTonalIconButton(
                    onClick = onBack,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp).size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                }
            }
        },
        title = {
            Text(
                "设置",
                style = LocalTextStyle.current.copy(
                    fontFamily = LocalAppFonts.current.topBarTitle,
                    fontSize = 32.sp,
                    lineHeight = 32.sp
                )
            )
        },
        actions = {
            if (inBubble) {
                FilledTonalIconButton(
                    onClick = onMinimize,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.padding(end = 4.dp).size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_down), contentDescription = "收起为气泡")
                }
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.padding(end = 8.dp).size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                }
            } else {
                FilledTonalIconButton(
                    onClick = onPopOut,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.padding(end = 8.dp).size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.open_in_browser), contentDescription = "转为悬浮气泡")
                }
            }
        },
        colors = topBarColors
    )
}

@Composable
private fun SearchHeaderMockCard(inBubble: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(8.dp)) {
            SearchHeaderActionMock(
                inBubble = inBubble,
                onPopOut = {},
                onMinimize = {},
                onClose = {}
            )
        }
    }
}

@Composable
private fun SettingsHeaderMockCard(inBubble: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        SettingsHeaderActionMock(
            inBubble = inBubble,
            onBack = {},
            onPopOut = {},
            onMinimize = {},
            onClose = {}
        )
    }
}
