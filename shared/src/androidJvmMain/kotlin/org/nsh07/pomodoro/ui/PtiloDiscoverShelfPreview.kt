package org.nsh07.pomodoro.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.PrimeTagInfo
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Discover · phone light", widthDp = 412, heightDp = 860)
@Composable
private fun DiscoverShelfPhoneLightPreview() {
    DiscoverShelfPreviewHost(dark = false, windowTier = PtiloWindowTier.PHONE, initialReordering = false)
}

@Preview(name = "Discover · phone dark", widthDp = 412, heightDp = 860)
@Composable
private fun DiscoverShelfPhoneDarkPreview() {
    DiscoverShelfPreviewHost(dark = true, windowTier = PtiloWindowTier.PHONE, initialReordering = false)
}

@Preview(name = "Discover · desktop light", widthDp = 1120, heightDp = 820)
@Composable
private fun DiscoverShelfDesktopPreview() {
    DiscoverShelfPreviewHost(dark = false, windowTier = PtiloWindowTier.DESKTOP, initialReordering = false)
}

@Preview(name = "Discover · reorder mode", widthDp = 412, heightDp = 860)
@Composable
private fun DiscoverShelfReorderPreview() {
    DiscoverShelfPreviewHost(dark = false, windowTier = PtiloWindowTier.PHONE, initialReordering = true)
}

@Composable
private fun DiscoverShelfPreviewHost(
    dark: Boolean,
    windowTier: PtiloWindowTier,
    initialReordering: Boolean
) {
    var order by remember { mutableStateOf(DiscoverShelfModule.defaultOrder) }
    var reordering by remember { mutableStateOf(initialReordering) }
    val settings = remember { PtiloSettings() }

    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        CompositionLocalProvider(
            LocalPtiloUpdateFeedLayout provides { _, _ -> },
            LocalPtiloOpenArtist provides { _, _ -> }
        ) {
            Surface {
                PtiloDiscoverShelfContent(
                    shelves = sampleDiscoverShelves(),
                    isLoading = false,
                    error = null,
                    moduleOrder = order,
                    isReordering = reordering,
                    showChannels = false,
                    settings = settings,
                    windowTier = windowTier,
                    selectedId = 1L,
                    isLoggedIn = false,
                    bottomPadding = 16.dp,
                    canCustomizeOrder = true,
                    onToggleReordering = { reordering = !reordering },
                    onUpdateModuleOrder = { order = it },
                    onResetModuleOrder = { order = DiscoverShelfModule.defaultOrder }
                )
            }
        }
    }
}

private fun sampleDiscoverShelves(): ShaftDiscoverShelvesDto = ShaftDiscoverShelvesDto(
    spotlightArticles = listOf(
        SpotlightArticleDto(
            id = 101L,
            title = "秋日斜阳下的城市剪影特辑",
            category = "illust",
            subcategoryLabel = "特辑",
            publishDate = "2026-11-18T00:00:00+09:00"
        ),
        SpotlightArticleDto(
            id = 102L,
            title = "机械翼与星象仪：幻想建筑设定精选",
            category = "illust",
            subcategoryLabel = "世界观",
            publishDate = "2026-11-15T00:00:00+09:00"
        )
    ),
    primeTags = listOf(
        PrimeTagIndexItem(tag = PrimeTagInfo(name = "オリジナル", translated_name = "原创")),
        PrimeTagIndexItem(tag = PrimeTagInfo(name = "風景", translated_name = "风景")),
        PrimeTagIndexItem(tag = PrimeTagInfo(name = "アークナイツ", translated_name = "明日方舟"))
    ),
    latest = listOf(
        sampleIllust(id = 1L, title = "抚云间 · 晨雾", authorName = "HibernalGlow", totalBookmarks = 1280),
        sampleIllust(id = 2L, title = "雨后电车站", authorName = "Mina", totalBookmarks = 640),
        sampleIllust(id = 3L, title = "图书馆午后", authorName = "Sora", totalBookmarks = 920)
    ),
    recentHot = listOf(
        sampleIllust(id = 11L, title = "夜航星图", authorName = "Kuro", totalBookmarks = 8420),
        sampleIllust(id = 12L, title = "白昼梦境", authorName = "Yuki", totalBookmarks = 5310)
    ),
    siteRecommend = listOf(
        sampleIllust(id = 21L, title = "冬日温室", authorName = "Aoi", totalBookmarks = 15200),
        sampleIllust(id = 22L, title = "海上列车", authorName = "Ren", totalBookmarks = 11800)
    )
)

private fun sampleIllust(
    id: Long,
    title: String,
    authorName: String,
    totalBookmarks: Int
) = IllustSummaryDto(
    id = id,
    title = title,
    authorId = id * 10,
    authorName = authorName,
    width = 1200,
    height = 1600,
    pageCount = 1,
    totalBookmarks = totalBookmarks,
    totalViews = totalBookmarks * 3,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = listOf("オリジナル"),
    previewUrl = ""
)
