package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.PrimeTagInfo
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette

@Preview(name = "Discover cards · light", widthDp = 412, heightDp = 920)
@Composable
private fun DiscoverCardsLightPreview() = DiscoverCardsPreviewHost(dark = false)

@Preview(name = "Discover cards · dark", widthDp = 412, heightDp = 920)
@Composable
private fun DiscoverCardsDarkPreview() = DiscoverCardsPreviewHost(dark = true)

@Preview(name = "Discover bento · phone light", widthDp = 412, heightDp = 700)
@Composable
private fun DiscoverBentoPhoneLightPreview() = DiscoverBentoPreviewHost(dark = false, tier = PtiloWindowTier.PHONE)

@Preview(name = "Discover bento · desktop dark", widthDp = 1120, heightDp = 600)
@Composable
private fun DiscoverBentoDesktopDarkPreview() = DiscoverBentoPreviewHost(dark = true, tier = PtiloWindowTier.DESKTOP)

@Composable
private fun DiscoverBentoPreviewHost(dark: Boolean, tier: PtiloWindowTier) {
    val settings = remember { PtiloSettings() }
    // 混合横/方/竖比例，用于直观检查 justified 排布是否真的消除了行内空白。
    val illusts = remember {
        listOf(
            bentoSample(1L, 1200, 1600, "星河夜曲 · 晨光"),
            bentoSample(2L, 1600, 900, "雨后电车站"),
            bentoSample(3L, 1000, 1000, "图书馆午后"),
            bentoSample(4L, 900, 1500, "夜航星图"),
            bentoSample(5L, 1800, 1000, "白昼梦境"),
            bentoSample(6L, 1100, 1500, "冬日温室"),
            bentoSample(7L, 1500, 1100, "海上列车")
        )
    }
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        CompositionLocalProvider(LocalPtiloOpenArtist provides { _, _ -> }) {
            Surface {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShelfSectionHeader(title = "Bento 自适应排布", accentIndex = 0)
                    PtiloDiscoverBentoGrid(
                        illusts = illusts,
                        settings = settings,
                        windowTier = tier,
                        onSelectIllust = {},
                        onQuickDownload = {}
                    )
                }
            }
        }
    }
}

private fun bentoSample(id: Long, width: Int, height: Int, title: String) = IllustSummaryDto(
    id = id,
    title = title,
    authorId = id * 10,
    authorName = "Artist $id",
    width = width,
    height = height,
    pageCount = 1,
    totalBookmarks = (id * 137).toInt(),
    totalViews = (id * 411).toInt(),
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = listOf("オリジナル"),
    previewUrl = ""
)

@Composable
private fun DiscoverCardsPreviewHost(dark: Boolean) {
    val settings = remember { PtiloSettings() }
    val sampleIllust = IllustSummaryDto(
        id = 1001L,
        title = "星河夜曲 · 晨光",
        authorId = 42L,
        authorName = "Starlight",
        width = 1200,
        height = 1600,
        pageCount = 1,
        totalBookmarks = 6540,
        totalViews = 18200,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = listOf("オリジナル", "星空"),
        previewUrl = "",
        authorAvatarUrl = ""
    )
    val sampleArticle = SpotlightArticleDto(
        id = 201L,
        title = "夜景与星轨：都市天际线专题特辑",
        category = "illust",
        subcategoryLabel = "特辑",
        publishDate = "2026-11-20T10:00:00+09:00"
    )
    val sampleTag = PrimeTagIndexItem(
        tag = PrimeTagInfo(name = "オリジナル", translated_name = "原创"),
        previewSquareUrls = emptyList()
    )

    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        CompositionLocalProvider(LocalPtiloOpenArtist provides { _, _ -> }) {
            Surface {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ShelfSectionHeader(
                        title = "特辑 pixivision",
                        subtitle = "官方精选专题企划与画师画集",
                        actionText = "查看全部",
                        onActionClick = {}
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DiscoverHeroModuleCard(
                            title = "漫画",
                            subtitle = "推荐漫画 · 官方连载",
                            icon = Res.drawable.palette,
                            containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                            contentColor = colorScheme.onPrimaryContainer,
                            iconBgColor = colorScheme.primary,
                            iconTint = colorScheme.onPrimary,
                            onClick = {},
                            modifier = Modifier.weight(1f)
                        )
                        DiscoverHeroModuleCard(
                            title = "小说",
                            subtitle = "推荐小说 · 精选阅读",
                            icon = Res.drawable.mobile_text,
                            containerColor = colorScheme.secondaryContainer.copy(alpha = 0.78f),
                            contentColor = colorScheme.onSecondaryContainer,
                            iconBgColor = colorScheme.secondary,
                            iconTint = colorScheme.onSecondary,
                            onClick = {},
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PrimeTagCard(
                            item = sampleTag,
                            settings = settings,
                            onClick = {}
                        )
                        DiscoverIllustHorizontalCard(
                            illust = sampleIllust,
                            settings = settings,
                            onClick = {},
                            onQuickDownload = {}
                        )
                    }

                    PixivisionCard(
                        article = sampleArticle,
                        settings = settings,
                        onClick = {}
                    )

                    DiscoverChipGroupCard(
                        title = "更多分类",
                        subtitle = "直达漫步、连载画单与专题频道",
                        entries = discoverCategoryEntries.take(6),
                        chipContainerColor = colorScheme.surfaceContainerHigh,
                        chipContentColor = colorScheme.onSurface,
                        onSelectChannel = {}
                    )

                    DiscoverPlazaBannerCard(onOpenPlaza = {})
                }
            }
        }
    }
}
