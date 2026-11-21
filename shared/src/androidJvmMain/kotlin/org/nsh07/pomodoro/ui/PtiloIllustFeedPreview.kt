package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode

@Preview(name = "Illustrations · masonry · light", widthDp = 412, heightDp = 840)
@Composable
private fun MasonryFeedPreview() = FeedPreview(FeedLayoutMode.MASONRY)

@Preview(name = "Illustrations · grid media · light", widthDp = 412, heightDp = 840)
@Composable
private fun SocialGridFeedPreview() = FeedPreview(FeedLayoutMode.SOCIAL, multiFirst = true)

@Preview(name = "Illustrations · tiled media · dark", widthDp = 412, heightDp = 840)
@Composable
private fun SocialTiledFeedPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL,
    dark = true,
    multiFirst = true,
    settings = PtiloSettings(multiImageLayoutMode = MultiImageLayoutMode.TILED)
)

@Preview(name = "Illustrations · paired single posts · dark", widthDp = 820, heightDp = 1000)
@Composable
private fun SocialDoubleFeedPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL,
    dark = true,
    settings = PtiloSettings(socialPostColumnMode = SocialPostColumnMode.DOUBLE, cardShowQuickDownload = true)
)

@Preview(name = "Illustrations · adaptive group across an album · phone", widthDp = 360, heightDp = 800)
@Composable
private fun AdaptiveSocialFeedPhonePreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL, interleaveAlbum = true,
    settings = PtiloSettings(mergeSingleImagePosts = true)
)

@Preview(name = "Illustrations · adaptive group across an album · dark", widthDp = 820, heightDp = 950)
@Composable
private fun AdaptiveSocialFeedDesktopPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL, dark = true, interleaveAlbum = true,
    settings = PtiloSettings(mergeSingleImagePosts = true, cardShowQuickDownload = true)
)

@Preview(name = "Adaptive merging switch · large text", widthDp = 320, fontScale = 1.3f)
@Composable
private fun MergeSingleImagePostsSettingPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Column(Modifier.padding(16.dp)) { MergeSingleImagePostsSetting(checked = true) {} }
        }
    }
}

@Preview(name = "Layout preferences · narrow · large text", widthDp = 320, heightDp = 680, fontScale = 1.3f)
@Composable
private fun FeedPreferencesPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                PtiloFeedPresentationSettings(PtiloSettings(followingFeedLayout = FeedLayoutMode.SOCIAL)) {}
            }
        }
    }
}

@Composable
private fun FeedPreview(
    layout: FeedLayoutMode,
    dark: Boolean = false,
    multiFirst: Boolean = false,
    interleaveAlbum: Boolean = false,
    settings: PtiloSettings = PtiloSettings()
) {
    val single = IllustSummaryDto(
        id = 101, title = "沿着海岸回家", authorId = 1, authorName = "纸风车工作室",
        width = 1160, height = 780, pageCount = 1, totalBookmarks = 327, totalViews = 1810,
        isBookmarked = true, isAi = false, isR18 = false, tags = emptyList(), previewUrl = "fixture:coast"
    )
    val portrait = single.copy(id = 102, title = "深夜车站与最后一班列车", width = 780, height = 1180, isBookmarked = false)
    val album = single.copy(id = 103, title = "六张冬日速写", pageCount = 6, pageUrls = List(6) { "fixture:page/$it" })
    CompositionLocalProvider(LocalInspectionMode provides true) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            Surface {
                PtiloIllustFeedLayout(
                    items = when {
                        interleaveAlbum -> listOf(single, album, portrait, portrait.copy(id = 104, title = "还未配对的作品"))
                        multiFirst -> listOf(album, single, portrait)
                        else -> listOf(single, portrait, album)
                    },
                    settings = settings,
                    layoutMode = layout,
                    selectedId = portrait.id,
                    bottomPadding = 12.dp,
                    minCardWidth = 140.dp,
                    spacing = 8.dp,
                    onSelectIllust = {},
                    onQuickDownload = {},
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
