package org.nsh07.pomodoro.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.nsh07.pomodoro.ui.notification.PtiloNotificationCenter
import org.nsh07.pomodoro.ui.notification.PtiloNotificationChannel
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
    fun notificationsRemainIndependentWhenPulseHubAndGlobalHubAreDisabled() {
        val center = PtiloNotificationCenter().apply {
            settings = PtiloSettings(
                navigation = NavigationSettings(
                    inAppNotificationsEnabled = true,
                    inAppNotifyResumeProgress = true,
                    pulseHubEnabled = false,
                    globalHubEnabled = false
                )
            )
        }
        val host = PtiloPulseHubHost(center).apply {
            settings = center.settings
            effectiveSidebar = false
        }
        center.registerProgressController(createControllerWithPendingBanner())

        assertTrue(center.shouldShowStandaloneOverlay())
        assertNotNull(center.activeResumeNotification())
        assertNull(host.activeInterruptCard())
    }

    @Test
    fun visibleHubClaimSuppressesDuplicatePopupAndReleaseRestoresIt() {
        val center = PtiloNotificationCenter()
        val host = PtiloPulseHubHost(center).apply {
            settings = PtiloSettings(
                navigation = NavigationSettings(
                    inAppNotificationsEnabled = true,
                    inAppNotifyResumeProgress = true,
                    pulseHubEnabled = true,
                    pulseHubDesktopSidebarEnabled = true,
                    pulseHubReceiveNotifications = true,
                    pulseHubSuppressDuplicatePopupWhenVisible = true
                )
            )
            effectiveSidebar = true
            desktopSidebarHasSpace = true
        }
        center.registerProgressController(createControllerWithPendingBanner())

        // 中枢尚未认领时，独立悬浮通知照常展示
        assertTrue(center.shouldShowStandaloneOverlay())

        // 中枢可见并认领通道后，中枢展示通知，独立弹窗自动避让
        center.claim("desktop_sidebar_pulse", setOf(PtiloNotificationChannel.RESUME_PROGRESS))
        assertFalse(center.shouldShowStandaloneOverlay())
        val card = host.activeInterruptCard()
        assertNotNull(card)
        assertEquals("恢复", card.actionLabel)
        assertNotNull(card.onMuteForSession)

        // 中枢隐藏或关闭释放认领后，独立弹窗立刻自动恢复
        center.release("desktop_sidebar_pulse")
        assertTrue(center.shouldShowStandaloneOverlay())
    }

    @Test
    fun mirrorModeAllowsBothHubAndStandaloneOverlaySimultaneously() {
        val center = PtiloNotificationCenter()
        val host = PtiloPulseHubHost(center).apply {
            settings = PtiloSettings(
                navigation = NavigationSettings(
                    inAppNotificationsEnabled = true,
                    inAppNotifyResumeProgress = true,
                    pulseHubEnabled = true,
                    pulseHubDesktopSidebarEnabled = true,
                    pulseHubReceiveNotifications = true,
                    pulseHubSuppressDuplicatePopupWhenVisible = false
                )
            )
            effectiveSidebar = true
            desktopSidebarHasSpace = true
        }
        center.registerProgressController(createControllerWithPendingBanner())
        center.claim("desktop_sidebar_pulse", setOf(PtiloNotificationChannel.RESUME_PROGRESS))

        assertNotNull(host.activeInterruptCard())
        assertTrue(center.shouldShowStandaloneOverlay())
    }

    @Test
    fun sessionDndBellSuppressesAllFutureResumeNotificationsInAppLifecycle() {
        val center = PtiloNotificationCenter().apply {
            settings = PtiloSettings(navigation = NavigationSettings(inAppNotificationsEnabled = true))
        }
        val firstController = createControllerWithPendingBanner()
        center.registerProgressController(firstController)
        assertTrue(center.shouldShowStandaloneOverlay())

        firstController.muteForSession()

        assertTrue(PtiloNotificationDndStore.mutedForSession)
        assertFalse(center.shouldShowStandaloneOverlay())
        assertNull(center.activeResumeNotification())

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
