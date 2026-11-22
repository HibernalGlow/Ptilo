package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.recommend

/**
 * 可离线渲染的确定性预览：展示滚动让位头部在展开/收起、竖屏/横屏、放大字体下的布局。
 * 不联网、不读写磁盘，仅用占位块模拟筛选栏与结果流。
 */
@Preview(name = "Scroll-away header · phone expanded", widthDp = 360, heightDp = 800)
@Composable
private fun ScrollAwayHeaderExpandedPreview() {
    ScrollAwayHeaderPreview(collapsed = false)
}

@Preview(name = "Scroll-away header · phone collapsed", widthDp = 360, heightDp = 800)
@Composable
private fun ScrollAwayHeaderCollapsedPreview() {
    ScrollAwayHeaderPreview(collapsed = true)
}

@Preview(name = "Scroll-away header · landscape", widthDp = 800, heightDp = 360)
@Composable
private fun ScrollAwayHeaderLandscapePreview() {
    ScrollAwayHeaderPreview(collapsed = false)
}

@Preview(name = "Scroll-away header · font 1.3", widthDp = 360, heightDp = 800, fontScale = 1.3f)
@Composable
private fun ScrollAwayHeaderLargeFontPreview() {
    ScrollAwayHeaderPreview(collapsed = false)
}

@Composable
private fun ScrollAwayHeaderPreview(collapsed: Boolean) {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            val state = remember {
                PtiloScrollAwayState(initialCollapsePx = if (collapsed) 4000f else 0f)
            }
            PtiloScrollAwayHeader(
                enabled = true,
                state = state,
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                header = { FakeSearchHeader() },
                content = { FakeResultFeed() }
            )
        }
    }
}

@Composable
private fun FakeSearchHeader() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().height(44.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("搜索标签、作品名或角色…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("插画", "小说", "画师").forEachIndexed { index, label ->
                Surface(
                    shape = CircleShape,
                    color = if (index == 0) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("热度预览", "近一月", "筛选 (2)").forEach { label ->
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("搜索预设 (1)", style = MaterialTheme.typography.labelLarge)
                Text("トレンカ・近一月 · 热度预览 · 自动监测", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun FakeResultFeed() {
    val cards = remember { (1..24).map { it } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(cards) { index ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().height(132.dp)
            ) {
                Text(
                    text = "搜索结果 ${index}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Preview(name = "Adaptive tabs · wide labels", widthDp = 420, heightDp = 96)
@Composable
private fun AdaptiveTabsWidePreview() {
    AdaptiveTabsPreview(widthDp = 420)
}

@Preview(name = "Adaptive tabs · narrow icons", widthDp = 200, heightDp = 96)
@Composable
private fun AdaptiveTabsNarrowPreview() {
    AdaptiveTabsPreview(widthDp = 200)
}

@Composable
private fun AdaptiveTabsPreview(widthDp: Int) {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            PtiloAdaptiveSegmentedTabs(
                tabs = listOf(
                    PtiloSegmentedTab("推荐内容", Res.drawable.recommend, true, {}),
                    PtiloSegmentedTab("热门标签", Res.drawable.label, false, {})
                ),
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                fillWidth = true
            )
        }
    }
}
