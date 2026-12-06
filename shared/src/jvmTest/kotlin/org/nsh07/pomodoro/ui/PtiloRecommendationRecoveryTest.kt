package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PixivNovel
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PtiloRecommendationRecoveryTest {
    @Test
    fun hotTagsErrorAndToolbarRefreshBothRetryTagsRatherThanRecommendations() = withPhoneAuditEnvironment { env ->
        val viewport = PhoneAuditViewports.NARROW_360
        var tagRefreshes = 0
        var recommendRefreshes = 0
        runPhoneAuditUiTest(viewport) {
            setContent {
                PhoneAuditContentHost(env, viewport) {
                    PtiloRecommendPage(
                        rankingPreviewItems = emptyList(), recommendedItems = emptyList(), trendingTags = emptyList(),
                        hasMore = false, selectedId = null, windowTier = PtiloWindowTier.PHONE,
                        settings = env.settings.copy(shaftNative = env.settings.shaftNative.copy(recommendHotTagsFirst = true)),
                        isLoading = false, error = null, isLoggedIn = true, bottomPadding = 88.dp,
                        onRefresh = { recommendRefreshes++ }, onLoadMore = {}, onOpenLogin = {},
                        onOpenFullRanking = {}, onSelectIllust = {}, onQuickDownload = {}, onSelectTagSearch = {},
                        hotTagsError = "fixture network failure", onRefreshHotTags = { tagRefreshes++ }
                    )
                }
            }
            requireDisplayedBounds("热门标签加载失败")
            onNodeWithText("重试").performClick()
            onNodeWithContentDescription("刷新").performClick()
            runOnIdle {
                assertEquals(2, tagRefreshes)
                assertEquals(0, recommendRefreshes)
            }
        }
    }

    @Test
    fun mixedFeedShowsIllustrationFailureAlongsideNovelAndCanRecover() {
        PhoneAuditEnvironment(PixivNovel(id = 123L, title = "Fixture novel recommendation")).use { env ->
            val viewport = PhoneAuditViewports.BASELINE_2670x1200
            val illustration = PhoneAuditFixtures.illusts.first().copy(title = "Fixture illustration recommendation", previewUrl = "")
            val failure = mutableStateOf(true)
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env, viewport) {
                        Box {
                            PtiloRecommendPage(
                                rankingPreviewItems = emptyList(), recommendedItems = if (failure.value) emptyList() else listOf(illustration),
                                trendingTags = emptyList(), hasMore = false, selectedId = null,
                                windowTier = PtiloWindowTier.PHONE, settings = env.settings,
                                isLoading = false, error = "fixture illustration failure".takeIf { failure.value },
                                isLoggedIn = true, bottomPadding = 88.dp,
                                onRefresh = { failure.value = false }, onLoadMore = {}, onOpenLogin = {},
                                onOpenFullRanking = {}, onSelectIllust = {}, onQuickDownload = {}, onSelectTagSearch = {}
                            )
                        }
                    }
                }
                waitUntil(timeoutMillis = 5_000) { displayedNodesWithText("Fixture novel recommendation", useUnmergedTree = true).isNotEmpty() }
                requireDisplayedBounds("插画推荐加载失败")
                onNodeWithText("重试插画推荐").performClick()
                requireDisplayedBounds("Fixture illustration recommendation", useUnmergedTree = true)
                requireDisplayedBounds("Fixture novel recommendation", useUnmergedTree = true)
            }
        }
    }
}
