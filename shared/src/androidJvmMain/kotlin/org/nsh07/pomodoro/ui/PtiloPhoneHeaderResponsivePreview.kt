package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "推荐页顶栏 · 400dp (2670×1200 @3.0)", widthDp = 400, heightDp = 180, showBackground = true)
@Composable
private fun RecommendHeaderPhone400Preview() {
    PhoneHeaderPreviewHost(dark = true) { settings ->
        PtiloRecommendHeader(
            pages = listOf("推荐内容", "热门标签", "R-18 专区"),
            basePages = listOf("推荐内容", "热门标签"),
            currentPage = 0,
            r18PageIndex = 2,
            lens = PtiloMediaLens.ALL,
            onSelectLens = {},
            hasRecommendItems = true,
            hasR18Items = true,
            r18Mode = R18ChannelMode.DAY_R18,
            showR18Tab = true,
            isLoading = false,
            r18Loading = false,
            isLoggedIn = true,
            isCompact = true,
            settings = settings,
            hasMediaLens = true,
            accountId = 1L,
            onSelectPage = {},
            onOpenRecall = {},
            onToggleR18 = {},
            onRefresh = {},
            onOpenLogin = {}
        )
    }
}

@Preview(name = "推荐页顶栏 · 360dp 窄屏基准", widthDp = 360, heightDp = 190, showBackground = true)
@Composable
private fun RecommendHeaderPhone360Preview() {
    PhoneHeaderPreviewHost(dark = false) { settings ->
        PtiloRecommendHeader(
            pages = listOf("推荐内容", "热门标签", "R-18 专区"),
            basePages = listOf("推荐内容", "热门标签"),
            currentPage = 1,
            r18PageIndex = 2,
            lens = PtiloMediaLens.PICTURES,
            onSelectLens = {},
            hasRecommendItems = true,
            hasR18Items = true,
            r18Mode = R18ChannelMode.DAY_R18,
            showR18Tab = true,
            isLoading = false,
            r18Loading = false,
            isLoggedIn = false,
            isCompact = true,
            settings = settings,
            hasMediaLens = true,
            accountId = 1L,
            onSelectPage = {},
            onOpenRecall = {},
            onToggleR18 = {},
            onRefresh = {},
            onOpenLogin = {}
        )
    }
}

@Preview(name = "关注动态顶栏 · 400dp (2670×1200 @3.0)", widthDp = 400, heightDp = 160, showBackground = true)
@Composable
private fun FollowingHeaderPhone400Preview() {
    PhoneHeaderPreviewHost(dark = true) {
        PtiloFollowingHeader(
            lens = PtiloMediaLens.PICTURES,
            onSelectLens = {},
            restrict = "all",
            isPhone = true,
            isLoggedIn = true,
            isLoading = false,
            hasMediaLens = true,
            accountId = 1L,
            counts = mapOf(
                PtiloMediaLens.ALL to 42,
                PtiloMediaLens.PICTURES to 30,
                PtiloMediaLens.NOVELS to 12
            ),
            onOpenRecall = {},
            onOpenLogin = {},
            onRefresh = {}
        )
    }
}

@Preview(name = "关注动态顶栏 · 360dp 窄屏基准", widthDp = 360, heightDp = 170, showBackground = true)
@Composable
private fun FollowingHeaderPhone360Preview() {
    PhoneHeaderPreviewHost(dark = false) {
        PtiloFollowingHeader(
            lens = PtiloMediaLens.ALL,
            onSelectLens = {},
            restrict = "public",
            isPhone = true,
            isLoggedIn = false,
            isLoading = false,
            hasMediaLens = true,
            accountId = 1L,
            counts = mapOf(
                PtiloMediaLens.ALL to 18,
                PtiloMediaLens.PICTURES to 15,
                PtiloMediaLens.NOVELS to 3
            ),
            onOpenRecall = {},
            onOpenLogin = {},
            onRefresh = {}
        )
    }
}

@Preview(name = "插画卡片动态两行标签 · 400dp 2列", widthDp = 400, heightDp = 320, showBackground = true)
@Composable
private fun CardTwoLineTagsPhone400Preview() {
    PhoneCardTwoLineTagsPreviewContent(dark = false)
}

@Preview(name = "插画卡片动态两行标签 · 360dp 深色", widthDp = 360, heightDp = 320, showBackground = true)
@Composable
private fun CardTwoLineTagsPhone360Preview() {
    PhoneCardTwoLineTagsPreviewContent(dark = true)
}

@Composable
private fun PhoneCardTwoLineTagsPreviewContent(dark: Boolean) {
    val first = remember {
        IllustSummaryDto(
            id = 2001L,
            title = "夏きあちゃん",
            authorId = 88L,
            authorName = "街子まき",
            width = 1000,
            height = 1480,
            pageCount = 3,
            totalBookmarks = 2400,
            totalViews = 9800,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("萍亚(きあ)", "萍亚", "女の子", "水着", "海辺", "青髪", "オリジナル"),
            previewUrl = ""
        )
    }
    val second = remember {
        IllustSummaryDto(
            id = 2002L,
            title = "小游戏",
            authorId = 89L,
            authorName = "sheep",
            width = 1000,
            height = 1480,
            pageCount = 2,
            totalBookmarks = 1850,
            totalViews = 7600,
            isBookmarked = true,
            isAi = false,
            isR18 = false,
            tags = listOf("裸足脚底", "搔痒", "足裏", "くすぐり", "女の子", "オリジナル", "イラスト", "タイツ", "青髪"),
            previewUrl = ""
        )
    }

    PhoneHeaderPreviewHost(dark = dark) { settings ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                PtiloIllustMasonryCard(
                    illust = first,
                    settings = settings,
                    selected = false,
                    onClick = {},
                    onDownload = {},
                    onOpenArtist = {}
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                PtiloIllustMasonryCard(
                    illust = second,
                    settings = settings,
                    selected = false,
                    onClick = {},
                    onDownload = {},
                    onOpenArtist = {}
                )
            }
        }
    }
}

@Composable
private fun PhoneHeaderPreviewHost(
    dark: Boolean,
    content: @Composable (PtiloSettings) -> Unit
) {
    val settings = remember { PtiloSettings() }
    CompositionLocalProvider(LocalInspectionMode provides true) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            ProvideExpressiveShapes(settings = settings) {
                Surface(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        content(settings)
                    }
                }
            }
        }
    }
}
