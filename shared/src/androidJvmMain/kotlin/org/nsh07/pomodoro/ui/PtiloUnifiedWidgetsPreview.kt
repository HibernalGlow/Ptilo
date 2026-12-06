package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import org.nsh07.pomodoro.ui.widgets.DEFAULT_DISCOVER_WIDGET_PLACEMENTS
import org.nsh07.pomodoro.ui.widgets.DEFAULT_FOLLOWING_ARTISTS_WIDGET_PLACEMENTS
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.widgets.buildDiscoverWidgetDescriptors
import org.nsh07.pomodoro.ui.widgets.buildFollowingArtistsWidgetDescriptors
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PrimeTagIndexItem
import org.ptilo.core.contracts.PrimeTagInfo
import org.ptilo.core.contracts.ShaftDiscoverShelvesDto
import org.ptilo.core.contracts.SpotlightArticleDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Discover & Artists widgets · desktop dark", widthDp = 1120, heightDp = 960)
@Composable
private fun DiscoverAndArtistsWidgetsDesktopDarkPreview() = UnifiedWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.DESKTOP)

@Preview(name = "Discover & Artists widgets · phone light", widthDp = 412, heightDp = 920)
@Composable
private fun DiscoverAndArtistsWidgetsPhoneLightPreview() = UnifiedWidgetsPreviewHost(dark = false, tier = PtiloWindowTier.PHONE)

// 1200×2670 @3.0 主力测试机的窄屏编辑态：标题、提示、恢复默认、完成必须同屏可见可点
@Preview(name = "Artists widgets · narrow phone editing", widthDp = 360, heightDp = 780)
@Composable
private fun ArtistsWidgetsNarrowPhoneEditingPreview() =
    UnifiedWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.PHONE, editing = true)

@Composable
internal fun UnifiedWidgetsPreviewHost(dark: Boolean, tier: PtiloWindowTier, editing: Boolean = false) {
    val settings = remember { PtiloSettings() }
    val sampleIllust = IllustSummaryDto(
        id = 1001L,
        title = "星河夜曲",
        authorId = 11L,
        authorName = "海风与纸",
        width = 1200,
        height = 1600,
        pageCount = 1,
        totalBookmarks = 1280,
        totalViews = 5400,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = listOf("オリジナル"),
        previewUrl = ""
    )
    val shelves = remember {
        ShaftDiscoverShelvesDto(
            latest = listOf(sampleIllust, sampleIllust.copy(id = 1002L, title = "雨后电车站", width = 1600, height = 900)),
            recentHot = listOf(sampleIllust.copy(id = 1003L, title = "冬日温室")),
            siteRecommend = listOf(sampleIllust.copy(id = 1004L, title = "夜航星图")),
            spotlightArticles = listOf(SpotlightArticleDto(id = 1L, title = "都市夜景特辑", category = "illust", subcategoryLabel = "特辑")),
            primeTags = listOf(PrimeTagIndexItem(tag = PrimeTagInfo(name = "オリジナル", translated_name = "原创"), previewSquareUrls = emptyList()))
        )
    }
    val artistsState = remember {
        RecommendedArtistsState(
            users = listOf(
                UserSummaryDto(11L, "海风与纸", "paperwind", ""),
                UserSummaryDto(12L, "夜行猫", "nightcat", ""),
                UserSummaryDto(13L, "冬木", "fuyuki", "")
            ),
            works = mapOf(11L to listOf(sampleIllust))
        )
    }
    val cols = if (tier == PtiloWindowTier.PHONE) 2 else 4
    var artistPlacements by remember { mutableStateOf(DEFAULT_FOLLOWING_ARTISTS_WIDGET_PLACEMENTS) }
    var discoverPlacements by remember { mutableStateOf(DEFAULT_DISCOVER_WIDGET_PLACEMENTS) }

    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalPtiloOpenArtist provides { _, _ -> }
    ) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            ProvideExpressiveShapes(settings = settings) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        PtiloWidgetGrid(
                            placements = artistPlacements,
                            descriptors = buildFollowingArtistsWidgetDescriptors(
                                state = artistsState,
                                settings = settings,
                                onOpenArtist = { _, _ -> },
                                onOpenMore = {},
                                onRetry = {},
                                onSelectIllust = {},
                                onUpdateSettings = {}
                            ),
                            columns = cols,
                            isEditing = editing,
                            onEditingChange = {},
                            onPlacementsChange = { next, _ -> artistPlacements = next },
                            onResetDefault = {},
                            cellHeight = 136.dp,
                            headerTitle = "推荐画师模块"
                        )

                        PtiloWidgetGrid(
                            placements = discoverPlacements,
                            descriptors = buildDiscoverWidgetDescriptors(
                                shelves = shelves,
                                settings = settings,
                                windowTier = tier,
                                onOpenManga = {},
                                onOpenNovels = {},
                                onOpenSubChannel = {},
                                onOpenPrimeTagsDialog = {},
                                onSelectTagSearch = {},
                                onSelectIllust = {},
                                onQuickDownload = {},
                                onArticleClick = {}
                            ),
                            columns = cols,
                            isEditing = false,
                            onEditingChange = {},
                            onPlacementsChange = { next, _ -> discoverPlacements = next },
                            onResetDefault = {},
                            cellHeight = 140.dp,
                            headerTitle = "发现页小组件"
                        )
                    }
                }
            }
        }
    }
}
