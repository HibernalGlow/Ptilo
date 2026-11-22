package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.ArtworkCardSettings
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Recommended artists · masonry · light", widthDp = 412, heightDp = 840)
@Composable
private fun RecommendedArtistsMasonryPreview() = RecommendedArtistsPreview(FeedLayoutMode.MASONRY, dark = false)

@Preview(name = "Recommended artists · social · dark", widthDp = 412, heightDp = 840)
@Composable
private fun RecommendedArtistsSocialPreview() = RecommendedArtistsPreview(FeedLayoutMode.SOCIAL, dark = true)

@Preview(name = "Recommended artists · desktop · masonry", widthDp = 1000, heightDp = 900)
@Composable
private fun RecommendedArtistsDesktopPreview() = RecommendedArtistsPreview(FeedLayoutMode.MASONRY, dark = false)

@Composable
private fun RecommendedArtistsPreview(layout: FeedLayoutMode, dark: Boolean) {
    val settings = remember(layout) {
        PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(
                recommendedArtistsFeedLayout = layout,
                recommendedArtistPreviewCount = 3
            ),
            cards = ArtworkCardSettings(cardShowQuickDownload = true),
        )
    }
    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalPtiloOpenArtist provides { _, _ -> },
        LocalPtiloUpdateFeedLayout provides { _, _ -> }
    ) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            Surface {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("推荐画师", style = typography.titleLarge)
                            Text("每位画师展示 3 张作品 · 共 3 位", style = typography.bodySmall)
                        }
                        PtiloFeedLayoutSwitch(FeedLayoutDestination.RECOMMENDED_ARTISTS, settings)
                    }
                    PtiloRecommendedArtistsFeed(
                        sections = previewRecommendedSections,
                        settings = settings,
                        layoutMode = layout,
                        selectedId = null,
                        previewCount = 3,
                        hasMore = true,
                        loadingMore = false,
                        loadError = null,
                        onLoadMore = {},
                        onArtistShown = {},
                        onRetryArtist = {},
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenArtist = { _, _ -> }
                    )
                }
            }
        }
    }
}

private val previewRecommendedSections = listOf(
    RecommendedArtistSection(
        artist = UserSummaryDto(11, "海风与纸", "paperwind", ""),
        works = listOf(
            previewIllust(1101, "沿着海岸回家", 1160, 780, "海辺", "夕方"),
            previewIllust(1102, "深夜车站的最后一班车", 780, 1180, "夜行", "オリジナル"),
            previewIllust(1103, "冬日速写三张", 900, 900, "スケッチ", "冬")
        )
    ),
    RecommendedArtistSection(
        artist = UserSummaryDto(12, "夜行猫", "nightcat", ""),
        works = listOf(
            previewIllust(1201, "雨后的霓虹街角", 1080, 1350, "街景", "霓虹"),
            previewIllust(1202, "窗边的猫", 1200, 900, "猫", "室内"),
            previewIllust(1203, "末班车的乘客", 840, 1120, "電車", "夜")
        )
    ),
    RecommendedArtistSection(
        artist = UserSummaryDto(13, "冬木", "fuyuki", ""),
        works = emptyList(),
        loading = true
    )
)

private fun previewIllust(
    id: Long,
    title: String,
    width: Int,
    height: Int,
    vararg tags: String
) = IllustSummaryDto(
    id = id,
    title = title,
    authorId = 11,
    authorName = "海风与纸",
    width = width,
    height = height,
    pageCount = 1,
    totalBookmarks = 128,
    totalViews = 2048,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = tags.toList(),
    previewUrl = "fixture:$id",
    createDate = "2026-11-20T18:30:00+09:00"
)
