package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressSyncArchive
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloPulseHubNotificationRoutingTest {

    private class FakeFeedProgressRepo(private val checkpoint: FeedProgressCheckpoint?) : FeedProgressRepository {
        override val feedProgressChanges: Flow<Long> = emptyFlow()
        override suspend fun getCheckpoint(accountId: Long, streamKey: String): FeedProgressCheckpoint? = checkpoint
        override suspend fun saveCheckpoint(accountId: Long, checkpoint: FeedProgressCheckpoint) = Unit
        override suspend fun deleteCheckpoint(accountId: Long, streamKey: String, deletedAt: Long) = Unit
        override suspend fun clearAllCheckpoints(accountId: Long, deletedAt: Long) = Unit
        override suspend fun getAllCheckpoints(accountId: Long): List<FeedProgressCheckpoint> = listOfNotNull(checkpoint)
        override suspend fun getSyncArchive(accountId: Long): FeedProgressSyncArchive = FeedProgressSyncArchive()
        override suspend fun mergeSyncArchive(accountId: Long, remote: FeedProgressSyncArchive, now: Long): FeedProgressSyncArchive = remote
    }

    @BeforeTest
    fun setUp() {
        PtiloNotificationDndStore.resetForTest()
    }

    @AfterTest
    fun tearDown() {
        PtiloNotificationDndStore.resetForTest()
    }

    private fun createControllerWithPendingBanner(): PtiloFeedProgressController {
        val cp = FeedProgressCheckpoint(
            streamKey = "following",
            anchorWorkId = 1001L,
            approxIndex = 32,
            updatedAt = 1_700_000_000_000L,
            deviceId = "mac-client",
            deviceLabel = "Mac"
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val controller = PtiloFeedProgressController(
            streamKey = "following",
            items = emptyList(),
            onRequestMore = null,
            scrollToIndex = { _, _ -> },
            repository = FakeFeedProgressRepo(cp),
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = scope
        )
        controller.loadInitialCheckpoint()
        assertTrue(controller.shouldShowBanner)
        return controller
    }

    @Test
    fun mobileAlwaysUsesUnifiedTopNotificationOverlay() {
        val host = PtiloPulseHubHost().apply {
            settings = PtiloSettings(navigation = NavigationSettings(pulseHubEnabled = true))
            effectiveSidebar = false
        }
        host.registerProgressController(createControllerWithPendingBanner())

        assertFalse(host.isDesktopSidebarHostingInterrupt)
        assertTrue(host.shouldShowTopNotificationOverlay())
        assertNull(host.activeInterruptCard())
    }

    @Test
    fun desktopSidebarHostsInterruptWhenEnabledAndFallsBackToTopOverlayWhenDisabled() {
        val host = PtiloPulseHubHost().apply {
            settings = PtiloSettings(
                navigation = NavigationSettings(
                    pulseHubEnabled = true,
                    pulseHubDesktopSidebarEnabled = true,
                    pulseHubShowResumeProgressCard = true
                )
            )
            effectiveSidebar = true
            desktopSidebarHasSpace = true
        }
        host.registerProgressController(createControllerWithPendingBanner())

        assertTrue(host.isDesktopSidebarHostingInterrupt)
        assertFalse(host.shouldShowTopNotificationOverlay())
        val card = host.activeInterruptCard()
        assertNotNull(card)
        assertEquals("恢复", card.actionLabel)
        assertNotNull(card.onMuteForSession)

        // 关闭桌面端侧栏轮播后，自动回退到同一个顶栏悬浮通知层
        host.settings = PtiloSettings(
            navigation = NavigationSettings(
                pulseHubEnabled = true,
                pulseHubDesktopSidebarEnabled = false
            )
        )
        assertFalse(host.isDesktopSidebarHostingInterrupt)
        assertTrue(host.shouldShowTopNotificationOverlay())
        assertNull(host.activeInterruptCard())
    }

    @Test
    fun sessionDndBellSuppressesAllFutureResumeNotificationsInAppLifecycle() {
        val host = PtiloPulseHubHost().apply {
            settings = PtiloSettings(navigation = NavigationSettings(pulseHubEnabled = true))
            effectiveSidebar = false
        }
        val firstController = createControllerWithPendingBanner()
        host.registerProgressController(firstController)
        assertTrue(host.shouldShowTopNotificationOverlay())

        firstController.muteForSession()

        assertTrue(PtiloNotificationDndStore.mutedForSession)
        assertFalse(host.shouldShowTopNotificationOverlay())
        assertNull(host.activeInterruptCard())

        // 同一应用生命周期内新建的进度控制器也不会再弹出恢复通知
        val secondController = PtiloFeedProgressController(
            streamKey = "discover",
            items = emptyList(),
            onRequestMore = null,
            scrollToIndex = { _, _ -> },
            repository = FakeFeedProgressRepo(
                FeedProgressCheckpoint(
                    streamKey = "discover",
                    anchorWorkId = 2002L,
                    approxIndex = 20,
                    updatedAt = 1_700_000_000_000L,
                    deviceId = "mac-client",
                    deviceLabel = "Mac"
                )
            ),
            accountId = 1L,
            settings = PtiloSettings(),
            coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
        secondController.loadInitialCheckpoint()
        assertFalse(secondController.shouldShowBanner)
    }
}
