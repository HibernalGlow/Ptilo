package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardInfoStyle
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PtiloHomeAndFollowingLayoutAuditTest {

    @Test
    fun cardTags_dynamicallyWrapTwoLinesWithoutOverflowClipOrVerticalWrap() = withPhoneAuditEnvironment { env ->
        val sampleWork = PhoneAuditFixtures.illusts[1] // 9 个标签（含 #裸足脚底 #搔痒 等长短混合）
        val cardWidths = listOf(184.dp to PhoneAuditViewports.BASELINE_2670x1200, 164.dp to PhoneAuditViewports.NARROW_360)

        cardWidths.forEach { (boxWidth, viewport) ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        Box(modifier = Modifier.width(boxWidth)) {
                            PtiloExpressiveCardTags(
                                illust = sampleWork,
                                overlay = true,
                                compact = false,
                                maxLines = 2
                            )
                        }
                    }
                }
                waitForIdle()

                val firstTag = requireDisplayedBounds("#裸足脚底", useUnmergedTree = true)
                val secondTag = requireDisplayedBounds("#搔痒", useUnmergedTree = true)
                val rowTwoCandidate = displayedNodesWithText("#足裏", useUnmergedTree = true).firstOrNull()?.boundsInRoot
                    ?: displayedNodesWithText("#くすぐり", useUnmergedTree = true).firstOrNull()?.boundsInRoot
                val overflowPill = displayedNodesWithText("+", substring = true, useUnmergedTree = true)
                    .firstOrNull { node ->
                        node.boundsInRoot.width > 0f &&
                            !displayedNodesWithText("#", substring = true, useUnmergedTree = true).any { it.id == node.id }
                    }?.boundsInRoot

                val maxCardPx = boxWidth.value * viewport.density.density + 1.5f
                assertTrue(firstTag.right <= maxCardPx, "First tag overflowed ${boxWidth}: $firstTag")
                assertTrue(secondTag.right <= maxCardPx, "Second tag overflowed ${boxWidth}: $secondTag")
                assertNoOverlap(firstTag, secondTag, "#裸足脚底", "#搔痒")

                val allTags = displayedNodesWithText("#", substring = true, useUnmergedTree = true)
                    .map { it.boundsInRoot }
                    .filter { it.width > 1f && it.height > 1f }
                val distinctRows = allTags.map { (it.top / (6f * viewport.density.density)).toInt() }.distinct().size
                assertTrue(
                    distinctRows >= 2 || rowTwoCandidate != null,
                    "Expected card tags to dynamically wrap onto 2 lines at width=$boxWidth, got rows=$distinctRows, tags=$allTags"
                )

                if (overflowPill != null) {
                    assertTrue(overflowPill.right <= maxCardPx, "Overflow pill +N clipped on right at $boxWidth: $overflowPill")
                    assertSingleLine(overflowPill, viewport, maxHeightDp = 26.dp, label = "Card tag +N overflow pill at $boxWidth")
                    assertNotSquished(overflowPill, viewport, minWidthDp = 16.dp, minHeightDp = 12.dp, label = "Card tag +N pill at $boxWidth")
                    allTags.forEachIndexed { idx, tagBounds ->
                        assertNoOverlap(tagBounds, overflowPill, "tag[$idx]", "+N pill")
                    }
                }
            }
        }
    }

    @Test
    fun illustMasonryCards_twoColumnPhoneTagsNeverClipOrOverlapAuthorRow() = withPhoneAuditEnvironment { env ->
        val cardOverlaySettings = env.settings.copy(
            cards = env.settings.cards.copy(
                cardInfoStyle = CardInfoStyle.OVERLAY,
                cardShowTags = true
            )
        )
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport, settings = cardOverlaySettings) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                PtiloIllustMasonryCard(
                                    illust = PhoneAuditFixtures.illusts[0],
                                    settings = cardOverlaySettings,
                                    selected = false,
                                    onClick = {},
                                    onDownload = {},
                                    onOpenArtist = {}
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                PtiloIllustMasonryCard(
                                    illust = PhoneAuditFixtures.illusts[1],
                                    settings = cardOverlaySettings,
                                    selected = false,
                                    onClick = {},
                                    onDownload = {},
                                    onOpenArtist = {}
                                )
                            }
                        }
                    }
                }
                waitForIdle()

                val leftCardTitle = requireDisplayedBounds("夏きあちゃん")
                val leftAuthor = requireDisplayedBounds("街子まき", substring = true, useUnmergedTree = true)
                val leftTag1 = requireDisplayedBounds("#萍亚(きあ)", substring = false, useUnmergedTree = true)
                val leftTag2 = requireDisplayedBounds("#萍亚", substring = false, useUnmergedTree = true)
                val rightAuthor = requireDisplayedBounds("sheep", substring = true, useUnmergedTree = true)
                val rightTag1 = requireDisplayedBounds("#裸足脚底", useUnmergedTree = true)
                val rightTag2 = requireDisplayedBounds("#搔痒", useUnmergedTree = true)

                listOf(
                    "leftTitle" to leftCardTitle,
                    "leftAuthor" to leftAuthor,
                    "leftTag1" to leftTag1,
                    "leftTag2" to leftTag2,
                    "rightAuthor" to rightAuthor,
                    "rightTag1" to rightTag1,
                    "rightTag2" to rightTag2
                ).forEach { (label, rect) ->
                    assertWithinViewport(rect, viewport, label)
                }

                assertNoOverlap(leftTag1, leftAuthor, "left #萍亚(きあ)", "left author row")
                assertNoOverlap(leftTag2, leftAuthor, "left #萍亚", "left author row")
                assertNoOverlap(rightTag1, rightAuthor, "right #裸足脚底", "right author row")
                assertNoOverlap(rightTag2, rightAuthor, "right #搔痒", "right author row")
            }
        }
    }

    @Test
    fun socialIllustPost_wrapsTagsCleanlyOnPhone() = withPhoneAuditEnvironment { env ->
        val socialSettings = env.settings.copy(
            cards = env.settings.cards.copy(
                socialCardInformation = env.settings.cards.socialCardInformation.copy(showTags = true)
            )
        )
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport, settings = socialSettings) {
                        PtiloSocialIllustPost(
                            illust = PhoneAuditFixtures.illusts[1],
                            settings = socialSettings,
                            selected = false,
                            onClick = {},
                            onDownload = {}
                        )
                    }
                }
                waitForIdle()

                val titleBounds = requireDisplayedBounds("小游戏", useUnmergedTree = true)
                val tag1 = requireDisplayedBounds("#裸足脚底", useUnmergedTree = true)
                val tag2 = requireDisplayedBounds("#搔痒", useUnmergedTree = true)
                assertWithinViewport(titleBounds, viewport, "social post title")
                assertWithinViewport(tag1, viewport, "social tag1")
                assertWithinViewport(tag2, viewport, "social tag2")
                assertNoOverlap(tag1, tag2, "social #裸足脚底", "social #搔痒")
            }
        }
    }

    @Test
    fun recommendPage_headerTabsAndRankingStripNeverCrowdOrHideLabels() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        PtiloRecommendPage(
                            rankingPreviewItems = PhoneAuditFixtures.illusts,
                            recommendedItems = PhoneAuditFixtures.illusts,
                            trendingTags = PhoneAuditFixtures.trendingTags,
                            hasMore = false,
                            selectedId = null,
                            settings = env.settings,
                            windowTier = PtiloWindowTier.PHONE,
                            isLoading = false,
                            error = null,
                            isLoggedIn = true,
                            bottomPadding = 88.dp,
                            onRefresh = {},
                            onLoadMore = {},
                            onOpenLogin = {},
                            onOpenFullRanking = {},
                            onSelectIllust = {},
                            onQuickDownload = {},
                            onSelectTagSearch = {},
                            showR18Tab = true,
                            r18Mode = R18ChannelMode.DAY_R18,
                            r18Items = PhoneAuditFixtures.illusts
                        )
                    }
                }
                waitForIdle()

                val recommendTab = requireDisplayedBounds("推荐内容")
                val hotTagTab = requireDisplayedBounds("热门标签")
                val r18Btn = requireDisplayedDescBounds("R-18 专区")
                val refreshBtn = requireDisplayedDescBounds("刷新")
                val recallBtn = requireDisplayedDescBounds("回顾推荐内容")
                val rankingTitle = requireDisplayedBounds("今日排行榜")
                val viewMore = requireDisplayedBounds("查看更多 >")

                val headerItems = listOf(
                    "推荐内容" to recommendTab,
                    "热门标签" to hotTagTab,
                    "回顾推荐内容" to recallBtn,
                    "R-18 专区" to r18Btn,
                    "刷新" to refreshBtn
                )
                headerItems.forEach { (name, rect) ->
                    assertWithinViewport(rect, viewport, "Recommend header/$name")
                }
                assertNotSquished(recommendTab, viewport, minWidthDp = 76.dp, minHeightDp = 34.dp, label = "推荐内容 tab")
                assertNotSquished(hotTagTab, viewport, minWidthDp = 76.dp, minHeightDp = 34.dp, label = "热门标签 tab")
                assertSingleLine(recommendTab, viewport, maxHeightDp = 56.dp, label = "推荐内容 tab")
                assertSingleLine(hotTagTab, viewport, maxHeightDp = 56.dp, label = "热门标签 tab")
                assertNoPairwiseOverlap(headerItems)

                assertWithinViewport(rankingTitle, viewport, "今日排行榜")
                assertWithinViewport(viewMore, viewport, "查看更多 >")
                assertNoOverlap(rankingTitle, viewMore, "今日排行榜", "查看更多 >")
            }
        }
    }

    @Test
    fun followingPage_titleNeverOverlapsMediaLensOrActionButtons() = withPhoneAuditEnvironment { env ->
        listOf(true, false).forEach { loggedIn ->
            PhoneAuditViewports.ALL.forEach { viewport ->
                runPhoneAuditUiTest(viewport) {
                    setContent {
                        PhoneAuditContentHost(env = env, viewport = viewport) {
                            PtiloFollowingPage(
                                restrict = "all",
                                items = PhoneAuditFixtures.illusts,
                                hasMore = false,
                                selectedId = null,
                                settings = env.settings,
                                windowTier = PtiloWindowTier.PHONE,
                                isLoading = false,
                                error = null,
                                isLoggedIn = loggedIn,
                                bottomPadding = 88.dp,
                                onSelectRestrict = {},
                                onRefresh = {},
                                onLoadMore = {},
                                onOpenLogin = {},
                                onSelectIllust = {},
                                onQuickDownload = {}
                            )
                        }
                    }
                    waitForIdle()

                    val titleBounds = requireDisplayedBounds("关注动态")
                    val recallBtn = requireDisplayedDescBounds("回顾当前关注动态")
                    val refreshBtn = requireDisplayedDescBounds("刷新")
                    val allLens = requireDisplayedBounds("全部", substring = true)
                    val pictureLens = requireDisplayedBounds("插画", substring = true)
                    val novelLens = requireDisplayedBounds("小说", substring = true)
                    val publicChip = requireDisplayedBounds("公开关注")
                    val privateChip = requireDisplayedBounds("悄悄关注")

                    val controls = mutableListOf(
                        "关注动态" to titleBounds,
                        "回顾当前关注动态" to recallBtn,
                        "刷新" to refreshBtn,
                        "全部" to allLens,
                        "插画" to pictureLens,
                        "小说" to novelLens
                    )
                    if (!loggedIn) {
                        controls += "登录" to requireDisplayedBounds("登录")
                    }

                    controls.forEach { (name, rect) ->
                        assertWithinViewport(rect, viewport, "Following/$name (loggedIn=$loggedIn)")
                    }
                    assertNoPairwiseOverlap(controls)

                    assertNotSquished(allLens, viewport, minWidthDp = 44.dp, minHeightDp = 32.dp, label = "Following lens 全部")
                    assertNotSquished(pictureLens, viewport, minWidthDp = 52.dp, minHeightDp = 32.dp, label = "Following lens 插画")
                    assertNotSquished(novelLens, viewport, minWidthDp = 44.dp, minHeightDp = 32.dp, label = "Following lens 小说")
                    assertWithinViewport(publicChip, viewport, "公开关注")
                    assertWithinViewport(privateChip, viewport, "悄悄关注")
                    assertNoOverlap(publicChip, privateChip, "公开关注", "悄悄关注")
                }
            }
        }
    }

    @Test
    fun mainTopBarAndBottomDock_fitWithoutOverflowOrCollision() = withPhoneAuditEnvironment { env ->
        PhoneAuditViewports.ALL.forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PtiloMainTopBar(
                                activeTab = PtiloTab.FOLLOWING,
                                settings = env.settings,
                                windowTier = PtiloWindowTier.PHONE,
                                effectiveSidebar = false,
                                authStatus = PhoneAuditFixtures.authStatus,
                                searchQuery = "",
                                activeDownloadCount = 2,
                                showBackButton = false,
                                subPageTitle = null,
                                applyStatusBarsPadding = false,
                                onSearchQueryChange = {},
                                onSubmitSearch = {},
                                onOpenSearchPage = {},
                                onAccountClick = {},
                                workspaceBubbleSlot = {
                                    Box(modifier = Modifier.size(36.dp)) {
                                        Text("画师")
                                    }
                                },
                                hasActiveWorkspaceBubble = true
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            PtiloBottomDockBar(
                                visibleTabs = listOf(
                                    PtiloTab.RECOMMEND,
                                    PtiloTab.DISCOVER,
                                    PtiloTab.FOLLOWING,
                                    PtiloTab.LIBRARY,
                                    PtiloTab.ME
                                ),
                                activeTab = PtiloTab.FOLLOWING,
                                settings = env.settings,
                                windowTier = PtiloWindowTier.PHONE,
                                onTabSelect = {}
                            )
                        }
                    }
                }
                waitForIdle()

                val search = requireDisplayedBounds("搜索", substring = true)
                val activeDockLabel = requireDisplayedBounds("动态")
                val bubble = requireDisplayedBounds("画师")
                assertWithinViewport(search, viewport, "TopBar search")
                assertWithinViewport(bubble, viewport, "TopBar workspace bubble")
                assertWithinViewport(activeDockLabel, viewport, "BottomDock active label")
                assertNoOverlap(search, bubble, "TopBar search", "TopBar bubble")
            }
        }
    }

    @Test
    fun multiImageMasonryCard_rendersNarrowBentoAndCompactWidthsWithoutCoerceRangeCrash() = withPhoneAuditEnvironment { env ->
        val multiPageWork = PhoneAuditFixtures.illusts[0].copy(
            id = 9001L,
            width = 720,
            height = 1200,
            pageCount = 4,
            pageUrls = listOf(
                "preview://sample/1.jpg",
                "preview://sample/2.jpg",
                "preview://sample/3.jpg",
                "preview://sample/4.jpg"
            )
        )
        val viewport520Dpi = PhoneViewportSpec(
            label = "2670x1200@3.25 (520dpi)",
            width = (1200f / 3.25f).dp,
            height = (2670f / 3.25f).dp,
            density = androidx.compose.ui.unit.Density(3.25f, 1f)
        )
        listOf(viewport520Dpi, PhoneAuditViewports.NARROW_360).forEach { viewport ->
            runPhoneAuditUiTest(viewport) {
                setContent {
                    PhoneAuditContentHost(env = env, viewport = viewport) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.width((326f / 3.25f).dp)) {
                                    PtiloIllustMasonryCard(
                                        illust = multiPageWork,
                                        settings = env.settings,
                                        selected = false,
                                        onClick = {},
                                        onDownload = {}
                                    )
                                }
                                Box(modifier = Modifier.width(48.dp)) {
                                    PtiloIllustMasonryCard(
                                        illust = multiPageWork.copy(id = 9002L),
                                        settings = env.settings,
                                        selected = false,
                                        onClick = {},
                                        onDownload = {}
                                    )
                                }
                            }
                            PtiloDiscoverBentoGrid(
                                illusts = listOf(
                                    multiPageWork.copy(id = 9003L),
                                    multiPageWork.copy(id = 9004L, width = 1600, height = 1000),
                                    multiPageWork.copy(id = 9005L)
                                ),
                                settings = env.settings,
                                windowTier = PtiloWindowTier.PHONE,
                                onSelectIllust = {},
                                onQuickDownload = {},
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                waitForIdle()
            }
        }
    }

    @Test
    fun desktopSidebarRootTab_collapsesEmptyTopBarToSaveTopSpace() = withPhoneAuditEnvironment { env ->
        val desktopViewport = PhoneViewportSpec(
            label = "1280x840 Desktop",
            width = 1280.dp,
            height = 840.dp,
            density = androidx.compose.ui.unit.Density(1f, 1f)
        )
        val desktopSettings = env.settings.copy(
            navigation = env.settings.navigation.copy(
                dockHiddenTabs = listOf("LIBRARY", "QUICK_REVIEW", "NOVELS", "DOWNLOADS", "SETTINGS"),
                topBarShowHostBadge = false,
                topBarShowAccount = false
            )
        )
        runPhoneAuditUiTest(desktopViewport) {
            setContent {
                PhoneAuditContentHost(env = env, viewport = desktopViewport) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        PtiloMainTopBar(
                            activeTab = PtiloTab.RECOMMEND,
                            settings = desktopSettings,
                            windowTier = PtiloWindowTier.DESKTOP,
                            effectiveSidebar = true,
                            authStatus = PhoneAuditFixtures.authStatus,
                            searchQuery = "",
                            applyStatusBarsPadding = false,
                            onSearchQueryChange = {},
                            onSubmitSearch = {},
                            onOpenSearchPage = {},
                            onAccountClick = {}
                        )
                        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            Text("推荐内容")
                        }
                    }
                }
            }
            waitForIdle()

            val contentTop = requireDisplayedBounds("推荐内容").top
            assertTrue(
                contentTop <= 12f,
                "Expected collapsed desktop top bar <= 12px, but content started at $contentTop"
            )
        }
    }
}
