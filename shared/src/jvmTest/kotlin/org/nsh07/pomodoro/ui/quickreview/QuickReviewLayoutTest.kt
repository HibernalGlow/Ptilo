package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.LocalPtiloUpdateFeedLayout
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class QuickReviewLayoutTest {

    @Test
    fun phoneHeaderIsCompactScrollsAwayAndBottomBarExposesAllActions() = runComposeUiTest {
        val actions = mutableStateListOf<String>()
        val transferredViewports = mutableStateListOf<Pair<Int, Int>?>()
        val works = (1L..16L).map { id ->
            IllustSummaryDto(
                id = id,
                title = "Sample artwork #$id",
                authorId = 100L + id,
                authorName = "Artist $id",
                width = 800,
                height = 1200,
                pageCount = 1,
                totalBookmarks = 12,
                totalViews = 100,
                isBookmarked = false,
                isAi = false,
                isR18 = false,
                tags = emptyList(),
                previewUrl = "",
                pageUrls = emptyList()
            )
        }
        val state = QuickReviewPageState(
            batch = QuickReviewBatchSnapshot(
                id = "batch-2",
                accountId = 1L,
                createdAt = 0L,
                workIds = works.map { it.id },
                works = works,
                source = QuickReviewSource.FOLLOWING
            ),
            reviewedCount = 2,
            canGoPreviousBatch = true,
            canGoNextSavedBatch = false,
            batchIndex = 2,
            batchHistoryCount = 2
        )

        setContent {
            TomatoTheme(darkTheme = true, dynamicColor = false) {
                Box(Modifier.size(360.dp, 680.dp)) {
                    QuickReviewPage(
                        state = state,
                        settings = PtiloSettings(),
                        windowTier = PtiloWindowTier.PHONE,
                        selectedIllustId = null,
                        bottomPadding = 0.dp,
                        hasAccount = true,
                        accountId = null,
                        onAction = { command ->
                            // 视口保存是布局驱动的簿记命令，不属于底栏动作断言范围。
                            if (command !is QuickReviewCommand.SaveViewport) actions += command.toString()
                        },
                        onSelectIllust = {},
                        onQuickDownload = {},
                        onOpenNovel = {},
                        onMinimize = { actions += "MINIMIZE" },
                        onClose = { actions += "CLOSE" },
                        isBubble = true,
                        onTogglePresentation = {
                            transferredViewports += it
                            actions += "TOGGLE_PRESENTATION"
                        },
                        topBarTrailingSlot = {
                            Text("B", modifier = Modifier.testTag("quick_review_bubble_slot"))
                        }
                    )
                }
            }
        }

        val initialHeaderBounds = onNodeWithTag("quick_review_header").getBoundsInRoot()
        assertTrue(
            initialHeaderBounds.bottom - initialHeaderBounds.top <= 96.dp,
            "Compact Quick Review header should stay <= 96.dp, got ${initialHeaderBounds.bottom - initialHeaderBounds.top}"
        )

        onNodeWithTag("quick_review_bottom_bar").assertIsDisplayed()
        onNodeWithTag("quick_review_settings").assertIsDisplayed()
        onNodeWithTag("quick_review_presentation_toggle").assertIsDisplayed()
        onNodeWithTag("quick_review_bubble_slot").assertIsDisplayed()
        val settingsBounds = onNodeWithTag("quick_review_settings").getBoundsInRoot()
        val presentationBounds = onNodeWithTag("quick_review_presentation_toggle").getBoundsInRoot()
        val bubbleBounds = onNodeWithTag("quick_review_bubble_slot").getBoundsInRoot()
        assertTrue(
            settingsBounds.top >= initialHeaderBounds.top && settingsBounds.bottom <= initialHeaderBounds.bottom,
            "Quick Review settings action should live inside the header"
        )
        assertTrue(
            presentationBounds.left >= settingsBounds.right && bubbleBounds.left >= presentationBounds.right,
            "Presentation toggle should sit beside settings, before the workspace bubble"
        )

        onNodeWithTag("quick_review_prev_batch").performClick()
        onNodeWithTag("quick_review_next_batch").performClick()
        onNodeWithTag("quick_review_complete_batch").performClick()
        onNodeWithTag("quick_review_minimize").performClick()
        onNodeWithTag("quick_review_close").performClick()
        onNodeWithTag("quick_review_presentation_toggle").performClick()
        assertEquals(listOf(0 to 0), transferredViewports.toList())
        assertEquals(
            listOf("PreviousBatch", "NextBatch", "CompleteBatch", "MINIMIZE", "CLOSE", "TOGGLE_PRESENTATION"),
            actions.toList()
        )

        repeat(3) {
            onNodeWithTag("quick_review_feed").performTouchInput { swipeUp() }
            waitForIdle()
        }

        val collapsedHeaderBottom = onNodeWithTag("quick_review_header").getBoundsInRoot().bottom
        assertTrue(
            collapsedHeaderBottom <= 1.dp,
            "Quick Review header should auto-hide on scroll, bottom=$collapsedHeaderBottom"
        )

        // 列表中段回滑（手指下滑）时，标题栏应立即自动重新出现，无需滑回顶部
        onNodeWithTag("quick_review_feed").performTouchInput {
            swipeDown(startY = centerY - 100f, endY = centerY + 100f)
        }
        waitForIdle()
        val revealedHeaderBottom = onNodeWithTag("quick_review_header").getBoundsInRoot().bottom
        assertTrue(
            revealedHeaderBottom >= (initialHeaderBounds.bottom - initialHeaderBounds.top) - 1.dp,
            "Quick Review header should reappear on upward scroll mid-feed, bottom=$revealedHeaderBottom"
        )
        onNodeWithTag("quick_review_settings").assertIsDisplayed()
    }

    @Test
    fun reviewSettingsOfferFeedLayoutAndDetailTap() = runComposeUiTest {
        val applied = mutableStateListOf<FeedLayoutMode>()
        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalPtiloUpdateFeedLayout provides { _, mode -> applied += mode }) {
                    Box(Modifier.size(400.dp, 760.dp)) {
                        QuickReviewPage(
                            state = QuickReviewPageState(),
                            settings = PtiloSettings(),
                            windowTier = PtiloWindowTier.PHONE,
                            selectedIllustId = null,
                            bottomPadding = 0.dp,
                            hasAccount = true,
                            accountId = null,
                            onAction = {},
                            onSelectIllust = {},
                            onQuickDownload = {},
                            onOpenNovel = {},
                            onMinimize = {},
                            onClose = {}
                        )
                    }
                }
            }
        }

        onNodeWithTag("quick_review_settings").performClick()
        waitForIdle()
        onNodeWithTag("quick_review_layout_masonry").assertIsDisplayed()
        onNodeWithTag("quick_review_layout_social").assertIsDisplayed()
        onNodeWithTag("quick_review_open_detail_tap").assertIsDisplayed()
        onNodeWithTag("quick_review_auto_advance").assertIsDisplayed()
        onNodeWithTag("quick_review_layout_social").performClick()
        waitForIdle()
        assertEquals(listOf(FeedLayoutMode.SOCIAL), applied.toList())
    }
}
