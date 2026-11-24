package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.CardInformationPreferences
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.ArtworkCardSettings
import org.ptilo.core.domain.FeedPresentationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SocialPostColumnMode

@Preview(name = "Illustrations · masonry · light", widthDp = 412, heightDp = 840)
@Composable
private fun MasonryFeedPreview() = FeedPreview(FeedLayoutMode.MASONRY)

@Preview(name = "Illustrations · masonry highlight · 360dp narrow", widthDp = 360, heightDp = 800)
@Composable
private fun MasonryHighlightNarrowPreview() = FeedPreview(FeedLayoutMode.MASONRY, dark = false)

@Preview(name = "Illustrations · social highlight · 400x890 mobile baseline", widthDp = 400, heightDp = 890)
@Composable
private fun SocialHighlightMobilePreview() = FeedPreview(FeedLayoutMode.SOCIAL, dark = false)

@Preview(name = "Illustrations · social highlight · dark", widthDp = 400, heightDp = 890)
@Composable
private fun SocialHighlightDarkPreview() = FeedPreview(FeedLayoutMode.SOCIAL, dark = true)

@Preview(name = "Illustrations · grid media · light", widthDp = 412, heightDp = 840)
@Composable
private fun SocialGridFeedPreview() = FeedPreview(FeedLayoutMode.SOCIAL, multiFirst = true)

@Preview(name = "Illustrations · tiled media · dark", widthDp = 412, heightDp = 840)
@Composable
private fun SocialTiledFeedPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL,
    dark = true,
    multiFirst = true,
    settings = PtiloSettings(feedPresentation = FeedPresentationSettings(multiImageLayoutMode = MultiImageLayoutMode.TILED))
)

@Preview(name = "Illustrations · paired single posts · dark", widthDp = 820, heightDp = 1000)
@Composable
private fun SocialDoubleFeedPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL,
    dark = true,
    settings = PtiloSettings(
        feedPresentation = FeedPresentationSettings(socialPostColumnMode = SocialPostColumnMode.DOUBLE),
        cards = ArtworkCardSettings(socialCardInformation = CardInformationPreferences(showQuickDownload = true)),
    )
)

@Preview(name = "Illustrations · adaptive group across an album · phone", widthDp = 360, heightDp = 800)
@Composable
private fun AdaptiveSocialFeedPhonePreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL, interleaveAlbum = true,
    settings = PtiloSettings(feedPresentation = FeedPresentationSettings(mergeSingleImagePosts = true))
)

@Preview(name = "Illustrations · adaptive group across an album · dark", widthDp = 820, heightDp = 950)
@Composable
private fun AdaptiveSocialFeedDesktopPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL, dark = true, interleaveAlbum = true,
    settings = PtiloSettings(
        feedPresentation = FeedPresentationSettings(mergeSingleImagePosts = true),
        cards = ArtworkCardSettings(socialCardInformation = CardInformationPreferences(showQuickDownload = true)),
    )
)

@Preview(name = "Illustrations · compact author profiles · large text", widthDp = 320, heightDp = 820, fontScale = 1.3f)
@Composable
private fun AdaptiveSocialFeedLargeTextPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL, interleaveAlbum = true,
    settings = PtiloSettings(
        feedPresentation = FeedPresentationSettings(mergeSingleImagePosts = true),
        cards = ArtworkCardSettings(socialCardInformation = CardInformationPreferences(showQuickDownload = true)),
    )
)

@Preview(name = "Image overlays · merged and album · compact", widthDp = 320, heightDp = 800, fontScale = 1.3f)
@Composable
private fun AdaptiveSocialOverlayPreview() = FeedPreview(
    layout = FeedLayoutMode.SOCIAL,
    interleaveAlbum = true,
    settings = PtiloSettings(
        feedPresentation = FeedPresentationSettings(mergeSingleImagePosts = true),
        cards = ArtworkCardSettings(
            socialCardInformation = CardInformationPreferences(style = CardInfoStyle.OVERLAY, showTags = true, showQuickDownload = true),
        ),
    )
)

@Preview(name = "Image overlays · shared style · dark", widthDp = 400, heightDp = 660)
@Composable
private fun MasonryOverlayPreview() = FeedPreview(
    layout = FeedLayoutMode.MASONRY,
    dark = true,
    settings = PtiloSettings(cards = ArtworkCardSettings(cardInfoStyle = CardInfoStyle.OVERLAY, cardShowTags = true))
)

@Preview(name = "Information profiles · narrow", widthDp = 320, heightDp = 680)
@Composable
private fun CardInformationEditorPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                var settings by remember { mutableStateOf(PtiloSettings(
                    cards = ArtworkCardSettings(cardInfoStyle = CardInfoStyle.OVERLAY, cardShowTags = true),
                )) }
                PtiloCardInformationEditor(settings) { settings = it }
            }
        }
    }
}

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
                PtiloFeedPresentationSettings(PtiloSettings(
                    feedPresentation = FeedPresentationSettings(followingFeedLayout = FeedLayoutMode.SOCIAL),
                )) {}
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
        id = 101,
        title = "沿着海岸回家",
        authorId = 1,
        authorName = "纸风车工作室",
        width = 1160,
        height = 780,
        pageCount = 1,
        totalBookmarks = 327,
        totalViews = 1810,
        isBookmarked = true,
        isAi = false,
        isR18 = false,
        tags = listOf("風景", "海辺", "夕方"),
        previewUrl = "fixture:coast",
        createDate = "2026-11-20T18:30:00+09:00"
    )
    val portrait = single.copy(
        id = 102,
        title = "深夜车站与最后一班列车",
        authorId = 2,
        authorName = "夜行猫",
        width = 780,
        height = 1180,
        totalBookmarks = 1293,
        totalViews = 14200,
        isBookmarked = false,
        isR18 = true,
        tags = listOf("オリジナル", "夜"),
        createDate = "2026-11-21T01:15:00+09:00"
    )
    val album = single.copy(
        id = 103,
        title = "六张冬日速写",
        authorId = 3,
        authorName = "冬木",
        pageCount = 6,
        pageUrls = List(6) { "fixture:page/$it" },
        tags = listOf("スケッチ", "冬")
    )
    val artistProfiles = mapOf(
        1L to UserDetailDto(1, "纸风车工作室", "paperwind", "", "画海边的日常，也收集傍晚的颜色。"),
        2L to UserDetailDto(2, "夜行猫", "nightcat", "", "记录夜晚的街景、末班车和那些错过的故事。")
    )
    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalPtiloOpenArtist provides { _, _ -> },
        LocalSocialArtistPreviewProfiles provides artistProfiles
    ) {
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
                    spacing = 12.dp,
                    onSelectIllust = {},
                    onQuickDownload = {},
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
